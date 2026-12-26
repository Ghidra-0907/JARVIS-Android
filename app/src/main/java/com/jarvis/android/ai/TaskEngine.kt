package com.jarvis.android.ai

import com.jarvis.android.core.model.AutonomyLevel
import com.jarvis.android.core.model.IntentCategory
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
import com.jarvis.android.memory.MemoryRepository
import com.jarvis.android.monitor.SystemMonitorManager
import com.jarvis.android.tools.JarvisToolRegistry
import com.jarvis.android.voice.VoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central Task Orchestration Engine implementing the 10-stage JARVIS pipeline:
 * 1. Receive Request -> 2. Analyze Intent -> 3. Decompose Steps -> 4. Check Permissions ->
 * 5. Enforce Autonomy (SAFE / ASSISTED / TRUSTED + Mandatory Sensitive Confirmation) ->
 * 6. Plan -> 7. Execute with Timeout -> 8. Verify Outcome -> 9. Bounded Error Recovery -> 10. Report.
 */
@Singleton
class TaskEngine @Inject constructor(
    private val intentAnalyzer: IntentAnalyzer,
    private val aiProviderManager: AiProviderManager,
    private val toolRegistry: JarvisToolRegistry,
    private val memoryRepository: MemoryRepository,
    private val preferencesRepository: JarvisPreferencesRepository,
    private val systemMonitor: SystemMonitorManager,
    private val voiceEngine: VoiceEngine
) {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null

    private val _hudState = MutableStateFlow(JarvisState.IDLE)
    val hudState: StateFlow<JarvisState> = _hudState.asStateFlow()

    private val _currentPlan = MutableStateFlow<TaskPlan?>(null)
    val currentPlan: StateFlow<TaskPlan?> = _currentPlan.asStateFlow()

    private val _lastAssistantReply = MutableStateFlow("Hệ thống JARVIS sẵn sàng.")
    val lastAssistantReply: StateFlow<String> = _lastAssistantReply.asStateFlow()

    fun syncVoiceToHudState(isListening: Boolean, isSpeaking: Boolean, isOnline: Boolean) {
        if (_hudState.value == JarvisState.THINKING || _hudState.value == JarvisState.EXECUTING) return
        _hudState.value = when {
            isListening -> JarvisState.LISTENING
            isSpeaking -> JarvisState.SPEAKING
            !isOnline -> JarvisState.OFFLINE
            else -> JarvisState.IDLE
        }
    }

    /**
     * Emergency STOP ALL button handler: aborts running jobs, cancels pending confirmations,
     * stops microphone & TTS immediately, and logs audit entry.
     */
    fun stopAll() {
        activeJob?.cancel()
        activeJob = null
        voiceEngine.stopAllVoiceActivity()

        val cancelled = _currentPlan.value?.let { plan ->
            plan.copy(
                isCancelled = true,
                isCompleted = true,
                steps = plan.steps.map { step ->
                    if (step.status == TaskStepStatus.PENDING ||
                        step.status == TaskStepStatus.RUNNING ||
                        step.status == TaskStepStatus.AWAITING_CONFIRMATION
                    ) {
                        step.copy(status = TaskStepStatus.CANCELLED, resultSummary = "Đã hủy bởi lệnh STOP ALL.")
                    } else step
                },
                finalReport = "Đã dừng khẩn cấp toàn bộ tác vụ (STOP ALL)."
            )
        }
        _currentPlan.value = cancelled
        _lastAssistantReply.value = "Đã dừng toàn bộ tác vụ và âm thanh theo lệnh STOP ALL."
        _hudState.value = JarvisState.IDLE

        engineScope.launch {
            memoryRepository.logAudit(
                actionType = "EMERGENCY_STOP",
                toolName = "STOP_ALL",
                autonomyMode = "ALL",
                status = "CANCELLED",
                details = "Người dùng nhấn STOP ALL hủy toàn bộ tiến trình đang chạy."
            )
        }
    }

    fun cancelCurrentPlan() {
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
            finalReport = "Đã hủy kế hoạch theo yêu cầu người dùng."
        )
        _hudState.value = JarvisState.IDLE
    }

    fun submitUserCommand(rawInput: String, speakReply: Boolean = true) {
        val query = rawInput.trim()
        if (query.isBlank()) return

        activeJob?.cancel()
        activeJob = engineScope.launch {
            val config = preferencesRepository.configFlow.first()
            val telemetry = systemMonitor.refresh()
            _hudState.value = JarvisState.THINKING

            try {
                val shortContext = memoryRepository.shortTerm.value
                val analyzed = intentAnalyzer.analyze(
                    rawQuery = query,
                    assistantName = config.assistantName,
                    lastActiveAppQuery = shortContext.lastOpenedAppQuery,
                    lastIntent = shortContext.lastIntent
                )

                memoryRepository.appendTurn("USER", query, analyzed.category)

                if (analyzed.needsClarification && analyzed.clarificationQuestionVi != null) {
                    deliverReply(analyzed.clarificationQuestionVi!!, analyzed.category, config, speakReply)
                    _hudState.value = if (telemetry.isOnline) JarvisState.IDLE else JarvisState.OFFLINE
                    return@launch
                }

                // Combine deterministic NLU tool calls with AI Provider reasoning when needed
                var plannedCalls: List<ToolCallRequest> = analyzed.suggestedTools
                var conversationalReply: String? = null

                if (plannedCalls.isEmpty()) {
                    val memories = memoryRepository.getAllMemoriesOnce().map { "${it.memoryKey}: ${it.memoryValue}" }
                    val aiResult = aiProviderManager.generateAssistantPlan(
                        userMessage = query,
                        config = config,
                        registeredTools = toolRegistry.registeredSpecs,
                        recentConversation = shortContext.recentTurns,
                        permittedMemories = memories
                    )
                    aiResult.fold(
                        onSuccess = { structured ->
                            conversationalReply = structured.reply
                            plannedCalls = structured.toolCalls
                        },
                        onFailure = { err ->
                            conversationalReply = "Lưu ý AI Provider: ${err.message}. JARVIS đang phản hồi bằng bộ xử lý cục bộ."
                        }
                    )
                }

                // Pure conversation (no tool calls)
                if (plannedCalls.isEmpty()) {
                    val replyText = conversationalReply ?: "Tôi đã ghi nhận yêu cầu."
                    deliverReply(replyText, analyzed.category, config, speakReply)
                    _hudState.value = if (telemetry.isOnline) JarvisState.IDLE else JarvisState.OFFLINE
                    return@launch
                }

                // Build TaskPlan with Autonomy checks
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

                val planId = "task_${UUID.randomUUID().toString().take(8)}"
                val plan = TaskPlan(
                    id = planId,
                    userQuery = query,
                    intent = analyzed.category,
                    autonomyApplied = config.autonomyLevel,
                    steps = steps,
                    directReply = conversationalReply
                )

                // Enforce SAFE MODE
                if (config.autonomyLevel == AutonomyLevel.SAFE) {
                    val safeReport = buildString {
                        appendLine("[SAFE MODE] Tôi đã phân tích yêu cầu và lập đề xuất ${steps.size} bước (không tự thực thi):")
                        steps.forEach { s -> appendLine("${s.index}. ${s.title} [${s.toolCall.toolName}]") }
                        append("Chuyển sang ASSISTED hoặc TRUSTED MODE nếu bạn muốn tôi thực hiện các bước này.")
                    }
                    _currentPlan.value = plan.copy(
                        isCompleted = true,
                        steps = steps.map { it.copy(status = TaskStepStatus.SKIPPED, resultSummary = "Chế độ SAFE MODE chỉ đề xuất.") },
                        finalReport = safeReport
                    )
                    deliverReply(safeReport, analyzed.category, config, speakReply)
                    _hudState.value = JarvisState.IDLE
                    return@launch
                }

                // Check if confirmation is required before running
                val hasSensitiveStep = steps.any { it.riskLevel == RiskLevel.SENSITIVE_ALWAYS_CONFIRM }
                val hasActionStep = steps.any { it.riskLevel != RiskLevel.READ_ONLY }
                val requiresUserConfirmation = hasSensitiveStep ||
                    (config.autonomyLevel == AutonomyLevel.ASSISTED && hasActionStep)

                if (requiresUserConfirmation) {
                    val waitingSteps = steps.map { it.copy(status = TaskStepStatus.AWAITING_CONFIRMATION) }
                    val promptMsg = if (hasSensitiveStep) {
                        "Tác vụ có thao tác nhạy cảm (${steps.joinToString { it.title }}). Vui lòng xác nhận để JARVIS thực hiện."
                    } else {
                        "[ASSISTED MODE] Đã chuẩn bị kế hoạch ${steps.size} bước. Nhấn Xác nhận để bắt đầu thực thi."
                    }
                    _currentPlan.value = plan.copy(steps = waitingSteps, finalReport = promptMsg)
                    deliverReply(promptMsg, analyzed.category, config, speakReply)
                    _hudState.value = JarvisState.IDLE
                    return@launch
                }

                // TRUSTED MODE (or pure READ_ONLY query in ASSISTED MODE): Execute immediately
                _currentPlan.value = plan
                executePlanInternal(plan, config, speakReply)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _hudState.value = JarvisState.ERROR
                val errMsg = "Gặp sự cố khi xử lý yêu cầu: ${e.localizedMessage ?: "Lỗi không xác định"}"
                _lastAssistantReply.value = errMsg
                memoryRepository.logAudit("TASK_ENGINE_ERROR", "engine", config.autonomyLevel.name, "ERROR", errMsg)
            }
        }
    }

    fun confirmAndExecutePendingPlan(speakReply: Boolean = true) {
        val pending = _currentPlan.value ?: return
        if (pending.isCompleted || pending.isCancelled) return

        activeJob?.cancel()
        activeJob = engineScope.launch {
            val config = preferencesRepository.configFlow.first()
            executePlanInternal(pending, config, speakReply)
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
                val msg = "[SAFE MODE] Đang ở chế độ An toàn nên kịch bản '$titleQuery' chỉ hiển thị danh sách bước mà không tự thực hiện."
                _currentPlan.value = plan.copy(isCompleted = true, finalReport = msg)
                deliverReply(msg, intentCategory, config, speakReply)
                return@launch
            }
            val hasSensitive = steps.any { it.riskLevel == RiskLevel.SENSITIVE_ALWAYS_CONFIRM }
            if (hasSensitive || config.autonomyLevel == AutonomyLevel.ASSISTED) {
                _currentPlan.value = plan.copy(
                    steps = steps.map { it.copy(status = TaskStepStatus.AWAITING_CONFIRMATION) },
                    finalReport = "Vui lòng xác nhận thực thi kịch bản '$titleQuery' (${steps.size} bước)."
                )
                deliverReply("Đã chuẩn bị kịch bản '$titleQuery'. Chờ bạn nhấn Xác nhận.", intentCategory, config, speakReply)
                return@launch
            }
            _currentPlan.value = plan
            executePlanInternal(plan, config, speakReply)
        }
    }

    private suspend fun executePlanInternal(
        initialPlan: TaskPlan,
        config: PersonalizationConfig,
        speakReply: Boolean
    ) {
        _hudState.value = JarvisState.EXECUTING
        val mutableSteps = initialPlan.steps.toMutableList()
        val outcomeLines = mutableListOf<String>()

        for (i in mutableSteps.indices) {
            val step = mutableSteps[i]
            mutableSteps[i] = step.copy(status = TaskStepStatus.RUNNING)
            _currentPlan.value = initialPlan.copy(steps = mutableSteps.toList())

            val (result, retriesUsed) = executeStepWithRecovery(step.toolCall, config)
            val newStatus = if (result.success) TaskStepStatus.SUCCEEDED else TaskStepStatus.FAILED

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
        val finalReport = outcomeLines.joinToString("\n")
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

        deliverReply(finalReport, initialPlan.intent, config, speakReply)
    }

    /**
     * Bounded Error Recovery (max 1 retry or safe alternative fallback; never loops infinitely).
     */
    private suspend fun executeStepWithRecovery(
        call: ToolCallRequest,
        config: PersonalizationConfig
    ): Pair<ToolExecutionResult, Int> {
        var attempts = 0
        val firstAttempt = runCatching {
            withTimeout(STEP_TIMEOUT_MS) {
                toolRegistry.execute(call, config)
            }
        }.getOrElse { err ->
            ToolExecutionResult(
                toolName = call.toolName,
                success = false,
                summaryVi = "Quá thời gian hoặc lỗi khi chạy '${call.toolName}': ${err.localizedMessage ?: "Timeout"}",
                errorDetail = err.localizedMessage
            )
        }

        if (firstAttempt.success || firstAttempt.missingPermission != null || firstAttempt.androidRestrictedFallbackUsed) {
            return firstAttempt to attempts
        }

        // Safe recovery fallback 1: if open_app failed for YouTube, fallback to YouTube browser search/home
        if (call.toolName == "open_app") {
            val missingApp = firstAttempt.data["missingAppQuery"].orEmpty()
            if (missingApp.equals("youtube", ignoreCase = true)) {
                attempts = 1
                val fallback = toolRegistry.execute(
                    ToolCallRequest("search_youtube", mapOf("query" to "trang chủ"), "Mở YouTube trên trình duyệt thay thế"),
                    config
                )
                return fallback.copy(
                    summaryVi = "Ứng dụng YouTube chưa cài đặt; đã mở YouTube trên trình duyệt thay thế."
                ) to attempts
            }
            return firstAttempt to attempts
        }

        // Safe recovery fallback 2: transient network retry (max 1 retry) for weather/web search
        if (call.toolName == "get_weather" || call.toolName == "search_web") {
            attempts = 1
            val retryResult = runCatching {
                withTimeout(STEP_TIMEOUT_MS) {
                    toolRegistry.execute(call, config)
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
        speakReply: Boolean
    ) {
        _lastAssistantReply.value = reply
        memoryRepository.appendTurn("ASSISTANT", reply, intent)
        if (speakReply) {
            voiceEngine.speak(reply, config)
        }
    }

    companion object {
        private const val STEP_TIMEOUT_MS = 25_000L
    }
}
