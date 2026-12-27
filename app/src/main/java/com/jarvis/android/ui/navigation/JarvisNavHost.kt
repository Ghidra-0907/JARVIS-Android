package com.jarvis.android.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.screens.AboutJarvisScreen
import com.jarvis.android.ui.screens.AiProviderSettingsScreen
import com.jarvis.android.ui.screens.AppManagerScreen
import com.jarvis.android.ui.screens.AutomationScreen
import com.jarvis.android.ui.screens.CameraVisionScreen
import com.jarvis.android.ui.screens.ChatHistoryScreen
import com.jarvis.android.ui.screens.DeviceControlScreen
import com.jarvis.android.ui.screens.FileAssistantScreen
import com.jarvis.android.ui.screens.Hud2DScreen
import com.jarvis.android.ui.screens.Hud3DScreen
import com.jarvis.android.ui.screens.MainHudScreen
import com.jarvis.android.ui.screens.MemoryManagerScreen
import com.jarvis.android.ui.screens.NotificationCenterScreen
import com.jarvis.android.ui.screens.OnboardingScreen
import com.jarvis.android.ui.screens.PermissionSetupScreen
import com.jarvis.android.ui.screens.PersonalizationScreen
import com.jarvis.android.ui.screens.SecuritySettingsScreen
import com.jarvis.android.ui.screens.SplashScreen
import com.jarvis.android.ui.screens.SystemMonitorScreen
import com.jarvis.android.ui.screens.VoiceAssistantScreen
import com.jarvis.android.ui.screens.WebSearchScreen

@Composable
fun JarvisNavHost(viewModel: JarvisMainViewModel) {
    val navController = rememberNavController()

    LaunchedEffect(viewModel) {
        viewModel.navigationEvents.collect { targetRoute ->
            when {
                targetRoute.startsWith("camera_vision") ->
                    navController.navigate(JarvisRoutes.CAMERA_VISION) { launchSingleTop = true }
                targetRoute == JarvisRoutes.AI_PROVIDER_SETTINGS ->
                    navController.navigate(JarvisRoutes.AI_PROVIDER_SETTINGS) { launchSingleTop = true }
                targetRoute == JarvisRoutes.PERSONALIZATION ->
                    navController.navigate(JarvisRoutes.PERSONALIZATION) { launchSingleTop = true }
                targetRoute == JarvisRoutes.SECURITY_SETTINGS ->
                    navController.navigate(JarvisRoutes.SECURITY_SETTINGS) { launchSingleTop = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = JarvisRoutes.SPLASH
    ) {
        composable(JarvisRoutes.SPLASH) {
            SplashScreen(
                viewModel = viewModel,
                onNavigateNext = { dest ->
                    navController.navigate(dest) {
                        popUpTo(JarvisRoutes.SPLASH) { inclusive = true }
                    }
                }
            )
        }
        composable(JarvisRoutes.ONBOARDING) {
            OnboardingScreen(
                viewModel = viewModel,
                onContinueToPermissions = {
                    navController.navigate(JarvisRoutes.PERMISSION_SETUP) {
                        popUpTo(JarvisRoutes.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }
        composable(JarvisRoutes.PERMISSION_SETUP) {
            PermissionSetupScreen(
                viewModel = viewModel,
                onContinueToHud = {
                    navController.navigate(JarvisRoutes.MAIN_HUD) {
                        popUpTo(JarvisRoutes.PERMISSION_SETUP) { inclusive = true }
                    }
                },
                onBack = if (navController.previousBackStackEntry != null) ({ navController.popBackStack() }) else null
            )
        }
        composable(JarvisRoutes.MAIN_HUD) {
            MainHudScreen(
                viewModel = viewModel,
                onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } }
            )
        }
        composable(JarvisRoutes.HUD_2D) {
            Hud2DScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.HUD_3D) {
            Hud3DScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.VOICE_ASSISTANT) {
            VoiceAssistantScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.CHAT_HISTORY) {
            ChatHistoryScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.MEMORY_MANAGER) {
            MemoryManagerScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.DEVICE_CONTROL) {
            DeviceControlScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.APP_MANAGER) {
            AppManagerScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.NOTIFICATION_CENTER) {
            NotificationCenterScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.CAMERA_VISION) {
            CameraVisionScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.FILE_ASSISTANT) {
            FileAssistantScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.AUTOMATION) {
            AutomationScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.SYSTEM_MONITOR) {
            SystemMonitorScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.WEB_SEARCH) {
            WebSearchScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.AI_PROVIDER_SETTINGS) {
            AiProviderSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(JarvisRoutes.PERSONALIZATION) {
            PersonalizationScreen(
                viewModel = viewModel,
                onNavigate = { route -> navController.navigate(route) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(JarvisRoutes.SECURITY_SETTINGS) {
            SecuritySettingsScreen(
                viewModel = viewModel,
                onNavigatePermissions = { navController.navigate(JarvisRoutes.PERMISSION_SETUP) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(JarvisRoutes.ABOUT_JARVIS) {
            AboutJarvisScreen(onBack = { navController.popBackStack() })
        }
    }
}
