# Prachurjo VPN — Installation, Usage & Privacy Architecture

## 1. Building & Installing the Android App

- **Debug APK**: `gradle :app:assembleDebug`
- **Release APK / AAB**: Configure release keystore environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) and run `gradle :app:assembleRelease` or `gradle :app:bundleRelease`.

## 2. Connecting to Real WireGuard Endpoints

Prachurjo VPN never ships fake servers or fabricated connection states. To establish a real WireGuard VPN tunnel, use either option:

1. **Provisioning Backend Sync**: Open **Settings -> Provisioning Backend URL**, enter your deployed HTTPS backend URL (e.g., `https://vpn-api.prachurjo.pro.bd`), and tap **Save & Sync**.
2. **Direct WireGuard Peer / `.conf` Import**: Open the **Servers** tab, tap the tune icon on any regional slot (e.g., USA - New York or Singapore), and enter your VPS endpoint, UDP port, server public key, and assigned CIDR — or paste a standard WireGuard `.conf` block.

On first connection, Android prompts for standard `VpnService` permission and (on Android 13+) notification permission for the persistent disconnect notification.

## 3. Privacy & Security Limitations (Honest Disclosure)

- **No Login / No Registration**: The app never asks for an email address, phone number, or password.
- **Hardware-Backed Key Storage**: Per-device Curve25519 private keys are generated on-device and encrypted at rest using Android Keystore (`AES/GCM/NoPadding`). Private keys are never transmitted or logged.
- **Infrastructure Reality**: Any WireGuard exit node that routes your traffic technically observes your source IP address, your WireGuard public key, and your outbound network connections after leaving the tunnel. **Prachurjo VPN does not make unverified zero-logging claims** — privacy guarantees depend directly on the VPS hosting provider, kernel configuration, and logging policy of the backend infrastructure you operate.
- **Android System Kill Switch**: Use **Settings -> Kill Switch** to open Android's native VPN settings and enable *Always-on VPN* + *Block connections without VPN* for kernel-level leak prevention.

---

**Developer:** Prachurjo Sorkar Porosh (`https://prachurjo.pro.bd/`)  
© 2026 Prachurjo VPN. All rights reserved.
