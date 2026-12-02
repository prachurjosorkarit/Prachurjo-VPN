package com.example.vpn.provisioning

import com.example.core.database.VpnServerEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

sealed interface SmartSelectionResult {
    data class Selected(
        val bestServer: VpnServerEntity,
        val measuredPingMs: Int?,
        val evaluatedCount: Int,
        val reachableCount: Int,
        val reason: String
    ) : SmartSelectionResult

    data class NoAvailableServers(
        val reason: String
    ) : SmartSelectionResult
}

/**
 * Intelligent server selection engine that evaluates only verified, configured ONLINE endpoints,
 * measures real TCP handshake latency concurrently, factors in real backend-reported server load
 * ONLY when present (never fabricating ping or load), and picks the lowest-cost optimal server.
 */
object SmartServerSelector {

    /**
     * Pure deterministic scoring function used both at runtime and in unit tests.
     * Lower score is better.
     */
    fun computeServerScore(
        server: VpnServerEntity,
        measuredPingMs: Int?
    ): Double {
        val pingComponent = (measuredPingMs ?: 1_200).toDouble()
        val loadComponent = server.loadPercent?.let { it.coerceIn(0, 100) * 1.8 } ?: 0.0
        val favoriteBonus = if (server.isFavorite) -8.0 else 0.0
        return pingComponent + loadComponent + favoriteBonus
    }

    /**
     * Pure ranking selection across pre-measured candidates.
     */
    fun pickBestCandidate(
        candidates: List<Pair<VpnServerEntity, Int?>>
    ): SmartSelectionResult {
        val eligible = candidates.filter { (server, _) -> server.isConfiguredAndAvailable }
        if (eligible.isEmpty()) {
            return SmartSelectionResult.NoAvailableServers(
                reason = "No verified WireGuard endpoints are configured yet. Sync a backend in Settings or configure a server endpoint first."
            )
        }

        val reachable = eligible.filter { (_, ping) -> ping != null && ping > 0 }
        val poolToRank = if (reachable.isNotEmpty()) reachable else eligible

        val winner = poolToRank.minByOrNull { (server, ping) ->
            computeServerScore(server, ping)
        } ?: return SmartSelectionResult.NoAvailableServers("Unable to evaluate server candidates.")

        val (bestServer, bestPing) = winner
        val reason = buildString {
            append("Selected ${bestServer.countryName} (${bestServer.city})")
            if (bestPing != null) {
                append(" • ${bestPing} ms measured")
            } else {
                append(" • verified endpoint")
            }
            if (bestServer.loadPercent != null) {
                append(" • ${bestServer.loadPercent}% load")
            }
        }

        return SmartSelectionResult.Selected(
            bestServer = bestServer.copy(pingMs = bestPing ?: bestServer.pingMs),
            measuredPingMs = bestPing,
            evaluatedCount = eligible.size,
            reachableCount = reachable.size,
            reason = reason
        )
    }

    /**
     * Runs real concurrent latency probing against all verified ONLINE servers and returns the best node.
     */
    suspend fun selectBestServer(
        servers: List<VpnServerEntity>,
        probeLatency: suspend (VpnServerEntity) -> Int?
    ): SmartSelectionResult = coroutineScope {
        val eligible = servers.filter { it.isConfiguredAndAvailable }
        if (eligible.isEmpty()) {
            return@coroutineScope SmartSelectionResult.NoAvailableServers(
                reason = "No verified WireGuard endpoints are configured yet. Sync a backend in Settings or import a WireGuard endpoint."
            )
        }

        val measured = eligible.map { server ->
            async {
                val rtt = probeLatency(server)
                server to rtt
            }
        }.awaitAll()

        pickBestCandidate(measured)
    }
}
