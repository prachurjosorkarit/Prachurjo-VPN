package com.example

import android.content.Context
import android.service.quicksettings.Tile
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.example.animations.globe.GlobeProjectionMath
import com.example.core.database.ServerAvailabilityStatus
import com.example.core.network.NetworkDiagnosticsService
import com.example.core.preferences.DashboardCardId
import com.example.core.security.WireGuardKeyManager
import com.example.vpn.provisioning.CloudflareWarpProvisioner
import com.example.vpn.provisioning.ServerProvisioningRepository
import com.example.vpn.provisioning.SmartSelectionResult
import com.example.vpn.provisioning.SmartServerSelector
import com.example.vpn.tile.PrachurjoQuickSettingsTileService
import com.example.vpn.tunnel.VpnConnectionState
import com.example.vpn.widget.PrachurjoVpnWidgetProvider
import com.example.vpn.wireguard.WireGuardConfigBuilder
import com.example.vpn.wireguard.WireGuardTunnelController
import com.wireguard.crypto.KeyPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun builtInGlobalFreeWarpServerIsVerifiedAndRegionalSlotsHaveNoFakeMetrics() {
        val warp = ServerProvisioningRepository.builtInGlobalFreeWarpServer()
        assertTrue(warp.isConfiguredAndAvailable)
        assertEquals("engage.cloudflareclient.com", warp.endpointHost)
        assertEquals(2408, warp.endpointPort)
        assertNull(warp.pingMs)
        assertNull(warp.loadPercent)

        val regions = ServerProvisioningRepository.canonicalUnconfiguredRegions()
        assertEquals(8, regions.size)
        val expectedCities = setOf(
            "New York", "London", "Frankfurt", "Amsterdam",
            "Singapore", "Tokyo", "Paris", "Mumbai"
        )
        assertEquals(expectedCities, regions.map { it.city }.toSet())

        regions.forEach { node ->
            assertFalse(node.isConfiguredAndAvailable)
            assertEquals(ServerAvailabilityStatus.UNCONFIGURED.id, node.status)
            assertNull(node.endpointHost)
            assertNull(node.pingMs)
            assertNull(node.loadPercent)
        }
    }

    @Test
    fun cloudflareWarpRegistrationParserExtractsValidWireGuardPeer() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provisioner = CloudflareWarpProvisioner(
            diagnosticsService = NetworkDiagnosticsService(context),
            keyManager = WireGuardKeyManager(context)
        )
        val base = ServerProvisioningRepository.builtInGlobalFreeWarpServer()
        val serverKey = KeyPair().publicKey.toBase64()
        val sampleJson = """
            {
              "config": {
                "interface": {
                  "addresses": {
                    "v4": "172.16.0.2",
                    "v6": "2606:4700:110:8a36:df92:102a:9602:fa18"
                  }
                },
                "peers": [
                  {
                    "public_key": "$serverKey",
                    "endpoint": {
                      "host": "engage.cloudflareclient.com:2408"
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val updated = provisioner.parseWarpRegistrationResponse(base, sampleJson)
        assertTrue(updated.isConfiguredAndAvailable)
        assertEquals("engage.cloudflareclient.com", updated.endpointHost)
        assertEquals(2408, updated.endpointPort)
        assertEquals(serverKey, updated.serverPublicKey)
        assertEquals("172.16.0.2/32, 2606:4700:110:8a36:df92:102a:9602:fa18/128", updated.assignedAddressCidr)
    }

    @Test
    fun smartServerSelectorPicksLowestLatencyVerifiedServerAndIgnoresUnconfigured() {
        val regions = ServerProvisioningRepository.canonicalUnconfiguredRegions()
        val fastNode = regions[0].copy(
            endpointHost = "203.0.113.10",
            endpointPort = 51820,
            serverPublicKey = KeyPair().publicKey.toBase64(),
            status = ServerAvailabilityStatus.ONLINE.id,
            loadPercent = 20
        )
        val slowNode = regions[1].copy(
            endpointHost = "203.0.113.20",
            endpointPort = 51820,
            serverPublicKey = KeyPair().publicKey.toBase64(),
            status = ServerAvailabilityStatus.ONLINE.id,
            loadPercent = 80
        )
        val unconfiguredNode = regions[2]

        val result = SmartServerSelector.pickBestCandidate(
            listOf(
                unconfiguredNode to 5, // Must be ignored since unconfigured
                slowNode to 145,
                fastNode to 28
            )
        )
        assertTrue(result is SmartSelectionResult.Selected)
        val selected = result as SmartSelectionResult.Selected
        assertEquals(fastNode.id, selected.bestServer.id)
        assertEquals(28, selected.measuredPingMs)
        assertEquals(2, selected.evaluatedCount)
    }

    @Test
    fun quickSettingsTilePresentationReflectsRealTunnelStates() {
        val warp = ServerProvisioningRepository.builtInGlobalFreeWarpServer()

        val off = PrachurjoQuickSettingsTileService.resolveTilePresentation(
            VpnConnectionState.Disconnected,
            warp
        )
        assertEquals(Tile.STATE_INACTIVE, off.tileState)
        assertTrue(off.subtitle.contains("Off"))

        val on = PrachurjoQuickSettingsTileService.resolveTilePresentation(
            VpnConnectionState.Connected(warp, System.currentTimeMillis(), 42L, "172.16.0.2/32"),
            warp
        )
        assertEquals(Tile.STATE_ACTIVE, on.tileState)
        assertTrue(on.subtitle.contains("Connected"))
    }

    @Test
    fun homeScreenWidgetRenderStateReflectsConnectionAndDisconnectButton() {
        val warp = ServerProvisioningRepository.builtInGlobalFreeWarpServer()

        val idle = PrachurjoVpnWidgetProvider.buildRenderState(VpnConnectionState.Disconnected, warp)
        assertFalse(idle.isConnected)
        assertEquals("Connect", idle.buttonText)

        val active = PrachurjoVpnWidgetProvider.buildRenderState(
            VpnConnectionState.Connected(warp, 1_700_000_000_000L, 120L, "172.16.0.2/32"),
            warp
        )
        assertTrue(active.isConnected)
        assertEquals("Disconnect", active.buttonText)
        assertEquals(1_700_000_000_000L, active.connectedAtMillis)
    }

    @Test
    fun interactiveGlobeProjectsAndHitTestsVisibleServerMarker() {
        val warp = ServerProvisioningRepository.builtInGlobalFreeWarpServer()
        val projected = GlobeProjectionMath.project(
            latitudeDeg = warp.latitude,
            longitudeDeg = warp.longitude,
            yawDeg = (-warp.longitude).toFloat(),
            pitchDeg = 0f,
            centerX = 200f,
            centerY = 200f,
            radius = 120f
        )
        assertTrue(projected.isVisible)
        val hit = GlobeProjectionMath.findHitServer(
            tapOffset = Offset(projected.x + 4f, projected.y - 3f),
            servers = listOf(warp),
            yawDeg = (-warp.longitude).toFloat(),
            pitchDeg = 0f,
            centerX = 200f,
            centerY = 200f,
            radius = 120f,
            hitRadiusPx = 30f
        )
        assertNotNull(hit)
        assertEquals(warp.id, hit?.id)
    }

    @Test
    fun liveNetworkMonitorDeltaCalculationIsAccurate() {
        assertEquals(500_000L, WireGuardTunnelController.computeDeltaBytesPerSec(1_000_000L, 1_500_000L, 1000L))
        assertEquals(0L, WireGuardTunnelController.computeDeltaBytesPerSec(2_000L, 1_000L, 1000L))
        assertEquals(0L, WireGuardTunnelController.computeDeltaBytesPerSec(0L, 500L, 0L))
    }

    @Test
    fun wireGuardConfigBuilderAndConfParserWorkEndToEnd() {
        val deviceKeyPair = KeyPair()
        val serverKeyPair = KeyPair()
        val configured = ServerProvisioningRepository.builtInGlobalFreeWarpServer().copy(
            serverPublicKey = serverKeyPair.publicKey.toBase64(),
            assignedAddressCidr = "172.16.0.2/32"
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
        assertEquals(2, config.`interface`.dnsServers.size)

        val encoded = DashboardCardId.encodeOrder(
            listOf(DashboardCardId.TRAFFIC_STATS, DashboardCardId.VPN_CONTROL, DashboardCardId.CONNECTION_META)
        )
        assertEquals(DashboardCardId.TRAFFIC_STATS, DashboardCardId.decodeOrder(encoded).first())
    }
}
