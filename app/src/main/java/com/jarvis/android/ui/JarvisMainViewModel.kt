package com.jarvis.android.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.android.ai.AiProviderManager
import com.jarvis.android.ai.TaskEngine
import com.jarvis.android.automation.AutomationManager
import com.jarvis.android.camera.CameraVisionAnalyzer
import com.jarvis.android.camera.LocalVisionResult
import com.jarvis.android.core.model.AiProviderType
import com.jarvis.android.core.model.AutonomyLevel
import com.jarvis.android.core.model.GraphicsQuality
import com.jarvis.android.core.model.HudColorTheme
import com.jarvis.android.core.model.HudMode
import com.jarvis.android.core.model.IntentCategory
import com.jarvis.android.core.model.JarvisModuleId
import com.jarvis.android.core.model.JarvisState
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.core.model.TaskPlan
import com.jarvis.android.core.model.ToolCallRequest
import com.jarvis.android.data.preferences.JarvisPreferencesRepository
import com.jarvis.android.device.DeviceController
import com.jarvis.android.device.InstalledAppInfo
import com.jarvis.android.device.InstalledAppsManager
import com.jarvis.android.device.JarvisAccessibilityService
import com.jarvis.android.feature.automation.AutomationCondition
import com.jarvis.android.feature.automation.AutomationScenarioSpec
import com.jarvis.android.feature.automation.AutomationStepSpec
import com.jarvis.android.feature.automation.BuiltInScenarios
import com.jarvis.android.files.DocumentReadResult
import com.jarvis.android.files.FileAssistantManager
import com.jarvis.android.files.JarvisNoteFile
import com.jarvis.android.files.MediaFileEntry
import com.jarvis.android.memory.MemoryRepository
import com.jarvis.android.memory.db.ActivityAuditLogEntity
import com.jarvis.android.memory.db.ChatMessageEntity
import com.jarvis.android.memory.db.ConversationEntity
import com.jarvis.android.memory.db.MemoryEntryEntity
import com.jarvis.android.monitor.SystemMonitorManager
import com.jarvis.android.monitor.SystemTelemetrySnapshot
import com.jarvis.android.notifications.CapturedNotification
import com.jarvis.android.notifications.JarvisNotificationListenerService
import com.jarvis.android.security.KeystoreVault
import com.jarvis.android.security.PermissionHelper
import com.jarvis.android.security.PermissionItemStatus
import com.jarvis.android.tools.JarvisToolRegistry
import com.jarvis.android.voice.JarvisWakeWordService
import com.jarvis.android.voice.VoiceEngine
import com.jarvis.android.voice.VoiceOption
import com.jarvis.android.web.WeatherReport
import com.jarvis.android.web.WebAndWeatherService
import com.jarvis.android.web.WebSearchResultItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class JarvisMainViewModel @Inject constructor(
    private val preferencesRepository: JarvisPreferencesRepository,
    private val taskEngine: TaskEngine,
    private val voiceEngine: VoiceEngine,
    private val aiProviderManager: AiProviderManager,
    private val keystoreVault: KeystoreVault,
    private val permissionHelper: PermissionHelper,
    private val systemMonitor: SystemMonitorManager,
    private val appsManager: InstalledAppsManager,
    private val deviceController: DeviceController,
    private val memoryRepository: MemoryRepository,
    private val cameraVisionAnalyzer: CameraVisionAnalyzer,
    private val fileAssistantManager: FileAssistantManager,
    private val automationManager: AutomationManager,
    private val webAndWeatherService: WebAndWeatherService,
    private val toolRegistry: JarvisToolRegistry
) : ViewModel() {

    val config: StateFlow<PersonalizationConfig> = preferencesRepository.configFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PersonalizationConfig())

    val hudState: StateFlow<JarvisState> = taskEngine.hudState
    val currentPlan: StateFlow<TaskPlan?> = taskEngine.currentPlan
    val pendingVoiceApproval = taskEngine.pendingVoiceApproval
    val osPermissionRequests = taskEngine.osPermissionRequests
    val lastAssistantReply: StateFlow<String> = taskEngine.lastAssistantReply

    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val voiceAmplitude: StateFlow<Float> = voiceEngine.voiceAmplitude
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val voiceError: StateFlow<String?> = voiceEngine.lastError
    val availableVoices: StateFlow<List<VoiceOption>> = voiceEngine.availableVoices
    val verifiedVoiceStatus = voiceEngine.verifiedVoiceStatus
    val wakeServiceRunning: StateFlow<Boolean> = JarvisWakeWordService.isRunning

    val telemetry: StateFlow<SystemTelemetrySnapshot> = systemMonitor.telemetry
    val flashlightEnabled: StateFlow<Boolean> = deviceController.flashlightEnabled

    val conversations: StateFlow<List<ConversationEntity>> = memoryRepository.conversationsFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val activeMessages: StateFlow<List<ChatMessageEntity>> = memoryRepository.shortTerm
        .flatMapLatest { ctx -> memoryRepository.observeMessages(ctx.activeConversationId) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val memories: StateFlow<List<MemoryEntryEntity>> = memoryRepository.memoriesFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val auditLogs: StateFlow<List<ActivityAuditLogEntity>> = memoryRepository.auditLogsFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val notifications: StateFlow<List<CapturedNotification>> = JarvisNotificationListenerService.notifications
    val notificationServiceConnected: StateFlow<Boolean> = JarvisNotificationListenerService.isConnected
    val notificationModuleEnabled: StateFlow<Boolean> = JarvisNotificationListenerService.moduleEnabled

    val accessibilityConnected: StateFlow<Boolean> = JarvisAccessibilityService.isServiceConnected
    val accessibilitySwitchEnabled: StateFlow<Boolean> = JarvisAccessibilityService.userSwitchEnabled

    val scenarios: StateFlow<List<AutomationScenarioSpec>> = automationManager.allScenariosFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, BuiltInScenarios.defaults())

    val navigationEvents = toolRegistry.uiNavigationEvents

    // UI Screen States
    private val _permissions = MutableStateFlow<List<PermissionItemStatus>>(emptyList())
    val permissions: StateFlow<List<PermissionItemStatus>> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _appsLoading = MutableStateFlow(false)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    // Camera Vision state
    private val _visionBitmap = MutableStateFlow<Bitmap?>(null)
    val visionBitmap: StateFlow<Bitmap?> = _visionBitmap.asStateFlow()

    private val _localVisionResult = MutableStateFlow<LocalVisionResult?>(null)
    val localVisionResult: StateFlow<LocalVisionResult?> = _localVisionResult.asStateFlow()

    private val _aiVisionAnswer = MutableStateFlow<String?>(null)
    val aiVisionAnswer: StateFlow<String?> = _aiVisionAnswer.asStateFlow()

    private val _visionBusy = MutableStateFlow(false)
    val visionBusy: StateFlow<Boolean> = _visionBusy.asStateFlow()

    // File Assistant state
    private val _workspaceNotes = MutableStateFlow<List<JarvisNoteFile>>(emptyList())
    val workspaceNotes: StateFlow<List<JarvisNoteFile>> = _workspaceNotes.asStateFlow()

    private val _deviceFiles = MutableStateFlow<List<MediaFileEntry>>(emptyList())
    val deviceFiles: StateFlow<List<MediaFileEntry>> = _deviceFiles.asStateFlow()

    private val _openedDocument = MutableStateFlow<DocumentReadResult?>(null)
    val openedDocument: StateFlow<DocumentReadResult?> = _openedDocument.asStateFlow()

    private val _documentSummary = MutableStateFlow<String?>(null)
    val documentSummary: StateFlow<String?> = _documentSummary.asStateFlow()

    private val _fileBusy = MutableStateFlow(false)
    val fileBusy: StateFlow<Boolean> = _fileBusy.asStateFlow()

    // Web Search & Weather state
    private val _webResults = MutableStateFlow<List<WebSearchResultItem>>(emptyList())
    val webResults: StateFlow<List<WebSearchResultItem>> = _webResults.asStateFlow()

    private val _webPageSummary = MutableStateFlow<String?>(null)
    val webPageSummary: StateFlow<String?> = _webPageSummary.asStateFlow()

    private val _weatherReport = MutableStateFlow<WeatherReport?>(null)
    val weatherReport: StateFlow<WeatherReport?> = _weatherReport.asStateFlow()

    private val _webBusy = MutableStateFlow(false)
    val webBusy: StateFlow<Boolean> = _webBusy.asStateFlow()

    private val _webError = MutableStateFlow<String?>(null)
    val webError: StateFlow<String?> = _webError.asStateFlow()

    // AI Provider test state
    private val _aiTestFeedback = MutableStateFlow<String?>(null)
    val aiTestFeedback: StateFlow<String?> = _aiTestFeedback.asStateFlow()

    private val _aiTestLoading = MutableStateFlow(false)
    val aiTestLoading: StateFlow<Boolean> = _aiTestLoading.asStateFlow()

    // Chat search results
    private val _chatSearchResults = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    val chatSearchResults: StateFlow<List<ChatMessageEntity>> = _chatSearchResults.asStateFlow()

    init {
        refreshPermissions()
        refreshWorkspaceNotes()

        // Periodic lightweight telemetry refresh (every 4s while ViewModel active)
        viewModelScope.launch {
            while (isActive) {
                val snap = systemMonitor.refresh()
                taskEngine.syncVoiceToHudState(
                    isListening = isListening.value,
                    isSpeaking = isSpeaking.value,
                    isOnline = snap.isOnline
                )
                delay(4000L)
            }
        }

        // Sync voice state transitions immediately
        viewModelScope.launch {
            combine(isListening, isSpeaking, telemetry) { listening, speaking, snap ->
                Triple(listening, speaking, snap.isOnline)
            }.collect { (listening, speaking, online) ->
                taskEngine.syncVoiceToHudState(listening, speaking, online)
            }
        }

        // Route all recognized speech (with confidence scores) through Unified Voice Command Router
        viewModelScope.launch {
            voiceEngine.recognitionEvents.collect { processed ->
                taskEngine.handleRecognizedSpeech(processed)
            }
        }

        // Listen for background Wake Word triggers
        viewModelScope.launch {
            JarvisWakeWordService.wakeEvents.collect { transcript ->
                val stripped = transcript.replace(Regex("(?i)hey jarvis|jarvis"), "").trim()
                if (stripped.length > 2) {
                    taskEngine.submitUserCommand(stripped, speakReply = true, fromVoiceInput = true)
                } else {
                    val cfg = config.value
                    val prompt = if (cfg.languageCode == "en") "At your service." else "Tôi đang nghe."
                    voiceEngine.speak(prompt, cfg) {
                        voiceEngine.startListening(cfg.autoDetectLanguage, cfg.languageCode)
                    }
                }
            }
        }
    }

    fun consumeApprovedCameraSession(): Boolean = toolRegistry.consumeApprovedCameraSession()

    fun onOsPermissionResult(permission: String, granted: Boolean) {
        refreshPermissions()
        taskEngine.onOsPermissionResult(permission, granted)
    }

    fun onHostLifecycleStop() {
        // Xiaomi 15 battery & privacy protection: release foreground SpeechRecognizer binder when backgrounded
        if (!config.value.wakeWordBackgroundService) {
            voiceEngine.releaseMicrophoneResources()
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    // --- Onboarding & Permissions ---
    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesRepository.update { it.copy(onboardingCompleted = true) }
        }
    }

    fun refreshPermissions() {
        _permissions.value = permissionHelper.getAllPermissionStatuses()
    }

    fun openSpecialPermission(id: String) {
        val intent = permissionHelper.buildSpecialSettingsIntent(id)
        // Launched via PermissionHelper context safely
        runCatching {
            if (id == "app_details") permissionHelper.openAppDetailsSettings()
        }
    }

    fun getSpecialPermissionIntent(id: String) = permissionHelper.buildSpecialSettingsIntent(id)

    // --- Voice & Command Execution ---
    fun toggleMicListening() {
        if (isListening.value) {
            voiceEngine.stopListening()
        } else {
            val cfg = config.value
            voiceEngine.startListening(cfg.autoDetectLanguage, cfg.languageCode)
        }
    }

    fun activateAssistantGreeting() {
        val cfg = config.value
        voiceEngine.speak(cfg.greetingMessage, cfg)
    }

    fun interruptTts() {
        voiceEngine.interruptSpeaking()
    }

    fun sendCommand(text: String, speakReply: Boolean = true) {
        taskEngine.submitUserCommand(text, speakReply)
    }

    fun confirmPendingTask() {
        taskEngine.confirmAndExecutePendingPlan(speakReply = true)
    }

    fun cancelPendingTask() {
        taskEngine.cancelCurrentPlan()
    }

    fun triggerStopAll() {
        taskEngine.stopAll()
        _statusBanner.value = "STOP ALL: Đã dừng toàn bộ tác vụ, micro và giọng nói."
    }

    // --- HUD & Personalization ---
    fun setHudMode(mode: HudMode) {
        viewModelScope.launch { preferencesRepository.update { it.copy(hudMode = mode) } }
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        viewModelScope.launch { preferencesRepository.update { it.copy(graphicsQuality = quality) } }
    }

    fun setHudColorTheme(theme: HudColorTheme) {
        viewModelScope.launch { preferencesRepository.update { it.copy(hudColorTheme = theme) } }
    }

    fun updatePersonalization(transform: (PersonalizationConfig) -> PersonalizationConfig) {
        viewModelScope.launch {
            preferencesRepository.update(transform)
            val updated = config.value
            voiceEngine.syncBackgroundWakeService(
                enabled = updated.wakeWordEnabled && updated.wakeWordBackgroundService,
                wakePhrase = updated.wakePhrase
            )
        }
    }

    fun setWakeWordConfig(enabled: Boolean, backgroundService: Boolean, phrase: String) {
        viewModelScope.launch {
            preferencesRepository.update {
                it.copy(
                    wakeWordEnabled = enabled,
                    wakeWordBackgroundService = backgroundService,
                    wakePhrase = phrase.lowercase().trim().ifBlank { "hey jarvis" }
                )
            }
            voiceEngine.syncBackgroundWakeService(enabled && backgroundService, phrase)
        }
    }

    fun testVoiceOutput() {
        val cfg = config.value
        val sample = if (cfg.languageCode == "en") {
            "Hello, I am ${cfg.assistantName}. All holographic systems are online."
        } else {
            "Xin chào, tôi là ${cfg.assistantName}. Hệ thống điều khiển trung tâm đang hoạt động ổn định."
        }
        voiceEngine.speak(sample, cfg)
    }

    // --- AI Provider Settings ---
    fun getMaskedApiKey(provider: AiProviderType): String = keystoreVault.getMaskedKeyHint(provider)
    fun hasApiKey(provider: AiProviderType): Boolean = keystoreVault.hasApiKey(provider)

    fun saveProviderConfig(
        provider: AiProviderType,
        rawApiKeyInput: String,
        modelName: String,
        customUrl: String,
        cloudConsent: Boolean
    ) {
        viewModelScope.launch {
            if (rawApiKeyInput.isNotBlank()) {
                keystoreVault.saveApiKey(provider, rawApiKeyInput)
            }
            preferencesRepository.update {
                it.copy(
                    activeProvider = provider,
                    selectedModel = modelName.ifBlank { provider.defaultModel },
                    customBaseUrl = customUrl.trim(),
                    cloudDataConsent = cloudConsent
                )
            }
            _aiTestFeedback.value = "Đã lưu cấu hình ${provider.displayName} an toàn trong Android Keystore."
        }
    }

    fun deleteProviderApiKey(provider: AiProviderType) {
        keystoreVault.clearApiKey(provider)
        _aiTestFeedback.value = "Đã xóa API Key của ${provider.displayName} khỏi Android Keystore."
    }

    fun testAiConnection(provider: AiProviderType, customUrl: String, modelName: String) {
        viewModelScope.launch {
            _aiTestLoading.value = true
            _aiTestFeedback.value = "Đang kiểm tra kết nối tới ${provider.displayName}..."
            val res = aiProviderManager.testConnection(provider, customUrl, modelName)
            _aiTestFeedback.value = res.fold(
                onSuccess = { "✓ $it" },
                onFailure = { "✗ Kết nối thất bại: ${it.message}" }
            )
            _aiTestLoading.value = false
        }
    }

    // --- Device Control & App Manager ---
    fun toggleFlashlight(enable: Boolean) {
        val res = deviceController.toggleFlashlight(enable)
        _statusBanner.value = res.summaryVi
    }

    fun setMediaVolume(percent: Int) {
        val res = deviceController.setVolumePercent(percent, "music")
        _statusBanner.value = res.summaryVi
    }

    fun getCurrentVolume(): Int = deviceController.getCurrentMediaVolumePercent()

    fun openSystemSection(section: String) {
        val res = deviceController.openSystemSettings(section)
        _statusBanner.value = res.summaryVi
    }

    fun adjustBrightness(percent: Int?) {
        val res = deviceController.adjustBrightnessOrOpenSettings(percent)
        _statusBanner.value = res.summaryVi
    }

    fun toggleDnd(enable: Boolean) {
        val res = deviceController.setDoNotDisturbOrOpenSettings(enable)
        _statusBanner.value = res.summaryVi
    }

    fun createQuickAlarm(hour: Int, minute: Int, label: String) {
        val res = deviceController.createAlarm(hour, minute, label)
        _statusBanner.value = res.summaryVi
    }

    fun createQuickTimer(minutes: Int) {
        val res = deviceController.createTimer(minutes * 60, "Hẹn giờ JARVIS")
        _statusBanner.value = res.summaryVi
    }

    fun requestConfirmedCall(recipient: String) {
        taskEngine.runDirectToolRequests(
            titleQuery = "Gọi điện cho $recipient",
            intentCategory = IntentCategory.DEVICE_CONTROL,
            requests = listOf(ToolCallRequest("dial_contact", mapOf("query" to recipient), "Mở giao diện gọi tới $recipient"))
        )
    }

    fun requestConfirmedSms(recipient: String, body: String) {
        taskEngine.runDirectToolRequests(
            titleQuery = "Soạn tin nhắn tới $recipient",
            intentCategory = IntentCategory.DEVICE_CONTROL,
            requests = listOf(ToolCallRequest("compose_sms", mapOf("recipient" to recipient, "body" to body), "Soạn tin nhắn SMS tới $recipient"))
        )
    }

    fun toggleAccessibilitySwitch(enabled: Boolean) {
        JarvisAccessibilityService.setUserSwitchEnabled(enabled)
    }

    fun runAccessibilityAction(action: JarvisAccessibilityService.AllowedGlobalAction) {
        val ok = JarvisAccessibilityService.executeAction(action)
        _statusBanner.value = if (ok) "Đã thực hiện thao tác trợ năng: ${action.name}" else "Dịch vụ Trợ năng chưa bật hoặc đang tắt công tắc."
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _appsLoading.value = true
            _installedApps.value = appsManager.listLaunchableApps()
            _appsLoading.value = false
        }
    }

    fun launchInstalledApp(app: InstalledAppInfo) {
        viewModelScope.launch {
            val ok = appsManager.launchApp(app.packageName)
            _statusBanner.value = if (ok) "Đang mở ${app.appName}." else "Không thể mở ${app.appName}."
            loadInstalledApps()
        }
    }

    fun toggleFavoriteApp(app: InstalledAppInfo) {
        viewModelScope.launch {
            appsManager.toggleFavorite(app)
            loadInstalledApps()
        }
    }

    fun saveAppVoiceAlias(app: InstalledAppInfo, alias: String) {
        viewModelScope.launch {
            appsManager.saveCustomAlias(app, alias)
            _statusBanner.value = "Đã lưu lệnh tắt '$alias' cho ${app.appName}."
            loadInstalledApps()
        }
    }

    fun openAppSettings(packageName: String) = appsManager.openAppInfo(packageName)
    fun uninstallAppWithSystemDialog(packageName: String) = appsManager.requestSystemUninstallDialog(packageName)

    // --- Notification Center ---
    fun setNotificationModuleEnabled(enabled: Boolean) {
        JarvisNotificationListenerService.setModuleEnabled(enabled)
    }

    fun refreshNotifications() = JarvisNotificationListenerService.forceRefresh()

    fun dismissNotification(key: String) {
        JarvisNotificationListenerService.dismissNotification(key)
    }

    fun speakNotification(n: CapturedNotification) {
        val content = if (n.isSensitive) {
            "Thông báo từ ${n.appLabel} có chứa mã bảo mật nhạy cảm nên tôi đã ẩn nội dung."
        } else {
            "Thông báo từ ${n.appLabel}. ${n.title}. ${n.text}"
        }
        voiceEngine.speak(content, config.value)
    }

    fun summarizeAllNotifications() {
        viewModelScope.launch {
            val list = notifications.value.filter { !it.isSensitive }.take(10)
            if (list.isEmpty()) {
                _statusBanner.value = "Không có thông báo công khai nào để tóm tắt."
                return@launch
            }
            val joined = list.joinToString("\n") { "[${it.appLabel}] ${it.title}: ${it.text}" }
            val summary = aiProviderManager.summarizeContent("Thông báo mới", joined, config.value)
            _statusBanner.value = summary
            voiceEngine.speak(summary, config.value)
        }
    }

    // --- Memory & Chat History ---
    fun startNewChatSession() {
        viewModelScope.launch { memoryRepository.startNewConversation() }
    }

    fun selectChatSession(id: String) = memoryRepository.selectConversation(id)

    fun deleteChatSession(id: String) {
        viewModelScope.launch { memoryRepository.deleteConversation(id) }
    }

    fun clearAllChatHistory() {
        viewModelScope.launch {
            memoryRepository.deleteAllConversations()
            _statusBanner.value = "Đã xóa toàn bộ lịch sử trò chuyện."
        }
    }

    fun searchChatMessages(query: String) {
        viewModelScope.launch {
            _chatSearchResults.value = if (query.isBlank()) emptyList() else memoryRepository.searchHistory(query)
        }
    }

    fun addMemoryEntry(category: String, key: String, value: String) {
        viewModelScope.launch {
            val res = memoryRepository.saveLongTermMemory(category, key, value)
            _statusBanner.value = res.fold(
                onSuccess = { "Đã lưu mục ghi nhớ mới." },
                onFailure = { "Lỗi: ${it.message}" }
            )
        }
    }

    fun updateMemoryEntry(entry: MemoryEntryEntity) {
        viewModelScope.launch { memoryRepository.updateMemory(entry) }
    }

    fun deleteMemoryEntry(id: Long) {
        viewModelScope.launch { memoryRepository.deleteMemory(id) }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryRepository.clearAllMemories()
            _statusBanner.value = "Đã xóa toàn bộ bộ nhớ dài hạn."
        }
    }

    fun exportMemoriesToWorkspaceNote() {
        viewModelScope.launch {
            val rawJson = memoryRepository.exportJson()
            val file = fileAssistantManager.createOrSaveNote("jarvis_memory_export.json", rawJson)
            _statusBanner.value = "Đã xuất dữ liệu bộ nhớ ra tệp '${file.name}' trong Trợ lý Tệp tin."
            refreshWorkspaceNotes()
        }
    }

    fun importMemoriesFromJson(rawJson: String) {
        viewModelScope.launch {
            val res = memoryRepository.importJson(rawJson)
            _statusBanner.value = res.fold(
                onSuccess = { "Đã nhập thành công $it mục ghi nhớ an toàn." },
                onFailure = { "Dữ liệu JSON không hợp lệ: ${it.message}" }
            )
        }
    }

    // --- Camera Vision ---
    fun analyzeCapturedBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _visionBusy.value = true
            _visionBitmap.value = bitmap
            _aiVisionAnswer.value = null
            _localVisionResult.value = cameraVisionAnalyzer.analyzeBitmapOffline(bitmap)
            _visionBusy.value = false
        }
    }

    fun analyzeSelectedImageUri(uri: Uri) {
        viewModelScope.launch {
            _visionBusy.value = true
            _aiVisionAnswer.value = null
            val bmp = cameraVisionAnalyzer.loadBitmapFromUri(uri)
            _visionBitmap.value = bmp
            _localVisionResult.value = cameraVisionAnalyzer.analyzeUriOffline(uri)
            _visionBusy.value = false
        }
    }

    fun askAiAboutCurrentImage(question: String) {
        val bmp = _visionBitmap.value ?: return
        viewModelScope.launch {
            _visionBusy.value = true
            val b64 = cameraVisionAnalyzer.encodeBitmapToBase64Jpeg(bmp)
            val res = aiProviderManager.analyzeImageWithAi(b64, question, config.value)
            _aiVisionAnswer.value = res.fold(
                onSuccess = { it },
                onFailure = { "Không thể phân tích AI Cloud: ${it.message}" }
            )
            _visionBusy.value = false
        }
    }

    // --- File Assistant ---
    fun refreshWorkspaceNotes() {
        viewModelScope.launch {
            _workspaceNotes.value = fileAssistantManager.listWorkspaceNotes()
        }
    }

    fun saveWorkspaceNote(title: String, content: String) {
        viewModelScope.launch {
            val saved = fileAssistantManager.createOrSaveNote(title, content)
            _statusBanner.value = "Đã lưu tệp '${saved.name}'."
            refreshWorkspaceNotes()
        }
    }

    fun renameNote(oldName: String, newName: String) {
        viewModelScope.launch {
            val ok = fileAssistantManager.renameWorkspaceNote(oldName, newName)
            _statusBanner.value = if (ok) "Đã đổi tên tệp thành công." else "Không thể đổi tên tệp."
            refreshWorkspaceNotes()
        }
    }

    fun duplicateNote(name: String) {
        viewModelScope.launch {
            val copy = fileAssistantManager.copyWorkspaceNote(name)
            _statusBanner.value = if (copy != null) "Đã tạo bản sao '${copy.name}'." else "Không thể sao chép."
            refreshWorkspaceNotes()
        }
    }

    fun deleteNoteConfirmed(name: String) {
        viewModelScope.launch {
            val ok = fileAssistantManager.deleteWorkspaceNote(name)
            _statusBanner.value = if (ok) "Đã xóa '$name'." else "Không tìm thấy '$name'."
            refreshWorkspaceNotes()
        }
    }

    fun shareNoteConfirmed(name: String) {
        fileAssistantManager.shareWorkspaceNote(name)
    }

    fun readSafDocument(uri: Uri) {
        viewModelScope.launch {
            _fileBusy.value = true
            _documentSummary.value = null
            val res = fileAssistantManager.readSafDocument(uri)
            res.fold(
                onSuccess = { doc -> _openedDocument.value = doc },
                onFailure = { err -> _statusBanner.value = "Lỗi đọc tệp: ${err.message}" }
            )
            _fileBusy.value = false
        }
    }

    fun summarizeOpenedDocument() {
        val doc = _openedDocument.value ?: return
        viewModelScope.launch {
            _fileBusy.value = true
            _documentSummary.value = aiProviderManager.summarizeContent(doc.fileName, doc.extractedText, config.value)
            _fileBusy.value = false
        }
    }

    fun importSafDocument(uri: Uri) {
        viewModelScope.launch {
            val imported = fileAssistantManager.importSafDocumentToWorkspace(uri)
            _statusBanner.value = if (imported != null) "Đã sao chép '${imported.name}' vào kho JARVIS." else "Không thể sao chép tệp."
            refreshWorkspaceNotes()
        }
    }

    fun openMediaEntryExternally(entry: MediaFileEntry) {
        fileAssistantManager.openSafUriExternally(entry.contentUri, entry.mimeType)
    }

    fun searchDeviceFiles(query: String, category: String) {
        viewModelScope.launch {
            _fileBusy.value = true
            _deviceFiles.value = fileAssistantManager.searchDeviceFiles(query, category)
            _fileBusy.value = false
        }
    }

    // --- Automation ---
    fun runAutomationScenario(scenario: AutomationScenarioSpec) {
        val snap = systemMonitor.refresh()
        val (ok, blockReason) = BuiltInScenarios.checkCondition(
            scenario.condition,
            snap.batteryPercent,
            snap.isCharging,
            snap.networkTypeLabel == "Wi-Fi"
        )
        if (!ok) {
            _statusBanner.value = "Không thỏa điều kiện chạy '${scenario.name}': $blockReason"
            return
        }
        val requests = BuiltInScenarios.toToolRequests(scenario)
        taskEngine.runDirectToolRequests(
            titleQuery = scenario.name,
            intentCategory = IntentCategory.AUTOMATION,
            requests = requests,
            speakReply = true
        )
    }

    fun saveCustomAutomationScenario(
        existingId: String?,
        name: String,
        description: String,
        triggerPhrase: String,
        steps: List<AutomationStepSpec>,
        minBattery: Int?,
        scheduleHour: Int?,
        scheduleMinute: Int?
    ) {
        viewModelScope.launch {
            automationManager.saveCustomScenario(
                existingId = existingId,
                name = name,
                description = description,
                triggerPhrase = triggerPhrase,
                steps = steps,
                condition = AutomationCondition(minBatteryPercent = minBattery),
                scheduleHour = scheduleHour,
                scheduleMinute = scheduleMinute,
                enabled = true
            )
            _statusBanner.value = "Đã lưu kịch bản tự động hóa '$name'."
        }
    }

    fun deleteCustomScenario(id: String) {
        viewModelScope.launch {
            automationManager.deleteCustomScenario(id)
            _statusBanner.value = "Đã xóa kịch bản tùy chỉnh."
        }
    }

    // --- Web Search & Weather ---
    fun performWebSearch(query: String) {
        viewModelScope.launch {
            _webBusy.value = true
            _webError.value = null
            _webPageSummary.value = null
            val res = webAndWeatherService.searchWeb(query)
            res.fold(
                onSuccess = { _webResults.value = it },
                onFailure = { _webError.value = it.message }
            )
            _webBusy.value = false
        }
    }

    fun readAndSummarizeUrl(url: String) {
        viewModelScope.launch {
            _webBusy.value = true
            _webError.value = null
            val res = webAndWeatherService.readWebPage(url)
            res.fold(
                onSuccess = { page ->
                    val summary = aiProviderManager.summarizeContent(page.title, page.plainText, config.value)
                    _webPageSummary.value = "Tiêu đề: ${page.title} (${page.wordCount} từ)\n\n$summary\n\nTrích đoạn gốc:\n${page.plainText.take(1200)}"
                },
                onFailure = { _webError.value = it.message }
            )
            _webBusy.value = false
        }
    }

    fun fetchWeather(city: String) {
        viewModelScope.launch {
            _webBusy.value = true
            _webError.value = null
            val res = webAndWeatherService.getWeather(city)
            res.fold(
                onSuccess = { _weatherReport.value = it },
                onFailure = { _webError.value = it.message }
            )
            _webBusy.value = false
        }
    }

    // --- Security & Autonomy ---
    fun setAutonomyLevel(level: AutonomyLevel) {
        viewModelScope.launch {
            preferencesRepository.update { it.copy(autonomyLevel = level) }
            memoryRepository.logAudit("AUTONOMY_CHANGE", "security", level.name, "UPDATED", "Chuyển mức tự chủ sang ${level.titleVi}")
        }
    }

    fun toggleModuleEnabled(moduleId: JarvisModuleId, enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.update { cfg ->
                val updatedSet = if (enabled) cfg.disabledModules - moduleId.name else cfg.disabledModules + moduleId.name
                cfg.copy(disabledModules = updatedSet)
            }
        }
    }

    fun clearAuditLog() {
        viewModelScope.launch { memoryRepository.clearAuditLogs() }
    }

    fun wipeAllUserDataAndKeys() {
        viewModelScope.launch {
            taskEngine.stopAll()
            keystoreVault.clearAllKeys()
            memoryRepository.clearAllMemories()
            memoryRepository.deleteAllConversations()
            memoryRepository.clearAuditLogs()
            _statusBanner.value = "Đã xóa sạch API Key, Bộ nhớ, Lịch sử hội thoại và Nhật ký hoạt động."
        }
    }
}
