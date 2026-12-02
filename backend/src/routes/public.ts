import { Router } from 'express';
import rateLimit from 'express-rate-limit';
import { z } from 'zod';
import { pool } from '../db.js';
import { addWireGuardPeer, removeWireGuardPeer } from '../wireguardAgent.js';

export const publicRouter = Router();

const provisionLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 30,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: 'Too many provisioning requests. Please try again later.' }
});

const wgPublicKeySchema = z
  .string()
  .trim()
  .regex(/^[A-Za-z0-9+/]{42}[AEIMQUYcgkosw048]=$/, 'Invalid WireGuard Curve25519 public key');

const provisionBodySchema = z.object({
  device_id: z.string().uuid(),
  client_public_key: wgPublicKeySchema,
  server_id: z.string().trim().min(2).max(40).regex(/^[a-z0-9-]+$/)
});

publicRouter.get('/health', async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({
      status: 'ok',
      timestamp: new Date().toISOString(),
      api_version: '1.0.0'
    });
  } catch {
    res.status(503).json({ status: 'degraded', timestamp: new Date().toISOString() });
  }
});

publicRouter.get('/servers', async (_req, res) => {
  const result = await pool.query(
    `SELECT id, country_name, country_code, city, endpoint_host, endpoint_port,
            public_key, supports_secure_core, supports_p2p, load_percent, status, dns_servers
     FROM vpn_servers
     ORDER BY CASE WHEN status = 'ONLINE' THEN 0 WHEN status = 'MAINTENANCE' THEN 1 ELSE 2 END,
              country_name ASC`
  );
  res.json({ servers: result.rows });
});

publicRouter.post('/provision', provisionLimiter, async (req, res) => {
  const parsed = provisionBodySchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: 'Invalid provisioning payload.' });
    return;
  }

  const { device_id, client_public_key, server_id } = parsed.data;
  const client = await pool.connect();

  try {
    await client.query('BEGIN');

    const serverRes = await client.query(
      `SELECT id, endpoint_host, endpoint_port, public_key, subnet_prefix, dns_servers, status
       FROM vpn_servers WHERE id = $1`,
      [server_id]
    );
    const server = serverRes.rows[0];
    if (!server || server.status !== 'ONLINE') {
      await client.query('ROLLBACK');
      res.status(404).json({ error: 'Selected server is unavailable or under maintenance.' });
      return;
    }

    // Reuse existing active allocation if this device/public key is already registered
    const existingRes = await client.query(
      `SELECT assigned_address FROM device_peers
       WHERE server_id = $1 AND client_public_key = $2 AND revoked_at IS NULL`,
      [server_id, client_public_key]
    );

    let assignedAddress: string;
    if (existingRes.rows[0]) {
      assignedAddress = existingRes.rows[0].assigned_address;
      await client.query(
        `UPDATE device_peers SET last_provisioned_at = NOW()
         WHERE server_id = $1 AND client_public_key = $2`,
        [server_id, client_public_key]
      );
    } else {
      const usedOctetsRes = await client.query<{ assigned_octet: number }>(
        `SELECT assigned_octet FROM device_peers WHERE server_id = $1 AND revoked_at IS NULL`,
        [server_id]
      );
      const used = new Set(usedOctetsRes.rows.map((r) => r.assigned_octet));
      let nextOctet = -1;
      for (let octet = 2; octet <= 254; octet++) {
        if (!used.has(octet)) {
          nextOctet = octet;
          break;
        }
      }
      if (nextOctet === -1) {
        await client.query('ROLLBACK');
        res.status(503).json({ error: 'Server peer IP pool is full.' });
        return;
      }

      assignedAddress = `${server.subnet_prefix}.${nextOctet}/32`;
      await client.query(
        `INSERT INTO device_peers (device_id, server_id, client_public_key, assigned_octet, assigned_address)
         VALUES ($1, $2, $3, $4, $5)`,
        [device_id, server_id, client_public_key, nextOctet, assignedAddress]
      );
    }

    await addWireGuardPeer(client_public_key, assignedAddress);
    await client.query('COMMIT');

    const dnsList = String(server.dns_servers || process.env.DEFAULT_DNS || '1.1.1.1, 1.0.0.1')
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);

    res.json({
      server_id: server.id,
      endpoint_host: server.endpoint_host,
      endpoint_port: server.endpoint_port,
      server_public_key: server.public_key,
      assigned_address: assignedAddress,
      dns_servers: dnsList,
      allowed_ips: ['0.0.0.0/0', '::/0'],
      persistent_keepalive: 25
    });
  } catch (err) {
    await client.query('ROLLBACK');
    res.status(500).json({ error: 'Failed to provision WireGuard peer.' });
  } finally {
    client.release();
  }
});

publicRouter.post('/revoke', provisionLimiter, async (req, res) => {
  const parsed = provisionBodySchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: 'Invalid revoke payload.' });
    return;
  }
  const { device_id, client_public_key, server_id } = parsed.data;
  await pool.query(
    `UPDATE device_peers
     SET revoked_at = NOW()
     WHERE device_id = $1 AND server_id = $2 AND client_public_key = $3 AND revoked_at IS NULL`,
    [device_id, server_id, client_public_key]
  );
  await removeWireGuardPeer(client_public_key);
  res.json({ revoked: true });
});
