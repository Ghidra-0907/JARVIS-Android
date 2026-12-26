package com.jarvis.android.memory.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val role: String, // USER, ASSISTANT, TOOL
    val content: String,
    val intentCategory: String = "CHAT",
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "memory_entries")
data class MemoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // PREFERENCE, FREQUENT_APP, PERSONAL_COMMAND, USER_FACT, REMINDER
    val memoryKey: String,
    val memoryValue: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "app_shortcuts")
data class AppShortcutEntity(
    @PrimaryKey val packageName: String,
    val displayName: String,
    val customVoiceAlias: String = "",
    val isFavorite: Boolean = false,
    val launchCount: Int = 0
)

@Serializable
@Entity(tableName = "custom_scenarios")
data class CustomScenarioEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val triggerPhrase: String,
    val stepsJson: String,
    val conditionJson: String,
    val scheduleHour: Int? = null,
    val scheduleMinute: Int? = null,
    val enabled: Boolean = true
)

@Serializable
@Entity(tableName = "activity_audit_logs")
data class ActivityAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val actionType: String,
    val toolName: String,
    val autonomyMode: String,
    val status: String,
    val details: String
)
