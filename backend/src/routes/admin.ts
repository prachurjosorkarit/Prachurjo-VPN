import { Router } from 'express';
import rateLimit from 'express-rate-limit';
import { z } from 'zod';
import { pool } from '../db.js';
import {
  hashPassword,
  isAdminConfigured,
  issueAdminBearerToken,
  requireAdminAuth,
  verifyAdminSecret
} from '../auth.js';

export const adminRouter = Router();

const authLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  max: 15,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: 'Too many authentication attempts. Try again shortly.' }
});

const serverUpsertSchema = z.object({
  id: z.string().trim().min(2).max(40).regex(/^[a-z0-9-]+$/),
  country_name: z.string().trim().min(2).max(60),
  country_code: z.string().trim().length(2).transform((v) => v.toUpperCase()),
  city: z.string().trim().min(2).max(60),
  endpoint_host: z.string().trim().min(3).max(255),
  endpoint_port: z.number().int().min(1).max(65535),
  public_key: z
    .string()
    .trim()
    .regex(/^[A-Za-z0-9+/]{42}[AEIMQUYcgkosw048]=$/, 'Invalid WireGuard public key'),
  subnet_prefix: z
    .string()
    .trim()
    .regex(/^(\d{1,3}\.){2}\d{1,3}$/)
    .default('10.66.66'),
  dns_servers: z.string().trim().default('1.1.1.1, 1.0.0.1'),
  supports_secure_core: z.boolean().default(false),
  supports_p2p: z.boolean().default(false),
  load_percent: z.number().int().min(0).max(100).default(0),
  status: z.enum(['ONLINE', 'MAINTENANCE', 'OFFLINE']).default('ONLINE')
});

const appConfigSchema = z.object({
  min_android_version_code: z.number().int().min(1),
  latest_android_version_name: z.string().trim().min(1).max(32),
  maintenance_banner: z.string().max(240).default(''),
  default_dns: z.string().trim().min(7).max(120)
});

adminRouter.get('/auth-status', async (_req, res) => {
  const configured = await isAdminConfigured();
  res.json({ configured });
});

adminRouter.post('/bootstrap', authLimiter, async (req, res) => {
  const parsed = z.object({ password: z.string().min(10).max(128) }).safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: 'Choose an admin password of at least 10 characters.' });
    return;
  }
  if (await isAdminConfigured()) {
    res.status(409).json({ error: 'Admin access is already configured.' });
    return;
  }
  const { hash, salt } = hashPassword(parsed.data.password);
  const insert = await pool.query(
    `INSERT INTO admin_credentials (id, password_hash, salt)
     VALUES (1, $1, $2)
     ON CONFLICT (id) DO NOTHING`,
    [hash, salt]
  );
  if (insert.rowCount === 0) {
    res.status(409).json({ error: 'Admin access was already claimed.' });
    return;
  }
  res.status(201).json({ token: issueAdminBearerToken() });
});

adminRouter.post('/login', authLimiter, async (req, res) => {
  const parsed = z.object({ password: z.string().min(1).max(128) }).safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: 'Password is required.' });
    return;
  }
  const ok = await verifyAdminSecret(parsed.data.password);
  if (!ok) {
    res.status(401).json({ error: 'Invalid admin credentials.' });
    return;
  }
  res.json({ token: issueAdminBearerToken() });
});

// All routes below require verified Admin Bearer token
adminRouter.use(requireAdminAuth);

adminRouter.get('/overview', async (_req, res) => {
  const [serversRes, peersRes, configRes] = await Promise.all([
    pool.query(`SELECT * FROM vpn_servers ORDER BY country_name ASC`),
    pool.query(`SELECT COUNT(*)::int AS active_peers FROM device_peers WHERE revoked_at IS NULL`),
    pool.query(`SELECT * FROM app_config WHERE id = 1`)
  ]);
  const servers = serversRes.rows;
  res.json({
    summary: {
      total_servers: servers.length,
      online_servers: servers.filter((s) => s.status === 'ONLINE').length,
      maintenance_servers: servers.filter((s) => s.status === 'MAINTENANCE').length,
      offline_servers: servers.filter((s) => s.status === 'OFFLINE').length,
      active_peers: peersRes.rows[0]?.active_peers ?? 0,
      api_status: 'ONLINE'
    },
    servers,
    app_config: configRes.rows[0]
  });
});

adminRouter.post('/servers', async (req, res) => {
  const parsed = serverUpsertSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: 'Invalid server configuration.', details: parsed.error.flatten() });
    return;
  }
  const s = parsed.data;
  const result = await pool.query(
    `INSERT INTO vpn_servers (
       id, country_name, country_code, city, endpoint_host, endpoint_port,
       public_key, subnet_prefix, dns_servers, supports_secure_core,
       supports_p2p, load_percent, status, last_health_check_at
     ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,NOW())
     ON CONFLICT (id) DO UPDATE SET
       country_name = EXCLUDED.country_name,
       country_code = EXCLUDED.country_code,
       city = EXCLUDED.city,
       endpoint_host = EXCLUDED.endpoint_host,
       endpoint_port = EXCLUDED.endpoint_port,
       public_key = EXCLUDED.public_key,
       subnet_prefix = EXCLUDED.subnet_prefix,
       dns_servers = EXCLUDED.dns_servers,
       supports_secure_core = EXCLUDED.supports_secure_core,
       supports_p2p = EXCLUDED.supports_p2p,
       load_percent = EXCLUDED.load_percent,
       status = EXCLUDED.status,
       last_health_check_at = NOW()
     RETURNING *`,
    [
      s.id,
      s.country_name,
      s.country_code,
      s.city,
      s.endpoint_host,
      s.endpoint_port,
      s.public_key,
      s.subnet_prefix,
      s.dns_servers,
      s.supports_secure_core,
      s.supports_p2p,
      s.load_percent,
      s.status
    ]
  );
  res.status(201).json({ server: result.rows[0] });
});

adminRouter.patch('/servers/:id/status', async (req, res) => {
  const id = String(req.params.id ?? '').trim();
  const parsed = z
    .object({
      status: z.enum(['ONLINE', 'MAINTENANCE', 'OFFLINE']),
      load_percent: z.number().int().min(0).max(100).optional()
    })
    .safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: 'Invalid status payload.' });
    return;
  }
  const result = await pool.query(
    `UPDATE vpn_servers
     SET status = $1,
         load_percent = COALESCE($2, load_percent),
         last_health_check_at = NOW()
     WHERE id = $3
     RETURNING *`,
    [parsed.data.status, parsed.data.load_percent ?? null, id]
  );
  if (result.rowCount === 0) {
    res.status(404).json({ error: 'Server not found.' });
    return;
  }
  res.json({ server: result.rows[0] });
});

adminRouter.delete('/servers/:id', async (req, res) => {
  const id = String(req.params.id ?? '').trim();
  const result = await pool.query('DELETE FROM vpn_servers WHERE id = $1', [id]);
  if (result.rowCount === 0) {
    res.status(404).json({ error: 'Server not found.' });
    return;
  }
  res.json({ deleted: true });
});

adminRouter.put('/app-config', async (req, res) => {
  const parsed = appConfigSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: 'Invalid app configuration.' });
    return;
  }
  const cfg = parsed.data;
  const result = await pool.query(
    `UPDATE app_config
     SET min_android_version_code = $1,
         latest_android_version_name = $2,
         maintenance_banner = $3,
         default_dns = $4,
         updated_at = NOW()
     WHERE id = 1
     RETURNING *`,
    [
      cfg.min_android_version_code,
      cfg.latest_android_version_name,
      cfg.maintenance_banner,
      cfg.default_dns
    ]
  );
  res.json({ app_config: result.rows[0] });
});
