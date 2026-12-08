package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val preferredLanguage: String = "AUTO",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("displayName", displayName)
        put("email", email)
        if (!photoUrl.isNullOrBlank()) {
            put("photoUrl", photoUrl)
        }
        put("preferredLanguage", CloudEnumUtils.normalizeLanguageCode(preferredLanguage))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class AgentCloudTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val actionType: String = "REMINDER",
    val payload: String = "",
    val scheduleType: String = "ONE_TIME",
    val status: String = "SCHEDULED",
    val resultSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("title", title)
        put("actionType", CloudEnumUtils.normalizeTaskActionType(actionType))
        put("payload", payload)
        put("scheduleType", CloudEnumUtils.normalizeScheduleType(scheduleType))
        put("status", CloudEnumUtils.normalizeTaskStatus(status))
        if (!resultSummary.isNullOrBlank()) {
            put("resultSummary", resultSummary)
        }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class AgentCloudMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val text: String = "",
    val languageCode: String = "AUTO",
    val actionTag: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("role", CloudEnumUtils.normalizeMessageRole(role))
        put("text", text)
        put("languageCode", CloudEnumUtils.normalizeLanguageCode(languageCode))
        if (!actionTag.isNullOrBlank()) {
            put("actionTag", actionTag)
        }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class AgentCloudLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "",
    val summary: String = "",
    val status: String = "INFO",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "category" to category,
        "summary" to summary,
        "status" to CloudEnumUtils.normalizeLogStatus(status),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

object CloudEnumUtils {
    private val validLanguages = setOf("AUTO", "HI", "EN")
    private val validActionTypes = setOf("NETLIFY_SYNC", "NOTIFICATION_DIGEST", "REMINDER")
    private val validScheduleTypes = setOf("ONE_TIME", "PERIODIC_15M", "DAILY")
    private val validTaskStatuses = setOf("SCHEDULED", "RUNNING", "COMPLETED", "CANCELLED", "FAILED")
    private val validRoles = setOf("USER", "ASSISTANT")
    private val validLogStatuses = setOf("SUCCESS", "CONFIRMED", "CANCELLED", "ERROR", "INFO")

    fun normalizeLanguageCode(raw: String?): String {
        val upper = raw?.trim()?.uppercase().orEmpty()
        return if (upper in validLanguages) upper else "AUTO"
    }

    fun normalizeTaskActionType(raw: String?): String {
        val upper = raw?.trim()?.uppercase().orEmpty()
        return if (upper in validActionTypes) upper else "REMINDER"
    }

    fun normalizeScheduleType(raw: String?): String {
        val upper = raw?.trim()?.uppercase().orEmpty()
        return if (upper in validScheduleTypes) upper else "ONE_TIME"
    }

    fun normalizeTaskStatus(raw: String?): String {
        val upper = raw?.trim()?.uppercase().orEmpty()
        return if (upper in validTaskStatuses) upper else "SCHEDULED"
    }

    fun normalizeMessageRole(raw: String?): String {
        val upper = raw?.trim()?.uppercase().orEmpty()
        return if (upper in validRoles) upper else "USER"
    }

    fun normalizeLogStatus(raw: String?): String {
        val upper = raw?.trim()?.uppercase().orEmpty()
        return if (upper in validLogStatuses) upper else "INFO"
    }
}
