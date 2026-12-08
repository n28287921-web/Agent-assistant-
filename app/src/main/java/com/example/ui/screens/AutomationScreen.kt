package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.AgentCloudTask
import com.example.data.local.AutomationTaskEntity
import com.example.ui.AgentViewModel
import com.example.ui.CloudUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive

@Composable
fun AutomationScreen(
    viewModel: AgentViewModel,
    cloudTasksState: CloudUiState<List<AgentCloudTask>>? = null,
    modifier: Modifier = Modifier
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val accessibilityActive by viewModel.accessibilityActive.collectAsStateWithLifecycle()
    val notifActive by viewModel.notificationServiceActive.collectAsStateWithLifecycle()
    val activePackage by viewModel.activePackageName.collectAsStateWithLifecycle()

    var taskTitle by remember { mutableStateOf("") }
    var taskPayload by remember { mutableStateOf("") }
    var selectedAction by remember { mutableStateOf("NETLIFY_SYNC") }
    var selectedSchedule by remember { mutableStateOf("ONE_TIME") }
    var clickLabelInput by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Background Task Creator (WorkManager)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Schedule, null, tint = ElectricCyan)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Background Task Manager (WorkManager)",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Text(
                        text = "Schedules background jobs respecting Android Doze, battery saver, and network constraints.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
                        label = { Text("Task title") },
                        placeholder = { Text("e.g., Hourly Netlify Sync") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_title_input")
                    )

                    OutlinedTextField(
                        value = taskPayload,
                        onValueChange = { taskPayload = it },
                        label = { Text("Task detail / reminder note") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_payload_input")
                    )

                    Text("Action Type", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "NETLIFY_SYNC" to "Cloud Sync",
                            "NOTIFICATION_DIGEST" to "Notif Digest",
                            "REMINDER" to "Reminder"
                        ).forEach { (type, label) ->
                            FilterChip(
                                selected = selectedAction == type,
                                onClick = { selectedAction = type },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("Schedule", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "ONE_TIME" to "Run Now",
                            "PERIODIC_15M" to "Every 15m",
                            "DAILY" to "Delayed (1h)"
                        ).forEach { (sched, label) ->
                            FilterChip(
                                selected = selectedSchedule == sched,
                                onClick = { selectedSchedule = sched },
                                label = { Text(label) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val title = taskTitle.ifBlank { "Agent Task ($selectedAction)" }
                            viewModel.scheduleAutomationTask(
                                title = title,
                                actionType = selectedAction,
                                payload = taskPayload,
                                scheduleType = selectedSchedule
                            )
                            taskTitle = ""
                            taskPayload = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_task_button")
                    ) {
                        Text("Schedule Background Task")
                    }
                }
            }
        }

        // Scheduled & Completed Tasks
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Automation Queue (${tasks.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                if (cloudTasksState is CloudUiState.Success) {
                    Surface(
                        color = EmeraldActive.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "Cloud: ${cloudTasksState.data.size} synced",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldActive,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (tasks.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No background tasks yet. Schedule a WorkManager task above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(tasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    onCancel = { viewModel.cancelAutomationTask(task) },
                    onDelete = { viewModel.deleteAutomationTask(task.id) }
                )
            }
        }

        // Accessibility Service UI Automation Panel (User-Approved)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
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
                            Icon(Icons.Filled.TouchApp, null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("UI Automation (Accessibility)", style = MaterialTheme.typography.titleLarge)
                        }
                        StatusBadge(active = accessibilityActive)
                    }
                    Text(
                        text = if (activePackage.isNotBlank()) "Last active app: $activePackage"
                        else "Requires explicit Accessibility authorization and per-action confirmation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = { viewModel.requestAccessibilityConfirmation("Navigate Back", "GLOBAL_BACK") },
                            label = { Text("Back") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = { viewModel.requestAccessibilityConfirmation("Go Home", "GLOBAL_HOME") },
                            label = { Text("Home") },
                            leadingIcon = { Icon(Icons.Filled.Home, null, Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = { viewModel.requestAccessibilityConfirmation("Open Recents", "GLOBAL_RECENTS") },
                            label = { Text("Recents") },
                            leadingIcon = { Icon(Icons.Filled.ViewCarousel, null, Modifier.size(16.dp)) }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = clickLabelInput,
                            onValueChange = { clickLabelInput = it },
                            label = { Text("Tap visible UI text") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (clickLabelInput.isNotBlank()) {
                                    viewModel.requestAccessibilityConfirmation(
                                        actionLabel = "Tap \"$clickLabelInput\"",
                                        actionType = "CLICK_TEXT",
                                        targetText = clickLabelInput
                                    )
                                }
                            },
                            modifier = Modifier.testTag("accessibility_click_button")
                        ) {
                            Text("Confirm Tap")
                        }
                    }
                }
            }
        }

        // Captured Notifications Feed + Gemini Summary
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.NotificationsActive, null, tint = ElectricCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("Captured Notifications (${notifications.size})", style = MaterialTheme.typography.titleLarge)
                }
                StatusBadge(active = notifActive)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.summarizeNotificationsWithGemini() },
                    modifier = Modifier.testTag("summarize_notifications_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Summarize with Gemini")
                }
                if (notifications.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearNotifications() }) {
                        Text("Clear")
                    }
                }
            }
        }

        items(notifications.take(12), key = { it.id }) { notif ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "${notif.appLabel} • ${notif.title}",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = notif.content,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: AutomationTaskEntity,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = when (task.status) {
        "COMPLETED" -> EmeraldActive
        "RUNNING", "SCHEDULED" -> ElectricCyan
        "CANCELLED" -> AmberWarning
        else -> MaterialTheme.colorScheme.error
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${task.actionType} • ${task.scheduleType} • ${task.status}",
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
                if (task.resultSummary.isNotBlank()) {
                    Text(
                        text = task.resultSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (task.status == "SCHEDULED" || task.status == "RUNNING") {
                IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Cancel, contentDescription = "Cancel task", tint = AmberWarning)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete task")
            }
        }
    }
}

@Composable
fun StatusBadge(active: Boolean) {
    Surface(
        color = (if (active) EmeraldActive else AmberWarning).copy(alpha = 0.18f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = if (active) "ON" else "OFF",
            style = MaterialTheme.typography.labelMedium,
            color = if (active) EmeraldActive else AmberWarning,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
