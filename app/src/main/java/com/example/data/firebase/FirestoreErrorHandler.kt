package com.example.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class OperationType {
    CREATE, UPDATE, DELETE, LIST, GET, WRITE
}

data class FirestoreErrorInfo(
    val error: String,
    val operationType: OperationType,
    val path: String?,
    val userId: String?,
    val providerIds: List<String>,
    val timestamp: String
)

fun logFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
) {
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerIds = currentUser?.providerData?.mapNotNull { it.providerId }.orEmpty()
    val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    val info = FirestoreErrorInfo(
        error = exception.message ?: exception.toString(),
        operationType = operationType,
        path = path,
        userId = currentUser?.uid,
        providerIds = providerIds,
        timestamp = isoFormat.format(Date())
    )

    val json = JSONObject().apply {
        put("error", info.error)
        put("operationType", info.operationType.name.lowercase(Locale.US))
        put("path", info.path ?: JSONObject.NULL)
        put("userId", info.userId ?: JSONObject.NULL)
        put("providerIds", JSONArray(info.providerIds))
        put("timestamp", info.timestamp)
    }.toString()

    Log.e("FirestoreError", "Firestore Error: $json", exception)
}

fun handleFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String?
): Nothing {
    logFirestoreError(exception, operationType, path)
    throw exception
}
