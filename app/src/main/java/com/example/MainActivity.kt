package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.feature.PrachurjoVpnViewModel
import com.example.navigation.PrachurjoNavHost
import com.example.ui.theme.PrachurjoVpnTheme

class MainActivity : ComponentActivity() {

    private val viewModel: PrachurjoVpnViewModel by viewModels {
        PrachurjoVpnViewModel.factory(application as PrachurjoVpnApp)
    }

    private val externalTriggerCounter = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleIncomingIntent(intent)
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            PrachurjoVpnTheme(themeStyle = prefs.themeStyle) {
                PrachurjoNavHost(
                    viewModel = viewModel,
                    externalTriggerCount = externalTriggerCounter.intValue,
                    onConsumeExternalTrigger = { externalTriggerCounter.intValue = 0 }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_TRIGGER_VPN_ACTION, false) == true) {
            intent.removeExtra(EXTRA_TRIGGER_VPN_ACTION)
            externalTriggerCounter.intValue += 1
        }
    }

    companion object {
        const val EXTRA_TRIGGER_VPN_ACTION = "com.example.EXTRA_TRIGGER_VPN_ACTION"
    }
}
