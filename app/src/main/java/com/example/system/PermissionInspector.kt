package com.example.system

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.services.AgentAccessibilityService

data class PermissionStatusSnapshot(
    val microphoneGranted: Boolean = false,
    val cameraGranted: Boolean = false,
    val contactsGranted: Boolean = false,
    val callPhoneGranted: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val notificationListenerEnabled: Boolean = false,
    val accessibilityServiceEnabled: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val canInstallPackages: Boolean = true
) {
    val activeCount: Int
        get() = listOf(
            microphoneGranted,
            cameraGranted,
            contactsGranted,
            callPhoneGranted,
            postNotificationsGranted,
            notificationListenerEnabled,
            accessibilityServiceEnabled,
            batteryOptimizationIgnored,
            canInstallPackages
        ).count { it }

    val totalCount: Int = 9

    fun toSummaryMap(): Map<String, Boolean> = mapOf(
        "microphone" to microphoneGranted,
        "camera" to cameraGranted,
        "contacts" to contactsGranted,
        "call_phone" to callPhoneGranted,
        "post_notifications" to postNotificationsGranted,
        "notification_listener" to notificationListenerEnabled,
        "accessibility_service" to accessibilityServiceEnabled,
        "battery_unrestricted" to batteryOptimizationIgnored,
        "install_unknown_apps" to canInstallPackages
    )
}

object PermissionInspector {

    fun inspect(context: Context): PermissionStatusSnapshot {
        fun hasPerm(permission: String): Boolean =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPerm(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val notifListenerEnabled = NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)

        val accessibilityEnabled = isAccessibilityServiceEnabled(context)

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        val canInstall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }

        return PermissionStatusSnapshot(
            microphoneGranted = hasPerm(Manifest.permission.RECORD_AUDIO),
            cameraGranted = hasPerm(Manifest.permission.CAMERA),
            contactsGranted = hasPerm(Manifest.permission.READ_CONTACTS),
            callPhoneGranted = hasPerm(Manifest.permission.CALL_PHONE),
            postNotificationsGranted = postNotif,
            notificationListenerEnabled = notifListenerEnabled,
            accessibilityServiceEnabled = accessibilityEnabled,
            batteryOptimizationIgnored = batteryIgnored,
            canInstallPackages = canInstall
        )
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, AgentAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabledServices.split(':')
            .any { ComponentName.unflattenFromString(it) == expectedComponent }
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
    }
}
