import React, { useEffect, useState } from 'react';

interface ServerNode {
  id: string;
  country_name: string;
  country_code: string;
  city: string;
  endpoint_host: string;
  endpoint_port: number;
  public_key: string;
  supports_secure_core: boolean;
  supports_p2p: boolean;
  load_percent: number;
  status: 'ONLINE' | 'MAINTENANCE' | 'OFFLINE';
  dns_servers: string;
}

interface OverviewPayload {
  summary: {
    total_servers: number;
    online_servers: number;
    maintenance_servers: number;
    offline_servers: number;
    active_peers: number;
    api_status: string;
  };
  servers: ServerNode[];
  app_config: {
    min_android_version_code: number;
    latest_android_version_name: string;
    maintenance_banner: string;
    default_dns: string;
  };
}

const API_BASE = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/$/, '') || 'http://localhost:8443';

const cardStyle: React.CSSProperties = {
  background: 'linear-gradient(180deg, rgba(255,255,255,0.07), rgba(19,17,30,0.92))',
  border: '1px solid rgba(255,255,255,0.14)',
  borderRadius: 20,
  padding: 20,
  boxShadow: '0 12px 32px rgba(144,101,245,0.14)'
};

const inputStyle: React.CSSProperties = {
  width: '100%',
  padding: '10px 12px',
  borderRadius: 12,
  border: '1px solid rgba(255,255,255,0.18)',
  background: '#111019',
  color: '#ffffff',
  boxSizing: 'border-box'
};

const primaryBtn: React.CSSProperties = {
  background: 'linear-gradient(90deg, #9065F5, #B18AFF)',
  color: '#ffffff',
  border: 'none',
  borderRadius: 12,
  padding: '10px 16px',
  fontWeight: 600,
  cursor: 'pointer'
};

export const App: React.FC = () => {
  // Security: Keep admin Bearer token strictly in React memory (never localStorage/sessionStorage)
  const [token, setToken] = useState<string | null>(null);
  const [isAdminConfigured, setIsAdminConfigured] = useState<boolean | null>(null);
  const [password, setPassword] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);
  const [overview, setOverview] = useState<OverviewPayload | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  // Add server form state
  const [newServer, setNewServer] = useState({
    id: '',
    country_name: '',
    country_code: 'US',
    city: '',
    endpoint_host: '',
    endpoint_port: 51820,
    public_key: '',
    dns_servers: '1.1.1.1, 1.0.0.1',
    supports_secure_core: false,
    supports_p2p: false
  });

  // App config form state
  const [versionCode, setVersionCode] = useState(1);
  const [versionName, setVersionName] = useState('1.0');
  const [defaultDns, setDefaultDns] = useState('1.1.1.1, 1.0.0.1');
  const [banner, setBanner] = useState('');

  useEffect(() => {
    fetch(`${API_BASE}/api/v1/admin/auth-status`)
      .then((r) => r.json())
      .then((d: { configured: boolean }) => setIsAdminConfigured(d.configured))
      .catch(() => setIsAdminConfigured(true));
  }, []);

  const loadOverview = async (bearer: string) => {
    const res = await fetch(`${API_BASE}/api/v1/admin/overview`, {
      headers: { Authorization: `Bearer ${bearer}` }
    });
    if (!res.ok) {
      if (res.status === 401) setToken(null);
      return;
    }
    const data = (await res.json()) as OverviewPayload;
    setOverview(data);
    if (data.app_config) {
      setVersionCode(data.app_config.min_android_version_code);
      setVersionName(data.app_config.latest_android_version_name);
      setDefaultDns(data.app_config.default_dns);
      setBanner(data.app_config.maintenance_banner);
    }
  };

  useEffect(() => {
    if (token) void loadOverview(token);
  }, [token]);

  const handleAuthSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setAuthError(null);
    const endpoint = isAdminConfigured === false ? 'bootstrap' : 'login';
    const res = await fetch(`${API_BASE}/api/v1/admin/${endpoint}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ password })
    });
    const data = (await res.json()) as { token?: string; error?: string };
    if (!res.ok || !data.token) {
      setAuthError(data.error || 'Authentication failed.');
      return;
    }
    setPassword('');
    setIsAdminConfigured(true);
    setToken(data.token);
  };

  const handleAddServer = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;
    setFeedback(null);
    const res = await fetch(`${API_BASE}/api/v1/admin/servers`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`
      },
      body: JSON.stringify(newServer)
    });
    const data = (await res.json()) as { error?: string };
    if (!res.ok) {
      setFeedback(data.error || 'Failed to add server.');
      return;
    }
    setFeedback(`Saved WireGuard server ${newServer.id}.`);
    setNewServer({
      id: '',
      country_name: '',
      country_code: 'US',
      city: '',
      endpoint_host: '',
      endpoint_port: 51820,
      public_key: '',
      dns_servers: '1.1.1.1, 1.0.0.1',
      supports_secure_core: false,
      supports_p2p: false
    });
    await loadOverview(token);
  };

  const handleStatusToggle = async (node: ServerNode, nextStatus: ServerNode['status']) => {
    if (!token) return;
    await fetch(`${API_BASE}/api/v1/admin/servers/${encodeURIComponent(node.id)}/status`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`
      },
      body: JSON.stringify({ status: nextStatus })
    });
    await loadOverview(token);
  };

  const handleDeleteServer = async (id: string) => {
    if (!token) return;
    await fetch(`${API_BASE}/api/v1/admin/servers/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${token}` }
    });
    await loadOverview(token);
  };

  const handleSaveAppConfig = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;
    const res = await fetch(`${API_BASE}/api/v1/admin/app-config`, {
      method: 'PUT',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`
      },
      body: JSON.stringify({
        min_android_version_code: versionCode,
        latest_android_version_name: versionName,
        maintenance_banner: banner,
        default_dns: defaultDns
      })
    });
    if (res.ok) {
      setFeedback('App version & DNS configuration updated.');
      await loadOverview(token);
    }
  };

  if (!token) {
    return (
      <main style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', padding: 24, background: 'radial-gradient(circle at top, #1f113d, #050505 60%)' }}>
        <form onSubmit={handleAuthSubmit} style={{ ...cardStyle, width: '100%', maxWidth: 420 }}>
          <h1 style={{ marginTop: 0, fontSize: 24 }}>Prachurjo VPN Admin</h1>
          <p style={{ color: '#A5A5A5', fontSize: 14 }}>
            {isAdminConfigured === false
              ? 'First-run setup: create a strong admin password (10+ characters) to claim this server.'
              : 'Sign in with your server-configured admin credentials.'}
          </p>
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder={isAdminConfigured === false ? 'Create admin password' : 'Admin password'}
            style={{ ...inputStyle, marginBottom: 14 }}
            required
          />
          {authError && <p style={{ color: '#FF5252', fontSize: 13 }}>{authError}</p>}
          <button type="submit" style={{ ...primaryBtn, width: '100%' }}>
            {isAdminConfigured === false ? 'Claim Admin Access' : 'Sign In'}
          </button>
        </form>
      </main>
    );
  }

  return (
    <main style={{ maxWidth: 1120, margin: '0 auto', padding: '28px 20px 64px' }}>
      <header style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 24 }}>
        <div>
          <h1 style={{ margin: 0, fontSize: 28 }}>Prachurjo VPN Infrastructure Console</h1>
          <p style={{ margin: '4px 0 0', color: '#A5A5A5', fontSize: 14 }}>
            WireGuard Fleet Management • Anonymous Provisioning API
          </p>
        </div>
        <button
          onClick={() => setToken(null)}
          style={{ background: '#1A1626', color: '#C4A5FF', border: '1px solid #9065F5', borderRadius: 12, padding: '8px 14px', cursor: 'pointer' }}
        >
          Sign Out
        </button>
      </header>

      {feedback && (
        <div style={{ ...cardStyle, borderColor: '#35D59A', marginBottom: 18, padding: 14, color: '#35D59A' }}>
          {feedback}
        </div>
      )}

      {/* Overview Stats */}
      <section style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(170px, 1fr))', gap: 14, marginBottom: 22 }}>
        <StatTile label="Total Servers" value={overview?.summary.total_servers ?? 0} />
        <StatTile label="Online" value={overview?.summary.online_servers ?? 0} accent="#35D59A" />
        <StatTile label="Maintenance" value={overview?.summary.maintenance_servers ?? 0} accent="#FFB74D" />
        <StatTile label="Offline" value={overview?.summary.offline_servers ?? 0} accent="#FF5252" />
        <StatTile label="Active Peers" value={overview?.summary.active_peers ?? 0} accent="#C4A5FF" />
        <StatTile label="API Status" value={overview?.summary.api_status ?? 'ONLINE'} accent="#35D59A" />
      </section>

      {/* Server Fleet Table */}
      <section style={{ ...cardStyle, marginBottom: 22 }}>
        <h2 style={{ marginTop: 0 }}>Configured WireGuard Nodes</h2>
        {overview?.servers.length === 0 ? (
          <p style={{ color: '#A5A5A5' }}>No WireGuard servers registered yet. Add a verified VPS node below.</p>
        ) : (
          <div style={{ display: 'grid', gap: 12 }}>
            {overview?.servers.map((node) => (
              <div
                key={node.id}
                style={{
                  display: 'flex',
                  flexWrap: 'wrap',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 12,
                  padding: 14,
                  borderRadius: 14,
                  background: 'rgba(255,255,255,0.04)',
                  border: '1px solid rgba(255,255,255,0.08)'
                }}
              >
                <div>
                  <strong>{node.country_name} — {node.city}</strong>{' '}
                  <span style={{ color: '#C4A5FF', fontSize: 12 }}>({node.id})</span>
                  <div style={{ color: '#A5A5A5', fontSize: 13 }}>
                    {node.endpoint_host}:{node.endpoint_port} • Load: {node.load_percent}% • Status: {node.status}
                  </div>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <button
                    onClick={() => handleStatusToggle(node, node.status === 'ONLINE' ? 'MAINTENANCE' : 'ONLINE')}
                    style={{ background: '#261C42', color: '#fff', border: '1px solid #9065F5', borderRadius: 10, padding: '6px 12px', cursor: 'pointer' }}
                  >
                    {node.status === 'ONLINE' ? 'Set Maintenance' : 'Set Online'}
                  </button>
                  <button
                    onClick={() => handleDeleteServer(node.id)}
                    style={{ background: '#3A151B', color: '#FF5252', border: '1px solid #FF5252', borderRadius: 10, padding: '6px 12px', cursor: 'pointer' }}
                  >
                    Remove
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* Add Server & App Version Management */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 18 }}>
        <form onSubmit={handleAddServer} style={cardStyle}>
          <h2 style={{ marginTop: 0 }}>Register WireGuard Server</h2>
          <div style={{ display: 'grid', gap: 10 }}>
            <input style={inputStyle} placeholder="Node ID (e.g. us-nyc)" value={newServer.id} onChange={(e) => setNewServer({ ...newServer, id: e.target.value })} required />
            <input style={inputStyle} placeholder="Country Name (e.g. United States)" value={newServer.country_name} onChange={(e) => setNewServer({ ...newServer, country_name: e.target.value })} required />
            <input style={inputStyle} placeholder="Country Code (e.g. US)" maxLength={2} value={newServer.country_code} onChange={(e) => setNewServer({ ...newServer, country_code: e.target.value.toUpperCase() })} required />
            <input style={inputStyle} placeholder="City (e.g. New York)" value={newServer.city} onChange={(e) => setNewServer({ ...newServer, city: e.target.value })} required />
            <input style={inputStyle} placeholder="Endpoint Host / IP" value={newServer.endpoint_host} onChange={(e) => setNewServer({ ...newServer, endpoint_host: e.target.value })} required />
            <input style={inputStyle} type="number" placeholder="UDP Port (51820)" value={newServer.endpoint_port} onChange={(e) => setNewServer({ ...newServer, endpoint_port: Number(e.target.value) })} required />
            <input style={inputStyle} placeholder="Server WireGuard Public Key (Base64)" value={newServer.public_key} onChange={(e) => setNewServer({ ...newServer, public_key: e.target.value })} required />
            <button type="submit" style={primaryBtn}>Add / Update Server</button>
          </div>
        </form>

        <form onSubmit={handleSaveAppConfig} style={cardStyle}>
          <h2 style={{ marginTop: 0 }}>App Version & Global Config</h2>
          <div style={{ display: 'grid', gap: 10 }}>
            <label style={{ fontSize: 13, color: '#A5A5A5' }}>
              Minimum Android Version Code
              <input style={{ ...inputStyle, marginTop: 4 }} type="number" value={versionCode} onChange={(e) => setVersionCode(Number(e.target.value))} />
            </label>
            <label style={{ fontSize: 13, color: '#A5A5A5' }}>
              Latest Android Version Name
              <input style={{ ...inputStyle, marginTop: 4 }} value={versionName} onChange={(e) => setVersionName(e.target.value)} />
            </label>
            <label style={{ fontSize: 13, color: '#A5A5A5' }}>
              Default Tunnel DNS
              <input style={{ ...inputStyle, marginTop: 4 }} value={defaultDns} onChange={(e) => setDefaultDns(e.target.value)} />
            </label>
            <label style={{ fontSize: 13, color: '#A5A5A5' }}>
              Maintenance Banner
              <input style={{ ...inputStyle, marginTop: 4 }} value={banner} onChange={(e) => setBanner(e.target.value)} placeholder="Optional notice" />
            </label>
            <button type="submit" style={primaryBtn}>Save Configuration</button>
          </div>
        </form>
      </div>
    </main>
  );
};

const StatTile: React.FC<{ label: string; value: number | string; accent?: string }> = ({ label, value, accent = '#FFFFFF' }) => (
  <div style={cardStyle}>
    <div style={{ fontSize: 12, color: '#A5A5A5', textTransform: 'uppercase', letterSpacing: 0.6 }}>{label}</div>
    <div style={{ fontSize: 28, fontWeight: 700, color: accent, marginTop: 6 }}>{value}</div>
  </div>
);
