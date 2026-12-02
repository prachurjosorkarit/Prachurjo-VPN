import { execFile } from 'node:child_process';
import { promisify } from 'node:util';

const execFileAsync = promisify(execFile);

const WG_KEY_REGEX = /^[A-Za-z0-9+/]{42}[AEIMQUYcgkosw048]=$/;
const CIDR_V4_REGEX = /^(\d{1,3}\.){3}\d{1,3}\/32$/;
const IFACE_REGEX = /^[a-zA-Z0-9_-]{1,15}$/;

/**
 * Safely synchronizes WireGuard peer additions/removals on the Ubuntu VPS host
 * using execFile without shell interpolation.
 * Enable on the WireGuard VPS by setting WG_CONTROL_ENABLED=true.
 */
export async function addWireGuardPeer(clientPublicKey: string, allowedIpCidr: string): Promise<void> {
  if (process.env.WG_CONTROL_ENABLED !== 'true') return;
  const iface = process.env.WG_INTERFACE ?? 'wg0';
  if (!IFACE_REGEX.test(iface)) throw new Error('Invalid WireGuard interface name');
  if (!WG_KEY_REGEX.test(clientPublicKey)) throw new Error('Invalid WireGuard public key');
  if (!CIDR_V4_REGEX.test(allowedIpCidr)) throw new Error('Invalid assigned peer CIDR');

  await execFileAsync('wg', [
    'set',
    iface,
    'peer',
    clientPublicKey,
    'allowed-ips',
    allowedIpCidr
  ]);
}

export async function removeWireGuardPeer(clientPublicKey: string): Promise<void> {
  if (process.env.WG_CONTROL_ENABLED !== 'true') return;
  const iface = process.env.WG_INTERFACE ?? 'wg0';
  if (!IFACE_REGEX.test(iface)) throw new Error('Invalid WireGuard interface name');
  if (!WG_KEY_REGEX.test(clientPublicKey)) throw new Error('Invalid WireGuard public key');

  await execFileAsync('wg', ['set', iface, 'peer', clientPublicKey, 'remove']);
}
