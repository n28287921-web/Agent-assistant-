package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AgentDao {
    // Automation Tasks
    @Query("SELECT * FROM automation_tasks ORDER BY createdAt DESC")
    fun observeTasks(): Flow<List<AutomationTaskEntity>>

    @Query("SELECT * FROM automation_tasks ORDER BY createdAt DESC")
    suspend fun getTasksOnce(): List<AutomationTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: AutomationTaskEntity): Long

    @Query("UPDATE automation_tasks SET status = :status, lastRunAt = :lastRunAt, resultSummary = :resultSummary WHERE id = :id")
    suspend fun updateTaskStatus(id: Long, status: String, lastRunAt: Long?, resultSummary: String)

    @Query("UPDATE automation_tasks SET workRequestId = :workId WHERE id = :id")
    suspend fun updateTaskWorkId(id: Long, workId: String)

    @Query("DELETE FROM automation_tasks WHERE id = :id")
    suspend fun deleteTask(id: Long)

    // Chat Messages
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearMessages()

    // Captured Notifications
    @Query("SELECT * FROM captured_notifications ORDER BY timestamp DESC LIMIT 50")
    fun observeNotifications(): Flow<List<CapturedNotificationEntity>>

    @Query("SELECT * FROM captured_notifications ORDER BY timestamp DESC LIMIT 20")
    suspend fun getRecentNotificationsOnce(): List<CapturedNotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: CapturedNotificationEntity)

    @Query("DELETE FROM captured_notifications")
    suspend fun clearNotifications()

    // Activity Logs
    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeLogs(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs")
    suspend fun clearLogs()
}
