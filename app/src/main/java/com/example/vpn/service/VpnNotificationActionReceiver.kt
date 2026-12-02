package com.example.vpn.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.PrachurjoVpnApp

/**
 * Handles the Disconnect action directly from the persistent VPN foreground notification.
 */
class VpnNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_DISCONNECT_VPN) {
            val app = context.applicationContext as? PrachurjoVpnApp
            app?.tunnelController?.disconnect()
        }
    }

    companion object {
        const val ACTION_DISCONNECT_VPN = "com.example.vpn.ACTION_DISCONNECT_VPN"
    }
}
