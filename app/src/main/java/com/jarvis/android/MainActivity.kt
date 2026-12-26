package com.jarvis.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.navigation.JarvisNavHost
import com.jarvis.android.ui.theme.JarvisTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: JarvisMainViewModel = hiltViewModel()
            val config by viewModel.config.collectAsState()
            JarvisTheme(hudColorTheme = config.hudColorTheme) {
                JarvisNavHost(viewModel = viewModel)
            }
        }
    }
}
