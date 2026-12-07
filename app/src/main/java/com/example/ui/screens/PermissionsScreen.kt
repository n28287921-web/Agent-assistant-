package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.system.PermissionInspector
import com.example.ui.AgentViewModel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive

@Composable
fun PermissionsScreen(
    viewModel: AgentViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snapshot by viewModel.permissionSnapshot.collectAsStateWithLifecycle()

    val singlePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemState()
    }

    val multiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemState()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Security, null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Permission Dashboard", style = MaterialTheme.typography.titleLarge)
                        }
                        IconButton(
                            onClick = { viewModel.refreshSystemState() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("refresh_permissions_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh permission status")
                        }
                    }

                    Text(
                        text = "${snapshot.activeCount} of ${snapshot.totalCount} capabilities active",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldActive
                    )

                    LinearProgressIndicator(
                        progress = { snapshot.activeCount.toFloat() / snapshot.totalCount.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val toRequest = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                add(Manifest.permission.CAMERA)
                                add(Manifest.permission.READ_CONTACTS)
                                add(Manifest.permission.CALL_PHONE)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            multiPermLauncher.launch(toRequest)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grant_runtime_permissions_button")
                    ) {
                        Text("Grant Core Runtime Permissions")
                    }
                }
            }
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.Mic,
                title = "Microphone (Voice Assistant)",
                isEnabled = snapshot.microphoneGranted,
                guidance = "Required for Hindi + English speech recognition. Turn ON to speak commands; turn OFF anytime in App Settings.",
                actionLabel = if (snapshot.microphoneGranted) "Manage" else "Allow Mic",
                tag = "perm_mic_button",
                onAction = {
                    if (snapshot.microphoneGranted) PermissionInspector.openAppSettings(context)
                    else singlePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            )
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.CameraAlt,
                title = "Camera (Gemini Vision)",
                isEnabled = snapshot.cameraGranted,
                guidance = "Used only when you tap Camera to capture photos for Gemini AI analysis or Instagram/WhatsApp sharing.",
                actionLabel = if (snapshot.cameraGranted) "Manage" else "Allow Camera",
                tag = "perm_camera_button",
                onAction = {
                    if (snapshot.cameraGranted) PermissionInspector.openAppSettings(context)
                    else singlePermLauncher.launch(Manifest.permission.CAMERA)
                }
            )
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.PhotoLibrary,
                title = "Photo Picker (Zero-Permission)",
                isEnabled = true,
                guidance = "Uses Android's privacy-preserving Photo Picker—no broad storage permission needed on Android 10+.",
                actionLabel = "Always Ready",
                tag = "perm_photo_picker_button",
                onAction = { PermissionInspector.openAppSettings(context) }
            )
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.Contacts,
                title = "Contacts Lookup",
                isEnabled = snapshot.contactsGranted,
                guidance = "Resolves contact names when you say \"Call Priya\" or \"WhatsApp Rahul\".",
                actionLabel = if (snapshot.contactsGranted) "Manage" else "Allow Contacts",
                tag = "perm_contacts_button",
                onAction = {
                    if (snapshot.contactsGranted) PermissionInspector.openAppSettings(context)
                    else singlePermLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
            )
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.Call,
                title = "Phone Call Integration",
                isEnabled = snapshot.callPhoneGranted,
                guidance = "Places confirmed calls directly. Every call still opens a Confirmation Dialog before dialing.",
                actionLabel = if (snapshot.callPhoneGranted) "Manage" else "Allow Calls",
                tag = "perm_call_button",
                onAction = {
                    if (snapshot.callPhoneGranted) PermissionInspector.openAppSettings(context)
                    else singlePermLauncher.launch(Manifest.permission.CALL_PHONE)
                }
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                PermissionGuideCard(
                    icon = Icons.Filled.Notifications,
                    title = "Post Notifications (Android 13+)",
                    isEnabled = snapshot.postNotificationsGranted,
                    guidance = "Allows background WorkManager tasks to notify you when cloud sync or reminders finish.",
                    actionLabel = if (snapshot.postNotificationsGranted) "Manage" else "Allow Alerts",
                    tag = "perm_post_notif_button",
                    onAction = {
                        if (snapshot.postNotificationsGranted) PermissionInspector.openAppSettings(context)
                        else singlePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.NotificationsActive,
                title = "Notification Access Listener",
                isEnabled = snapshot.notificationListenerEnabled,
                guidance = "Manual ON/OFF step: Open Notification Access -> Select \"AI Mobile Agent 2.0\" -> Toggle ON to enable Gemini notification summaries.",
                actionLabel = "Open Notification Access",
                tag = "perm_notif_listener_button",
                onAction = { PermissionInspector.openNotificationListenerSettings(context) }
            )
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.AccessibilityNew,
                title = "Accessibility UI Automation",
                isEnabled = snapshot.accessibilityServiceEnabled,
                guidance = "Manual ON/OFF step: Open Accessibility -> Downloaded Apps -> \"AI Mobile Agent 2.0\" -> Toggle ON for confirmed Back/Home/Tap actions.",
                actionLabel = "Open Accessibility",
                tag = "perm_accessibility_button",
                onAction = { PermissionInspector.openAccessibilitySettings(context) }
            )
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.BatterySaver,
                title = "Battery & Background Restrictions",
                isEnabled = snapshot.batteryOptimizationIgnored,
                guidance = "WorkManager respects Doze mode. For reliable 15-min background sync, set Battery to \"Unrestricted\" in System Settings.",
                actionLabel = "Battery Settings",
                tag = "perm_battery_button",
                onAction = { PermissionInspector.openBatteryOptimizationSettings(context) }
            )
        }

        item {
            PermissionGuideCard(
                icon = Icons.Filled.SystemUpdate,
                title = "Install Unknown Apps (APK Installer)",
                isEnabled = snapshot.canInstallPackages,
                guidance = "Required on Android 8+ to launch the official Android Package Installer for downloaded APK updates.",
                actionLabel = if (snapshot.canInstallPackages) "Manage" else "Allow Installer",
                tag = "perm_install_unknown_button",
                onAction = { PermissionInspector.openInstallUnknownAppsSettings(context) }
            )
        }
    }
}

@Composable
private fun PermissionGuideCard(
    icon: ImageVector,
    title: String,
    isEnabled: Boolean,
    guidance: String,
    actionLabel: String,
    tag: String,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isEnabled) EmeraldActive else ElectricCyan
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                StatusBadge(active = isEnabled)
            }

            Text(
                text = guidance,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = onAction,
                modifier = Modifier.testTag(tag)
            ) {
                Text(actionLabel)
            }
        }
    }
}
