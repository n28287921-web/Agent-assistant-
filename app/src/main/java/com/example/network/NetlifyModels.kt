package com.example.network

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SyncTaskItem(
    val id: Long,
    val title: String,
    val actionType: String,
    val scheduleType: String,
    val status: String
)

@JsonClass(generateAdapter = true)
data class SyncNotificationItem(
    val appLabel: String,
    val title: String,
    val content: String,
    val timestamp: Long
)

@JsonClass(generateAdapter = true)
data class AgentSyncRequest(
    val deviceId: String,
    val deviceModel: String,
    val androidVersion: String,
    val appVersion: String,
    val permissionsSummary: Map<String, Boolean>,
    val tasks: List<SyncTaskItem>,
    val recentNotifications: List<SyncNotificationItem>,
    val acknowledgedCommandIds: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteDashboardCommand(
    val commandId: String,
    val actionType: String, // WHATSAPP, CALL, LAUNCH_APP, TASK, SPEAK
    val target: String,
    val payload: String,
    val createdAt: String
)

@JsonClass(generateAdapter = true)
data class AgentSyncResponse(
    val ok: Boolean,
    val serverTime: String = "",
    val pendingCommands: List<RemoteDashboardCommand> = emptyList(),
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class WhatsAppCloudRequest(
    val phoneNumberId: String,
    val recipientPhone: String,
    val messageBody: String
)

@JsonClass(generateAdapter = true)
data class InstagramPublishRequest(
    val igUserId: String,
    val imageUrl: String,
    val caption: String
)

@JsonClass(generateAdapter = true)
data class ApiActionResponse(
    val ok: Boolean,
    val externalId: String? = null,
    val message: String = ""
)
