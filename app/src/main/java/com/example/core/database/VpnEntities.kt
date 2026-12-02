package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ServerCategory(val id: String, val label: String) {
    ALL("ALL", "All"),
    FAVORITES("FAVORITES", "Favorites"),
    SECURE_CORE("SECURE_CORE", "Secure Core"),
    P2P("P2P", "P2P");

    companion object {
        fun fromId(id: String): ServerCategory = entries.firstOrNull { it.id == id } ?: ALL
    }
}

enum class ServerAvailabilityStatus(val id: String) {
    ONLINE("ONLINE"),
    UNCONFIGURED("UNCONFIGURED"),
    MAINTENANCE("MAINTENANCE"),
    OFFLINE("OFFLINE");

    companion object {
        fun fromId(id: String): ServerAvailabilityStatus =
            entries.firstOrNull { it.id == id } ?: UNCONFIGURED
    }
}

@Entity(tableName = "vpn_servers")
data class VpnServerEntity(
    @PrimaryKey val id: String,
    val countryName: String,
    val countryCode: String,
    val flagEmoji: String,
    val city: String,
    val category: String, // "STANDARD", "SECURE_CORE", "P2P"
    val supportsSecureCore: Boolean = false,
    val supportsP2p: Boolean = false,
    val endpointHost: String? = null,
    val endpointPort: Int? = null,
    val serverPublicKey: String? = null,
    val presharedKey: String? = null,
    val assignedAddressCidr: String? = null,
    val dnsServers: String? = null,
    val allowedIps: String = "0.0.0.0/0, ::/0",
    val persistentKeepaliveSec: Int = 25,
    val pingMs: Int? = null, // Measured real RTT only; null when unmeasured/unconfigured
    val loadPercent: Int? = null, // Reported by verified backend only; null when unconfigured
    val status: String = ServerAvailabilityStatus.UNCONFIGURED.id,
    val isManualConfig: Boolean = false,
    val lastVerifiedAt: Long? = null,
    val isFavorite: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
) {
    val isConfiguredAndAvailable: Boolean
        get() = status == ServerAvailabilityStatus.ONLINE.id &&
            !endpointHost.isNullOrBlank() &&
            (endpointPort ?: 0) in 1..65535 &&
            !serverPublicKey.isNullOrBlank()

    val endpointDisplay: String?
        get() = if (!endpointHost.isNullOrBlank() && endpointPort != null) {
            "$endpointHost:$endpointPort"
        } else {
            null
        }
}

@Entity(tableName = "vpn_sessions")
data class VpnSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serverId: String,
    val serverLabel: String,
    val flagEmoji: String,
    val protocol: String = "WireGuard",
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val durationSeconds: Long,
    val bytesUploaded: Long,
    val bytesDownloaded: Long,
    val exitIp: String? = null
)
