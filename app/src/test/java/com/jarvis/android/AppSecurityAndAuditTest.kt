package com.jarvis.android

import com.jarvis.android.core.FeatureAuditCatalog
import com.jarvis.android.core.model.FeatureImplementationStatus
import com.jarvis.android.ui.navigation.JarvisRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSecurityAndAuditTest {

    @Test
    fun `feature audit catalog tracks all core modules transparently`() {
        val entries = FeatureAuditCatalog.entries()
        assertTrue("Audit catalog should document >= 20 features", entries.size >= 20)
        assertTrue(entries.any { it.status == FeatureImplementationStatus.ANDROID_RESTRICTED })
        assertTrue(entries.any { it.status == FeatureImplementationStatus.REQUIRES_PERMISSION })
        assertTrue(entries.any { it.status == FeatureImplementationStatus.TESTED })
    }

    @Test
    fun `navigation defines all 21 required distinct routes`() {
        val routes = setOf(
            JarvisRoutes.SPLASH,
            JarvisRoutes.ONBOARDING,
            JarvisRoutes.PERMISSION_SETUP,
            JarvisRoutes.MAIN_HUD,
            JarvisRoutes.HUD_2D,
            JarvisRoutes.HUD_3D,
            JarvisRoutes.VOICE_ASSISTANT,
            JarvisRoutes.CHAT_HISTORY,
            JarvisRoutes.MEMORY_MANAGER,
            JarvisRoutes.DEVICE_CONTROL,
            JarvisRoutes.APP_MANAGER,
            JarvisRoutes.NOTIFICATION_CENTER,
            JarvisRoutes.CAMERA_VISION,
            JarvisRoutes.FILE_ASSISTANT,
            JarvisRoutes.AUTOMATION,
            JarvisRoutes.SYSTEM_MONITOR,
            JarvisRoutes.WEB_SEARCH,
            JarvisRoutes.AI_PROVIDER_SETTINGS,
            JarvisRoutes.PERSONALIZATION,
            JarvisRoutes.SECURITY_SETTINGS,
            JarvisRoutes.ABOUT_JARVIS
        )
        assertEquals(21, routes.size)
    }
}
