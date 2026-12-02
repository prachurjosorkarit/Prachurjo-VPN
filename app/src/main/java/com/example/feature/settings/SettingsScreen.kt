package com.example.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.design.GlassPillBadge
import com.example.core.design.LiquidGlassCard
import com.example.core.preferences.AnimationIntensity
import com.example.core.preferences.UserPreferences
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThemeStyle

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    devicePublicKey: String,
    anonymousDeviceId: String,
    onSetAutoConnect: (Boolean) -> Unit,
    onSetAutoReconnect: (Boolean) -> Unit,
    onSetDnsProtection: (Boolean) -> Unit,
    onSetCustomDns: (String) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onSetAnimationIntensity: (AnimationIntensity) -> Unit,
    onSetThemeStyle: (ThemeStyle) -> Unit,
    onSyncBackendUrl: (String) -> Unit,
    onRotateKeys: () -> Boolean,
    onClearStatistics: () -> Unit,
    onOpenDeveloperProfile: () -> Unit,
    bottomBarClearance: PaddingValues,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var showDnsDialog by remember { mutableStateOf(false) }
    var showBackendDialog by remember { mutableStateOf(false) }
    var showKillSwitchDialog by remember { mutableStateOf(false) }
    var showProtocolDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showClearStatsConfirm by remember { mutableStateOf(false) }
    var keyRotateStatus by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 14.dp,
            bottom = bottomBarClearance.calculateBottomPadding() + 24.dp
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "settings_title") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Text(
                    text = "WireGuard security, motion accessibility & provisioning",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Section 1: Connection & Security
        item(key = "section_connection") {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader("CONNECTION & PROTECTION")

                    SettingsToggleRow(
                        icon = Icons.Rounded.GppGood,
                        title = "Auto Connect",
                        subtitle = "Connect automatically on launch when an endpoint is verified",
                        checked = preferences.autoConnect,
                        onCheckedChange = onSetAutoConnect,
                        testTag = "toggle_auto_connect"
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = Icons.Rounded.Refresh,
                        title = "Auto Reconnect",
                        subtitle = "Monitor Wi-Fi and cellular switches automatically",
                        checked = preferences.autoReconnect,
                        onCheckedChange = onSetAutoReconnect,
                        testTag = "toggle_auto_reconnect"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Security,
                        title = "Kill Switch (Android Always-On VPN)",
                        subtitle = "Configure system-enforced block-without-VPN",
                        onClick = { showKillSwitchDialog = true },
                        testTag = "row_kill_switch"
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = Icons.Rounded.Dns,
                        title = "DNS Protection",
                        subtitle = "Route DNS inside WireGuard (${preferences.customDns})",
                        checked = preferences.dnsProtection,
                        onCheckedChange = onSetDnsProtection,
                        testTag = "toggle_dns_protection"
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.Router,
                        title = "Custom Tunnel DNS",
                        subtitle = preferences.customDns,
                        onClick = { showDnsDialog = true },
                        testTag = "row_custom_dns"
                    )
                }
            }
        }

        // Section 2: WireGuard Protocol & Provisioning Backend
        item(key = "section_wireguard") {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("WIREGUARD ENGINE & BACKEND")

                    SettingsActionRow(
                        icon = Icons.Rounded.Info,
                        title = "Protocol Information",
                        subtitle = "WireGuard • Curve25519 • ChaCha20-Poly1305 • BLAKE2s",
                        onClick = { showProtocolDialog = true },
                        testTag = "row_protocol_info"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Router,
                        title = "Provisioning Backend URL",
                        subtitle = preferences.provisioningBaseUrl.ifBlank { "Not configured (using manual peer mode)" },
                        onClick = { showBackendDialog = true },
                        testTag = "row_backend_url"
                    )
                    SettingsDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = AccentLavender, modifier = Modifier.size(18.dp))
                            Text("Device Curve25519 Public Key", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        }
                        Text(
                            text = devicePublicKey,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = AccentLavender
                        )
                        Text(
                            text = "Private key is encrypted inside Android Keystore and never exported or logged. Anonymous Device ID: ${anonymousDeviceId.take(8)}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedButton(
                            onClick = {
                                val ok = onRotateKeys()
                                keyRotateStatus = if (ok) {
                                    "Generated new hardware-backed Curve25519 key pair."
                                } else {
                                    "Key rotation requires Android Keystore."
                                }
                            },
                            modifier = Modifier.testTag("button_rotate_keys")
                        ) {
                            Text("Rotate Device Key Pair")
                        }
                        if (keyRotateStatus != null) {
                            Text(
                                text = keyRotateStatus!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = SuccessGreen
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Interface, Motion & Theme
        item(key = "section_experience") {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("INTERFACE & MOTION")

                    SettingsToggleRow(
                        icon = Icons.Rounded.Vibration,
                        title = "Haptic Feedback",
                        subtitle = "Tactile response on buttons, tabs, and drag reorder",
                        checked = preferences.hapticFeedback,
                        onCheckedChange = onSetHapticFeedback,
                        testTag = "toggle_haptics"
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = Icons.Rounded.Animation,
                        title = "Reduce Motion",
                        subtitle = "Minimize continuous orb, wave, and particle motion",
                        checked = preferences.reduceMotion,
                        onCheckedChange = onSetReduceMotion,
                        testTag = "toggle_reduce_motion"
                    )
                    SettingsDivider()

                    Text("Animation Intensity", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnimationIntensity.entries.forEach { level ->
                            val selected = preferences.animationIntensity == level
                            GlassPillBadge(
                                text = level.label.substringBefore(" "),
                                accentColor = if (selected) PrimaryPurple else Color.White.copy(alpha = 0.2f),
                                onClick = { onSetAnimationIntensity(level) },
                                modifier = Modifier.testTag("anim_level_${level.id}")
                            )
                        }
                    }

                    SettingsDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = AccentLavender, modifier = Modifier.size(18.dp))
                        Text("Theme Surface Preset", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeStyle.entries.forEach { style ->
                            val selected = preferences.themeStyle == style
                            GlassPillBadge(
                                text = when (style) {
                                    ThemeStyle.PURE_BLACK -> "Pure Black"
                                    ThemeStyle.DEEP_OBSIDIAN -> "Obsidian"
                                    ThemeStyle.VIOLET_NEBULA -> "Nebula"
                                },
                                accentColor = if (selected) PrimaryPurple else Color.White.copy(alpha = 0.2f),
                                onClick = { onSetThemeStyle(style) },
                                modifier = Modifier.testTag("theme_preset_${style.id}")
                            )
                        }
                    }
                }
            }
        }

        // Section 4: Data, Legal & Developer Profile
        item(key = "section_about") {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader("DATA, LEGAL & DEVELOPER")

                    SettingsActionRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = "Clear Local Statistics",
                        subtitle = "Erase stored local session history from this device",
                        onClick = { showClearStatsConfirm = true },
                        testTag = "row_clear_stats",
                        iconTint = ErrorRed
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Policy,
                        title = "Privacy Policy & Infrastructure Notice",
                        subtitle = "No registration • Honest VPN privacy limitations",
                        onClick = { showPrivacyDialog = true },
                        testTag = "row_privacy_policy"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Code,
                        title = "Open Source Licenses",
                        subtitle = "WireGuard-Android, Jetpack Compose, OkHttp, Lottie",
                        onClick = { showLicensesDialog = true },
                        testTag = "row_oss_licenses"
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = Icons.Rounded.Person,
                        title = "Developer Profile & About App",
                        subtitle = "Prachurjo Sorkar Porosh • v${BuildConfig.VERSION_NAME}",
                        onClick = onOpenDeveloperProfile,
                        testTag = "row_developer_profile"
                    )
                }
            }
        }
    }

    // Dialogs
    if (showDnsDialog) {
        var dnsInput by remember { mutableStateOf(preferences.customDns) }
        AlertDialog(
            onDismissRequest = { showDnsDialog = false },
            containerColor = Color(0xFF151221),
            title = { Text("Custom Tunnel DNS", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter comma-separated IPv4/IPv6 DNS resolvers applied to the WireGuard interface.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = dnsInput,
                        onValueChange = { dnsInput = it },
                        singleLine = true,
                        label = { Text("DNS Resolvers") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetCustomDns(dnsInput)
                        showDnsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showDnsDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBackendDialog) {
        var urlInput by remember { mutableStateOf(preferences.provisioningBaseUrl) }
        AlertDialog(
            onDismissRequest = { showBackendDialog = false },
            containerColor = Color(0xFF151221),
            title = { Text("Provisioning Backend URL", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter your HTTPS Prachurjo VPN provisioning API base URL to sync verified WireGuard nodes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        placeholder = { Text("https://vpn-api.yourdomain.com") },
                        label = { Text("HTTPS Base URL") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSyncBackendUrl(urlInput)
                        showBackendDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Save & Sync") }
            },
            dismissButton = {
                TextButton(onClick = { showBackendDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showKillSwitchDialog) {
        AlertDialog(
            onDismissRequest = { showKillSwitchDialog = false },
            containerColor = Color(0xFF151221),
            title = { Text("Android System Kill Switch", color = Color.White) },
            text = {
                Text(
                    "Android provides a kernel-enforced Kill Switch for VpnService apps. In Android VPN Settings, select Prachurjo VPN and enable both \"Always-on VPN\" and \"Block connections without VPN\" so no traffic can bypass the WireGuard tunnel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showKillSwitchDialog = false
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Open Android VPN Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showKillSwitchDialog = false }) { Text("Close") }
            }
        )
    }

    if (showProtocolDialog) {
        AlertDialog(
            onDismissRequest = { showProtocolDialog = false },
            containerColor = Color(0xFF151221),
            title = { Text("WireGuard Protocol", color = Color.White) },
            text = {
                Text(
                    "Prachurjo VPN uses the official WireGuard Android userspace tunnel (GoBackend) over UDP:\n\n" +
                        "• Key Exchange: Curve25519 ECDH\n" +
                        "• Symmetric Encryption: ChaCha20 with Poly1305 AEAD\n" +
                        "• Hashing: BLAKE2s\n" +
                        "• Private Key Storage: Hardware-backed Android Keystore (AES-256-GCM)\n" +
                        "• Authentication: None — anonymous per-device public key provisioning",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showProtocolDialog = false }) { Text("Close") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = Color(0xFF151221),
            title = { Text("Privacy & Infrastructure Disclosure", color = Color.White) },
            text = {
                Text(
                    "Prachurjo VPN requires no account, login, email, or registration.\n\n" +
                        "What stays on your device:\n" +
                        "• Your WireGuard private key is generated locally and encrypted via Android Keystore.\n" +
                        "• Session statistics are stored only in your local Room database and can be cleared anytime.\n\n" +
                        "Important Infrastructure Limitation:\n" +
                        "• The built-in Global Free (WARP) node registers your anonymous device public key with Cloudflare's public WARP WireGuard network (engage.cloudflareclient.com:2408) and is subject to Cloudflare's privacy terms.\n" +
                        "• Any WireGuard exit server you connect to (whether WARP, self-hosted, or operated via a provisioning backend) technically observes your device's source IP, assigned tunnel IP, and encrypted-to-internet destination traffic.\n" +
                        "• This app does NOT claim independently audited zero-logging; privacy guarantees depend on how your connected exit server or WireGuard backend is operated.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Understood") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            containerColor = Color(0xFF151221),
            title = { Text("Open Source Licenses", color = Color.White) },
            text = {
                Text(
                    "• WireGuard Android Tunnel (Apache License 2.0)\n" +
                        "• AndroidX Jetpack Compose, Navigation, Room, DataStore (Apache License 2.0)\n" +
                        "• Square Retrofit, OkHttp, Moshi (Apache License 2.0)\n" +
                        "• Airbnb Lottie Compose (Apache License 2.0)\n" +
                        "• Kotlin Coroutines (Apache License 2.0)\n" +
                        "• Google Fonts: Space Grotesk, Plus Jakarta Sans, JetBrains Mono (SIL OFL 1.1)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showClearStatsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearStatsConfirm = false },
            containerColor = Color(0xFF151221),
            title = { Text("Clear Local Statistics?", color = Color.White) },
            text = {
                Text(
                    "This permanently deletes all saved local VPN session history on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearStatistics()
                        showClearStatsConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                ) { Text("Clear History") }
            },
            dismissButton = {
                TextButton(onClick = { showClearStatsConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = AccentLavender,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.08f),
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = AccentLavender, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = PrimaryPurple,
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    iconTint: Color = AccentLavender
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary
        )
    }
}
