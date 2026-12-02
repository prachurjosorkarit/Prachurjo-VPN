package com.example.vpn.tunnel

import com.example.core.database.VpnServerEntity

sealed interface VpnConnectionState {
    data object Disconnected : VpnConnectionState
    data class Connecting(
        val server: VpnServerEntity,
        val stageLabel: String = "Preparing WireGuard tunnel…",
        val progress: Float = 0.25f
    ) : VpnConnectionState

    data class Connected(
        val server: VpnServerEntity,
        val connectedAtMillis: Long,
        val durationSeconds: Long = 0L,
        val assignedAddress: String = ""
    ) : VpnConnectionState

    data object Disconnecting : VpnConnectionState
    data class Error(
        val message: String,
        val server: VpnServerEntity? = null
    ) : VpnConnectionState
}

data class TrafficTelemetrySample(
    val timestampMillis: Long,
    val uploadBytesPerSec: Long,
    val downloadBytesPerSec: Long
)

data class LiveTrafficTelemetry(
    val uploadBytesPerSec: Long = 0L,
    val downloadBytesPerSec: Long = 0L,
    val peakUploadBytesPerSec: Long = 0L,
    val peakDownloadBytesPerSec: Long = 0L,
    val sessionUploadedBytes: Long = 0L,
    val sessionDownloadedBytes: Long = 0L,
    val recentSamples: List<TrafficTelemetrySample> = emptyList(),
    val measurementSource: String = "Device Network (VPN Off)",
    val isTunnelEncrypted: Boolean = false
)
