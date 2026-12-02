package com.example.vpn.provisioning

import com.example.core.database.ServerAvailabilityStatus
import com.example.core.database.VpnServerEntity
import com.example.core.network.NetworkDiagnosticsService
import com.example.core.security.WireGuardKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Anonymous, zero-login WireGuard peer provisioner for the built-in Global Free server
 * backed by Cloudflare's public WARP WireGuard network (engage.cloudflareclient.com:2408).
 *
 * - Sends ONLY the device's Curve25519 public key (private key stays encrypted in Android Keystore).
 * - Registers an anonymous WireGuard interface address (IPv4/IPv6 CIDR) directly with Cloudflare's API.
 * - Enables immediate, real, working WireGuard internet connectivity out of the box.
 */
class CloudflareWarpProvisioner(
    private val diagnosticsService: NetworkDiagnosticsService,
    private val keyManager: WireGuardKeyManager
) {
    private val secureRandom = SecureRandom()

    suspend fun provisionWarpPeer(server: VpnServerEntity): Result<VpnServerEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val publicKey = keyManager.getPublicKeyBase64()
                val installId = randomAlphaNumeric(22)
                val fcmToken = "$installId:APA91b${randomAlphaNumeric(134)}"
                val tosTimestamp = isoUtcNow()

                val payload = JSONObject().apply {
                    put("key", publicKey)
                    put("install_id", installId)
                    put("fcm_token", fcmToken)
                    put("tos", tosTimestamp)
                    put("model", "Android")
                    put("locale", "en_US")
                }.toString()

                val request = Request.Builder()
                    .url(WARP_REG_ENDPOINT)
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("User-Agent", "okhttp/3.12.1")
                    .header("CF-Client-Version", "a-6.10-2158")
                    .header("Accept", "application/json")
                    .build()

                diagnosticsService.okHttpClient.newCall(request).execute().use { response ->
                    val bodyText = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException(
                            "Free WireGuard registration returned HTTP ${response.code}. Check internet connection and try again."
                        )
                    }
                    parseWarpRegistrationResponse(server, bodyText)
                }
            }
        }

    internal fun parseWarpRegistrationResponse(
        baseServer: VpnServerEntity,
        responseJson: String
    ): VpnServerEntity {
        val root = JSONObject(responseJson)
        val config = root.getJSONObject("config")
        val iface = config.getJSONObject("interface")
        val addresses = iface.getJSONObject("addresses")
        val ipv4 = addresses.optString("v4").trim()
        val ipv6 = addresses.optString("v6").trim()
        require(ipv4.isNotBlank()) { "Provisioning response missing assigned IPv4 tunnel address." }

        val cidrList = buildList {
            add(if (ipv4.contains("/")) ipv4 else "$ipv4/32")
            if (ipv6.isNotBlank()) {
                add(if (ipv6.contains("/")) ipv6 else "$ipv6/128")
            }
        }.joinToString(", ")

        val peers = config.getJSONArray("peers")
        require(peers.length() > 0) { "Provisioning response missing WireGuard peer." }
        val peer0 = peers.getJSONObject(0)
        val peerPublicKey = peer0.optString("public_key").ifBlank { DEFAULT_WARP_PUBLIC_KEY }
        val endpointObj = peer0.optJSONObject("endpoint")
        val rawHost = endpointObj?.optString("host").orEmpty().trim()
        val (resolvedHost, resolvedPort) = parseHostPort(rawHost)

        return baseServer.copy(
            endpointHost = resolvedHost,
            endpointPort = resolvedPort,
            serverPublicKey = peerPublicKey,
            assignedAddressCidr = cidrList,
            dnsServers = "1.1.1.1, 1.0.0.1",
            allowedIps = "0.0.0.0/0, ::/0",
            persistentKeepaliveSec = 25,
            status = ServerAvailabilityStatus.ONLINE.id,
            isManualConfig = false,
            lastVerifiedAt = System.currentTimeMillis()
        )
    }

    private fun parseHostPort(rawHost: String): Pair<String, Int> {
        if (rawHost.isBlank()) return DEFAULT_WARP_HOST to DEFAULT_WARP_PORT
        val lastColon = rawHost.lastIndexOf(':')
        if (lastColon <= 0 || lastColon >= rawHost.lastIndex) {
            return rawHost to DEFAULT_WARP_PORT
        }
        val hostPart = rawHost.substring(0, lastColon).removeSurrounding("[", "]")
        val portPart = rawHost.substring(lastColon + 1).toIntOrNull() ?: DEFAULT_WARP_PORT
        return hostPart.ifBlank { DEFAULT_WARP_HOST } to portPart
    }

    private fun randomAlphaNumeric(length: Int): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        return buildString(length) {
            repeat(length) {
                append(chars[secureRandom.nextInt(chars.length)])
            }
        }
    }

    private fun isoUtcNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    companion object {
        const val WARP_SERVER_ID = "cf-warp-global"
        const val WARP_REG_ENDPOINT = "https://api.cloudflareclient.com/v0a2158/reg"
        const val DEFAULT_WARP_HOST = "engage.cloudflareclient.com"
        const val DEFAULT_WARP_PORT = 2408
        const val DEFAULT_WARP_PUBLIC_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
    }
}
