package com.example.vpn.wireguard

import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.net.VpnService
import com.example.core.database.VpnServerEntity
import com.example.core.database.VpnSessionDao
import com.example.core.database.VpnSessionEntity
import com.example.core.network.NetworkDiagnosticsService
import com.example.core.preferences.UserPreferencesRepository
import com.example.core.security.WireGuardKeyManager
import com.example.vpn.provisioning.ServerProvisioningRepository
import com.example.vpn.service.NetworkChangeMonitor
import com.example.vpn.service.PrachurjoTunnelForegroundService
import com.example.vpn.tile.PrachurjoQuickSettingsTileService
import com.example.vpn.tunnel.LiveTrafficTelemetry
import com.example.vpn.tunnel.TrafficTelemetrySample
import com.example.vpn.tunnel.VpnConnectionState
import com.example.vpn.widget.PrachurjoVpnWidgetProvider
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates the official WireGuard Android [GoBackend] tunnel lifecycle, real tunnel & device
 * traffic monitoring (`GoBackend.getStatistics` when connected, `TrafficStats` when monitoring
 * device traffic while idle), session persistence in Room, foreground notifications,
 * Quick Settings Tile synchronization, Home Screen Widget updates, and auto-reconnection.
 *
 * Strictly never fabricates connection states or traffic speeds.
 */
class WireGuardTunnelController(
    private val context: Context,
    private val keyManager: WireGuardKeyManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val provisioningRepository: ServerProvisioningRepository,
    private val sessionDao: VpnSessionDao,
    private val diagnosticsService: NetworkDiagnosticsService,
    private val networkChangeMonitor: NetworkChangeMonitor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val goBackend: GoBackend by lazy { GoBackend(context.applicationContext) }

    private val tunnelInstance = object : Tunnel {
        override fun getName(): String = TUNNEL_NAME
        override fun onStateChange(newState: Tunnel.State) {
            if (newState == Tunnel.State.DOWN && _connectionState.value is VpnConnectionState.Connected) {
                scope.launch { finalizeSessionAndReset() }
            }
        }
    }

    private val _connectionState = MutableStateFlow<VpnConnectionState>(VpnConnectionState.Disconnected)
    val connectionState: StateFlow<VpnConnectionState> = _connectionState.asStateFlow()

    private val _telemetry = MutableStateFlow(LiveTrafficTelemetry())
    val telemetry: StateFlow<LiveTrafficTelemetry> = _telemetry.asStateFlow()

    private val _publicIp = MutableStateFlow<String?>(null)
    val publicIp: StateFlow<String?> = _publicIp.asStateFlow()

    private var statsJob: Job? = null
    private var passiveMonitorJob: Job? = null
    private var activeServer: VpnServerEntity? = null
    private var sessionStartMillis: Long = 0L
    private var lastRxBytes: Long = 0L
    private var lastTxBytes: Long = 0L

    init {
        networkChangeMonitor.startMonitoring {
            scope.launch {
                val prefs = preferencesRepository.preferencesFlow.first()
                val server = activeServer
                if (prefs.autoReconnect && server != null &&
                    _connectionState.value is VpnConnectionState.Connected
                ) {
                    refreshPublicIp()
                }
            }
        }
        scope.launch { refreshPublicIp() }
    }

    private fun updateState(newState: VpnConnectionState) {
        _connectionState.value = newState
        notifySystemSurfaces()
    }

    fun notifySystemSurfaces() {
        PrachurjoQuickSettingsTileService.requestTileUpdate(context)
        PrachurjoVpnWidgetProvider.updateAllWidgets(context)
    }

    /**
     * Enables real device-level Android TrafficStats sampling ONLY while the user is actively
     * viewing the Live Network Monitor while disconnected — zero background battery drain.
     */
    fun setPassiveMonitorActive(active: Boolean) {
        if (!active) {
            passiveMonitorJob?.cancel()
            passiveMonitorJob = null
            return
        }
        if (_connectionState.value is VpnConnectionState.Connected) return
        if (passiveMonitorJob?.isActive == true) return

        passiveMonitorJob = scope.launch {
            var prevRx = safeTrafficStat { TrafficStats.getTotalRxBytes() }
            var prevTx = safeTrafficStat { TrafficStats.getTotalTxBytes() }
            var peakUp = 0L
            var peakDown = 0L

            while (isActive && _connectionState.value !is VpnConnectionState.Connected) {
                delay(1000L)
                val nowRx = safeTrafficStat { TrafficStats.getTotalRxBytes() }
                val nowTx = safeTrafficStat { TrafficStats.getTotalTxBytes() }
                if (prevRx != null && nowRx != null && prevTx != null && nowTx != null) {
                    val deltaRx = (nowRx - prevRx).coerceAtLeast(0L)
                    val deltaTx = (nowTx - prevTx).coerceAtLeast(0L)
                    peakDown = maxOf(peakDown, deltaRx)
                    peakUp = maxOf(peakUp, deltaTx)
                    val existing = _telemetry.value.recentSamples
                    val updatedSamples = (existing + TrafficTelemetrySample(
                        timestampMillis = System.currentTimeMillis(),
                        uploadBytesPerSec = deltaTx,
                        downloadBytesPerSec = deltaRx
                    )).takeLast(60)

                    _telemetry.value = LiveTrafficTelemetry(
                        uploadBytesPerSec = deltaTx,
                        downloadBytesPerSec = deltaRx,
                        peakUploadBytesPerSec = peakUp,
                        peakDownloadBytesPerSec = peakDown,
                        sessionUploadedBytes = 0L,
                        sessionDownloadedBytes = 0L,
                        recentSamples = updatedSamples,
                        measurementSource = "Device Interface (VPN Off)",
                        isTunnelEncrypted = false
                    )
                }
                prevRx = nowRx
                prevTx = nowTx
            }
        }
    }

    private inline fun safeTrafficStat(block: () -> Long): Long? {
        return runCatching {
            val value = block()
            if (value == TrafficStats.UNSUPPORTED.toLong() || value < 0L) null else value
        }.getOrNull()
    }

    /**
     * Checks Android OS VPN consent. Returns an [Intent] that must be launched by the Activity
     * if user consent has not yet been granted; returns null when ready to establish tunnel.
     */
    fun prepareVpnPermission(): Intent? = VpnService.prepare(context.applicationContext)

    fun refreshPublicIp() {
        scope.launch {
            _publicIp.value = diagnosticsService.fetchPublicIpv4()
        }
    }

    fun connect(server: VpnServerEntity) {
        if (_connectionState.value is VpnConnectionState.Connecting) return

        scope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()

            if (!server.isConfiguredAndAvailable && prefs.provisioningBaseUrl.isBlank()) {
                updateState(
                    VpnConnectionState.Error(
                        message = "${server.countryName} (${server.city}) has no verified WireGuard endpoint yet. Configure a backend URL in Settings or import a WireGuard endpoint on the Servers tab.",
                        server = server
                    )
                )
                return@launch
            }

            if (prepareVpnPermission() != null) {
                updateState(
                    VpnConnectionState.Error(
                        message = "Android VPN permission is required before starting the WireGuard tunnel.",
                        server = server
                    )
                )
                return@launch
            }

            passiveMonitorJob?.cancel()
            passiveMonitorJob = null

            updateState(
                VpnConnectionState.Connecting(
                    server = server,
                    stageLabel = "Provisioning WireGuard peer…",
                    progress = 0.30f
                )
            )
            PrachurjoTunnelForegroundService.startOrUpdate(
                context = context,
                title = "Prachurjo VPN Connecting",
                subtitle = "${server.countryName} • ${server.city}"
            )

            val resolvedServer = provisioningRepository.provisionDeviceForServer(
                baseUrl = prefs.provisioningBaseUrl,
                server = server
            ).getOrElse { ex ->
                PrachurjoTunnelForegroundService.stop(context)
                updateState(
                    VpnConnectionState.Error(
                        message = ex.localizedMessage ?: "Failed to provision WireGuard configuration.",
                        server = server
                    )
                )
                return@launch
            }

            updateState(
                VpnConnectionState.Connecting(
                    server = resolvedServer,
                    stageLabel = "Generating encrypted tunnel configuration…",
                    progress = 0.62f
                )
            )

            val keyPair = runCatching { keyManager.getOrCreateKeyPair() }.getOrElse { ex ->
                PrachurjoTunnelForegroundService.stop(context)
                updateState(
                    VpnConnectionState.Error(
                        message = ex.localizedMessage ?: "Unable to access Android Keystore key pair.",
                        server = resolvedServer
                    )
                )
                return@launch
            }

            val wgConfig = WireGuardConfigBuilder.buildTunnelConfig(
                deviceKeyPair = keyPair,
                server = resolvedServer,
                dnsProtectionEnabled = prefs.dnsProtection,
                customDns = prefs.customDns
            ).getOrElse { ex ->
                PrachurjoTunnelForegroundService.stop(context)
                updateState(
                    VpnConnectionState.Error(
                        message = ex.localizedMessage ?: "Invalid WireGuard tunnel configuration.",
                        server = resolvedServer
                    )
                )
                return@launch
            }

            updateState(
                VpnConnectionState.Connecting(
                    server = resolvedServer,
                    stageLabel = "Establishing WireGuard tunnel…",
                    progress = 0.85f
                )
            )

            val bringUpResult = runCatching {
                goBackend.setState(tunnelInstance, Tunnel.State.UP, wgConfig)
            }

            bringUpResult.onSuccess { state ->
                if (state == Tunnel.State.UP) {
                    activeServer = resolvedServer
                    sessionStartMillis = System.currentTimeMillis()
                    lastRxBytes = 0L
                    lastTxBytes = 0L
                    _telemetry.value = LiveTrafficTelemetry(
                        measurementSource = "WireGuard Tunnel (Encrypted)",
                        isTunnelEncrypted = true
                    )
                    updateState(
                        VpnConnectionState.Connected(
                            server = resolvedServer,
                            connectedAtMillis = sessionStartMillis,
                            durationSeconds = 0L,
                            assignedAddress = resolvedServer.assignedAddressCidr.orEmpty()
                        )
                    )
                    PrachurjoTunnelForegroundService.startOrUpdate(
                        context = context,
                        title = "Prachurjo VPN Connected",
                        subtitle = "${resolvedServer.countryName} (${resolvedServer.city}) • WireGuard"
                    )
                    startRealStatisticsPolling(resolvedServer)
                    refreshPublicIp()
                } else {
                    PrachurjoTunnelForegroundService.stop(context)
                    updateState(
                        VpnConnectionState.Error(
                            message = "WireGuard backend returned DOWN state.",
                            server = resolvedServer
                        )
                    )
                }
            }.onFailure { ex ->
                PrachurjoTunnelForegroundService.stop(context)
                updateState(
                    VpnConnectionState.Error(
                        message = ex.localizedMessage ?: "Failed to bring up WireGuard tunnel.",
                        server = resolvedServer
                    )
                )
            }
        }
    }

    fun disconnect() {
        scope.launch {
            val current = _connectionState.value
            if (current is VpnConnectionState.Disconnected) return@launch
            updateState(VpnConnectionState.Disconnecting)
            statsJob?.cancel()
            statsJob = null

            runCatching {
                goBackend.setState(tunnelInstance, Tunnel.State.DOWN, null)
            }
            finalizeSessionAndReset()
        }
    }

    fun clearError() {
        if (_connectionState.value is VpnConnectionState.Error) {
            updateState(VpnConnectionState.Disconnected)
        }
    }

    private fun startRealStatisticsPolling(server: VpnServerEntity) {
        statsJob?.cancel()
        statsJob = scope.launch {
            var peakUp = 0L
            var peakDown = 0L
            while (isActive && _connectionState.value is VpnConnectionState.Connected) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val durationSec = ((now - sessionStartMillis) / 1000L).coerceAtLeast(0L)

                val stats = runCatching { goBackend.getStatistics(tunnelInstance) }.getOrNull()
                val totalRx = stats?.totalRx() ?: lastRxBytes
                val totalTx = stats?.totalTx() ?: lastTxBytes

                val deltaRx = (totalRx - lastRxBytes).coerceAtLeast(0L)
                val deltaTx = (totalTx - lastTxBytes).coerceAtLeast(0L)
                lastRxBytes = totalRx
                lastTxBytes = totalTx

                peakUp = maxOf(peakUp, deltaTx)
                peakDown = maxOf(peakDown, deltaRx)

                val existingSamples = _telemetry.value.recentSamples
                val updatedSamples = (existingSamples + TrafficTelemetrySample(
                    timestampMillis = now,
                    uploadBytesPerSec = deltaTx,
                    downloadBytesPerSec = deltaRx
                )).takeLast(60)

                _telemetry.value = LiveTrafficTelemetry(
                    uploadBytesPerSec = deltaTx,
                    downloadBytesPerSec = deltaRx,
                    peakUploadBytesPerSec = peakUp,
                    peakDownloadBytesPerSec = peakDown,
                    sessionUploadedBytes = totalTx,
                    sessionDownloadedBytes = totalRx,
                    recentSamples = updatedSamples,
                    measurementSource = "WireGuard Tunnel (Encrypted)",
                    isTunnelEncrypted = true
                )

                val current = _connectionState.value
                if (current is VpnConnectionState.Connected) {
                    // Do not trigger widget broadcast every second (widget uses zero-wakeup native Chronometer)
                    _connectionState.value = current.copy(durationSeconds = durationSec)
                }

                if (durationSec % 5L == 0L) {
                    PrachurjoTunnelForegroundService.startOrUpdate(
                        context = context,
                        title = "Connected • ${server.countryName}",
                        subtitle = "${server.city} • ↑${formatRateCompact(deltaTx)} ↓${formatRateCompact(deltaRx)}"
                    )
                }
            }
        }
    }

    private suspend fun finalizeSessionAndReset() = withContext(Dispatchers.IO) {
        statsJob?.cancel()
        statsJob = null

        val server = activeServer
        val endedAt = System.currentTimeMillis()
        if (server != null && sessionStartMillis > 0L) {
            val durationSec = ((endedAt - sessionStartMillis) / 1000L).coerceAtLeast(1L)
            sessionDao.insertSession(
                VpnSessionEntity(
                    serverId = server.id,
                    serverLabel = "${server.countryName} — ${server.city}",
                    flagEmoji = server.flagEmoji,
                    protocol = "WireGuard",
                    startedAtMillis = sessionStartMillis,
                    endedAtMillis = endedAt,
                    durationSeconds = durationSec,
                    bytesUploaded = lastTxBytes,
                    bytesDownloaded = lastRxBytes,
                    exitIp = _publicIp.value
                )
            )
        }

        activeServer = null
        sessionStartMillis = 0L
        lastRxBytes = 0L
        lastTxBytes = 0L
        _telemetry.value = LiveTrafficTelemetry()
        updateState(VpnConnectionState.Disconnected)
        PrachurjoTunnelForegroundService.stop(context)
        refreshPublicIp()
    }

    companion object {
        private const val TUNNEL_NAME = "prachurjo_wg0"

        fun formatRateCompact(bytesPerSec: Long): String = when {
            bytesPerSec >= 1_000_000L -> String.format("%.1f MB/s", bytesPerSec / 1_000_000.0)
            bytesPerSec >= 1_000L -> String.format("%.1f KB/s", bytesPerSec / 1_000.0)
            else -> "$bytesPerSec B/s"
        }

        /**
         * Pure helper for deterministic throughput delta calculation and testing.
         */
        fun computeDeltaBytesPerSec(previousBytes: Long, currentBytes: Long, elapsedMillis: Long): Long {
            if (elapsedMillis <= 0L || currentBytes < previousBytes) return 0L
            return ((currentBytes - previousBytes) * 1000L) / elapsedMillis
        }
    }
}
