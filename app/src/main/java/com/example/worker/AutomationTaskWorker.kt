package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AgentDatabase
import com.example.data.local.AgentPreferences
import com.example.network.AgentSyncRequest
import com.example.network.NetlifyClientFactory
import com.example.network.SyncNotificationItem
import com.example.network.SyncTaskItem
import com.example.system.PermissionInspector

private const val TAG = "AutomationTaskWorker"
private const val CHANNEL_ID = "ai_agent_automation"

class AutomationTaskWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        val taskTitle = inputData.getString(KEY_TASK_TITLE) ?: "Background Automation"
        val actionType = inputData.getString(KEY_ACTION_TYPE) ?: "NETLIFY_SYNC"
        val payload = inputData.getString(KEY_PAYLOAD).orEmpty()

        val db = AgentDatabase.getInstance(applicationContext)
        val dao = db.agentDao()
        val prefs = AgentPreferences(applicationContext)

        if (taskId > 0) {
            dao.updateTaskStatus(taskId, "RUNNING", System.currentTimeMillis(), "Executing...")
        }

        return try {
            val summary = when (actionType) {
                "NETLIFY_SYNC" -> runNetlifySync(dao, prefs)
                "NOTIFICATION_DIGEST" -> {
                    val count = dao.getRecentNotificationsOnce().size
                    "Collected $count recent notifications for AI briefing."
                }
                else -> "Reminder triggered: ${payload.ifBlank { taskTitle }}"
            }

            if (taskId > 0) {
                dao.updateTaskStatus(taskId, "COMPLETED", System.currentTimeMillis(), summary)
            }
            dao.insertLog(
                ActivityLogEntity(
                    category = "WORKER",
                    summary = "$taskTitle: $summary",
                    status = "SUCCESS"
                )
            )
            postCompletionNotification(taskTitle, summary)
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Worker execution failed", e)
            val err = e.localizedMessage ?: "Background task failed."
            if (taskId > 0) {
                dao.updateTaskStatus(taskId, "FAILED", System.currentTimeMillis(), err)
            }
            dao.insertLog(
                ActivityLogEntity(
                    category = "WORKER",
                    summary = "$taskTitle failed: $err",
                    status = "ERROR"
                )
            )
            Result.retry()
        }
    }

    private suspend fun runNetlifySync(
        dao: com.example.data.local.AgentDao,
        prefs: AgentPreferences
    ): String {
        val settings = prefs.getSettingsOnce()
        if (settings.netlifyBaseUrl.isBlank()) {
            return "Skipped cloud sync: Netlify HTTPS URL not configured yet."
        }
        val api = NetlifyClientFactory.create(
            baseUrl = settings.netlifyBaseUrl,
            bearerToken = settings.netlifyBearerToken,
            deviceId = settings.deviceId
        )
        val permissions = PermissionInspector.inspect(applicationContext).toSummaryMap()
        val tasks = dao.getTasksOnce().take(20).map {
            SyncTaskItem(it.id, it.title, it.actionType, it.scheduleType, it.status)
        }
        val notifs = dao.getRecentNotificationsOnce().take(15).map {
            SyncNotificationItem(it.appLabel, it.title, it.content, it.timestamp)
        }
        val response = api.syncAgentState(
            AgentSyncRequest(
                deviceId = settings.deviceId,
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                androidVersion = "Android ${Build.VERSION.RELEASE}",
                appVersion = "2.0",
                permissionsSummary = permissions,
                tasks = tasks,
                recentNotifications = notifs
            )
        )
        prefs.updateLastSyncTimestamp(System.currentTimeMillis())
        return "Synced (${response.pendingCommands.size} remote command(s) waiting)."
    }

    private fun postCompletionNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.automation_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = applicationContext.getString(R.string.automation_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notif)
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val KEY_TASK_TITLE = "task_title"
        const val KEY_ACTION_TYPE = "action_type"
        const val KEY_PAYLOAD = "payload"
    }
}
