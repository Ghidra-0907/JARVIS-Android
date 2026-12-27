package com.jarvis.android.ai

import com.jarvis.android.core.model.AutonomyLevel
import com.jarvis.android.core.model.IntentCategory
import com.jarvis.android.core.model.JarvisLanguage
import com.jarvis.android.core.model.JarvisState
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.core.model.RiskLevel
import com.jarvis.android.core.model.TaskPlan
import com.jarvis.android.core.model.TaskStep
import com.jarvis.android.core.model.TaskStepStatus
import com.jarvis.android.core.model.ToolCallRequest
import com.jarvis.android.core.model.ToolExecutionResult
import com.jarvis.android.data.preferences.JarvisPreferencesRepository
import com.jarvis.android.feature.intent.IntentAnalyzer
import com.jarvis.android.feature.voice.ApprovalDecision
import com.jarvis.android.feature.voice.BilingualLanguageManager
import com.jarvis.android.feature.voice.ProcessedTranscript
import com.jarvis.android.feature.voice.VoiceApprovalEvaluator
import com.jarvis.android.memory.MemoryRepository
import com.jarvis.android.monitor.SystemMonitorManager
import com.jarvis.android.security.PermissionHelper
import com.jarvis.android.tools.JarvisToolRegistry
import com.jarvis.android.voice.VoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PendingVoiceApproval(
    val approvalId: String,
    val plan: TaskPlan,
    val language: JarvisLanguage,
    val requiredOsPermission: String?,
    val spokenPrompt: String,
    val clarificationAttempts: Int = 0
)

/**
 * Unified Voice Command Router & Central Task Engine (v0.2.0):
 * 1. Receive Audio -> 2. Transcribe with Confidence -> 3. Detect Language ->
 * 4. Understand Intent -> 5. Extract Parameters -> 6. Check Permissions ->
 * 7. Request Voice-Only Approval (with strict 15s timeout = denial & mandatory OS permission verification) ->
 * 8. Execute Registered Tool -> 9. Verify Execution -> 10. Respond via Multi-Voice TTS & Continuous Follow-up.
 */
@Singleton
class TaskEngine @Inject constructor(
    private val intentAnalyzer: IntentAnalyzer,
    private val languageManager: BilingualLanguageManager,
    private val aiProviderManager: AiProviderManager,
    private val toolRegistry: JarvisToolRegistry,
    private val memoryRepository: MemoryRepository,
    private val preferencesRepository: JarvisPreferencesRepository,
    private val permissionHelper: PermissionHelper,
    private val systemMonitor: SystemMonitorManager,
    private val voiceEngine: VoiceEngine
) {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null
    private var approvalTimeoutJob: Job? = null
    private var continuousFollowUpTurns = 0

    private val _hudState = MutableStateFlow(JarvisState.IDLE)
    val hudState: StateFlow<JarvisState> = _hudState.asStateFlow()

    private val _currentPlan = MutableStateFlow<TaskPlan?>(null)
    val currentPlan: StateFlow<TaskPlan?> = _currentPlan.asStateFlow()

    private val _pendingVoiceApproval = MutableStateFlow<PendingVoiceApproval?>(null)
    val pendingVoiceApproval: StateFlow<PendingVoiceApproval?> = _pendingVoiceApproval.asStateFlow()

    private val _lastAssistantReply = MutableStateFlow("JARVIS online.")
    val lastAssistantReply: StateFlow<String> = _lastAssistantReply.asStateFlow()

    /** Emits Android runtime permission string when verbal approval succeeded but OS grant is still needed. */
    private val _osPermissionRequests = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val osPermissionRequests: SharedFlow<String> = _osPermissionRequests.asSharedFlow()

    @Volatile private var planAwaitingOsPermissionGrant: Pair<TaskPlan, JarvisLanguage>? = null

    fun syncVoiceToHudState(isListening: Boolean, isSpeaking: Boolean, isOnline: Boolean) {
        if (_hudState.value == JarvisState.THINKING || _hudState.value == JarvisState.EXECUTING) return
        if (_pendingVoiceApproval.value != null && !isListening && !isSpeaking) {
            _hudState.value = JarvisState.CONFIRMATION
            return
        }
        _hudState.value = when {
            isListening -> JarvisState.LISTENING
            isSpeaking -> JarvisState.SPEAKING
            _pendingVoiceApproval.value != null -> JarvisState.CONFIRMATION
            !isOnline -> JarvisState.OFFLINE
            else -> JarvisState.IDLE
        }
    }

    /**
     * Entry point for live Speech-to-Text transcripts from [VoiceEngine].
     * Enforces confidence thresholds and routes active Voice-Only Approvals first.
     */
    fun handleRecognizedSpeech(processed: ProcessedTranscript) {
        val text = processed.canonicalText.trim()
        if (text.isBlank()) return

        // 1. Check if we are currently waiting for a Voice-Only Approval / Denial response!
        val activeApproval = _pendingVoiceApproval.value
        if (activeApproval != null) {
            handleSpokenApprovalDecision(activeApproval, text, processed.confidence)
            return
        }

        // 2. Check emergency voice cancellation even at moderate confidence
        if (VoiceApprovalEvaluator.isStopOrCancelCommand(text)) {
            val lang = languageManager.detectAndResolve(text).responseLanguage
            stopAll(speakConfirmation = true, language = lang)
            return
        }

        // 3. Reject low-confidence transcriptions before running any command
        if (processed.isLowConfidence) {
            val lang = languageManager.detectAndResolve(text).responseLanguage
            engineScope.launch {
                val config = preferencesRepository.configFlow.first()
                val askRepeat = if (lang == JarvisLanguage.EN) {
                    "Pardon me, the audio wasn't clear enough. Could you repeat your command?"
                } else {
                    "Xin lỗi, âm thanh chưa đủ rõ để thực thi an toàn. Bạn vui lòng nhắc lại câu lệnh."
                }
                _lastAssistantReply.value = askRepeat
                voiceEngine.speak(askRepeat, config, lang) {
                    if (config.continuousConversation) {
                        voiceEngine.startListening(config.autoDetectLanguage, config.languageCode)
                    }
                }
            }
            return
        }

        submitUserCommand(text, speakReply = true, fromVoiceInput = true)
    }

    private fun handleSpokenApprovalDecision(
        pending: PendingVoiceApproval,
        transcript: String,
        confidence: Float
    ) {
        approvalTimeoutJob?.cancel()
        val decision = VoiceApprovalEvaluator.evaluate(transcript, confidence, timedOut = false)
        val en = pending.language == JarvisLanguage.EN

        engineScope.launch {
            val config = preferencesRepository.configFlow.first()
            memoryRepository.appendTurn("USER", transcript, pending.plan.intent)

            when (decision) {
                ApprovalDecision.APPROVED -> {
                    _pendingVoiceApproval.value = null
                    memoryRepository.logAudit(
                        actionType = "VOICE_APPROVAL",
                        toolName = pending.plan.steps.joinToString { it.toolCall.toolName },
                        autonomyMode = config.autonomyLevel.name,
                        status = "APPROVED_BY_VOICE",
                        details = "Approved verbally ('$transcript', conf=${"%.2f".format(confidence)})"
                    )

                    // PART 9.4: Check if mandatory Android OS runtime permission is still missing
                    val missingOsPerm = pending.requiredOsPermission?.takeIf {
                        !permissionHelper.hasRuntimePermission(it)
                    }
                    if (missingOsPerm != null) {
                        planAwaitingOsPermissionGrant = pending.plan to pending.language
                        val sysMsg = if (en) {
                            "Thank you. Android requires a one-time system permission confirmation on screen. Please tap Allow to continue."
                        } else {
                            "Cảm ơn bạn đã đồng ý. Hệ điều hành Android yêu cầu xác nhận quyền hệ thống trên màn hình, vui lòng chạm Cho phép để tiếp tục."
                        }
                        _lastAssistantReply.value = sysMsg
                        _hudState.value = JarvisState.CONFIRMATION
                        voiceEngine.speak(sysMsg, config, pending.language) {
                            _osPermissionRequests.tryEmit(missingOsPerm)
                        }
                    } else {
                        executePlanInternal(pending.plan, config, pending.language, speakReply = true, fromVoice = true)
                    }
                }

                ApprovalDecision.DENIED, ApprovalDecision.DENIED_TIMEOUT -> {
                    _pendingVoiceApproval.value = null
                    cancelPlanWithAudit(
                        pending.plan,
                        reason = if (en) "Cancelled. I will not proceed." else "Đã rõ. Tôi đã hủy thao tác này."
                    )
                    val msg = if (en) "Understood. Action cancelled." else "Đã rõ. Đã hủy thao tác."
                    deliverReply(msg, pending.plan.intent, config, pending.language, speakReply = true, autoListenAfter = false)
                }

                ApprovalDecision.LOW_CONFIDENCE_REPEAT, ApprovalDecision.UNCLEAR_CLARIFY -> {
                    if (pending.clarificationAttempts >= 1) {
                        // Second unclear attempt -> strict safety denial
                        _pendingVoiceApproval.value = null
                        val denyMsg = if (en) {
                            "Approval was unclear, so I have cancelled the action for safety."
                        } else {
                            "Phản hồi xác nhận chưa rõ ràng nên tôi đã hủy thao tác để đảm bảo an toàn."
                        }
                        cancelPlanWithAudit(pending.plan, denyMsg)
                        deliverReply(denyMsg, pending.plan.intent, config, pending.language, speakReply = true, autoListenAfter = false)
                    } else {
                        val updated = pending.copy(clarificationAttempts = pending.clarificationAttempts + 1)
                        _pendingVoiceApproval.value = updated
                        _hudState.value = JarvisState.CONFIRMATION
                        val clarifyMsg = if (en) {
                            "I didn't catch a clear confirmation. Please say Yes to allow, or No to cancel."
                        } else {
                            "Tôi chưa nghe rõ xác nhận. Vui lòng nói Đồng ý để cho phép, hoặc Từ chối để hủy."
                        }
                        _lastAssistantReply.value = clarifyMsg
                        voiceEngine.speak(clarifyMsg, config, pending.language) {
                            armApprovalListeningAndTimeout(updated, config)
                        }
                    }
                }
            }
        }
    }

    /**
     * Called by MainActivity after Android's mandatory OS runtime permission dialog returns.
     * Verifies the OS permission was ACTUALLY granted before executing!
     */
    fun onOsPermissionResult(permission: String, granted: Boolean) {
        val waiting = planAwaitingOsPermissionGrant ?: return
        planAwaitingOsPermissionGrant = null
        val (plan, lang) = waiting
        val en = lang == JarvisLanguage.EN

        engineScope.launch {
            val config = preferencesRepository.configFlow.first()
            val actuallyGranted = granted && permissionHelper.hasRuntimePermission(permission)
            if (actuallyGranted) {
                executePlanInternal(plan, config, lang, speakReply = true, fromVoice = true)
            } else {
                val msg = if (en) {
                    "System permission was not granted, so I cannot perform that action."
                } else {
                    "Quyền hệ thống Android chưa được cấp nên tôi không thể thực hiện thao tác này."
                }
                cancelPlanWithAudit(plan, msg)
                deliverReply(msg, plan.intent, config, lang, speakReply = true, autoListenAfter = false)
            }
        }
    }

    fun stopAll(speakConfirmation: Boolean = false, language: JarvisLanguage? = null) {
        activeJob?.cancel()
        activeJob = null
        approvalTimeoutJob?.cancel()
        approvalTimeoutJob = null
        _pendingVoiceApproval.value = null
        planAwaitingOsPermissionGrant = null
        continuousFollowUpTurns = 0
        voiceEngine.stopAllVoiceActivity()

        val lang = language ?: languageManager.currentLanguage()
        val en = lang == JarvisLanguage.EN
        val stopMsg = if (en) "Stopped all active tasks." else "Đã dừng toàn bộ tác vụ."

        _currentPlan.value = _currentPlan.value?.let { plan ->
            plan.copy(
                isCancelled = true,
                isCompleted = true,
                steps = plan.steps.map { step ->
                    if (step.status == TaskStepStatus.PENDING ||
                        step.status == TaskStepStatus.RUNNING ||
                        step.status == TaskStepStatus.AWAITING_CONFIRMATION
                    ) {
                        step.copy(status = TaskStepStatus.CANCELLED, resultSummary = stopMsg)
                    } else step
                },
                finalReport = stopMsg
            )
        }
        _lastAssistantReply.value = stopMsg
        _hudState.value = JarvisState.IDLE

        engineScope.launch {
            memoryRepository.logAudit("EMERGENCY_STOP", "STOP_ALL", "ALL", "CANCELLED", stopMsg)
            if (speakConfirmation) {
                val config = preferencesRepository.configFlow.first()
                voiceEngine.speak(stopMsg, config, lang)
            }
        }
    }

    fun cancelCurrentPlan() {
        approvalTimeoutJob?.cancel()
        _pendingVoiceApproval.value = null
        val current = _currentPlan.value ?: return
        activeJob?.cancel()
        _currentPlan.value = current.copy(
            isCancelled = true,
            isCompleted = true,
            steps = current.steps.map {
                if (it.status == TaskStepStatus.AWAITING_CONFIRMATION || it.status == TaskStepStatus.PENDING) {
                    it.copy(status = TaskStepStatus.CANCELLED)
                } else it
            },
            finalReport = "Cancelled."
        )
        _hudState.value = JarvisState.IDLE
    }

    fun submitUserCommand(
        rawInput: String,
        speakReply: Boolean = true,
        fromVoiceInput: Boolean = false
    ) {
        val query = rawInput.trim()
        if (query.isBlank()) return
        if (!fromVoiceInput) {
            continuousFollowUpTurns = 0
        }

        // Allow typed approval/denial in fallback text mode too
        _pendingVoiceApproval.value?.let { pending ->
            handleSpokenApprovalDecision(pending, query, confidence = 0.95f)
            return
        }

        activeJob?.cancel()
        activeJob = engineScope.launch {
            val config = preferencesRepository.configFlow.first()
            val telemetry = systemMonitor.refresh()

            val fallbackLang = if (config.languageCode == "en") JarvisLanguage.EN else JarvisLanguage.VI
            val langDetection = if (config.autoDetectLanguage) {
                languageManager.detectAndResolve(query, fallbackLang)
            } else {
                languageManager.seedDefaultLanguage(config.languageCode)
                com.jarvis.android.feature.voice.LanguageDetectionResult(fallbackLang, false, 0, 0)
            }
            val lang = langDetection.responseLanguage
            val en = lang == JarvisLanguage.EN

            // Persist explicit language preference switch if requested
            langDetection.explicitLanguageChange?.let { newLang ->
                preferencesRepository.update { it.copy(languageCode = newLang.code) }
            }

            _hudState.value = JarvisState.THINKING

            try {
                val shortContext = memoryRepository.shortTerm.value
                val analyzed = intentAnalyzer.analyze(
                    rawQuery = query,
                    assistantName = config.assistantName,
                    lastActiveAppQuery = shortContext.lastOpenedAppQuery,
                    lastIntent = shortContext.lastIntent,
                    hasPreviousSearchResults = toolRegistry.lastSearchResults.value.isNotEmpty(),
                    fallbackLanguage = lang
                )

                if (analyzed.isStopCommand) {
                    stopAll(speakConfirmation = speakReply, language = lang)
                    return@launch
                }

                memoryRepository.appendTurn("USER", query, analyzed.category)

                val clarification = analyzed.clarificationFor(lang)
                if (analyzed.needsClarification && clarification != null) {
                    deliverReply(
                        reply = clarification,
                        intent = analyzed.category,
                        config = config,
                        language = lang,
                        speakReply = speakReply,
                        autoListenAfter = fromVoiceInput && config.continuousConversation
                    )
                    _hudState.value = if (telemetry.isOnline) JarvisState.IDLE else JarvisState.OFFLINE
                    return@launch
                }

                var plannedCalls: List<ToolCallRequest> = analyzed.suggestedTools
                var conversationalReply: String? = null

                if (plannedCalls.isEmpty()) {
                    val memories = memoryRepository.getAllMemoriesOnce().map { "${it.memoryKey}: ${it.memoryValue}" }
                    val aiResult = aiProviderManager.generateAssistantPlan(
                        userMessage = query,
                        config = config,
                        registeredTools = toolRegistry.registeredSpecs,
                        recentConversation = shortContext.recentTurns,
                        permittedMemories = memories,
                        responseLanguage = lang
                    )
                    aiResult.fold(
                        onSuccess = { structured ->
                            conversationalReply = structured.reply
                            plannedCalls = structured.toolCalls
                        },
                        onFailure = { err ->
                            conversationalReply = err.message
                        }
                    )
                }

                if (plannedCalls.isEmpty()) {
                    val replyText = conversationalReply
                        ?: if (en) "At your service." else "Tôi đã ghi nhận yêu cầu."
                    deliverReply(
                        reply = replyText,
                        intent = analyzed.category,
                        config = config,
                        language = lang,
                        speakReply = speakReply,
                        autoListenAfter = fromVoiceInput && config.continuousConversation
                    )
                    _hudState.value = if (telemetry.isOnline) JarvisState.IDLE else JarvisState.OFFLINE
                    return@launch
                }

                val steps = plannedCalls.mapIndexed { idx, call ->
                    val spec = toolRegistry.findSpec(call.toolName)
                    val risk = spec?.riskLevel ?: RiskLevel.SENSITIVE_ALWAYS_CONFIRM
                    TaskStep(
                        index = idx + 1,
                        title = call.reason.ifBlank { spec?.description ?: call.toolName },
                        toolCall = call,
                        riskLevel = risk
                    )
                }

                val plan = TaskPlan(
                    id = "task_${UUID.randomUUID().toString().take(8)}",
                    userQuery = query,
                    intent = analyzed.category,
                    autonomyApplied = config.autonomyLevel,
                    steps = steps,
                    directReply = conversationalReply
                )

                // Voice 2D/3D switching & read-only queries execute immediately even in SAFE mode
                val allReadOnly = steps.all { it.riskLevel == RiskLevel.READ_ONLY }

                if (config.autonomyLevel == AutonomyLevel.SAFE && !allReadOnly) {
                    val safeReport = if (en) {
                        "Safe Mode is active, so I will not execute device actions automatically. Proposed steps: " +
                            steps.joinToString("; ") { "${it.index}. ${it.title}" }
                    } else {
                        "Chế độ SAFE MODE đang bật nên tôi chỉ đề xuất kế hoạch mà không tự thực thi: " +
                            steps.joinToString("; ") { "${it.index}. ${it.title}" }
                    }
                    _currentPlan.value = plan.copy(
                        isCompleted = true,
                        steps = steps.map { it.copy(status = TaskStepStatus.SKIPPED) },
                        finalReport = safeReport
                    )
                    deliverReply(safeReport, analyzed.category, config, lang, speakReply, autoListenAfter = false)
                    _hudState.value = JarvisState.IDLE
                    return@launch
                }

                val hasSensitiveStep = steps.any { it.riskLevel == RiskLevel.SENSITIVE_ALWAYS_CONFIRM }
                val hasActionStep = steps.any { it.riskLevel != RiskLevel.READ_ONLY }
                val requiresApproval = hasSensitiveStep ||
                    (config.autonomyLevel == AutonomyLevel.ASSISTED && hasActionStep)

                if (requiresApproval) {
                    requestVoiceOnlyApproval(plan, config, lang, speakReply)
                    return@launch
                }

                _currentPlan.value = plan
                executePlanInternal(plan, config, lang, speakReply, fromVoice = fromVoiceInput)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _hudState.value = JarvisState.ERROR
                val errMsg = if (en) {
                    "An error occurred while processing your request: ${e.localizedMessage ?: "unknown error"}"
                } else {
                    "Gặp sự cố khi xử lý yêu cầu: ${e.localizedMessage ?: "Lỗi không xác định"}"
                }
                _lastAssistantReply.value = errMsg
                memoryRepository.logAudit("TASK_ENGINE_ERROR", "engine", config.autonomyLevel.name, "ERROR", errMsg)
            }
        }
    }

    /**
     * Initiates PART 9 Voice-Only Approval & Denial flow:
     * 1. Switches visual core to CONFIRMATION state.
     * 2. Announces intended action & required permission via TTS.
     * 3. Automatically opens microphone & starts strict 15-second timeout (timeout = denial).
     */
    private fun requestVoiceOnlyApproval(
        plan: TaskPlan,
        config: PersonalizationConfig,
        language: JarvisLanguage,
        speakPrompt: Boolean
    ) {
        val en = language == JarvisLanguage.EN
        val waitingSteps = plan.steps.map { it.copy(status = TaskStepStatus.AWAITING_CONFIRMATION) }
        val primaryTool = plan.steps.firstOrNull()?.toolCall?.toolName.orEmpty()
        val requiredOsPerm = plan.steps
            .flatMap { toolRegistry.findSpec(it.toolCall.toolName)?.requiredPermissions.orEmpty() }
            .firstOrNull()

        val spokenPrompt = when (primaryTool) {
            "open_camera_vision", "open_system_camera" ->
                if (en) "May I access your camera?"
                else "Tôi cần quyền truy cập camera của bạn. Bạn có đồng ý không?"

            "dial_contact" -> {
                val target = plan.steps.first().toolCall.arguments["query"].orEmpty()
                if (en) "Shall I open the phone dialer for $target? Please say Yes or No."
                else "Tôi sẽ mở giao diện gọi điện cho $target. Bạn có đồng ý không?"
            }

            "compose_sms" -> {
                val target = plan.steps.first().toolCall.arguments["recipient"].orEmpty()
                if (en) "May I open the message composer for $target? Please say Yes or No."
                else "Tôi sẽ mở trình soạn tin nhắn tới $target. Bạn có đồng ý không?"
            }

            "delete_note" -> {
                val file = plan.steps.first().toolCall.arguments["fileName"].orEmpty()
                if (en) "Confirm deleting note $file? Say Yes or No."
                else "Bạn có đồng ý xóa tệp ghi chú $file không?"
            }

            else -> {
                val summary = plan.steps.joinToString(", ") { it.title }
                if (en) "I am ready to perform: $summary. Do you approve?"
                else "Tôi chuẩn bị thực hiện: $summary. Bạn có đồng ý không?"
            }
        }

        val pending = PendingVoiceApproval(
            approvalId = "appr_${UUID.randomUUID().toString().take(8)}",
            plan = plan.copy(steps = waitingSteps, finalReport = spokenPrompt),
            language = language,
            requiredOsPermission = requiredOsPerm,
            spokenPrompt = spokenPrompt
        )

        _currentPlan.value = pending.plan
        _pendingVoiceApproval.value = pending
        _lastAssistantReply.value = spokenPrompt
        _hudState.value = JarvisState.CONFIRMATION

        if (speakPrompt && permissionHelper.hasMicPermission()) {
            voiceEngine.speak(spokenPrompt, config, language) {
                armApprovalListeningAndTimeout(pending, config)
            }
        } else {
            // Even if mic is unavailable, enforce strict timeout = denial (silence never means approval!)
            armApprovalTimeoutOnly(pending, config)
        }
    }

    private fun armApprovalListeningAndTimeout(
        pending: PendingVoiceApproval,
        config: PersonalizationConfig
    ) {
        if (_pendingVoiceApproval.value?.approvalId != pending.approvalId) return
        _hudState.value = JarvisState.CONFIRMATION
        armApprovalTimeoutOnly(pending, config)
        voiceEngine.startListening(
            autoDetect = config.autoDetectLanguage,
            preferredLanguageCode = pending.language.code,
            onNoSpeechOrError = {
                // Silence or recognizer timeout -> immediate denial per PART 9.3
                if (_pendingVoiceApproval.value?.approvalId == pending.approvalId) {
                    handleTimeoutDenial(pending, config)
                }
            }
        )
    }

    private fun armApprovalTimeoutOnly(
        pending: PendingVoiceApproval,
        config: PersonalizationConfig
    ) {
        approvalTimeoutJob?.cancel()
        approvalTimeoutJob = engineScope.launch {
            delay(APPROVAL_TIMEOUT_MS)
            if (_pendingVoiceApproval.value?.approvalId == pending.approvalId) {
                voiceEngine.stopListening()
                handleTimeoutDenial(pending, config)
            }
        }
    }

    private fun handleTimeoutDenial(
        pending: PendingVoiceApproval,
        config: PersonalizationConfig
    ) {
        approvalTimeoutJob?.cancel()
        _pendingVoiceApproval.value = null
        val en = pending.language == JarvisLanguage.EN
        val msg = if (en) "Approval timed out. Action cancelled." else "Hết thời gian chờ xác nhận. Đã hủy thao tác."
        engineScope.launch {
            cancelPlanWithAudit(pending.plan, msg)
            deliverReply(msg, pending.plan.intent, config, pending.language, speakReply = true, autoListenAfter = false)
        }
    }

    private suspend fun cancelPlanWithAudit(plan: TaskPlan, reason: String) {
        _currentPlan.value = plan.copy(
            isCancelled = true,
            isCompleted = true,
            steps = plan.steps.map { it.copy(status = TaskStepStatus.CANCELLED, resultSummary = reason) },
            finalReport = reason
        )
        _hudState.value = JarvisState.IDLE
        memoryRepository.logAudit(
            actionType = "VOICE_APPROVAL_DENIED",
            toolName = plan.steps.joinToString { it.toolCall.toolName },
            autonomyMode = plan.autonomyApplied.name,
            status = "DENIED",
            details = reason
        )
    }

    fun confirmAndExecutePendingPlan(speakReply: Boolean = true) {
        val pendingApproval = _pendingVoiceApproval.value
        val pendingPlan = pendingApproval?.plan ?: _currentPlan.value ?: return
        if (pendingPlan.isCompleted || pendingPlan.isCancelled) return
        val lang = pendingApproval?.language ?: languageManager.currentLanguage()
        approvalTimeoutJob?.cancel()
        _pendingVoiceApproval.value = null

        activeJob?.cancel()
        activeJob = engineScope.launch {
            val config = preferencesRepository.configFlow.first()
            executePlanInternal(pendingPlan, config, lang, speakReply, fromVoice = false)
        }
    }

    fun runDirectToolRequests(
        titleQuery: String,
        intentCategory: IntentCategory,
        requests: List<ToolCallRequest>,
        speakReply: Boolean = true
    ) {
        activeJob?.cancel()
        activeJob = engineScope.launch {
            val config = preferencesRepository.configFlow.first()
            val lang = languageManager.currentLanguage()
            val steps = requests.mapIndexed { index, req ->
                val spec = toolRegistry.findSpec(req.toolName)
                TaskStep(
                    index = index + 1,
                    title = req.reason.ifBlank { spec?.description ?: req.toolName },
                    toolCall = req,
                    riskLevel = spec?.riskLevel ?: RiskLevel.LOW_RISK_ACTION
                )
            }
            val plan = TaskPlan(
                id = "auto_${UUID.randomUUID().toString().take(8)}",
                userQuery = titleQuery,
                intent = intentCategory,
                autonomyApplied = config.autonomyLevel,
                steps = steps
            )
            if (config.autonomyLevel == AutonomyLevel.SAFE) {
                val msg = if (lang == JarvisLanguage.EN) "Safe Mode active: previewed '$titleQuery' without executing."
                else "[SAFE MODE] Chỉ hiển thị kịch bản '$titleQuery' mà không tự thực hiện."
                _currentPlan.value = plan.copy(isCompleted = true, finalReport = msg)
                deliverReply(msg, intentCategory, config, lang, speakReply, autoListenAfter = false)
                return@launch
            }
            val hasSensitive = steps.any { it.riskLevel == RiskLevel.SENSITIVE_ALWAYS_CONFIRM }
            if (hasSensitive || config.autonomyLevel == AutonomyLevel.ASSISTED) {
                requestVoiceOnlyApproval(plan, config, lang, speakReply)
                return@launch
            }
            _currentPlan.value = plan
            executePlanInternal(plan, config, lang, speakReply, fromVoice = false)
        }
    }

    private suspend fun executePlanInternal(
        initialPlan: TaskPlan,
        config: PersonalizationConfig,
        language: JarvisLanguage,
        speakReply: Boolean,
        fromVoice: Boolean
    ) {
        val isSilentUiSwitch = initialPlan.steps.size == 1 && initialPlan.steps.first().toolCall.toolName == "switch_hud_mode"
        if (!isSilentUiSwitch) {
            _hudState.value = JarvisState.EXECUTING
        }

        val mutableSteps = initialPlan.steps.toMutableList()
        val outcomeLines = mutableListOf<String>()
        var launchedExternalActivity = false

        for (i in mutableSteps.indices) {
            val step = mutableSteps[i]
            mutableSteps[i] = step.copy(status = TaskStepStatus.RUNNING)
            _currentPlan.value = initialPlan.copy(steps = mutableSteps.toList())

            val (result, retriesUsed) = executeStepWithRecovery(step.toolCall, config, language)
            val newStatus = if (result.success) TaskStepStatus.SUCCEEDED else TaskStepStatus.FAILED

            if (result.success && step.toolCall.toolName in EXTERNAL_LAUNCH_TOOLS) {
                launchedExternalActivity = true
            }

            mutableSteps[i] = step.copy(
                status = newStatus,
                resultSummary = result.summaryVi,
                retryCount = retriesUsed
            )
            _currentPlan.value = initialPlan.copy(steps = mutableSteps.toList())
            outcomeLines.add(result.summaryVi)

            memoryRepository.logAudit(
                actionType = "TOOL_EXECUTION",
                toolName = step.toolCall.toolName,
                autonomyMode = config.autonomyLevel.name,
                status = if (result.success) "SUCCESS" else "FAILED",
                details = result.summaryVi
            )
        }

        val anyFailed = mutableSteps.any { it.status == TaskStepStatus.FAILED }
        val finalReport = outcomeLines.joinToString(" ")
        _currentPlan.value = initialPlan.copy(
            steps = mutableSteps.toList(),
            isCompleted = true,
            finalReport = finalReport
        )

        _hudState.value = if (anyFailed && mutableSteps.all { it.status == TaskStepStatus.FAILED }) {
            JarvisState.ERROR
        } else {
            JarvisState.IDLE
        }

        val shouldContinueConversation = fromVoice &&
            config.continuousConversation &&
            !launchedExternalActivity &&
            !anyFailed &&
            initialPlan.intent in setOf(IntentCategory.CHAT, IntentCategory.SEARCH, IntentCategory.SYSTEM_INFORMATION)

        deliverReply(finalReport, initialPlan.intent, config, language, speakReply, autoListenAfter = shouldContinueConversation)
    }

    private suspend fun executeStepWithRecovery(
        call: ToolCallRequest,
        config: PersonalizationConfig,
        language: JarvisLanguage
    ): Pair<ToolExecutionResult, Int> {
        var attempts = 0
        val en = language == JarvisLanguage.EN
        val firstAttempt = runCatching {
            withTimeout(STEP_TIMEOUT_MS) {
                toolRegistry.execute(call, config, language)
            }
        }.getOrElse { err ->
            ToolExecutionResult(
                toolName = call.toolName,
                success = false,
                summaryVi = if (en) "Timed out or failed running '${call.toolName}'."
                else "Quá thời gian hoặc lỗi khi chạy '${call.toolName}'.",
                errorDetail = err.localizedMessage
            )
        }

        if (firstAttempt.success || firstAttempt.missingPermission != null || firstAttempt.androidRestrictedFallbackUsed) {
            return firstAttempt to attempts
        }

        if (call.toolName == "open_app") {
            val missingApp = firstAttempt.data["missingAppQuery"].orEmpty()
            if (missingApp.equals("youtube", ignoreCase = true)) {
                attempts = 1
                val fallback = toolRegistry.execute(
                    ToolCallRequest("search_youtube", mapOf("query" to "AI"), "Open YouTube in browser"),
                    config,
                    language
                )
                val msg = if (en) "YouTube app is not installed; opening YouTube in the browser instead."
                else "Ứng dụng YouTube chưa cài đặt; đang mở YouTube trên trình duyệt thay thế."
                return fallback.copy(summaryVi = msg) to attempts
            }
            return firstAttempt to attempts
        }

        if (call.toolName == "get_weather" || call.toolName == "search_web") {
            attempts = 1
            val retryResult = runCatching {
                withTimeout(STEP_TIMEOUT_MS) {
                    toolRegistry.execute(call, config, language)
                }
            }.getOrDefault(firstAttempt)
            return retryResult to attempts
        }

        return firstAttempt to attempts
    }

    private suspend fun deliverReply(
        reply: String,
        intent: IntentCategory,
        config: PersonalizationConfig,
        language: JarvisLanguage,
        speakReply: Boolean,
        autoListenAfter: Boolean
    ) {
        _lastAssistantReply.value = reply
        memoryRepository.appendTurn("ASSISTANT", reply, intent)
        if (speakReply) {
            voiceEngine.speak(reply, config, language) {
                if (autoListenAfter && continuousFollowUpTurns < MAX_CONTINUOUS_TURNS) {
                    continuousFollowUpTurns++
                    voiceEngine.startListening(config.autoDetectLanguage, language.code)
                } else {
                    continuousFollowUpTurns = 0
                }
            }
        }
    }

    companion object {
        private const val STEP_TIMEOUT_MS = 25_000L
        private const val APPROVAL_TIMEOUT_MS = 15_000L
        private const val MAX_CONTINUOUS_TURNS = 3

        private val EXTERNAL_LAUNCH_TOOLS = setOf(
            "open_app", "open_system_settings", "open_system_camera",
            "create_alarm", "create_timer", "dial_contact", "compose_sms",
            "search_youtube", "open_search_result"
        )
    }
}
