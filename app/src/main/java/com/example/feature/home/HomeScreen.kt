package com.example.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.animations.interactions.ReorderableDashboardCard
import com.example.animations.orb.VpnEarthOrb
import com.example.animations.particles.LiquidParticleBackground
import com.example.core.database.VpnServerEntity
import com.example.core.design.GlassIconButton
import com.example.core.design.GlassPillBadge
import com.example.core.design.LiquidGlassCard
import com.example.core.design.MorphingConnectButton
import com.example.core.design.TelemetryFormatters
import com.example.core.preferences.DashboardCardId
import com.example.core.preferences.UserPreferences
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SecondaryPurple
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.vpn.tunnel.LiveTrafficTelemetry
import com.example.vpn.tunnel.VpnConnectionState

@Composable
fun HomeScreen(
    connectionState: VpnConnectionState,
    selectedServer: VpnServerEntity?,
    telemetry: LiveTrafficTelemetry,
    publicIp: String?,
    preferences: UserPreferences,
    onConnectToggle: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshIp: () -> Unit,
    onDismissError: () -> Unit,
    onMoveCard: (DashboardCardId, Boolean) -> Unit,
    bottomBarClearance: PaddingValues,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val parallaxOffset by remember {
        derivedStateOf {
            (listState.firstVisibleItemIndex * 180 + listState.firstVisibleItemScrollOffset).toFloat()
        }
    }
    var isEditMode by remember { mutableStateOf(false) }

    val isConnected = connectionState is VpnConnectionState.Connected

    Box(modifier = modifier.fillMaxSize()) {
        LiquidParticleBackground(
            isConnected = isConnected,
            reduceMotion = preferences.reduceMotion,
            intensity = preferences.animationIntensity,
            parallaxOffsetY = parallaxOffset
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 12.dp,
                bottom = bottomBarClearance.calculateBottomPadding() + 24.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Status Header + Free Pro-Style Badge + Settings Shortcut
            item(key = "top_header") {
                HomeTopHeader(
                    connectionState = connectionState,
                    hapticsEnabled = preferences.hapticFeedback,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.widthIn(max = 600.dp)
                )
            }

            // Centerpiece Animated 3D Earth Orb
            item(key = "earth_orb") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    VpnEarthOrb(
                        connectionState = connectionState,
                        reduceMotion = preferences.reduceMotion,
                        intensity = preferences.animationIntensity,
                        onOrbClick = {
                            if (selectedServer?.isConfiguredAndAvailable == false &&
                                preferences.provisioningBaseUrl.isBlank() &&
                                connectionState !is VpnConnectionState.Connected
                            ) {
                                onOpenServers()
                            } else {
                                onConnectToggle()
                            }
                        }
                    )
                    if (connectionState is VpnConnectionState.Connecting) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = connectionState.stageLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentLavender
                        )
                    }
                }
            }

            // Real Error Banner if connection failed or server unconfigured
            if (connectionState is VpnConnectionState.Error) {
                item(key = "error_banner") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .testTag("connection_error_card"),
                        cornerRadius = 18.dp,
                        highlightBorder = true,
                        accentColor = ErrorRed,
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Error",
                                tint = ErrorRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tunnel Notice",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ErrorRed
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = connectionState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = onOpenServers,
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                                ) {
                                    Text("Configure Server Endpoint", color = AccentLavender)
                                }
                            }
                            IconButton(onClick = onDismissError) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Edit Layout Mode Active Bar
            item(key = "edit_mode_bar") {
                AnimatedVisibility(visible = isEditMode) {
                    LiquidGlassCard(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth(),
                        cornerRadius = 16.dp,
                        highlightBorder = true,
                        accentColor = PrimaryPurple,
                        contentPadding = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Edit Mode — Drag or tap arrows to reorder",
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentLavender,
                                modifier = Modifier.weight(1f)
                            )
                            GlassPillBadge(
                                text = "Done",
                                icon = Icons.Rounded.Check,
                                accentColor = SuccessGreen,
                                onClick = { isEditMode = false },
                                modifier = Modifier.testTag("edit_mode_done_button")
                            )
                        }
                    }
                }
            }

            // Reorderable Home Dashboard Cards (Persisted in DataStore)
            val cardOrder = preferences.dashboardCardOrder
            cardOrder.forEachIndexed { index, cardId ->
                item(key = cardId.id) {
                    val title = when (cardId) {
                        DashboardCardId.VPN_CONTROL -> "VPN Control Card"
                        DashboardCardId.TRAFFIC_STATS -> "Live Upload & Download"
                        DashboardCardId.CONNECTION_META -> "Tunnel Telemetry"
                    }
                    ReorderableDashboardCard(
                        cardTitle = title,
                        isEditMode = isEditMode,
                        canMoveUp = index > 0,
                        canMoveDown = index < cardOrder.lastIndex,
                        hapticsEnabled = preferences.hapticFeedback,
                        reduceMotion = preferences.reduceMotion,
                        onEnterEditMode = { isEditMode = true },
                        onMoveUp = { onMoveCard(cardId, true) },
                        onMoveDown = { onMoveCard(cardId, false) },
                        modifier = Modifier.widthIn(max = 600.dp)
                    ) { highlighted ->
                        when (cardId) {
                            DashboardCardId.VPN_CONTROL -> {
                                VpnControlCard(
                                    selectedServer = selectedServer,
                                    connectionState = connectionState,
                                    hasBackendConfigured = preferences.provisioningBaseUrl.isNotBlank(),
                                    hapticsEnabled = preferences.hapticFeedback,
                                    highlighted = highlighted,
                                    onSelectServerClick = onOpenServers,
                                    onConnectClick = {
                                        if (selectedServer?.isConfiguredAndAvailable == false &&
                                            preferences.provisioningBaseUrl.isBlank() &&
                                            connectionState !is VpnConnectionState.Connected
                                        ) {
                                            onOpenServers()
                                        } else {
                                            onConnectToggle()
                                        }
                                    }
                                )
                            }

                            DashboardCardId.TRAFFIC_STATS -> {
                                TrafficStatisticsRow(
                                    telemetry = telemetry,
                                    isConnected = isConnected,
                                    highlighted = highlighted
                                )
                            }

                            DashboardCardId.CONNECTION_META -> {
                                ConnectionTelemetryCard(
                                    connectionState = connectionState,
                                    selectedServer = selectedServer,
                                    publicIp = publicIp,
                                    highlighted = highlighted,
                                    onRefreshIp = onRefreshIp
                                )
                            }
                        }
                    }
                }
            }

            // Subtle long-press hint footer
            item(key = "reorder_hint") {
                Text(
                    text = "Long press any card to customize layout • 100% Free WireGuard",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary.copy(alpha = 0.65f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeTopHeader(
    connectionState: VpnConnectionState,
    hapticsEnabled: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (statusText, dotColor) = when (connectionState) {
        is VpnConnectionState.Connected -> "Protected" to SuccessGreen
        is VpnConnectionState.Connecting -> "Connecting" to SecondaryPurple
        is VpnConnectionState.Disconnecting -> "Closing" to WarningAmber
        is VpnConnectionState.Error -> "Attention" to ErrorRed
        VpnConnectionState.Disconnected -> "Unprotected" to TextSecondary
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassPillBadge(
            text = statusText,
            dotColor = dotColor,
            accentColor = if (connectionState is VpnConnectionState.Connected) SuccessGreen else PrimaryPurple,
            modifier = Modifier.testTag("home_status_pill")
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassPillBadge(
                text = "PRO • FREE",
                icon = Icons.Rounded.Bolt,
                accentColor = PrimaryPurple,
                modifier = Modifier.testTag("home_free_pro_badge")
            )
            GlassIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Open Settings",
                onClick = onOpenSettings,
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.testTag("home_settings_shortcut")
            )
        }
    }
}

@Composable
private fun VpnControlCard(
    selectedServer: VpnServerEntity?,
    connectionState: VpnConnectionState,
    hasBackendConfigured: Boolean,
    hapticsEnabled: Boolean,
    highlighted: Boolean,
    onSelectServerClick: () -> Unit,
    onConnectClick: () -> Unit
) {
    val isReady = (selectedServer?.isConfiguredAndAvailable == true) || hasBackendConfigured

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vpn_control_card"),
        highlightBorder = highlighted || connectionState is VpnConnectionState.Connected,
        accentColor = if (connectionState is VpnConnectionState.Connected) SuccessGreen else PrimaryPurple
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedServer?.isConfiguredAndAvailable == true) {
                        "Fastest Free Server"
                    } else {
                        "Selected Region"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentLavender
                )
                Text(
                    text = selectedServer?.pingMs?.let { "$it ms" } ?: "Ping: —",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selectedServer?.pingMs != null) SuccessGreen else TextSecondary
                )
            }

            // Server selector row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable(role = Role.Button, onClick = onSelectServerClick)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("home_server_selector_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PrimaryPurple.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selectedServer?.flagEmoji ?: "\uD83C\uDF10",
                            fontSize = 20.sp
                        )
                    }
                    Column {
                        Text(
                            text = selectedServer?.let { "${it.countryName} — ${it.city}" }
                                ?: "Select a Server",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            selectedServer == null -> "Tap to browse locations"
                            selectedServer.isConfiguredAndAvailable ->
                                selectedServer.endpointDisplay ?: "Verified WireGuard Node"
                            else -> "Endpoint required — tap to configure"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selectedServer?.isConfiguredAndAvailable == true) {
                                SuccessGreen
                            } else {
                                WarningAmber
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Choose server",
                    tint = TextSecondary
                )
            }

            MorphingConnectButton(
                connectionState = connectionState,
                isServerConfigured = isReady,
                hapticsEnabled = hapticsEnabled,
                onClick = onConnectClick
            )
        }
    }
}

@Composable
private fun TrafficStatisticsRow(
    telemetry: LiveTrafficTelemetry,
    isConnected: Boolean,
    highlighted: Boolean
) {
    val uploadRatio by animateFloatAsState(
        targetValue = if (isConnected) {
            (telemetry.uploadBytesPerSec.toFloat() / 2_000_000f).coerceIn(0.04f, 1f)
        } else {
            0f
        },
        animationSpec = tween(450),
        label = "upload_bar"
    )
    val downloadRatio by animateFloatAsState(
        targetValue = if (isConnected) {
            (telemetry.downloadBytesPerSec.toFloat() / 5_000_000f).coerceIn(0.04f, 1f)
        } else {
            0f
        },
        animationSpec = tween(450),
        label = "download_bar"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_traffic_stats_row"),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Upload Card
        LiquidGlassCard(
            modifier = Modifier.weight(1f),
            cornerRadius = 22.dp,
            highlightBorder = highlighted,
            accentColor = SecondaryPurple,
            contentPadding = 16.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(SecondaryPurple.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Upload",
                            tint = SecondaryPurple,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "UPLOAD",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Text(
                    text = TelemetryFormatters.formatSpeed(telemetry.uploadBytesPerSec),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1
                )

                LinearProgressIndicator(
                    progress = { uploadRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = SecondaryPurple,
                    trackColor = Color.White.copy(alpha = 0.08f)
                )

                Text(
                    text = "Total: ${TelemetryFormatters.formatBytes(telemetry.sessionUploadedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Download Card
        LiquidGlassCard(
            modifier = Modifier.weight(1f),
            cornerRadius = 22.dp,
            highlightBorder = highlighted,
            accentColor = SuccessGreen,
            contentPadding = 16.dp
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(SuccessGreen.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = "Download",
                            tint = SuccessGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "DOWNLOAD",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Text(
                    text = TelemetryFormatters.formatSpeed(telemetry.downloadBytesPerSec),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1
                )

                LinearProgressIndicator(
                    progress = { downloadRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = SuccessGreen,
                    trackColor = Color.White.copy(alpha = 0.08f)
                )

                Text(
                    text = "Total: ${TelemetryFormatters.formatBytes(telemetry.sessionDownloadedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ConnectionTelemetryCard(
    connectionState: VpnConnectionState,
    selectedServer: VpnServerEntity?,
    publicIp: String?,
    highlighted: Boolean,
    onRefreshIp: () -> Unit
) {
    val durationText = if (connectionState is VpnConnectionState.Connected) {
        TelemetryFormatters.formatDuration(connectionState.durationSeconds)
    } else {
        "00:00:00"
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_telemetry_card"),
        cornerRadius = 22.dp,
        highlightBorder = highlighted,
        contentPadding = 16.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = AccentLavender,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Connection Telemetry",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                }
                IconButton(
                    onClick = onRefreshIp,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Public IP",
                        tint = AccentLavender,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TelemetryMetaCell(label = "PUBLIC IP", value = publicIp ?: "Unavailable", modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(12.dp))
                TelemetryMetaCell(label = "PROTOCOL", value = "WireGuard", modifier = Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TelemetryMetaCell(label = "DURATION", value = durationText, modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(12.dp))
                TelemetryMetaCell(
                    label = "SELECTED NODE",
                    value = selectedServer?.city ?: "None",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TelemetryMetaCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
