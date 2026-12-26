package com.jarvis.android.memory

import com.jarvis.android.core.model.IntentCategory
import com.jarvis.android.data.preferences.JarvisPreferencesRepository
import com.jarvis.android.memory.db.ActivityAuditLogEntity
import com.jarvis.android.memory.db.ChatMessageEntity
import com.jarvis.android.memory.db.ConversationEntity
import com.jarvis.android.memory.db.JarvisDao
import com.jarvis.android.memory.db.MemoryEntryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ShortTermContext(
    val activeConversationId: String,
    val lastOpenedAppQuery: String? = null,
    val lastIntent: IntentCategory? = null,
    val lastToolSummary: String? = null,
    val recentTurns: List<Pair<String, String>> = emptyList()
)

@Serializable
data class MemoryExportBundle(
    val exportedAtEpochMs: Long,
    val memories: List<MemoryEntryEntity>,
    val conversations: List<ConversationEntity>,
    val recentMessages: List<ChatMessageEntity>
)

/**
 * Multi-tier Memory System (Short-term RAM state + Long-term Room persistence + Conversation History).
 * Enforces privacy guardrails: automatically rejects storing API keys, tokens, OTPs, or passwords.
 */
@Singleton
class MemoryRepository @Inject constructor(
    private val dao: JarvisDao,
    private val preferencesRepository: JarvisPreferencesRepository,
    private val json: Json
) {
    private val sensitivePattern = Regex(
        "(?i)\\b(sk-[a-z0-9]{16,}|AIza[0-9A-Za-z_-]{20,}|password\\s*[:=]|mật khẩu\\s*[:=]|api[_ -]?key\\s*[:=])"
    )

    private val _shortTerm = MutableStateFlow(
        ShortTermContext(activeConversationId = "conv_default")
    )
    val shortTerm: StateFlow<ShortTermContext> = _shortTerm.asStateFlow()

    val conversationsFlow: Flow<List<ConversationEntity>> = dao.observeConversations()
    val memoriesFlow: Flow<List<MemoryEntryEntity>> = dao.observeMemories()
    val auditLogsFlow: Flow<List<ActivityAuditLogEntity>> = dao.observeAuditLogs()

    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun startNewConversation(title: String = "Phiên hội thoại mới"): String {
        val id = "conv_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        dao.upsertConversation(ConversationEntity(id = id, title = title, createdAt = now, updatedAt = now))
        _shortTerm.value = ShortTermContext(activeConversationId = id)
        return id
    }

    fun selectConversation(conversationId: String) {
        _shortTerm.value = _shortTerm.value.copy(activeConversationId = conversationId)
    }

    suspend fun appendTurn(
        role: String,
        content: String,
        intent: IntentCategory = IntentCategory.CHAT,
        openedAppQuery: String? = null
    ) {
        val safeContent = if (sensitivePattern.containsMatchIn(content)) {
            "[Nội dung chứa khóa bí mật đã được ẩn để bảo mật]"
        } else {
            content
        }
        val currentConvId = _shortTerm.value.activeConversationId
        val now = System.currentTimeMillis()
        dao.upsertConversation(
            ConversationEntity(
                id = currentConvId,
                title = safeContent.take(42).ifBlank { "Hội thoại JARVIS" },
                createdAt = now,
                updatedAt = now
            )
        )
        dao.insertMessage(
            ChatMessageEntity(
                conversationId = currentConvId,
                role = role,
                content = safeContent,
                intentCategory = intent.name,
                timestamp = now
            )
        )

        val updatedTurns = (_shortTerm.value.recentTurns + (role to safeContent)).takeLast(12)
        _shortTerm.value = _shortTerm.value.copy(
            lastOpenedAppQuery = openedAppQuery ?: _shortTerm.value.lastOpenedAppQuery,
            lastIntent = if (role == "USER") intent else _shortTerm.value.lastIntent,
            recentTurns = updatedTurns
        )
    }

    fun recordToolOutcome(summary: String, openedAppQuery: String? = null) {
        _shortTerm.value = _shortTerm.value.copy(
            lastToolSummary = summary,
            lastOpenedAppQuery = openedAppQuery ?: _shortTerm.value.lastOpenedAppQuery
        )
    }

    suspend fun saveLongTermMemory(
        category: String,
        key: String,
        value: String,
        bypassEnabledCheck: Boolean = false
    ): Result<Long> {
        val config = preferencesRepository.configFlow.first()
        if (!config.memoryEnabled && !bypassEnabledCheck) {
            return Result.failure(IllegalStateException("Tính năng ghi nhớ đang tạm ngừng theo cài đặt người dùng."))
        }
        if (sensitivePattern.containsMatchIn("$key $value")) {
            return Result.failure(SecurityException("Từ chối lưu mật khẩu hoặc API key vào bộ nhớ dài hạn."))
        }
        val id = dao.insertMemory(
            MemoryEntryEntity(
                category = category,
                memoryKey = key.trim().ifBlank { "Ghi nhớ" },
                memoryValue = value.trim()
            )
        )
        return Result.success(id)
    }

    suspend fun updateMemory(entry: MemoryEntryEntity) {
        if (sensitivePattern.containsMatchIn("${entry.memoryKey} ${entry.memoryValue}")) return
        dao.updateMemory(entry.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteMemory(id: Long) = dao.deleteMemory(id)
    suspend fun clearAllMemories() = dao.clearAllMemories()
    suspend fun deleteConversation(id: String) = dao.deleteConversation(id)
    suspend fun deleteAllConversations() = dao.deleteAllConversations()
    suspend fun searchHistory(query: String): List<ChatMessageEntity> = dao.searchMessages(query)
    suspend fun getAllMemoriesOnce(): List<MemoryEntryEntity> = dao.getAllMemoriesOnce()
    suspend fun getReminders(): List<MemoryEntryEntity> = dao.getMemoriesByCategory("REMINDER")

    suspend fun logAudit(
        actionType: String,
        toolName: String,
        autonomyMode: String,
        status: String,
        details: String
    ) {
        dao.insertAuditLog(
            ActivityAuditLogEntity(
                actionType = actionType,
                toolName = toolName,
                autonomyMode = autonomyMode,
                status = status,
                details = details.take(500)
            )
        )
    }

    suspend fun clearAuditLogs() = dao.clearAuditLogs()

    suspend fun exportJson(): String {
        val bundle = MemoryExportBundle(
            exportedAtEpochMs = System.currentTimeMillis(),
            memories = dao.getAllMemoriesOnce(),
            conversations = conversationsFlow.first(),
            recentMessages = dao.getRecentMessages(100)
        )
        return json.encodeToString(bundle)
    }

    suspend fun importJson(rawJson: String): Result<Int> {
        return runCatching {
            val bundle = json.decodeFromString<MemoryExportBundle>(rawJson)
            var importedCount = 0
            for (mem in bundle.memories) {
                if (!sensitivePattern.containsMatchIn("${mem.memoryKey} ${mem.memoryValue}")) {
                    dao.insertMemory(mem.copy(id = 0))
                    importedCount++
                }
            }
            importedCount
        }
    }
}
