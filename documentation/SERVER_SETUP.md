# Prachurjo VPN — Ubuntu VPS, WireGuard & Backend Setup Guide

This guide describes how to deploy real WireGuard exit nodes, PostgreSQL, the Node.js provisioning API (`backend/`), and the React admin console (`admin-panel/`).

---

## 1. Ubuntu 24.04 VPS + WireGuard Exit Node Setup

```bash
sudo apt update && sudo apt install -y wireguard ufw postgresql nginx
```

Enable IPv4 and IPv6 packet forwarding:

```bash
sudo tee /etc/sysctl.d/99-prachurjo-vpn.conf << 'EOF'
net.ipv4.ip_forward = 1
net.ipv6.conf.all.forwarding = 1
EOF
sudo sysctl --system
```

Generate the server's WireGuard key pair (keep `server_private.key` strictly on the VPS with `chmod 600`; **never** upload it to the database or Android app):

```bash
umask 077
wg genkey | sudo tee /etc/wireguard/server_private.key | wg pubkey | sudo tee /etc/wireguard/server_public.key
```

Create `/etc/wireguard/wg0.conf` (replace `eth0` with your primary network interface):

```ini
[Interface]
Address = 10.66.66.1/24
ListenPort = 51820
PrivateKey = <CONTENTS_OF_server_private.key>
SaveConfig = false
PostUp = iptables -A FORWARD -i wg0 -j ACCEPT; iptables -t nat -A POSTROUTING -o eth0 -j MASQUERADE
PostDown = iptables -D FORWARD -i wg0 -j ACCEPT; iptables -t nat -D POSTROUTING -o eth0 -j MASQUERADE
```

Start WireGuard and open UDP `51820`:

```bash
sudo ufw allow 51820/udp
sudo ufw allow 443/tcp
sudo systemctl enable --now wg-quick@wg0
```

---

## 2. PostgreSQL & Provisioning Backend Deployment

```bash
sudo -u postgres psql -c "CREATE USER prachurjo_vpn WITH PASSWORD 'REPLACE_WITH_STRONG_PASSWORD';"
sudo -u postgres psql -c "CREATE DATABASE prachurjo_vpn OWNER prachurjo_vpn;"
psql "postgres://prachurjo_vpn:REPLACE_WITH_STRONG_PASSWORD@127.0.0.1:5432/prachurjo_vpn" -f backend/schema.sql
```

Configure `backend/.env` (from `backend/.env.example`):

```env
PORT=8443
DATABASE_URL=postgres://prachurjo_vpn:REPLACE_WITH_STRONG_PASSWORD@127.0.0.1:5432/prachurjo_vpn
ADMIN_ORIGIN=https://admin.prachurjo.pro.bd
ADMIN_PASSCODE=REPLACE_WITH_STRONG_ADMIN_PASSCODE
WG_INTERFACE=wg0
WG_CONTROL_ENABLED=true
DEFAULT_DNS=1.1.1.1,1.0.0.1
```

Build and run the backend behind a TLS reverse proxy (Nginx or Caddy on HTTPS 443):

```bash
cd backend
npm install
npm run build
npm start
```

---

## 3. Admin Panel Deployment

```bash
cd admin-panel
npm install
VITE_API_BASE_URL=https://vpn-api.prachurjo.pro.bd npm run build
```

Serve `admin-panel/dist/` over HTTPS at `https://admin.prachurjo.pro.bd`. Sign in using your `ADMIN_PASSCODE` (or claim first-run admin credentials if `ADMIN_PASSCODE` is unset) and register each VPS node using its `server_public.key` and public IP/hostname.
