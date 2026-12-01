package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "automation_tasks")
data class AutomationTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val actionType: String,
    val payload: String,
    val scheduleType: String, // ONE_TIME, PERIODIC_15M, DAILY
    val status: String,       // SCHEDULED, RUNNING, COMPLETED, FAILED, CANCELLED
    val workRequestId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastRunAt: Long? = null,
    val resultSummary: String = ""
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val role: String, // USER, ASSISTANT, SYSTEM
    val text: String,
    val languageCode: String = "en-IN",
    val actionTag: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "captured_notifications")
data class CapturedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String, // VOICE, PERMISSION, NETLIFY, WHATSAPP, INSTAGRAM, CALL, ACCESSIBILITY, WORKER
    val summary: String,
    val status: String,   // SUCCESS, CONFIRMED, CANCELLED, ERROR, INFO
    val timestamp: Long = System.currentTimeMillis()
)
