package com.example.feature

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.PrachurjoVpnApp
import com.example.core.database.ServerCategory
import com.example.core.database.VpnServerEntity
import com.example.core.database.VpnSessionDao
import com.example.core.database.VpnSessionEntity
import com.example.core.network.NetworkDiagnosticsService
import com.example.core.network.NetworkLeakCheckResult
import com.example.core.preferences.AnimationIntensity
import com.example.core.preferences.DashboardCardId
import com.example.core.preferences.UserPreferences
import com.example.core.preferences.UserPreferencesRepository
import com.example.core.security.WireGuardKeyManager
import com.example.ui.theme.ThemeStyle
import com.example.vpn.provisioning.ServerProvisioningRepository
import com.example.vpn.provisioning.SmartSelectionResult
import com.example.vpn.provisioning.SyncResult
import com.example.vpn.service.NetworkChangeMonitor
import com.example.vpn.service.UnderlyingNetworkStatus
import com.example.vpn.tunnel.LiveTrafficTelemetry
import com.example.vpn.tunnel.VpnConnectionState
import com.example.vpn.wireguard.WireGuardConfigBuilder
import com.example.vpn.wireguard.WireGuardTunnelController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ServersUiState(
    val allServers: List<VpnServerEntity> = emptyList(),
    val filteredServers: List<VpnServerEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: ServerCategory = ServerCategory.ALL,
    val selectedServerId: String = "us-nyc",
    val isSyncing: Boolean = false,
    val isSmartSelecting: Boolean = false,
    val syncStatusMessage: String? = null,
    val probingServerId: String? = null
)

data class StatisticsUiState(
    val telemetry: LiveTrafficTelemetry = LiveTrafficTelemetry(),
    val sessions: List<VpnSessionEntity> = emptyList(),
    val totalHistoricalUploaded: Long = 0L,
    val totalHistoricalDownloaded: Long = 0L,
    val leakCheckResult: NetworkLeakCheckResult? = null,
    val isRunningLeakCheck: Boolean = false
)

class PrachurjoVpnViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val serverRepository: ServerProvisioningRepository,
    private val sessionDao: VpnSessionDao,
    private val keyManager: WireGuardKeyManager,
    private val diagnosticsService: NetworkDiagnosticsService,
    val tunnelController: WireGuardTunnelController,
    networkChangeMonitor: NetworkChangeMonitor
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferences()
        )

    val connectionState: StateFlow<VpnConnectionState> = tunnelController.connectionState
    val telemetry: StateFlow<LiveTrafficTelemetry> = tunnelController.telemetry
    val publicIp: StateFlow<String?> = tunnelController.publicIp
    val networkStatus: StateFlow<UnderlyingNetworkStatus> = networkChangeMonitor.networkStatus

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow(ServerCategory.ALL)
    private val _isSyncing = MutableStateFlow(false)
    private val _isSmartSelecting = MutableStateFlow(false)
    private val _syncStatusMessage = MutableStateFlow<String?>(null)
    private val _probingServerId = MutableStateFlow<String?>(null)

    private val _devicePublicKey = MutableStateFlow(keyManager.getPublicKeyBase64())
    val devicePublicKey: StateFlow<String> = _devicePublicKey.asStateFlow()

    private val _anonymousDeviceId = MutableStateFlow(keyManager.getOrCreateAnonymousDeviceId())
    val anonymousDeviceId: StateFlow<String> = _anonymousDeviceId.asStateFlow()

    private data class ServerActionStatus(
        val isSyncing: Boolean,
        val isSmartSelecting: Boolean,
        val statusMessage: String?,
        val probingServerId: String?
    )

    val serversUiState: StateFlow<ServersUiState> = combine(
        serverRepository.serversFlow,
        _searchQuery,
        _selectedCategory,
        preferences,
        combine(_isSyncing, _isSmartSelecting, _syncStatusMessage, _probingServerId) { sync, smart, msg, probing ->
            ServerActionStatus(sync, smart, msg, probing)
        }
    ) { servers, query, category, prefs, action ->
        val trimmed = query.trim().lowercase()
        val filtered = servers.filter { node ->
            val matchesCategory = when (category) {
                ServerCategory.ALL -> true
                ServerCategory.FAVORITES -> node.isFavorite
                ServerCategory.SECURE_CORE -> node.supportsSecureCore
                ServerCategory.P2P -> node.supportsP2p
            }
            val matchesSearch = trimmed.isEmpty() ||
                node.countryName.lowercase().contains(trimmed) ||
                node.city.lowercase().contains(trimmed) ||
                node.countryCode.lowercase().contains(trimmed)
            matchesCategory && matchesSearch
        }
        ServersUiState(
            allServers = servers,
            filteredServers = filtered,
            searchQuery = query,
            selectedCategory = category,
            selectedServerId = prefs.selectedServerId,
            isSyncing = action.isSyncing,
            isSmartSelecting = action.isSmartSelecting,
            syncStatusMessage = action.statusMessage,
            probingServerId = action.probingServerId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ServersUiState()
    )

    val selectedServer: StateFlow<VpnServerEntity?> = combine(
        serverRepository.serversFlow,
        preferences
    ) { servers, prefs ->
        servers.firstOrNull { it.id == prefs.selectedServerId }
            ?: servers.firstOrNull { it.isConfiguredAndAvailable }
            ?: servers.firstOrNull()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private val _leakCheckResult = MutableStateFlow<NetworkLeakCheckResult?>(null)
    private val _isRunningLeakCheck = MutableStateFlow(false)

    val statisticsUiState: StateFlow<StatisticsUiState> = combine(
        telemetry,
        sessionDao.observeRecentSessions(),
        sessionDao.observeTotalUploaded(),
        sessionDao.observeTotalDownloaded(),
        combine(_leakCheckResult, _isRunningLeakCheck) { res, loading -> Pair(res, loading) }
    ) { live, sessions, histUp, histDown, leakPair ->
        StatisticsUiState(
            telemetry = live,
            sessions = sessions,
            totalHistoricalUploaded = histUp,
            totalHistoricalDownloaded = histDown,
            leakCheckResult = leakPair.first,
            isRunningLeakCheck = leakPair.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StatisticsUiState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: ServerCategory) {
        _selectedCategory.value = category
    }

    fun selectServer(serverId: String) {
        viewModelScope.launch {
            preferencesRepository.setSelectedServerId(serverId)
            tunnelController.clearError()
            tunnelController.notifySystemSurfaces()
        }
    }

    fun toggleFavoriteServer(server: VpnServerEntity) {
        viewModelScope.launch {
            serverRepository.toggleFavorite(server.id, !server.isFavorite)
        }
    }

    fun runSmartServerSelection() {
        if (_isSmartSelecting.value) return
        viewModelScope.launch {
            _isSmartSelecting.value = true
            _syncStatusMessage.value = "Measuring real latency across verified servers…"
            when (val result = serverRepository.runSmartServerSelection()) {
                is SmartSelectionResult.Selected -> {
                    preferencesRepository.setSelectedServerId(result.bestServer.id)
                    tunnelController.notifySystemSurfaces()
                    _syncStatusMessage.value = result.reason
                }
                is SmartSelectionResult.NoAvailableServers -> {
                    _syncStatusMessage.value = result.reason
                }
            }
            _isSmartSelecting.value = false
        }
    }

    fun setPassiveNetworkMonitor(active: Boolean) {
        tunnelController.setPassiveMonitorActive(active)
    }

    fun connectSelectedServer() {
        val server = selectedServer.value ?: return
        tunnelController.connect(server)
    }

    fun connectSpecificServer(server: VpnServerEntity) {
        viewModelScope.launch {
            preferencesRepository.setSelectedServerId(server.id)
            tunnelController.notifySystemSurfaces()
            tunnelController.connect(server)
        }
    }

    fun disconnect() {
        tunnelController.disconnect()
    }

    fun clearConnectionError() {
        tunnelController.clearError()
    }

    fun refreshPublicIp() {
        tunnelController.refreshPublicIp()
    }

    fun syncServersFromBackend(overrideUrl: String? = null) {
        viewModelScope.launch {
            val url = (overrideUrl ?: preferences.value.provisioningBaseUrl).trim()
            if (overrideUrl != null) {
                preferencesRepository.setProvisioningBaseUrl(url)
            }
            _isSyncing.value = true
            _syncStatusMessage.value = null
            when (val result = serverRepository.syncFromBackend(url)) {
                is SyncResult.Success -> {
                    _syncStatusMessage.value =
                        "Synced ${result.totalCount} server nodes (${result.verifiedCount} verified online)."
                    tunnelController.notifySystemSurfaces()
                }
                is SyncResult.Error -> {
                    _syncStatusMessage.value = result.message
                }
            }
            _isSyncing.value = false
        }
    }

    fun probeServerLatency(server: VpnServerEntity) {
        viewModelScope.launch {
            _probingServerId.value = server.id
            serverRepository.probeServerLatency(server)
            _probingServerId.value = null
        }
    }

    fun configureManualWireGuardEndpoint(
        serverId: String,
        endpointHost: String,
        endpointPort: Int,
        serverPublicKey: String,
        assignedAddressCidr: String,
        dnsServers: String?,
        presharedKey: String? = null,
        onResult: (Result<VpnServerEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = serverRepository.configureManualEndpoint(
                serverId = serverId,
                endpointHost = endpointHost,
                endpointPort = endpointPort,
                serverPublicKey = serverPublicKey,
                assignedAddressCidr = assignedAddressCidr,
                dnsServers = dnsServers,
                presharedKey = presharedKey
            )
            if (res.isSuccess) {
                preferencesRepository.setSelectedServerId(serverId)
                res.getOrNull()?.let { serverRepository.probeServerLatency(it) }
                tunnelController.notifySystemSurfaces()
            }
            onResult(res)
        }
    }

    fun importWireGuardConfForServer(
        serverId: String,
        rawConf: String,
        onResult: (Result<VpnServerEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val parsed = WireGuardConfigBuilder.parseWireGuardConf(rawConf)
            if (parsed.isFailure) {
                onResult(Result.failure(parsed.exceptionOrNull() ?: IllegalArgumentException("Invalid WireGuard config")))
                return@launch
            }
            val cfg = parsed.getOrThrow()
            val saved = serverRepository.configureManualEndpoint(
                serverId = serverId,
                endpointHost = cfg.endpointHost,
                endpointPort = cfg.endpointPort,
                serverPublicKey = cfg.serverPublicKey,
                assignedAddressCidr = cfg.assignedAddressCidr,
                dnsServers = cfg.dnsServers,
                presharedKey = cfg.presharedKey,
                allowedIps = cfg.allowedIps
            )
            if (saved.isSuccess) {
                preferencesRepository.setSelectedServerId(serverId)
                saved.getOrNull()?.let { serverRepository.probeServerLatency(it) }
                tunnelController.notifySystemSurfaces()
            }
            onResult(saved)
        }
    }

    fun clearManualServerEndpoint(serverId: String) {
        viewModelScope.launch {
            serverRepository.clearManualEndpoint(serverId)
            tunnelController.notifySystemSurfaces()
        }
    }

    fun runLeakTest() {
        viewModelScope.launch {
            _isRunningLeakCheck.value = true
            val expectedDns = if (preferences.value.dnsProtection) preferences.value.customDns else null
            _leakCheckResult.value = diagnosticsService.runFullLeakCheck(expectedDns)
            _isRunningLeakCheck.value = false
        }
    }

    fun rotateWireGuardKeys(): Boolean {
        return runCatching {
            val fresh = keyManager.rotateKeyPair()
            _devicePublicKey.value = fresh.publicKey.toBase64()
            true
        }.getOrDefault(false)
    }

    fun moveDashboardCard(cardId: DashboardCardId, moveUp: Boolean) {
        viewModelScope.launch {
            val current = preferences.value.dashboardCardOrder.toMutableList()
            val idx = current.indexOf(cardId)
            if (idx == -1) return@launch
            val targetIdx = if (moveUp) idx - 1 else idx + 1
            if (targetIdx !in current.indices) return@launch
            val item = current.removeAt(idx)
            current.add(targetIdx, item)
            preferencesRepository.setDashboardCardOrder(current)
        }
    }

    fun setAutoConnect(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setAutoConnect(enabled) }
    fun setAutoReconnect(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setAutoReconnect(enabled) }
    fun setDnsProtection(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setDnsProtection(enabled) }
    fun setCustomDns(dns: String) = viewModelScope.launch { preferencesRepository.setCustomDns(dns) }
    fun setHapticFeedback(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setHapticFeedback(enabled) }
    fun setReduceMotion(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setReduceMotion(enabled) }
    fun setAnimationIntensity(intensity: AnimationIntensity) =
        viewModelScope.launch { preferencesRepository.setAnimationIntensity(intensity) }
    fun setThemeStyle(style: ThemeStyle) = viewModelScope.launch { preferencesRepository.setThemeStyle(style) }
    fun setProvisioningBaseUrl(url: String) =
        viewModelScope.launch { preferencesRepository.setProvisioningBaseUrl(url) }

    fun clearLocalStatistics() {
        viewModelScope.launch {
            sessionDao.clearAllSessions()
        }
    }

    companion object {
        fun factory(app: PrachurjoVpnApp): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PrachurjoVpnViewModel(
                        preferencesRepository = app.preferencesRepository,
                        serverRepository = app.serverRepository,
                        sessionDao = app.database.sessionDao(),
                        keyManager = app.keyManager,
                        diagnosticsService = app.diagnosticsService,
                        tunnelController = app.tunnelController,
                        networkChangeMonitor = app.networkChangeMonitor
                    ) as T
                }
            }
    }
}
