PRACHURJO VPN — RELEASE PACKAGE README
======================================

Developer : Prachurjo Sorkar Porosh
Website   : https://prachurjo.pro.bd/
Copyright : © 2026 Prachurjo VPN. All rights reserved.
Package   : com.aistudio.prachurjovpn.kxmzqr
Version   : 1.0 (Version Code 1)
Build Type: Debug APK (installable directly on Android 7.0+ / API 24+)

FILES IN THIS FOLDER
--------------------
- PrachurjoVPN.apk : Built Android application package (Debug build).
- build-info.txt   : Verified build metadata, file size, SHA-256 checksum, and feature list.
- README.txt       : Installation and usage guide.

HOW TO INSTALL ON ANDROID
-------------------------
1. Transfer `PrachurjoVPN.apk` to your Android phone (Android 7.0 or newer).
2. Tap `PrachurjoVPN.apk` in your file manager.
3. If prompted, allow "Install unknown apps" for your file manager or browser.
4. Tap "Install" and then open "Prachurjo VPN".

QUICK START — CONNECT WITH BUILT-IN FREE SERVER
-----------------------------------------------
1. Open Prachurjo VPN. The "Global Free (WARP)" server is pre-selected and ready immediately.
2. Tap the main purple orb power button to connect.
3. Accept Android's standard VPN connection permission dialog on first connect.
4. Prachurjo VPN registers your device's locally-generated Curve25519 public key anonymously with Cloudflare's public WARP WireGuard endpoint (engage.cloudflareclient.com:2408) and brings up an encrypted WireGuard tunnel.

USING QUICK SETTINGS TILE & HOME SCREEN WIDGET
----------------------------------------------
- Quick Settings Tile:
  Swipe down twice from the top of your Android screen -> tap the Edit (pencil) icon -> drag the "Prachurjo VPN" tile into your active Quick Settings panel for one-tap VPN control even when the app is closed.
- Home Screen Widget:
  Long-press an empty area of your Android Home Screen -> tap "Widgets" -> find "Prachurjo VPN" -> drag it onto your Home Screen and resize as desired.

CONNECTING YOUR OWN WIREGUARD SERVERS (OPTIONAL)
------------------------------------------------
- To enable the 8 regional server locations (United States, Germany, Singapore, United Kingdom, Japan, Canada, Netherlands, India), either:
  a) Configure a custom WireGuard peer directly from the Servers screen (tap the server config button), or
  b) Deploy the included `/backend/` Node.js WireGuard provisioning API and enter its HTTPS URL in Settings -> Provisioning Backend URL.

EXPORTING A SIGNED RELEASE BUILD
--------------------------------
This package contains a Debug APK because private release signing keys are never hardcoded. To produce a signed release build for distribution, supply `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` in your CI/build environment (or use AI Studio's APK/AAB export menu) and run `gradle :app:assembleRelease`.
