package com.example.vpn.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.PrachurjoVpnApp
import com.example.core.database.VpnServerEntity
import com.example.vpn.tunnel.VpnConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Android Quick Settings / Control Center Tile for one-tap Prachurjo VPN toggle.
 * - Synchronizes directly with [com.example.vpn.wireguard.WireGuardTunnelController].
 * - Works even when MainActivity is closed.
 * - Handles VPN permission consent and unconfigured endpoints safely by collapsing & launching MainActivity.
 */
class PrachurjoQuickSettingsTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTileSnapshot()
    }

    override fun onStartListening() {
        super.onStartListening()
        val app = application as? PrachurjoVpnApp ?: return
        observeJob?.cancel()
        observeJob = tileScope.launch {
            combine(
                app.tunnelController.connectionState,
                app.serverRepository.serversFlow,
                app.preferencesRepository.preferencesFlow
            ) { state, servers, prefs ->
                val selected = servers.firstOrNull { it.id == prefs.selectedServerId }
                    ?: servers.firstOrNull { it.isConfiguredAndAvailable }
                    ?: servers.firstOrNull()
                state to selected
            }.collect { (state, selected) ->
                applyStateToTile(state, selected)
            }
        }
    }

    override fun onStopListening() {
        observeJob?.cancel()
        observeJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? PrachurjoVpnApp ?: return

        tileScope.launch {
            val currentState = app.tunnelController.connectionState.value
            when (currentState) {
                is VpnConnectionState.Connected,
                is VpnConnectionState.Connecting -> {
                    app.tunnelController.disconnect()
                    refreshTileSnapshot()
                }

                is VpnConnectionState.Disconnecting -> {
                    // Already tearing down
                }

                is VpnConnectionState.Disconnected,
                is VpnConnectionState.Error -> {
                    val prefs = app.preferencesRepository.preferencesFlow.first()
                    val servers = app.serverRepository.getAllServersOnce()
                    val target = servers.firstOrNull { it.id == prefs.selectedServerId }
                        ?: servers.firstOrNull { it.isConfiguredAndAvailable }
                        ?: servers.firstOrNull()

                    val needsPermission = app.tunnelController.prepareVpnPermission() != null
                    val canConnectDirectly = target != null &&
                        (target.isConfiguredAndAvailable || prefs.provisioningBaseUrl.isNotBlank()) &&
                        !needsPermission

                    if (canConnectDirectly && target != null) {
                        app.tunnelController.connect(target)
                    } else {
                        // Open MainActivity to request system VpnService permission or configure server
                        launchAppForConsentOrConfig()
                    }
                }
            }
        }
    }

    private fun launchAppForConsentOrConfig() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TRIGGER_VPN_ACTION, true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                TILE_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTileSnapshot() {
        val app = application as? PrachurjoVpnApp ?: return
        tileScope.launch {
            val state = app.tunnelController.connectionState.value
            val prefs = app.preferencesRepository.preferencesFlow.first()
            val selected = app.serverRepository.getServerById(prefs.selectedServerId)
            applyStateToTile(state, selected)
        }
    }

    private fun applyStateToTile(state: VpnConnectionState, selectedServer: VpnServerEntity?) {
        val tile = qsTile ?: return
        val presentation = resolveTilePresentation(state, selectedServer)
        tile.state = presentation.tileState
        tile.label = presentation.label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = presentation.subtitle
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = presentation.subtitle
        }
        tile.updateTile()
    }

    data class TilePresentation(
        val tileState: Int,
        val label: String,
        val subtitle: String
    )

    companion object {
        private const val TILE_REQUEST_CODE = 7021

        fun resolveTilePresentation(
            state: VpnConnectionState,
            selectedServer: VpnServerEntity?
        ): TilePresentation {
            val serverLabel = selectedServer?.city ?: "Prachurjo VPN"
            return when (state) {
                is VpnConnectionState.Connected -> TilePresentation(
                    tileState = Tile.STATE_ACTIVE,
                    label = "Prachurjo VPN",
                    subtitle = "Connected • ${state.server.city}"
                )

                is VpnConnectionState.Connecting -> TilePresentation(
                    tileState = Tile.STATE_ACTIVE,
                    label = "Prachurjo VPN",
                    subtitle = "Connecting • ${state.server.city}"
                )

                is VpnConnectionState.Disconnecting -> TilePresentation(
                    tileState = Tile.STATE_INACTIVE,
                    label = "Prachurjo VPN",
                    subtitle = "Disconnecting…"
                )

                is VpnConnectionState.Error -> TilePresentation(
                    tileState = Tile.STATE_INACTIVE,
                    label = "Prachurjo VPN",
                    subtitle = "Action Needed • Tap"
                )

                VpnConnectionState.Disconnected -> TilePresentation(
                    tileState = Tile.STATE_INACTIVE,
                    label = "Prachurjo VPN",
                    subtitle = if (selectedServer?.isConfiguredAndAvailable == true) {
                        "$serverLabel • Off"
                    } else {
                        "Off • Configure"
                    }
                )
            }
        }

        fun requestTileUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, PrachurjoQuickSettingsTileService::class.java)
                )
            }
        }
    }
}
