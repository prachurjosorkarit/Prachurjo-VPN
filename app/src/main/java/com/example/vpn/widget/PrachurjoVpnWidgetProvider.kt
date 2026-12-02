package com.example.vpn.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.PrachurjoVpnApp
import com.example.R
import com.example.core.database.VpnServerEntity
import com.example.vpn.tunnel.VpnConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Home Screen Widget for Prachurjo VPN featuring Purple Liquid Glass styling,
 * real WireGuard status synchronization, low-battery native Chronometer duration counter,
 * resizable layout support, and one-tap Connect/Disconnect control.
 */
class PrachurjoVpnWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgetsAsync(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidgetsAsync(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_TOGGLE_VPN) {
            handleToggleAction(context)
        }
    }

    private fun handleToggleAction(context: Context) {
        val app = context.applicationContext as? PrachurjoVpnApp ?: return
        val pendingResult = goAsync()
        widgetScope.launch {
            try {
                val state = app.tunnelController.connectionState.value
                when (state) {
                    is VpnConnectionState.Connected,
                    is VpnConnectionState.Connecting -> {
                        app.tunnelController.disconnect()
                    }

                    is VpnConnectionState.Disconnecting -> Unit

                    is VpnConnectionState.Disconnected,
                    is VpnConnectionState.Error -> {
                        val prefs = app.preferencesRepository.preferencesFlow.first()
                        val servers = app.serverRepository.getAllServersOnce()
                        val selected = servers.firstOrNull { it.id == prefs.selectedServerId }
                            ?: servers.firstOrNull { it.isConfiguredAndAvailable }
                            ?: servers.firstOrNull()

                        val needsPermission = app.tunnelController.prepareVpnPermission() != null
                        val canConnect = selected != null &&
                            (selected.isConfiguredAndAvailable || prefs.provisioningBaseUrl.isNotBlank()) &&
                            !needsPermission

                        if (canConnect && selected != null) {
                            app.tunnelController.connect(selected)
                        } else {
                            val openIntent = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(MainActivity.EXTRA_TRIGGER_VPN_ACTION, true)
                            }
                            context.startActivity(openIntent)
                        }
                    }
                }
            } finally {
                updateAllWidgets(context)
                pendingResult.finish()
            }
        }
    }

    data class WidgetRenderState(
        val statusText: String,
        val serverText: String,
        val buttonText: String,
        val isConnected: Boolean,
        val connectedAtMillis: Long?,
        val statusColorHex: Int
    )

    companion object {
        const val ACTION_WIDGET_TOGGLE_VPN = "com.example.vpn.widget.ACTION_WIDGET_TOGGLE_VPN"
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun buildRenderState(
            connectionState: VpnConnectionState,
            selectedServer: VpnServerEntity?
        ): WidgetRenderState {
            val serverLabel = selectedServer?.let { "${it.flagEmoji} ${it.countryName} — ${it.city}" }
                ?: "Select Server"

            return when (connectionState) {
                is VpnConnectionState.Connected -> WidgetRenderState(
                    statusText = "Connected • WireGuard",
                    serverText = "${connectionState.server.flagEmoji} ${connectionState.server.countryName} — ${connectionState.server.city}",
                    buttonText = "Disconnect",
                    isConnected = true,
                    connectedAtMillis = connectionState.connectedAtMillis,
                    statusColorHex = 0xFF35D59A.toInt()
                )

                is VpnConnectionState.Connecting -> WidgetRenderState(
                    statusText = "Connecting…",
                    serverText = "${connectionState.server.flagEmoji} ${connectionState.server.countryName} — ${connectionState.server.city}",
                    buttonText = "Cancel",
                    isConnected = false,
                    connectedAtMillis = null,
                    statusColorHex = 0xFFB18AFF.toInt()
                )

                is VpnConnectionState.Disconnecting -> WidgetRenderState(
                    statusText = "Disconnecting…",
                    serverText = serverLabel,
                    buttonText = "Stopping…",
                    isConnected = false,
                    connectedAtMillis = null,
                    statusColorHex = 0xFFFFB74D.toInt()
                )

                is VpnConnectionState.Error -> WidgetRenderState(
                    statusText = "Action Needed",
                    serverText = serverLabel,
                    buttonText = "Open App",
                    isConnected = false,
                    connectedAtMillis = null,
                    statusColorHex = 0xFFFF5252.toInt()
                )

                VpnConnectionState.Disconnected -> WidgetRenderState(
                    statusText = "Not Connected",
                    serverText = serverLabel,
                    buttonText = if (selectedServer?.isConfiguredAndAvailable == true) "Connect" else "Configure",
                    isConnected = false,
                    connectedAtMillis = null,
                    statusColorHex = 0xFFA5A5A5.toInt()
                )
            }
        }

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, PrachurjoVpnWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            updateWidgetsAsync(appContext, manager, ids)
        }

        private fun updateWidgetsAsync(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as? PrachurjoVpnApp ?: return
            widgetScope.launch {
                val state = app.tunnelController.connectionState.value
                val prefs = app.preferencesRepository.preferencesFlow.first()
                val servers = app.serverRepository.getAllServersOnce()
                val selected = servers.firstOrNull { it.id == prefs.selectedServerId }
                    ?: servers.firstOrNull { it.isConfiguredAndAvailable }
                    ?: servers.firstOrNull()

                val render = buildRenderState(state, selected)
                appWidgetIds.forEach { widgetId ->
                    val views = createRemoteViews(context, manager, widgetId, render)
                    manager.updateAppWidget(widgetId, views)
                }
            }
        }

        private fun createRemoteViews(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            render: WidgetRenderState
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_prachurjo_vpn)
            val options = manager.getAppWidgetOptions(widgetId)
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 240)
            val isCompactWidth = minWidthDp < 200

            views.setTextViewText(R.id.widget_status_text, render.statusText)
            views.setTextColor(R.id.widget_status_text, render.statusColorHex)
            views.setTextViewText(R.id.widget_server_text, render.serverText)
            views.setTextViewText(R.id.widget_action_button, render.buttonText)

            views.setInt(
                R.id.widget_action_button,
                "setBackgroundResource",
                if (render.isConnected) R.drawable.widget_button_disconnect else R.drawable.widget_button_connect
            )

            // Zero-wakeup native Chronometer when connected for minimal battery usage
            if (render.isConnected && render.connectedAtMillis != null) {
                val elapsedMs = (System.currentTimeMillis() - render.connectedAtMillis).coerceAtLeast(0L)
                val base = SystemClock.elapsedRealtime() - elapsedMs
                views.setChronometer(R.id.widget_duration_chronometer, base, "%s", true)
                views.setViewVisibility(R.id.widget_duration_chronometer, if (isCompactWidth) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.widget_duration_idle, View.GONE)
            } else {
                views.setChronometer(R.id.widget_duration_chronometer, SystemClock.elapsedRealtime(), "%s", false)
                views.setViewVisibility(R.id.widget_duration_chronometer, View.GONE)
                views.setViewVisibility(R.id.widget_duration_idle, if (isCompactWidth) View.GONE else View.VISIBLE)
                views.setTextViewText(R.id.widget_duration_idle, "00:00:00")
            }

            // Tap body to open Prachurjo VPN
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                widgetId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root_container, openPending)

            // Tap action button to toggle VPN
            val toggleIntent = Intent(context, PrachurjoVpnWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_TOGGLE_VPN
            }
            val togglePending = PendingIntent.getBroadcast(
                context,
                widgetId + 1000,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_action_button, togglePending)

            return views
        }
    }
}
