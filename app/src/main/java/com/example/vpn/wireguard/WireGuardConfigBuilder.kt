package com.example.vpn.wireguard

import com.example.core.database.VpnServerEntity
import com.wireguard.config.Config
import com.wireguard.config.Interface
import com.wireguard.config.Peer
import com.wireguard.crypto.KeyPair
import java.io.BufferedReader
import java.io.StringReader

/**
 * Builds and validates official WireGuard [Config] objects from verified server endpoints
 * or standard WireGuard .conf text.
 * Never logs or exposes private keys.
 */
object WireGuardConfigBuilder {

    fun buildTunnelConfig(
        deviceKeyPair: KeyPair,
        server: VpnServerEntity,
        dnsProtectionEnabled: Boolean,
        customDns: String
    ): Result<Config> = runCatching {
        val host = server.endpointHost?.trim().orEmpty()
        val port = server.endpointPort ?: 0
        val peerPublicKey = server.serverPublicKey?.trim().orEmpty()
        val assignedAddress = server.assignedAddressCidr?.trim().orEmpty()

        require(host.isNotBlank() && port in 1..65535) {
            "Server endpoint is not configured for ${server.countryName} - ${server.city}."
        }
        require(peerPublicKey.isNotBlank()) {
            "Server WireGuard public key is missing."
        }
        require(assignedAddress.isNotBlank()) {
            "Device tunnel interface address (CIDR) is not provisioned yet."
        }

        val interfaceBuilder = Interface.Builder()
            .setKeyPair(deviceKeyPair)
            .parseAddresses(assignedAddress)
            .setMtu(1280)

        if (dnsProtectionEnabled) {
            val effectiveDns = server.dnsServers?.takeIf { it.isNotBlank() }
                ?: customDns.takeIf { it.isNotBlank() }
                ?: "1.1.1.1, 1.0.0.1"
            interfaceBuilder.parseDnsServers(effectiveDns)
        }

        val peerBuilder = Peer.Builder()
            .parsePublicKey(peerPublicKey)
            .parseEndpoint("$host:$port")
            .parseAllowedIPs(server.allowedIps.ifBlank { "0.0.0.0/0, ::/0" })
            .parsePersistentKeepalive(server.persistentKeepaliveSec.coerceIn(10, 120).toString())

        if (!server.presharedKey.isNullOrBlank()) {
            peerBuilder.parsePreSharedKey(server.presharedKey.trim())
        }

        Config.Builder()
            .setInterface(interfaceBuilder.build())
            .addPeer(peerBuilder.build())
            .build()
    }

    /**
     * Parses a user-imported standard WireGuard .conf configuration to extract peer details
     * safely without persisting raw unencrypted private keys into the server table.
     */
    data class ParsedImportedConfig(
        val endpointHost: String,
        val endpointPort: Int,
        val serverPublicKey: String,
        val presharedKey: String?,
        val assignedAddressCidr: String,
        val dnsServers: String?,
        val allowedIps: String,
        val keepaliveSec: Int
    )

    fun parseWireGuardConf(rawConf: String): Result<ParsedImportedConfig> = runCatching {
        val parsed = Config.parse(BufferedReader(StringReader(rawConf.trim())))
        val peer = parsed.peers.firstOrNull()
            ?: throw IllegalArgumentException("WireGuard config must contain at least one [Peer] section.")
        val endpoint = peer.endpoint.orElseThrow {
            IllegalArgumentException("Peer Endpoint (host:port) is required.")
        }
        val addresses = parsed.`interface`.addresses.joinToString(", ") { it.toString() }
        require(addresses.isNotBlank()) { "Interface Address (e.g. 10.66.66.2/32) is required." }

        val dns = parsed.`interface`.dnsServers
            .mapNotNull { it.hostAddress }
            .joinToString(", ")
            .ifBlank { null }

        val allowedIps = peer.allowedIps.joinToString(", ") { it.toString() }
            .ifBlank { "0.0.0.0/0, ::/0" }

        ParsedImportedConfig(
            endpointHost = endpoint.host,
            endpointPort = endpoint.port,
            serverPublicKey = peer.publicKey.toBase64(),
            presharedKey = peer.preSharedKey.map { it.toBase64() }.orElse(null),
            assignedAddressCidr = addresses,
            dnsServers = dns,
            allowedIps = allowedIps,
            keepaliveSec = peer.persistentKeepalive.orElse(25)
        )
    }
}
