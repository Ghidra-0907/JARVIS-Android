package com.jarvis.android.memory.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface JarvisDao {

    // Conversations & Messages
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE content LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT 100")
    suspend fun searchMessages(query: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessages(limit: Int = 20): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    // Long-term Memory
    @Query("SELECT * FROM memory_entries ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memory_entries ORDER BY updatedAt DESC")
    suspend fun getAllMemoriesOnce(): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE category = :category ORDER BY updatedAt DESC")
    suspend fun getMemoriesByCategory(category: String): List<MemoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(entry: MemoryEntryEntity): Long

    @Update
    suspend fun updateMemory(entry: MemoryEntryEntity)

    @Query("DELETE FROM memory_entries WHERE id = :id")
    suspend fun deleteMemory(id: Long)

    @Query("DELETE FROM memory_entries")
    suspend fun clearAllMemories()

    // App Shortcuts & Favorites
    @Query("SELECT * FROM app_shortcuts")
    fun observeAppShortcuts(): Flow<List<AppShortcutEntity>>

    @Query("SELECT * FROM app_shortcuts")
    suspend fun getAppShortcutsOnce(): List<AppShortcutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppShortcut(shortcut: AppShortcutEntity)

    // Custom Automation Scenarios
    @Query("SELECT * FROM custom_scenarios ORDER BY name ASC")
    fun observeCustomScenarios(): Flow<List<CustomScenarioEntity>>

    @Query("SELECT * FROM custom_scenarios")
    suspend fun getCustomScenariosOnce(): List<CustomScenarioEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomScenario(scenario: CustomScenarioEntity)

    @Query("DELETE FROM custom_scenarios WHERE id = :id")
    suspend fun deleteCustomScenario(id: String)

    // Activity Audit Log
    @Query("SELECT * FROM activity_audit_logs ORDER BY timestamp DESC LIMIT 250")
    fun observeAuditLogs(): Flow<List<ActivityAuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: ActivityAuditLogEntity)

    @Query("DELETE FROM activity_audit_logs")
    suspend fun clearAuditLogs()
}

@Database(
    entities = [
        ConversationEntity::class,
        ChatMessageEntity::class,
        MemoryEntryEntity::class,
        AppShortcutEntity::class,
        CustomScenarioEntity::class,
        ActivityAuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun jarvisDao(): JarvisDao
}
