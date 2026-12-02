package com.example.navigation

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.database.VpnServerEntity
import com.example.core.design.LiquidGlassBottomBar
import com.example.core.design.LiquidGlassNavigationRail
import com.example.core.design.VpnTopLevelTab
import com.example.feature.PrachurjoVpnViewModel
import com.example.feature.developer.DeveloperScreen
import com.example.feature.home.HomeScreen
import com.example.feature.servers.ServersScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.statistics.StatisticsScreen
import com.example.vpn.tunnel.VpnConnectionState

object PrachurjoRoutes {
    const val HOME = "home"
    const val SERVERS = "servers"
    const val STATISTICS = "statistics"
    const val SETTINGS = "settings"
    const val DEVELOPER = "developer"
}

@Composable
fun PrachurjoNavHost(
    viewModel: PrachurjoVpnViewModel,
    externalTriggerCount: Int = 0,
    onConsumeExternalTrigger: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: PrachurjoRoutes.HOME

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val selectedServer by viewModel.selectedServer.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val publicIp by viewModel.publicIp.collectAsStateWithLifecycle()
    val serversUiState by viewModel.serversUiState.collectAsStateWithLifecycle()
    val statisticsUiState by viewModel.statisticsUiState.collectAsStateWithLifecycle()
    val devicePublicKey by viewModel.devicePublicKey.collectAsStateWithLifecycle()
    val anonymousDeviceId by viewModel.anonymousDeviceId.collectAsStateWithLifecycle()

    var pendingConnectServer by remember { mutableStateOf<VpnServerEntity?>(null) }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val target = pendingConnectServer
            pendingConnectServer = null
            if (target != null) {
                viewModel.connectSpecificServer(target)
            } else {
                viewModel.connectSelectedServer()
            }
        } else {
            pendingConnectServer = null
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun navigateToTab(tab: VpnTopLevelTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun requestPermissionsAndConnect(targetServer: VpnServerEntity?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val prepareIntent = viewModel.tunnelController.prepareVpnPermission()
        if (prepareIntent != null) {
            pendingConnectServer = targetServer
            vpnPermissionLauncher.launch(prepareIntent)
        } else if (targetServer != null) {
            viewModel.connectSpecificServer(targetServer)
        } else {
            viewModel.connectSelectedServer()
        }
    }

    // Handle external Quick Settings Tile or Home Screen Widget trigger when permission/config is needed
    LaunchedEffect(externalTriggerCount) {
        if (externalTriggerCount > 0) {
            onConsumeExternalTrigger()
            val server = selectedServer
            val ready = server?.isConfiguredAndAvailable == true || preferences.provisioningBaseUrl.isNotBlank()
            if (ready) {
                requestPermissionsAndConnect(server)
            } else {
                navigateToTab(VpnTopLevelTab.SERVERS)
            }
        }
    }

    var autoConnectAttempted by remember { mutableStateOf(false) }
    LaunchedEffect(preferences.autoConnect, selectedServer?.id) {
        if (!autoConnectAttempted &&
            preferences.autoConnect &&
            selectedServer?.isConfiguredAndAvailable == true &&
            connectionState is VpnConnectionState.Disconnected &&
            viewModel.tunnelController.prepareVpnPermission() == null
        ) {
            autoConnectAttempted = true
            viewModel.connectSelectedServer()
        }
    }

    val selectedTab = remember(currentRoute) {
        VpnTopLevelTab.entries.firstOrNull { it.route == currentRoute } ?: VpnTopLevelTab.HOME
    }
    val showTopLevelNav = currentRoute != PrachurjoRoutes.DEVELOPER
    val animDuration = if (preferences.reduceMotion) 0 else 220

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWideScreen = maxWidth >= 720.dp
        val contentBottomClearance = PaddingValues(
            bottom = if (showTopLevelNav && !isWideScreen) 96.dp else 16.dp
        )

        Row(modifier = Modifier.fillMaxSize()) {
            if (isWideScreen && showTopLevelNav) {
                LiquidGlassNavigationRail(
                    selectedTab = selectedTab,
                    hapticsEnabled = preferences.hapticFeedback,
                    onSelectTab = ::navigateToTab
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = PrachurjoRoutes.HOME,
                    enterTransition = { fadeIn(tween(animDuration)) },
                    exitTransition = { fadeOut(tween(animDuration)) },
                    popEnterTransition = { fadeIn(tween(animDuration)) },
                    popExitTransition = { fadeOut(tween(animDuration)) }
                ) {
                    composable(PrachurjoRoutes.HOME) {
                        HomeScreen(
                            connectionState = connectionState,
                            selectedServer = selectedServer,
                            telemetry = telemetry,
                            publicIp = publicIp,
                            preferences = preferences,
                            onConnectToggle = {
                                if (connectionState is VpnConnectionState.Connected ||
                                    connectionState is VpnConnectionState.Connecting
                                ) {
                                    viewModel.disconnect()
                                } else {
                                    requestPermissionsAndConnect(selectedServer)
                                }
                            },
                            onOpenServers = { navigateToTab(VpnTopLevelTab.SERVERS) },
                            onOpenSettings = { navigateToTab(VpnTopLevelTab.SETTINGS) },
                            onRefreshIp = viewModel::refreshPublicIp,
                            onDismissError = viewModel::clearConnectionError,
                            onMoveCard = viewModel::moveDashboardCard,
                            bottomBarClearance = contentBottomClearance
                        )
                    }

                    composable(PrachurjoRoutes.SERVERS) {
                        ServersScreen(
                            uiState = serversUiState,
                            isConnected = connectionState is VpnConnectionState.Connected,
                            hapticsEnabled = preferences.hapticFeedback,
                            reduceMotion = preferences.reduceMotion,
                            provisioningBaseUrl = preferences.provisioningBaseUrl,
                            onSearchChange = viewModel::updateSearchQuery,
                            onCategorySelect = viewModel::selectCategory,
                            onSelectServer = { server -> viewModel.selectServer(server.id) },
                            onToggleFavorite = viewModel::toggleFavoriteServer,
                            onSmartSelectBest = viewModel::runSmartServerSelection,
                            onConnectServer = { server ->
                                requestPermissionsAndConnect(server)
                                navigateToTab(VpnTopLevelTab.HOME)
                            },
                            onSyncBackend = { viewModel.syncServersFromBackend() },
                            onProbeLatency = viewModel::probeServerLatency,
                            onSaveManualEndpoint = { serverId, host, port, pubKey, cidr, dns, onDone ->
                                viewModel.configureManualWireGuardEndpoint(
                                    serverId = serverId,
                                    endpointHost = host,
                                    endpointPort = port,
                                    serverPublicKey = pubKey,
                                    assignedAddressCidr = cidr,
                                    dnsServers = dns
                                ) { res ->
                                    onDone(res.exceptionOrNull()?.localizedMessage)
                                }
                            },
                            onImportConf = { serverId, rawConf, onDone ->
                                viewModel.importWireGuardConfForServer(serverId, rawConf) { res ->
                                    onDone(res.exceptionOrNull()?.localizedMessage)
                                }
                            },
                            onClearManualEndpoint = viewModel::clearManualServerEndpoint,
                            bottomBarClearance = contentBottomClearance
                        )
                    }

                    composable(PrachurjoRoutes.STATISTICS) {
                        StatisticsScreen(
                            uiState = statisticsUiState,
                            connectionState = connectionState,
                            selectedServer = selectedServer,
                            publicIp = publicIp,
                            onSetLiveMonitorActive = viewModel::setPassiveNetworkMonitor,
                            onRunLeakTest = viewModel::runLeakTest,
                            bottomBarClearance = contentBottomClearance
                        )
                    }

                    composable(PrachurjoRoutes.SETTINGS) {
                        SettingsScreen(
                            preferences = preferences,
                            devicePublicKey = devicePublicKey,
                            anonymousDeviceId = anonymousDeviceId,
                            onSetAutoConnect = viewModel::setAutoConnect,
                            onSetAutoReconnect = viewModel::setAutoReconnect,
                            onSetDnsProtection = viewModel::setDnsProtection,
                            onSetCustomDns = viewModel::setCustomDns,
                            onSetHapticFeedback = viewModel::setHapticFeedback,
                            onSetReduceMotion = viewModel::setReduceMotion,
                            onSetAnimationIntensity = viewModel::setAnimationIntensity,
                            onSetThemeStyle = viewModel::setThemeStyle,
                            onSyncBackendUrl = { url -> viewModel.syncServersFromBackend(url) },
                            onRotateKeys = viewModel::rotateWireGuardKeys,
                            onClearStatistics = viewModel::clearLocalStatistics,
                            onOpenDeveloperProfile = {
                                navController.navigate(PrachurjoRoutes.DEVELOPER)
                            },
                            bottomBarClearance = contentBottomClearance
                        )
                    }

                    composable(PrachurjoRoutes.DEVELOPER) {
                        DeveloperScreen(
                            hapticsEnabled = preferences.hapticFeedback,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                if (!isWideScreen && showTopLevelNav) {
                    LiquidGlassBottomBar(
                        selectedTab = selectedTab,
                        hapticsEnabled = preferences.hapticFeedback,
                        onSelectTab = ::navigateToTab,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}
