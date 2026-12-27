package com.jarvis.android.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class RiskLevel {
    /** Read-only queries (battery, time, weather, app search). Safe in TRUSTED and ASSISTED. */
    READ_ONLY,
    /** Low-risk device action (open app, toggle flashlight, open system settings page, set alarm UI). */
    LOW_RISK_ACTION,
    /** Always requires explicit user confirmation regardless of SAFE/ASSISTED/TRUSTED mode. */
    SENSITIVE_ALWAYS_CONFIRM
}

@Serializable
data class ToolParameterSpec(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = true
)

@Serializable
data class ToolSpec(
    val name: String,
    val description: String,
    val parameters: List<ToolParameterSpec>,
    val requiredPermissions: List<String> = emptyList(),
    val riskLevel: RiskLevel = RiskLevel.LOW_RISK_ACTION,
    val moduleId: JarvisModuleId = JarvisModuleId.DEVICE_CONTROL
)

@Serializable
data class ToolCallRequest(
    val toolName: String,
    val arguments: Map<String, String> = emptyMap(),
    val reason: String = ""
)

@Serializable
data class ToolExecutionResult(
    val toolName: String,
    val success: Boolean,
    val summaryVi: String,
    val data: Map<String, String> = emptyMap(),
    val requiresUserAction: Boolean = false,
    val androidRestrictedFallbackUsed: Boolean = false,
    val missingPermission: String? = null,
    val errorDetail: String? = null
)

@Serializable
enum class TaskStepStatus {
    PENDING,
    AWAITING_CONFIRMATION,
    RUNNING,
    SUCCEEDED,
    FAILED,
    SKIPPED,
    CANCELLED
}

@Serializable
data class TaskStep(
    val index: Int,
    val title: String,
    val toolCall: ToolCallRequest,
    val riskLevel: RiskLevel,
    val status: TaskStepStatus = TaskStepStatus.PENDING,
    val resultSummary: String? = null,
    val retryCount: Int = 0
)

@Serializable
data class TaskPlan(
    val id: String,
    val userQuery: String,
    val intent: IntentCategory,
    val autonomyApplied: AutonomyLevel,
    val steps: List<TaskStep>,
    val directReply: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false,
    val isCancelled: Boolean = false,
    val finalReport: String? = null
)

@Serializable
data class PersonalizationConfig(
    val assistantName: String = "JARVIS",
    val languageCode: String = "vi",
    val autoDetectLanguage: Boolean = true,
    val continuousConversation: Boolean = true,
    val greetingMessage: String = "Xin chào. Hệ thống JARVIS đã sẵn sàng phục vụ.",
    val hudMode: HudMode = HudMode.HUD_3D,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH_QUALITY,
    val autoThermalThrottle: Boolean = true,
    val hudColorTheme: HudColorTheme = HudColorTheme.CYAN_CORE,
    val glowEffectsEnabled: Boolean = true,
    val ttsSpeechRate: Float = 1.15f,
    val ttsPitch: Float = 0.92f,
    val ttsVolume: Float = 1.0f,
    val preferredVoiceName: String = "",
    val preferredEnglishVoiceName: String = "",
    val wakeWordEnabled: Boolean = false,
    val wakeWordBackgroundService: Boolean = false,
    val wakePhrase: String = "hey jarvis",
    val autonomyLevel: AutonomyLevel = AutonomyLevel.ASSISTED,
    val activeProvider: AiProviderType = AiProviderType.OFFLINE_LOCAL_RULES,
    val customBaseUrl: String = "",
    val selectedModel: String = "gemini-2.0-flash",
    val cloudDataConsent: Boolean = false,
    val memoryEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val disabledModules: Set<String> = emptySet()
)

@Serializable
data class FeatureAuditEntry(
    val moduleName: String,
    val featureName: String,
    val status: FeatureImplementationStatus,
    val requiredPermission: String? = null,
    val notes: String = ""
)
