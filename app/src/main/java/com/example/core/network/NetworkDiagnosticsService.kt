package com.example.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

data class NetworkLeakCheckResult(
    val ipv4Address: String?,
    val ipv6Address: String?,
    val activeDnsServers: List<String>,
    val isVpnTransportActive: Boolean,
    val checkedAtMillis: Long = System.currentTimeMillis(),
    val diagnosticNote: String
)

/**
 * Provides real HTTPS networking, public IP inspection, DNS leak inspection via Android LinkProperties,
 * and genuine TCP handshake latency measurement against configured WireGuard hosts.
 * Never fabricates IP addresses, ping times, or leak results.
 */
class NetworkDiagnosticsService(private val context: Context) {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun createProvisioningApi(rawBaseUrl: String): ProvisioningApiService? {
        val normalized = normalizeHttpsUrl(rawBaseUrl) ?: return null
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ProvisioningApiService::class.java)
    }

    fun normalizeHttpsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    suspend fun fetchPublicIpv4(): String? = withContext(Dispatchers.IO) {
        fetchIpFromEndpoint("https://api.ipify.org?format=json")
    }

    suspend fun fetchPublicIpv6(): String? = withContext(Dispatchers.IO) {
        fetchIpFromEndpoint("https://api6.ipify.org?format=json")
    }

    private fun fetchIpFromEndpoint(url: String): String? {
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                JSONObject(body).optString("ip").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    fun inspectActiveDnsAndTransport(): Pair<List<String>, Boolean> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return Pair(emptyList(), false)
        val activeNetwork = cm.activeNetwork ?: return Pair(emptyList(), false)
        val capabilities = cm.getNetworkCapabilities(activeNetwork)
        val isVpn = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val linkProps = cm.getLinkProperties(activeNetwork)
        val dnsList = linkProps?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?.distinct()
            .orEmpty()
        return Pair(dnsList, isVpn)
    }

    suspend fun runFullLeakCheck(expectedTunnelDns: String?): NetworkLeakCheckResult =
        withContext(Dispatchers.IO) {
            val ipv4 = fetchPublicIpv4()
            val ipv6 = fetchPublicIpv6()
            val (dnsServers, vpnTransport) = inspectActiveDnsAndTransport()

            val expectedTokens = expectedTunnelDns
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()

            val note = when {
                !vpnTransport ->
                    "No active Android VPN transport detected. Traffic is currently using your local ISP network."
                dnsServers.isEmpty() ->
                    "VPN transport is active, but system DNS servers could not be enumerated."
                expectedTokens.isNotEmpty() && dnsServers.all { it in expectedTokens } ->
                    "VPN transport active. Active DNS resolvers match your configured tunnel DNS."
                else ->
                    "VPN transport active. Verify that your active DNS resolvers (${dnsServers.joinToString()}) belong to your VPN configuration."
            }

            NetworkLeakCheckResult(
                ipv4Address = ipv4,
                ipv6Address = ipv6,
                activeDnsServers = dnsServers,
                isVpnTransportActive = vpnTransport,
                diagnosticNote = note
            )
        }

    /**
     * Measures real TCP reachability RTT to an actually configured host (e.g. port 443 or endpoint port).
     * Returns null if unreachable or unconfigured — never invents fake ping values.
     */
    suspend fun measureRealHostLatencyMs(host: String, port: Int = 443, timeoutMs: Int = 2500): Int? =
        withContext(Dispatchers.IO) {
            if (host.isBlank()) return@withContext null
            val probePort = if (port in 1..65535) port else 443
            runCatching {
                val startNs = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, probePort), timeoutMs)
                }
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt()
                elapsedMs.coerceAtLeast(1)
            }.getOrNull()
        }
}
