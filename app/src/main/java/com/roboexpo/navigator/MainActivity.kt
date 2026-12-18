package com.roboexpo.navigator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.roboexpo.navigator.ui.NavigatorApp
import com.roboexpo.navigator.ui.theme.DishaSetuTheme
import dagger.hilt.android.AndroidEntryPoint

/** Hosts the single-activity Compose application. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DishaSetuTheme {
                NavigatorApp()
            }
        }
    }
}
