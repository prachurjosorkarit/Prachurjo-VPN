package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.feature.PrachurjoVpnViewModel
import com.example.navigation.PrachurjoNavHost
import com.example.ui.theme.PrachurjoVpnTheme

class MainActivity : ComponentActivity() {

    private val viewModel: PrachurjoVpnViewModel by viewModels {
        PrachurjoVpnViewModel.factory(application as PrachurjoVpnApp)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            PrachurjoVpnTheme(themeStyle = prefs.themeStyle) {
                PrachurjoNavHost(viewModel = viewModel)
            }
        }
    }
}
