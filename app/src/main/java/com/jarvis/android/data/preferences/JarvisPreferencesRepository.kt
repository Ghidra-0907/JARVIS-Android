package com.jarvis.android.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jarvis.android.core.model.AiProviderType
import com.jarvis.android.core.model.AutonomyLevel
import com.jarvis.android.core.model.GraphicsQuality
import com.jarvis.android.core.model.HudColorTheme
import com.jarvis.android.core.model.HudMode
import com.jarvis.android.core.model.PersonalizationConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_personalization")

@Singleton
class JarvisPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val GREETING = stringPreferencesKey("greeting_message")
        val HUD_MODE = stringPreferencesKey("hud_mode")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val AUTO_THERMAL = booleanPreferencesKey("auto_thermal_throttle")
        val HUD_COLOR = stringPreferencesKey("hud_color_theme")
        val GLOW_EFFECTS = booleanPreferencesKey("glow_effects")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_VOLUME = floatPreferencesKey("tts_volume")
        val PREFERRED_VOICE = stringPreferencesKey("preferred_voice")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_BG = booleanPreferencesKey("wake_word_bg")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val AUTONOMY_LEVEL = stringPreferencesKey("autonomy_level")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val CLOUD_CONSENT = booleanPreferencesKey("cloud_data_consent")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val DISABLED_MODULES = stringSetPreferencesKey("disabled_modules")
    }

    val configFlow: Flow<PersonalizationConfig> = context.jarvisDataStore.data.map { prefs ->
        PersonalizationConfig(
            assistantName = prefs[Keys.ASSISTANT_NAME] ?: "JARVIS",
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "vi",
            greetingMessage = prefs[Keys.GREETING] ?: "Xin chào. Hệ thống JARVIS đã sẵn sàng phục vụ.",
            hudMode = runCatching { HudMode.valueOf(prefs[Keys.HUD_MODE] ?: "") }.getOrDefault(HudMode.HUD_3D),
            graphicsQuality = runCatching { GraphicsQuality.valueOf(prefs[Keys.GRAPHICS_QUALITY] ?: "") }.getOrDefault(GraphicsQuality.HIGH_QUALITY),
            autoThermalThrottle = prefs[Keys.AUTO_THERMAL] ?: true,
            hudColorTheme = runCatching { HudColorTheme.valueOf(prefs[Keys.HUD_COLOR] ?: "") }.getOrDefault(HudColorTheme.CYAN_CORE),
            glowEffectsEnabled = prefs[Keys.GLOW_EFFECTS] ?: true,
            ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 0.92f,
            ttsVolume = prefs[Keys.TTS_VOLUME] ?: 1.0f,
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE] ?: "",
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeWordBackgroundService = prefs[Keys.WAKE_WORD_BG] ?: false,
            wakePhrase = prefs[Keys.WAKE_PHRASE] ?: "hey jarvis",
            autonomyLevel = runCatching { AutonomyLevel.valueOf(prefs[Keys.AUTONOMY_LEVEL] ?: "") }.getOrDefault(AutonomyLevel.ASSISTED),
            activeProvider = runCatching { AiProviderType.valueOf(prefs[Keys.ACTIVE_PROVIDER] ?: "") }.getOrDefault(AiProviderType.OFFLINE_LOCAL_RULES),
            customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: "",
            selectedModel = prefs[Keys.SELECTED_MODEL] ?: "gemini-2.0-flash",
            cloudDataConsent = prefs[Keys.CLOUD_CONSENT] ?: false,
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            disabledModules = prefs[Keys.DISABLED_MODULES] ?: emptySet()
        )
    }

    suspend fun update(transform: (PersonalizationConfig) -> PersonalizationConfig) {
        context.jarvisDataStore.edit { prefs ->
            val current = PersonalizationConfig(
                assistantName = prefs[Keys.ASSISTANT_NAME] ?: "JARVIS",
                languageCode = prefs[Keys.LANGUAGE_CODE] ?: "vi",
                greetingMessage = prefs[Keys.GREETING] ?: "Xin chào. Hệ thống JARVIS đã sẵn sàng phục vụ.",
                hudMode = runCatching { HudMode.valueOf(prefs[Keys.HUD_MODE] ?: "") }.getOrDefault(HudMode.HUD_3D),
                graphicsQuality = runCatching { GraphicsQuality.valueOf(prefs[Keys.GRAPHICS_QUALITY] ?: "") }.getOrDefault(GraphicsQuality.HIGH_QUALITY),
                autoThermalThrottle = prefs[Keys.AUTO_THERMAL] ?: true,
                hudColorTheme = runCatching { HudColorTheme.valueOf(prefs[Keys.HUD_COLOR] ?: "") }.getOrDefault(HudColorTheme.CYAN_CORE),
                glowEffectsEnabled = prefs[Keys.GLOW_EFFECTS] ?: true,
                ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
                ttsPitch = prefs[Keys.TTS_PITCH] ?: 0.92f,
                ttsVolume = prefs[Keys.TTS_VOLUME] ?: 1.0f,
                preferredVoiceName = prefs[Keys.PREFERRED_VOICE] ?: "",
                wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
                wakeWordBackgroundService = prefs[Keys.WAKE_WORD_BG] ?: false,
                wakePhrase = prefs[Keys.WAKE_PHRASE] ?: "hey jarvis",
                autonomyLevel = runCatching { AutonomyLevel.valueOf(prefs[Keys.AUTONOMY_LEVEL] ?: "") }.getOrDefault(AutonomyLevel.ASSISTED),
                activeProvider = runCatching { AiProviderType.valueOf(prefs[Keys.ACTIVE_PROVIDER] ?: "") }.getOrDefault(AiProviderType.OFFLINE_LOCAL_RULES),
                customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: "",
                selectedModel = prefs[Keys.SELECTED_MODEL] ?: "gemini-2.0-flash",
                cloudDataConsent = prefs[Keys.CLOUD_CONSENT] ?: false,
                memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
                onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
                disabledModules = prefs[Keys.DISABLED_MODULES] ?: emptySet()
            )
            val next = transform(current)
            prefs[Keys.ASSISTANT_NAME] = next.assistantName.ifBlank { "JARVIS" }
            prefs[Keys.LANGUAGE_CODE] = next.languageCode
            prefs[Keys.GREETING] = next.greetingMessage
            prefs[Keys.HUD_MODE] = next.hudMode.name
            prefs[Keys.GRAPHICS_QUALITY] = next.graphicsQuality.name
            prefs[Keys.AUTO_THERMAL] = next.autoThermalThrottle
            prefs[Keys.HUD_COLOR] = next.hudColorTheme.name
            prefs[Keys.GLOW_EFFECTS] = next.glowEffectsEnabled
            prefs[Keys.TTS_RATE] = next.ttsSpeechRate.coerceIn(0.5f, 2.0f)
            prefs[Keys.TTS_PITCH] = next.ttsPitch.coerceIn(0.5f, 1.5f)
            prefs[Keys.TTS_VOLUME] = next.ttsVolume.coerceIn(0.0f, 1.0f)
            prefs[Keys.PREFERRED_VOICE] = next.preferredVoiceName
            prefs[Keys.WAKE_WORD_ENABLED] = next.wakeWordEnabled
            prefs[Keys.WAKE_WORD_BG] = next.wakeWordBackgroundService
            prefs[Keys.WAKE_PHRASE] = next.wakePhrase.lowercase().trim().ifBlank { "hey jarvis" }
            prefs[Keys.AUTONOMY_LEVEL] = next.autonomyLevel.name
            prefs[Keys.ACTIVE_PROVIDER] = next.activeProvider.name
            prefs[Keys.CUSTOM_BASE_URL] = next.customBaseUrl.trim()
            prefs[Keys.SELECTED_MODEL] = next.selectedModel.trim().ifBlank { next.activeProvider.defaultModel }
            prefs[Keys.CLOUD_CONSENT] = next.cloudDataConsent
            prefs[Keys.MEMORY_ENABLED] = next.memoryEnabled
            prefs[Keys.ONBOARDING_DONE] = next.onboardingCompleted
            prefs[Keys.DISABLED_MODULES] = next.disabledModules
        }
    }
}
