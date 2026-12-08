package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreAgentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required")

    private fun sanitizeDocId(rawId: String): String {
        val clean = rawId.trim().replace("/", "_").replace("..", "_")
        return clean.take(128).ifBlank { "doc" }
    }

    // ---------------------------------------------------------------
    // Real-time Streams (ServerTimestampBehavior.ESTIMATE)
    // ---------------------------------------------------------------

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection("users")
            .document(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    fun observeTasks(userId: String): Flow<List<AgentCloudTask>> =
        db.collection("users")
            .document(userId)
            .collection("tasks")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        AgentCloudTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

    fun observeMessages(userId: String): Flow<List<AgentCloudMessage>> =
        db.collection("users")
            .document(userId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        AgentCloudMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

    fun observeLogs(userId: String): Flow<List<AgentCloudLog>> =
        db.collection("users")
            .document(userId)
            .collection("logs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        AgentCloudLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

    // ---------------------------------------------------------------
    // Mutations (Validated & Crash-Safe Result<T>)
    // ---------------------------------------------------------------

    suspend fun upsertUserProfile(preferredLanguage: String = "AUTO"): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)

            val rawDisplayName = user?.displayName?.trim()?.take(100)
                ?.takeIf { it.isNotEmpty() }
                ?: user?.email?.substringBefore("@")?.take(100)?.takeIf { it.isNotEmpty() }
                ?: "Agent User"
            val rawEmail = user?.email?.trim()?.take(200)
                ?.takeIf { it.length >= 3 }
                ?: "$uid@users.noreply"
            val rawPhotoUrl = user?.photoUrl?.toString()?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
            val normalizedLang = CloudEnumUtils.normalizeLanguageCode(preferredLanguage)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val model = UserProfile(
                    userId = uid,
                    displayName = rawDisplayName,
                    email = rawEmail,
                    photoUrl = rawPhotoUrl,
                    preferredLanguage = normalizedLang
                )
                docRef.set(model.toCreateMap()).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("displayName", rawDisplayName)
                    put("email", rawEmail)
                    if (rawPhotoUrl != null) {
                        put("photoUrl", rawPhotoUrl)
                    }
                    put("preferredLanguage", normalizedLang)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(languageCode: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users")
                .document(uid)
                .update(
                    mapOf(
                        "preferredLanguage" to CloudEnumUtils.normalizeLanguageCode(languageCode),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertTask(
        taskId: String,
        title: String,
        actionType: String,
        payload: String,
        scheduleType: String,
        status: String,
        resultSummary: String? = null
    ): Result<String> {
        var path = "users/tasks"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(taskId)
            path = "users/$uid/tasks/$safeId"
            val docRef = db.collection("users").document(uid).collection("tasks").document(safeId)

            val boundedTitle = title.trim().take(140).ifBlank { "Agent Task" }
            val boundedPayload = payload.trim().take(1000)
            val boundedSummary = resultSummary?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
            val normalizedSchedule = CloudEnumUtils.normalizeScheduleType(scheduleType)
            val normalizedStatus = CloudEnumUtils.normalizeTaskStatus(status)
            val normalizedAction = CloudEnumUtils.normalizeTaskActionType(actionType)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val model = AgentCloudTask(
                    userId = uid,
                    title = boundedTitle,
                    actionType = normalizedAction,
                    payload = boundedPayload,
                    scheduleType = normalizedSchedule,
                    status = normalizedStatus,
                    resultSummary = boundedSummary
                )
                docRef.set(model.toCreateMap()).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("title", boundedTitle)
                    put("payload", boundedPayload)
                    put("scheduleType", normalizedSchedule)
                    put("status", normalizedStatus)
                    if (boundedSummary != null) {
                        put("resultSummary", boundedSummary)
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            }
            Result.success(safeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskStatus(
        taskId: String,
        status: String,
        resultSummary: String? = null
    ): Result<Unit> {
        var path = "users/tasks"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(taskId)
            path = "users/$uid/tasks/$safeId"
            val updates = buildMap<String, Any> {
                put("status", CloudEnumUtils.normalizeTaskStatus(status))
                val trimmed = resultSummary?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
                if (trimmed != null) {
                    put("resultSummary", trimmed)
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users")
                .document(uid)
                .collection("tasks")
                .document(safeId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        var path = "users/tasks"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(taskId)
            path = "users/$uid/tasks/$safeId"
            db.collection("users")
                .document(uid)
                .collection("tasks")
                .document(safeId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        role: String,
        text: String,
        languageCode: String,
        actionTag: String? = null
    ): Result<String> {
        var path = "users/messages"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("messages").document()
            path = "users/$uid/messages/${docRef.id}"

            val boundedText = text.trim().take(4000).ifBlank { "..." }
            val boundedTag = actionTag?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            val model = AgentCloudMessage(
                userId = uid,
                role = CloudEnumUtils.normalizeMessageRole(role),
                text = boundedText,
                languageCode = CloudEnumUtils.normalizeLanguageCode(languageCode),
                actionTag = boundedTag
            )
            docRef.set(model.toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearMessages(): Result<Unit> {
        var path = "users/messages"
        return try {
            val uid = requireUserId()
            path = "users/$uid/messages"
            val snapshot = db.collection("users")
                .document(uid)
                .collection("messages")
                .get()
                .await()
            if (!snapshot.isEmpty) {
                val batch = db.batch()
                snapshot.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addLog(
        category: String,
        summary: String,
        status: String
    ): Result<String> {
        var path = "users/logs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("logs").document()
            path = "users/$uid/logs/${docRef.id}"

            val model = AgentCloudLog(
                userId = uid,
                category = category.trim().take(50).ifBlank { "AGENT" },
                summary = summary.trim().take(500).ifBlank { "Action recorded" },
                status = CloudEnumUtils.normalizeLogStatus(status)
            )
            docRef.set(model.toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
