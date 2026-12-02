package com.example.feature.servers

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.animations.globe.Interactive3DServerGlobe
import com.example.core.database.ServerAvailabilityStatus
import com.example.core.database.ServerCategory
import com.example.core.database.VpnServerEntity
import com.example.core.design.GlassPillBadge
import com.example.core.design.LiquidGlassCard
import com.example.feature.ServersUiState
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    uiState: ServersUiState,
    isConnected: Boolean,
    hapticsEnabled: Boolean,
    reduceMotion: Boolean,
    provisioningBaseUrl: String,
    onSearchChange: (String) -> Unit,
    onCategorySelect: (ServerCategory) -> Unit,
    onSelectServer: (VpnServerEntity) -> Unit,
    onToggleFavorite: (VpnServerEntity) -> Unit,
    onSmartSelectBest: () -> Unit,
    onConnectServer: (VpnServerEntity) -> Unit,
    onSyncBackend: () -> Unit,
    onProbeLatency: (VpnServerEntity) -> Unit,
    onSaveManualEndpoint: (
        serverId: String,
        host: String,
        port: Int,
        publicKey: String,
        addressCidr: String,
        dns: String?,
        onDone: (String?) -> Unit
    ) -> Unit,
    onImportConf: (serverId: String, rawConf: String, onDone: (String?) -> Unit) -> Unit,
    onClearManualEndpoint: (String) -> Unit,
    bottomBarClearance: PaddingValues,
    modifier: Modifier = Modifier
) {
    var detailSheetServer by remember { mutableStateOf<VpnServerEntity?>(null) }
    var show3DGlobe by remember { mutableStateOf(true) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val liveDetailServer = detailSheetServer?.let { current ->
        uiState.allServers.firstOrNull { it.id == current.id } ?: current
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 14.dp,
                bottom = bottomBarClearance.calculateBottomPadding() + 24.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "servers_header") {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Global Servers",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White
                            )
                            val verifiedCount = uiState.allServers.count { it.isConfiguredAndAvailable }
                            Text(
                                text = "$verifiedCount of ${uiState.allServers.size} endpoints verified",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (verifiedCount > 0) SuccessGreen else TextSecondary
                            )
                        }

                        GlassPillBadge(
                            text = if (show3DGlobe) "Hide Globe" else "3D Globe",
                            icon = Icons.Rounded.Public,
                            accentColor = if (show3DGlobe) PrimaryPurple else Color.White.copy(alpha = 0.25f),
                            onClick = { show3DGlobe = !show3DGlobe },
                            modifier = Modifier.testTag("servers_toggle_globe")
                        )
                    }

                    // Quick Action Pills: Smart Select Best + Sync Backend API
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassPillBadge(
                            text = if (uiState.isSmartSelecting) "Measuring…" else "Smart Select Best",
                            icon = Icons.Rounded.AutoAwesome,
                            accentColor = PrimaryPurple,
                            onClick = onSmartSelectBest,
                            modifier = Modifier.testTag("servers_smart_select_button")
                        )
                        GlassPillBadge(
                            text = if (uiState.isSyncing) "Syncing…" else "Sync API",
                            icon = Icons.Rounded.CloudSync,
                            accentColor = Color.White.copy(alpha = 0.28f),
                            onClick = onSyncBackend,
                            modifier = Modifier.testTag("servers_sync_button")
                        )
                    }
                }
            }

            // Interactive Animated 3D Server Globe
            item(key = "interactive_globe_section") {
                AnimatedVisibility(visible = show3DGlobe) {
                    Interactive3DServerGlobe(
                        servers = uiState.allServers,
                        selectedServerId = uiState.selectedServerId,
                        isConnected = isConnected,
                        hapticsEnabled = hapticsEnabled,
                        reduceMotion = reduceMotion,
                        onSelectServer = onSelectServer,
                        modifier = Modifier.widthIn(max = 600.dp)
                    )
                }
            }

            if (uiState.allServers.none { it.isConfiguredAndAvailable }) {
                item(key = "unconfigured_notice") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth(),
                        cornerRadius = 18.dp,
                        accentColor = WarningAmber,
                        contentPadding = 14.dp
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Real WireGuard Endpoints Required",
                                style = MaterialTheme.typography.titleSmall,
                                color = WarningAmber
                            )
                            Text(
                                text = "Smart Select and server cards only measure real verified endpoints. Sync a backend URL in Settings or tap any server's tune icon to import a WireGuard config.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (provisioningBaseUrl.isNotBlank()) {
                                Text(
                                    text = "Backend: $provisioningBaseUrl",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentLavender
                                )
                            }
                        }
                    }
                }
            }

            if (!uiState.syncStatusMessage.isNullOrBlank()) {
                item(key = "sync_feedback") {
                    Text(
                        text = uiState.syncStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = AccentLavender,
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .testTag("servers_status_feedback")
                    )
                }
            }

            // Search Bar
            item(key = "search_bar") {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .testTag("servers_search_input"),
                    placeholder = { Text("Search country or city…", color = TextSecondary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search servers",
                            tint = AccentLavender
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryPurple,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                        focusedContainerColor = Color(0xCC151320),
                        unfocusedContainerColor = Color(0xB312101A),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
            }

            // Category Filter Selector (All / Favorites / Secure Core / P2P)
            item(key = "category_chips") {
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ServerCategory.entries.forEach { category ->
                        val selected = uiState.selectedCategory == category
                        GlassPillBadge(
                            text = category.label,
                            icon = if (category == ServerCategory.FAVORITES) Icons.Rounded.Star else null,
                            accentColor = if (selected) PrimaryPurple else Color.White.copy(alpha = 0.25f),
                            onClick = { onCategorySelect(category) },
                            modifier = Modifier.testTag("server_category_${category.id.lowercase()}")
                        )
                    }
                }
            }

            // Server Cards List
            items(
                items = uiState.filteredServers,
                key = { it.id }
            ) { server ->
                ServerNodeCard(
                    server = server,
                    isSelected = server.id == uiState.selectedServerId,
                    isProbing = uiState.probingServerId == server.id,
                    hapticsEnabled = hapticsEnabled,
                    onClick = { onSelectServer(server) },
                    onToggleFavorite = { onToggleFavorite(server) },
                    onLongPressOrDetails = { detailSheetServer = server },
                    modifier = Modifier.widthIn(max = 600.dp)
                )
            }

            if (uiState.filteredServers.isEmpty()) {
                item(key = "empty_search") {
                    LiquidGlassCard(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                    ) {
                        val emptyText = if (uiState.selectedCategory == ServerCategory.FAVORITES) {
                            "No favorite servers pinned yet. Tap the star icon on any server card to favorite it."
                        } else {
                            "No regions match \"${uiState.searchQuery}\". Try clearing the filter."
                        }
                        Text(
                            text = emptyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }

    if (liveDetailServer != null) {
        ModalBottomSheet(
            onDismissRequest = { detailSheetServer = null },
            sheetState = sheetState,
            containerColor = Color(0xFF12101B),
            contentColor = Color.White
        ) {
            ServerDetailAndConfigSheet(
                server = liveDetailServer,
                isProbing = uiState.probingServerId == liveDetailServer.id,
                onProbeLatency = { onProbeLatency(liveDetailServer) },
                onConnect = {
                    detailSheetServer = null
                    onConnectServer(liveDetailServer)
                },
                onSaveManualEndpoint = { host, port, pubKey, cidr, dns, onDone ->
                    onSaveManualEndpoint(liveDetailServer.id, host, port, pubKey, cidr, dns, onDone)
                },
                onImportConf = { rawConf, onDone ->
                    onImportConf(liveDetailServer.id, rawConf, onDone)
                },
                onClearManual = { onClearManualEndpoint(liveDetailServer.id) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerNodeCard(
    server: VpnServerEntity,
    isSelected: Boolean,
    isProbing: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLongPressOrDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val status = ServerAvailabilityStatus.fromId(server.status)
    val (statusLabel, statusColor) = when (status) {
        ServerAvailabilityStatus.ONLINE -> "Verified" to SuccessGreen
        ServerAvailabilityStatus.MAINTENANCE -> "Maintenance" to WarningAmber
        ServerAvailabilityStatus.OFFLINE -> "Offline" to ErrorRed
        ServerAvailabilityStatus.UNCONFIGURED -> "Endpoint Required" to TextSecondary
    }

    val cardScale by animateFloatAsState(
        targetValue = if (isSelected) 1.01f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "server_card_scale"
    )
    val accent by animateColorAsState(
        targetValue = when {
            isSelected && server.isConfiguredAndAvailable -> SuccessGreen
            isSelected -> PrimaryPurple
            else -> Color.White.copy(alpha = 0.2f)
        },
        label = "server_card_accent"
    )

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .scale(cardScale)
            .testTag("server_card_${server.id}")
            .combinedClickable(
                onClick = {
                    if (hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    onClick()
                },
                onLongClick = {
                    if (hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onLongPressOrDetails()
                }
            ),
        cornerRadius = 22.dp,
        highlightBorder = isSelected,
        accentColor = accent,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(PrimaryPurple.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = server.flagEmoji, fontSize = 22.sp)
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = server.countryName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = AccentLavender,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Text(
                        text = buildString {
                            append(server.city)
                            if (server.supportsSecureCore) append(" • Secure Core")
                            if (server.supportsP2p) append(" • P2P")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                        }
                        // Only show real backend-reported server load when actually available
                        if (server.loadPercent != null) {
                            Text(
                                text = "Load: ${server.loadPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isProbing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AccentLavender
                    )
                } else {
                    Text(
                        text = server.pingMs?.let { "$it ms" } ?: "— ms",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (server.pingMs != null) SuccessGreen else TextSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onToggleFavorite()
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("server_favorite_${server.id}")
                    ) {
                        Icon(
                            imageVector = if (server.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = if (server.isFavorite) "Remove favorite" else "Add to favorites",
                            tint = if (server.isFavorite) WarningAmber else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onLongPressOrDetails,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("server_details_${server.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Server details and WireGuard config",
                            tint = AccentLavender,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerDetailAndConfigSheet(
    server: VpnServerEntity,
    isProbing: Boolean,
    onProbeLatency: () -> Unit,
    onConnect: () -> Unit,
    onSaveManualEndpoint: (
        host: String,
        port: Int,
        publicKey: String,
        addressCidr: String,
        dns: String?,
        onDone: (String?) -> Unit
    ) -> Unit,
    onImportConf: (rawConf: String, onDone: (String?) -> Unit) -> Unit,
    onClearManual: () -> Unit
) {
    var showImportTab by remember { mutableStateOf(false) }
    var host by remember(server.id) { mutableStateOf(server.endpointHost.orEmpty()) }
    var port by remember(server.id) { mutableStateOf((server.endpointPort ?: 51820).toString()) }
    var peerPubKey by remember(server.id) { mutableStateOf(server.serverPublicKey.orEmpty()) }
    var cidr by remember(server.id) { mutableStateOf(server.assignedAddressCidr ?: "10.66.66.2/32") }
    var dns by remember(server.id) { mutableStateOf(server.dnsServers ?: "1.1.1.1, 1.0.0.1") }
    var rawConf by remember(server.id) { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = server.flagEmoji, fontSize = 30.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${server.countryName} — ${server.city}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = server.endpointDisplay ?: "No WireGuard endpoint configured",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (server.isConfiguredAndAvailable) SuccessGreen else WarningAmber
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onProbeLatency,
                enabled = !server.endpointHost.isNullOrBlank() && !isProbing,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isProbing) "Probing…" else "Measure Ping")
            }
            Button(
                onClick = onConnect,
                enabled = server.isConfiguredAndAvailable,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.weight(1f)
            ) {
                Text("Connect Node")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassPillBadge(
                text = "Peer Fields",
                icon = Icons.Rounded.Info,
                accentColor = if (!showImportTab) PrimaryPurple else Color.White.copy(alpha = 0.2f),
                onClick = { showImportTab = false }
            )
            GlassPillBadge(
                text = "Paste .conf",
                icon = Icons.Rounded.FileUpload,
                accentColor = if (showImportTab) PrimaryPurple else Color.White.copy(alpha = 0.2f),
                onClick = { showImportTab = true }
            )
        }

        if (!showImportTab) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("Server Endpoint Host / IP") },
                placeholder = { Text("wg-us.yourdomain.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter(Char::isDigit) },
                    label = { Text("UDP Port") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cidr,
                    onValueChange = { cidr = it },
                    label = { Text("Assigned CIDR") },
                    singleLine = true,
                    modifier = Modifier.weight(1.5f)
                )
            }
            OutlinedTextField(
                value = peerPubKey,
                onValueChange = { peerPubKey = it },
                label = { Text("Server WireGuard Public Key (Base64)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = dns,
                onValueChange = { dns = it },
                label = { Text("Tunnel DNS Servers") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val parsedPort = port.toIntOrNull() ?: 51820
                    onSaveManualEndpoint(host, parsedPort, peerPubKey, cidr, dns) { err ->
                        feedback = err ?: "Verified endpoint saved for ${server.city}."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Verified Endpoint")
            }
        } else {
            OutlinedTextField(
                value = rawConf,
                onValueChange = { rawConf = it },
                label = { Text("Paste WireGuard .conf ([Interface] & [Peer])") },
                minLines = 6,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onImportConf(rawConf) { err ->
                        feedback = err ?: "WireGuard configuration imported for ${server.city}."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Parse & Save WireGuard Config")
            }
        }

        if (server.isManualConfig) {
            TextButton(
                onClick = {
                    onClearManual()
                    feedback = "Endpoint cleared."
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Remove Saved Endpoint", color = ErrorRed)
            }
        }

        if (!feedback.isNullOrBlank()) {
            Text(
                text = feedback!!,
                style = MaterialTheme.typography.bodySmall,
                color = AccentLavender
            )
        }
    }
}
