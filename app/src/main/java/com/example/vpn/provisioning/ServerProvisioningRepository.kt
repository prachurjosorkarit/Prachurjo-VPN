package com.example.vpn.provisioning

import com.example.core.database.ServerAvailabilityStatus
import com.example.core.database.VpnServerDao
import com.example.core.database.VpnServerEntity
import com.example.core.network.NetworkDiagnosticsService
import com.example.core.network.ProvisionPeerRequestDto
import com.example.core.network.RevokePeerRequestDto
import com.example.core.security.WireGuardKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

sealed interface SyncResult {
    data class Success(val verifiedCount: Int, val totalCount: Int) : SyncResult
    data class Error(val message: String) : SyncResult
}

/**
 * Manages the 8 canonical Prachurjo VPN regional server slots plus verified WireGuard provisioning.
 * Strictly enforces:
 * - Regional slots are seeded as UNCONFIGURED with null ping and null load.
 * - Locations only become ONLINE / available when backed by a verified provisioning backend
 *   or an explicitly configured real WireGuard peer endpoint.
 * - Never invents working servers, fake endpoints, fake pings, or fake load values.
 */
class ServerProvisioningRepository(
    private val serverDao: VpnServerDao,
    private val diagnosticsService: NetworkDiagnosticsService,
    private val keyManager: WireGuardKeyManager
) {
    val serversFlow: Flow<List<VpnServerEntity>> = serverDao.observeAllServers()

    suspend fun ensureCanonicalRegionsSeeded() = withContext(Dispatchers.IO) {
        if (serverDao.countServers() == 0) {
            serverDao.upsertAll(canonicalUnconfiguredRegions())
        }
    }

    suspend fun getServerById(id: String): VpnServerEntity? = serverDao.getServerById(id)

    /**
     * Synchronizes real WireGuard server metadata from a user-deployed Prachurjo VPN backend.
     */
    suspend fun syncFromBackend(baseUrl: String): SyncResult = withContext(Dispatchers.IO) {
        val api = diagnosticsService.createProvisioningApi(baseUrl)
            ?: return@withContext SyncResult.Error("Enter a valid HTTPS backend URL (e.g., https://vpn-api.yourdomain.com).")

        runCatching {
            val response = api.getServers()
            val mapped = response.servers.map { dto ->
                val normalizedStatus = when (dto.status.uppercase()) {
                    "ONLINE" -> ServerAvailabilityStatus.ONLINE.id
                    "MAINTENANCE" -> ServerAvailabilityStatus.MAINTENANCE.id
                    "OFFLINE" -> ServerAvailabilityStatus.OFFLINE.id
                    else -> ServerAvailabilityStatus.UNCONFIGURED.id
                }
                VpnServerEntity(
                    id = dto.id,
                    countryName = dto.countryName,
                    countryCode = dto.countryCode.uppercase(),
                    flagEmoji = countryCodeToFlag(dto.countryCode),
                    city = dto.city,
                    category = when {
                        dto.supportsSecureCore -> "SECURE_CORE"
                        dto.supportsP2p -> "P2P"
                        else -> "STANDARD"
                    },
                    supportsSecureCore = dto.supportsSecureCore,
                    supportsP2p = dto.supportsP2p,
                    endpointHost = dto.endpointHost,
                    endpointPort = dto.endpointPort,
                    serverPublicKey = dto.publicKey,
                    dnsServers = dto.dnsServers,
                    loadPercent = dto.loadPercent?.coerceIn(0, 100),
                    status = normalizedStatus,
                    isManualConfig = false,
                    lastVerifiedAt = System.currentTimeMillis()
                )
            }
            if (mapped.isNotEmpty()) {
                serverDao.upsertAll(mapped)
            }
            val onlineCount = mapped.count { it.isConfiguredAndAvailable }
            SyncResult.Success(verifiedCount = onlineCount, totalCount = mapped.size)
        }.getOrElse { ex ->
            SyncResult.Error(ex.localizedMessage ?: "Unable to reach provisioning backend.")
        }
    }

    /**
     * Provisions an anonymous WireGuard peer allocation from the configured backend using only
     * the device's Curve25519 public key and anonymous UUID.
     */
    suspend fun provisionDeviceForServer(
        baseUrl: String,
        server: VpnServerEntity
    ): Result<VpnServerEntity> = withContext(Dispatchers.IO) {
        // If server already has manual complete configuration (including assigned CIDR), use directly
        if (server.isManualConfig &&
            !server.assignedAddressCidr.isNullOrBlank() &&
            server.isConfiguredAndAvailable
        ) {
            return@withContext Result.success(server)
        }

        val api = diagnosticsService.createProvisioningApi(baseUrl)
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "No HTTPS provisioning backend configured. Configure a backend URL in Settings or import a WireGuard peer for ${server.countryName}."
                )
            )

        runCatching {
            val request = ProvisionPeerRequestDto(
                deviceId = keyManager.getOrCreateAnonymousDeviceId(),
                clientPublicKey = keyManager.getPublicKeyBase64(),
                serverId = server.id
            )
            val provisioned = api.provisionPeer(request)
            val updated = server.copy(
                endpointHost = provisioned.endpointHost,
                endpointPort = provisioned.endpointPort,
                serverPublicKey = provisioned.serverPublicKey,
                assignedAddressCidr = provisioned.assignedAddress,
                dnsServers = provisioned.dnsServers.joinToString(", "),
                allowedIps = provisioned.allowedIps.joinToString(", ").ifBlank { "0.0.0.0/0, ::/0" },
                persistentKeepaliveSec = provisioned.persistentKeepalive,
                status = ServerAvailabilityStatus.ONLINE.id,
                lastVerifiedAt = System.currentTimeMillis()
            )
            serverDao.upsert(updated)
            updated
        }
    }

    suspend fun revokeProvisionedPeer(baseUrl: String, serverId: String) = withContext(Dispatchers.IO) {
        val api = diagnosticsService.createProvisioningApi(baseUrl) ?: return@withContext
        runCatching {
            api.revokePeer(
                RevokePeerRequestDto(
                    deviceId = keyManager.getOrCreateAnonymousDeviceId(),
                    clientPublicKey = keyManager.getPublicKeyBase64(),
                    serverId = serverId
                )
            )
        }
    }

    /**
     * Saves a real user-configured or imported WireGuard endpoint into a regional slot.
     */
    suspend fun configureManualEndpoint(
        serverId: String,
        endpointHost: String,
        endpointPort: Int,
        serverPublicKey: String,
        assignedAddressCidr: String,
        dnsServers: String?,
        presharedKey: String? = null,
        allowedIps: String = "0.0.0.0/0, ::/0"
    ): Result<VpnServerEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = serverDao.getServerById(serverId)
                ?: throw IllegalArgumentException("Server slot not found.")
            require(endpointHost.isNotBlank()) { "Endpoint host or IP is required." }
            require(endpointPort in 1..65535) { "Endpoint port must be between 1 and 65535." }
            require(serverPublicKey.trim().length >= 42) { "Enter a valid Base64 WireGuard public key." }
            require(assignedAddressCidr.contains("/")) { "Assigned address must use CIDR notation (e.g. 10.66.66.2/32)." }

            val updated = existing.copy(
                endpointHost = endpointHost.trim(),
                endpointPort = endpointPort,
                serverPublicKey = serverPublicKey.trim(),
                presharedKey = presharedKey?.trim()?.takeIf { it.isNotEmpty() },
                assignedAddressCidr = assignedAddressCidr.trim(),
                dnsServers = dnsServers?.trim()?.takeIf { it.isNotEmpty() },
                allowedIps = allowedIps.trim().ifBlank { "0.0.0.0/0, ::/0" },
                status = ServerAvailabilityStatus.ONLINE.id,
                isManualConfig = true,
                lastVerifiedAt = System.currentTimeMillis()
            )
            serverDao.upsert(updated)
            updated
        }
    }

    suspend fun clearManualEndpoint(serverId: String) = withContext(Dispatchers.IO) {
        val existing = serverDao.getServerById(serverId) ?: return@withContext
        serverDao.upsert(
            existing.copy(
                endpointHost = null,
                endpointPort = null,
                serverPublicKey = null,
                presharedKey = null,
                assignedAddressCidr = null,
                dnsServers = null,
                pingMs = null,
                loadPercent = null,
                status = ServerAvailabilityStatus.UNCONFIGURED.id,
                isManualConfig = false,
                lastVerifiedAt = null
            )
        )
    }

    /**
     * Measures genuine TCP reachability RTT for a configured server endpoint.
     */
    suspend fun probeServerLatency(server: VpnServerEntity): Int? = withContext(Dispatchers.IO) {
        val host = server.endpointHost?.takeIf { it.isNotBlank() } ?: return@withContext null
        val rtt = diagnosticsService.measureRealHostLatencyMs(host, 443)
            ?: diagnosticsService.measureRealHostLatencyMs(host, server.endpointPort ?: 51820)
        serverDao.updateMeasuredPing(server.id, rtt, System.currentTimeMillis())
        rtt
    }

    companion object {
        fun canonicalUnconfiguredRegions(): List<VpnServerEntity> = listOf(
            VpnServerEntity(
                id = "us-nyc",
                countryName = "United States",
                countryCode = "US",
                flagEmoji = "\uD83C\uDDFA\uD83C\uDDF8",
                city = "New York",
                category = "STANDARD",
                supportsSecureCore = true,
                supportsP2p = true
            ),
            VpnServerEntity(
                id = "uk-lon",
                countryName = "United Kingdom",
                countryCode = "GB",
                flagEmoji = "\uD83C\uDDEC\uD83C\uDDE7",
                city = "London",
                category = "STANDARD",
                supportsSecureCore = true,
                supportsP2p = false
            ),
            VpnServerEntity(
                id = "de-fra",
                countryName = "Germany",
                countryCode = "DE",
                flagEmoji = "\uD83C\uDDE9\uD83C\uDDEA",
                city = "Frankfurt",
                category = "SECURE_CORE",
                supportsSecureCore = true,
                supportsP2p = true
            ),
            VpnServerEntity(
                id = "nl-ams",
                countryName = "Netherlands",
                countryCode = "NL",
                flagEmoji = "\uD83C\uDDF3\uD83C\uDDF1",
                city = "Amsterdam",
                category = "P2P",
                supportsSecureCore = true,
                supportsP2p = true
            ),
            VpnServerEntity(
                id = "sg-sin",
                countryName = "Singapore",
                countryCode = "SG",
                flagEmoji = "\uD83C\uDDF8\uD83C\uDDEC",
                city = "Singapore",
                category = "P2P",
                supportsSecureCore = false,
                supportsP2p = true
            ),
            VpnServerEntity(
                id = "jp-tok",
                countryName = "Japan",
                countryCode = "JP",
                flagEmoji = "\uD83C\uDDEF\uD83C\uDDF5",
                city = "Tokyo",
                category = "STANDARD",
                supportsSecureCore = true,
                supportsP2p = false
            ),
            VpnServerEntity(
                id = "fr-par",
                countryName = "France",
                countryCode = "FR",
                flagEmoji = "\uD83C\uDDEB\uD83C\uDDF7",
                city = "Paris",
                category = "STANDARD",
                supportsSecureCore = false,
                supportsP2p = true
            ),
            VpnServerEntity(
                id = "in-bom",
                countryName = "India",
                countryCode = "IN",
                flagEmoji = "\uD83C\uDDEE\uD83C\uDDF3",
                city = "Mumbai",
                category = "STANDARD",
                supportsSecureCore = false,
                supportsP2p = false
            )
        )

        fun countryCodeToFlag(code: String): String {
            val clean = code.trim().uppercase()
            if (clean.length != 2) return "\uD83C\uDF10"
            val first = Character.codePointAt(clean, 0) - 0x41 + 0x1F1E6
            val second = Character.codePointAt(clean, 1) - 0x41 + 0x1F1E6
            return String(Character.toChars(first)) + String(Character.toChars(second))
        }
    }
}
