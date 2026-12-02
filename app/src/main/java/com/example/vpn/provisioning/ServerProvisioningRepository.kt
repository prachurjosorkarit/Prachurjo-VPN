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
 * Manages the built-in Global Free WireGuard node (Cloudflare WARP Anycast — works immediately
 * without login) plus the 8 dedicated regional VPS slots, favorites persistence, real-world
 * coordinates for the 3D Server Globe, and Smart Server Selection.
 *
 * Strictly never invents fake endpoints, fake pings, or fake load values.
 */
class ServerProvisioningRepository(
    private val serverDao: VpnServerDao,
    private val diagnosticsService: NetworkDiagnosticsService,
    private val keyManager: WireGuardKeyManager
) {
    private val warpProvisioner = CloudflareWarpProvisioner(diagnosticsService, keyManager)

    val serversFlow: Flow<List<VpnServerEntity>> = serverDao.observeAllServers()

    suspend fun ensureCanonicalRegionsSeeded() = withContext(Dispatchers.IO) {
        val canonical = canonicalUnconfiguredRegions()
        val freeWarpNode = builtInGlobalFreeWarpServer()

        if (serverDao.countServers() == 0) {
            serverDao.upsertAll(listOf(freeWarpNode) + canonical)
        } else {
            val existing = serverDao.getAllServersOnce()
            if (existing.none { it.id == CloudflareWarpProvisioner.WARP_SERVER_ID }) {
                serverDao.upsert(freeWarpNode)
            }
            // Backfill coordinates for upgraded v1 -> v2 installs without touching user configs/favorites
            val coordMap = (listOf(freeWarpNode) + canonical)
                .associateBy({ it.id }, { it.latitude to it.longitude })
            existing.forEach { node ->
                if (node.latitude == 0.0 && node.longitude == 0.0) {
                    val coords = coordMap[node.id] ?: defaultCoordinatesForCountry(node.countryCode)
                    serverDao.updateCoordinates(node.id, coords.first, coords.second)
                }
            }
        }
    }

    suspend fun getAllServersOnce(): List<VpnServerEntity> = withContext(Dispatchers.IO) {
        serverDao.getAllServersOnce()
    }

    suspend fun getServerById(id: String): VpnServerEntity? = serverDao.getServerById(id)

    suspend fun toggleFavorite(serverId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        serverDao.setFavorite(serverId, favorite)
    }

    suspend fun runSmartServerSelection(): SmartSelectionResult = withContext(Dispatchers.IO) {
        val all = serverDao.getAllServersOnce()
        SmartServerSelector.selectBestServer(all) { node ->
            probeServerLatency(node)
        }
    }

    suspend fun syncFromBackend(baseUrl: String): SyncResult = withContext(Dispatchers.IO) {
        val api = diagnosticsService.createProvisioningApi(baseUrl)
            ?: return@withContext SyncResult.Error("Enter a valid HTTPS backend URL (e.g., https://vpn-api.yourdomain.com).")

        runCatching {
            val response = api.getServers()
            val existingById = serverDao.getAllServersOnce().associateBy { it.id }
            val mapped = response.servers.map { dto ->
                val prev = existingById[dto.id]
                val coords = if (prev != null && (prev.latitude != 0.0 || prev.longitude != 0.0)) {
                    prev.latitude to prev.longitude
                } else {
                    defaultCoordinatesForCountry(dto.countryCode)
                }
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
                    lastVerifiedAt = System.currentTimeMillis(),
                    isFavorite = prev?.isFavorite ?: false,
                    latitude = coords.first,
                    longitude = coords.second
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
     * Provisions a real WireGuard peer allocation:
     * 1. Built-in Global Free node -> provisions anonymously via Cloudflare WARP WireGuard API.
     * 2. Manual imported peer -> uses locally saved CIDR & public key directly.
     * 3. Self-hosted backend node -> provisions via user's HTTPS Prachurjo VPN backend.
     */
    suspend fun provisionDeviceForServer(
        baseUrl: String,
        server: VpnServerEntity
    ): Result<VpnServerEntity> = withContext(Dispatchers.IO) {
        // Case 1: Built-in Global Free (Cloudflare WARP) node
        if (server.id == CloudflareWarpProvisioner.WARP_SERVER_ID) {
            if (!server.assignedAddressCidr.isNullOrBlank() && server.isConfiguredAndAvailable) {
                return@withContext Result.success(server)
            }
            val provisioned = warpProvisioner.provisionWarpPeer(server)
            provisioned.getOrNull()?.let { saved ->
                serverDao.upsert(saved)
            }
            return@withContext provisioned
        }

        // Case 2: Manually configured WireGuard peer with complete CIDR
        if (server.isManualConfig &&
            !server.assignedAddressCidr.isNullOrBlank() &&
            server.isConfiguredAndAvailable
        ) {
            return@withContext Result.success(server)
        }

        // Case 3: Custom Prachurjo VPN HTTPS Provisioning Backend
        val api = diagnosticsService.createProvisioningApi(baseUrl)
            ?: return@withContext Result.failure(
                IllegalStateException(
                    "No HTTPS provisioning backend configured for ${server.countryName}. Select 'Global Free (WARP)' for instant free connection, or configure a backend URL / WireGuard peer."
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
        val probeTarget = if (server.id == CloudflareWarpProvisioner.WARP_SERVER_ID) {
            "1.1.1.1"
        } else {
            host
        }
        val rtt = diagnosticsService.measureRealHostLatencyMs(probeTarget, 443)
            ?: diagnosticsService.measureRealHostLatencyMs(host, server.endpointPort ?: 51820)
        serverDao.updateMeasuredPing(server.id, rtt, System.currentTimeMillis())
        rtt
    }

    companion object {
        /**
         * Built-in 100% Free, Zero-Login Global Anycast WireGuard server backed by Cloudflare WARP.
         * Provisions a real per-device interface CIDR automatically on first connect.
         */
        fun builtInGlobalFreeWarpServer(): VpnServerEntity = VpnServerEntity(
            id = CloudflareWarpProvisioner.WARP_SERVER_ID,
            countryName = "Global Free (WARP)",
            countryCode = "GL",
            flagEmoji = "\uD83C\uDF10",
            city = "Nearest Anycast Edge",
            category = "SECURE_CORE",
            supportsSecureCore = true,
            supportsP2p = true,
            endpointHost = CloudflareWarpProvisioner.DEFAULT_WARP_HOST,
            endpointPort = CloudflareWarpProvisioner.DEFAULT_WARP_PORT,
            serverPublicKey = CloudflareWarpProvisioner.DEFAULT_WARP_PUBLIC_KEY,
            dnsServers = "1.1.1.1, 1.0.0.1",
            allowedIps = "0.0.0.0/0, ::/0",
            persistentKeepaliveSec = 25,
            pingMs = null, // Measured live via Smart Select / Probe — never fake
            loadPercent = null, // Cloudflare does not expose load% — never fake
            status = ServerAvailabilityStatus.ONLINE.id,
            isManualConfig = false,
            isFavorite = true,
            latitude = 23.8103,
            longitude = 90.4125
        )

        fun canonicalUnconfiguredRegions(): List<VpnServerEntity> = listOf(
            VpnServerEntity(
                id = "us-nyc",
                countryName = "United States",
                countryCode = "US",
                flagEmoji = "\uD83C\uDDFA\uD83C\uDDF8",
                city = "New York",
                category = "STANDARD",
                supportsSecureCore = true,
                supportsP2p = true,
                latitude = 40.7128,
                longitude = -74.0060
            ),
            VpnServerEntity(
                id = "uk-lon",
                countryName = "United Kingdom",
                countryCode = "GB",
                flagEmoji = "\uD83C\uDDEC\uD83C\uDDE7",
                city = "London",
                category = "STANDARD",
                supportsSecureCore = true,
                supportsP2p = false,
                latitude = 51.5074,
                longitude = -0.1278
            ),
            VpnServerEntity(
                id = "de-fra",
                countryName = "Germany",
                countryCode = "DE",
                flagEmoji = "\uD83C\uDDE9\uD83C\uDDEA",
                city = "Frankfurt",
                category = "SECURE_CORE",
                supportsSecureCore = true,
                supportsP2p = true,
                latitude = 50.1109,
                longitude = 8.6821
            ),
            VpnServerEntity(
                id = "nl-ams",
                countryName = "Netherlands",
                countryCode = "NL",
                flagEmoji = "\uD83C\uDDF3\uD83C\uDDF1",
                city = "Amsterdam",
                category = "P2P",
                supportsSecureCore = true,
                supportsP2p = true,
                latitude = 52.3676,
                longitude = 4.9041
            ),
            VpnServerEntity(
                id = "sg-sin",
                countryName = "Singapore",
                countryCode = "SG",
                flagEmoji = "\uD83C\uDDF8\uD83C\uDDEC",
                city = "Singapore",
                category = "P2P",
                supportsSecureCore = false,
                supportsP2p = true,
                latitude = 1.3521,
                longitude = 103.8198
            ),
            VpnServerEntity(
                id = "jp-tok",
                countryName = "Japan",
                countryCode = "JP",
                flagEmoji = "\uD83C\uDDEF\uD83C\uDDF5",
                city = "Tokyo",
                category = "STANDARD",
                supportsSecureCore = true,
                supportsP2p = false,
                latitude = 35.6762,
                longitude = 139.6503
            ),
            VpnServerEntity(
                id = "fr-par",
                countryName = "France",
                countryCode = "FR",
                flagEmoji = "\uD83C\uDDEB\uD83C\uDDF7",
                city = "Paris",
                category = "STANDARD",
                supportsSecureCore = false,
                supportsP2p = true,
                latitude = 48.8566,
                longitude = 2.3522
            ),
            VpnServerEntity(
                id = "in-bom",
                countryName = "India",
                countryCode = "IN",
                flagEmoji = "\uD83C\uDDEE\uD83C\uDDF3",
                city = "Mumbai",
                category = "STANDARD",
                supportsSecureCore = false,
                supportsP2p = false,
                latitude = 19.0760,
                longitude = 72.8777
            )
        )

        fun defaultCoordinatesForCountry(countryCode: String): Pair<Double, Double> =
            when (countryCode.trim().uppercase()) {
                "US" -> 40.7128 to -74.0060
                "GB", "UK" -> 51.5074 to -0.1278
                "DE" -> 50.1109 to 8.6821
                "NL" -> 52.3676 to 4.9041
                "SG" -> 1.3521 to 103.8198
                "JP" -> 35.6762 to 139.6503
                "FR" -> 48.8566 to 2.3522
                "IN" -> 19.0760 to 72.8777
                "CA" -> 43.6532 to -79.3832
                "AU" -> -33.8688 to 151.2093
                "BR" -> -23.5505 to -46.6333
                "BD", "GL" -> 23.8103 to 90.4125
                else -> 20.0 to 0.0
            }

        fun countryCodeToFlag(code: String): String {
            val clean = code.trim().uppercase()
            if (clean.length != 2) return "\uD83C\uDF10"
            if (clean == "GL") return "\uD83C\uDF10"
            val first = Character.codePointAt(clean, 0) - 0x41 + 0x1F1E6
            val second = Character.codePointAt(clean, 1) - 0x41 + 0x1F1E6
            return String(Character.toChars(first)) + String(Character.toChars(second))
        }
    }
}
