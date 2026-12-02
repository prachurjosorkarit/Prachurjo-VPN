-- Prachurjo VPN PostgreSQL Schema
-- Stores WireGuard server metadata, anonymous device peer allocations,
-- admin credential hash, and app release configuration.
-- NOTE: Server private keys are NEVER stored in this database.

CREATE TABLE IF NOT EXISTS vpn_servers (
    id TEXT PRIMARY KEY,
    country_name TEXT NOT NULL,
    country_code CHAR(2) NOT NULL,
    city TEXT NOT NULL,
    endpoint_host TEXT NOT NULL,
    endpoint_port INTEGER NOT NULL CHECK (endpoint_port BETWEEN 1 AND 65535),
    public_key TEXT NOT NULL,
    subnet_prefix TEXT NOT NULL DEFAULT '10.66.66',
    dns_servers TEXT NOT NULL DEFAULT '1.1.1.1, 1.0.0.1',
    supports_secure_core BOOLEAN NOT NULL DEFAULT FALSE,
    supports_p2p BOOLEAN NOT NULL DEFAULT FALSE,
    load_percent INTEGER NOT NULL DEFAULT 0 CHECK (load_percent BETWEEN 0 AND 100),
    status TEXT NOT NULL DEFAULT 'ONLINE' CHECK (status IN ('ONLINE', 'MAINTENANCE', 'OFFLINE')),
    last_health_check_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS device_peers (
    id BIGSERIAL PRIMARY KEY,
    device_id TEXT NOT NULL,
    server_id TEXT NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
    client_public_key TEXT NOT NULL,
    assigned_octet INTEGER NOT NULL CHECK (assigned_octet BETWEEN 2 AND 254),
    assigned_address TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_provisioned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    revoked_at TIMESTAMPTZ,
    UNIQUE (server_id, assigned_octet),
    UNIQUE (server_id, client_public_key)
);

CREATE INDEX IF NOT EXISTS idx_device_peers_device_server
    ON device_peers (device_id, server_id);

CREATE TABLE IF NOT EXISTS admin_credentials (
    id SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    password_hash TEXT NOT NULL,
    salt TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS app_config (
    id SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    min_android_version_code INTEGER NOT NULL DEFAULT 1,
    latest_android_version_name TEXT NOT NULL DEFAULT '1.0',
    maintenance_banner TEXT NOT NULL DEFAULT '',
    default_dns TEXT NOT NULL DEFAULT '1.1.1.1, 1.0.0.1',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO app_config (id) VALUES (1) ON CONFLICT (id) DO NOTHING;
