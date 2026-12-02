package com.example

import android.app.Application
import com.example.core.database.PrachurjoDatabase
import com.example.core.network.NetworkDiagnosticsService
import com.example.core.preferences.UserPreferencesRepository
import com.example.core.security.WireGuardKeyManager
import com.example.vpn.provisioning.ServerProvisioningRepository
import com.example.vpn.service.NetworkChangeMonitor
import com.example.vpn.wireguard.WireGuardTunnelController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application-scoped dependency container using clean constructor injection.
 */
class PrachurjoVpnApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: PrachurjoDatabase
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set
    lateinit var keyManager: WireGuardKeyManager
        private set
    lateinit var diagnosticsService: NetworkDiagnosticsService
        private set
    lateinit var serverRepository: ServerProvisioningRepository
        private set
    lateinit var networkChangeMonitor: NetworkChangeMonitor
        private set
    lateinit var tunnelController: WireGuardTunnelController
        private set

    override fun onCreate() {
        super.onCreate()
        database = PrachurjoDatabase.getInstance(this)
        preferencesRepository = UserPreferencesRepository(this)
        keyManager = WireGuardKeyManager(this)
        diagnosticsService = NetworkDiagnosticsService(this)
        serverRepository = ServerProvisioningRepository(
            serverDao = database.serverDao(),
            diagnosticsService = diagnosticsService,
            keyManager = keyManager
        )
        networkChangeMonitor = NetworkChangeMonitor(this)
        tunnelController = WireGuardTunnelController(
            context = this,
            keyManager = keyManager,
            preferencesRepository = preferencesRepository,
            provisioningRepository = serverRepository,
            sessionDao = database.sessionDao(),
            diagnosticsService = diagnosticsService,
            networkChangeMonitor = networkChangeMonitor
        )

        appScope.launch {
            serverRepository.ensureCanonicalRegionsSeeded()
        }
    }
}
