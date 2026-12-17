package com.roboexpo.navigator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import com.roboexpo.navigator.ui.NavigatorApp
import com.roboexpo.navigator.ui.theme.RoboExpoTheme

/** Hosts the single-activity Compose application. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            RoboExpoTheme {
                NavigatorApp()
            }
        }
    }
}
