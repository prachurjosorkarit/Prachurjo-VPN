package com.example.vpn.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UnderlyingNetworkStatus(
    val isOnline: Boolean = true,
    val transportLabel: String = "Unknown",
    val changeCount: Int = 0
)

/**
 * Monitors real Android network availability and transport changes (Wi-Fi <-> Cellular)
 * so the WireGuard controller can handle automatic reconnection reliably.
 */
class NetworkChangeMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _networkStatus = MutableStateFlow(UnderlyingNetworkStatus())
    val networkStatus: StateFlow<UnderlyingNetworkStatus> = _networkStatus.asStateFlow()

    private var onNetworkRestored: (() -> Unit)? = null
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val label = resolveTransportLabel(network)
            val wasOffline = !_networkStatus.value.isOnline
            _networkStatus.value = UnderlyingNetworkStatus(
                isOnline = true,
                transportLabel = label,
                changeCount = _networkStatus.value.changeCount + 1
            )
            if (wasOffline) {
                onNetworkRestored?.invoke()
            }
        }

        override fun onLost(network: Network) {
            _networkStatus.value = _networkStatus.value.copy(
                isOnline = false,
                transportLabel = "Offline",
                changeCount = _networkStatus.value.changeCount + 1
            )
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val label = transportLabelFromCapabilities(capabilities)
            _networkStatus.value = _networkStatus.value.copy(
                isOnline = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                transportLabel = label
            )
        }
    }

    fun startMonitoring(onRestored: () -> Unit) {
        onNetworkRestored = onRestored
        if (registered) return
        val cm = connectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, callback)
            registered = true
        }
    }

    fun stopMonitoring() {
        if (!registered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.unregisterNetworkCallback(callback)
        }
        registered = false
    }

    private fun resolveTransportLabel(network: Network): String {
        val caps = connectivityManager?.getNetworkCapabilities(network) ?: return "Network"
        return transportLabelFromCapabilities(caps)
    }

    private fun transportLabelFromCapabilities(caps: NetworkCapabilities): String = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Network"
    }
}
