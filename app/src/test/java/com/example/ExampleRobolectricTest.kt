package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.ServerAvailabilityStatus
import com.example.core.preferences.DashboardCardId
import com.example.vpn.provisioning.ServerProvisioningRepository
import com.example.vpn.wireguard.WireGuardConfigBuilder
import com.wireguard.crypto.KeyPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appNameMatchesPrachurjoVpn() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Prachurjo VPN", context.getString(R.string.app_name))
    }

    @Test
    fun canonicalRegionsContainAllEightCitiesAndNoFakePingsOrEndpoints() {
        val regions = ServerProvisioningRepository.canonicalUnconfiguredRegions()
        assertEquals(8, regions.size)

        val expectedCities = setOf(
            "New York", "London", "Frankfurt", "Amsterdam",
            "Singapore", "Tokyo", "Paris", "Mumbai"
        )
        assertEquals(expectedCities, regions.map { it.city }.toSet())

        // Strictly verify no fake endpoints, pings, or load values are seeded
        regions.forEach { node ->
            assertFalse(node.isConfiguredAndAvailable)
            assertEquals(ServerAvailabilityStatus.UNCONFIGURED.id, node.status)
            assertNull(node.endpointHost)
            assertNull(node.pingMs)
            assertNull(node.loadPercent)
        }
    }

    @Test
    fun wireGuardConfigBuilderCreatesValidTunnelConfigAndRejectsUnconfiguredServer() {
        val deviceKeyPair = KeyPair()
        val serverKeyPair = KeyPair()
        val unconfigured = ServerProvisioningRepository.canonicalUnconfiguredRegions().first()

        val unconfiguredResult = WireGuardConfigBuilder.buildTunnelConfig(
            deviceKeyPair = deviceKeyPair,
            server = unconfigured,
            dnsProtectionEnabled = true,
            customDns = "1.1.1.1, 1.0.0.1"
        )
        assertTrue(unconfiguredResult.isFailure)

        val configured = unconfigured.copy(
            endpointHost = "203.0.113.10",
            endpointPort = 51820,
            serverPublicKey = serverKeyPair.publicKey.toBase64(),
            assignedAddressCidr = "10.66.66.2/32",
            status = ServerAvailabilityStatus.ONLINE.id
        )
        val validResult = WireGuardConfigBuilder.buildTunnelConfig(
            deviceKeyPair = deviceKeyPair,
            server = configured,
            dnsProtectionEnabled = true,
            customDns = "1.1.1.1, 1.0.0.1"
        )
        assertTrue(validResult.isSuccess)
        val config = validResult.getOrThrow()
        assertEquals(1, config.peers.size)
        assertEquals(serverKeyPair.publicKey, config.peers.first().publicKey)
        assertEquals(2, config.`interface`.dnsServers.size)
    }

    @Test
    fun wireGuardConfParserExtractsPeerAndInterfaceSafely() {
        val clientKey = KeyPair()
        val serverKey = KeyPair()
        val sampleConf = """
            [Interface]
            PrivateKey = ${clientKey.privateKey.toBase64()}
            Address = 10.66.66.7/32
            DNS = 1.1.1.1, 1.0.0.1

            [Peer]
            PublicKey = ${serverKey.publicKey.toBase64()}
            Endpoint = 198.51.100.42:51820
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
        """.trimIndent()

        val parsed = WireGuardConfigBuilder.parseWireGuardConf(sampleConf)
        assertTrue(parsed.isSuccess)
        val data = parsed.getOrThrow()
        assertEquals("198.51.100.42", data.endpointHost)
        assertEquals(51820, data.endpointPort)
        assertEquals(serverKey.publicKey.toBase64(), data.serverPublicKey)
        assertEquals("10.66.66.7/32", data.assignedAddressCidr)
    }

    @Test
    fun dashboardCardOrderEncodingRoundTripsWithFallback() {
        val customOrder = listOf(
            DashboardCardId.TRAFFIC_STATS,
            DashboardCardId.CONNECTION_META,
            DashboardCardId.VPN_CONTROL
        )
        val encoded = DashboardCardId.encodeOrder(customOrder)
        assertEquals(customOrder, DashboardCardId.decodeOrder(encoded))
        assertEquals(DashboardCardId.defaultOrder, DashboardCardId.decodeOrder(""))
    }
}
