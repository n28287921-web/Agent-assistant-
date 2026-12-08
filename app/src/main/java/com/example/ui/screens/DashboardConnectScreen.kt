package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.AgentViewModel
import com.example.ui.CloudSyncViewModel
import com.example.ui.CloudUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardConnectScreen(
    viewModel: AgentViewModel,
    cloudViewModel: CloudSyncViewModel? = null,
    userDisplayName: String = "",
    userEmail: String = "",
    userPhotoUrl: String? = null,
    onSignOut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val remoteCommands by viewModel.remoteCommands.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    val cloudProfileState = cloudViewModel?.profileState?.collectAsStateWithLifecycle()?.value
    val cloudTasksState = cloudViewModel?.cloudTasksState?.collectAsStateWithLifecycle()?.value
    val cloudMessagesState = cloudViewModel?.cloudMessagesState?.collectAsStateWithLifecycle()?.value
    val cloudLogsState = cloudViewModel?.cloudLogsState?.collectAsStateWithLifecycle()?.value

    var netlifyUrl by remember(settings.netlifyBaseUrl) { mutableStateOf(settings.netlifyBaseUrl) }
    var bearerToken by remember(settings.netlifyBearerToken) { mutableStateOf(settings.netlifyBearerToken) }

    var waPhoneId by remember(settings.whatsappPhoneNumberId) { mutableStateOf(settings.whatsappPhoneNumberId) }
    var igBusinessId by remember(settings.instagramBusinessId) { mutableStateOf(settings.instagramBusinessId) }

    var waRecipient by remember { mutableStateOf("") }
    var waMessage by remember { mutableStateOf("") }
    var useWaCloudApi by remember { mutableStateOf(false) }

    var igCaption by remember { mutableStateOf("") }
    var igPublicImageUrl by remember { mutableStateOf("") }
    var useIgGraphApi by remember { mutableStateOf(false) }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Google Account & Firebase Firestore Sync Card
        if (cloudViewModel != null) {
            item {
                val profile = (cloudProfileState as? CloudUiState.Success)?.data
                val taskCount = (cloudTasksState as? CloudUiState.Success)?.data?.size
                val msgCount = (cloudMessagesState as? CloudUiState.Success)?.data?.size
                val logCount = (cloudLogsState as? CloudUiState.Success)?.data?.size
                val syncError = (cloudProfileState as? CloudUiState.Error)?.message
                    ?: (cloudTasksState as? CloudUiState.Error)?.message
                    ?: (cloudMessagesState as? CloudUiState.Error)?.message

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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (!userPhotoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = userPhotoUrl,
                                        contentDescription = "Google account avatar",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = ElectricCyan.copy(alpha = 0.16f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Person,
                                            contentDescription = "Signed-in account",
                                            tint = ElectricCyan,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = profile?.displayName?.ifBlank { userDisplayName }
                                            ?: userDisplayName.ifBlank { "Google Account" },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = profile?.email?.ifBlank { userEmail } ?: userEmail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = (if (syncError == null) EmeraldActive else AmberWarning).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.CloudDone,
                                        contentDescription = null,
                                        tint = if (syncError == null) EmeraldActive else AmberWarning,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (syncError == null) "FIRESTORE ON" else "SYNC ISSUE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (syncError == null) EmeraldActive else AmberWarning
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Cloud Sync: ${taskCount ?: "…"} tasks • ${msgCount ?: "…"} messages • ${logCount ?: "…"} logs",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )

                        if (!syncError.isNullOrBlank()) {
                            Text(
                                text = syncError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // Netlify HTTPS Connection Card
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
                        Icon(Icons.Filled.Hub, null, tint = ElectricCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Netlify Web Dashboard (HTTPS)", style = MaterialTheme.typography.titleLarge)
                    }

                    Text(
                        text = "Device ID: ${settings.deviceId.ifBlank { "initializing…" }} • Last sync: " +
                            if (settings.lastSyncTimestamp > 0) timeFormat.format(Date(settings.lastSyncTimestamp)) else "Never",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = netlifyUrl,
                        onValueChange = { netlifyUrl = it },
                        label = { Text("Netlify HTTPS Base URL") },
                        placeholder = { Text("https://your-agent-dashboard.netlify.app") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("netlify_url_input")
                    )

                    OutlinedTextField(
                        value = bearerToken,
                        onValueChange = { bearerToken = it },
                        label = { Text("Dashboard Sync Bearer Token") },
                        leadingIcon = { Icon(Icons.Filled.Lock, null) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("netlify_token_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.saveNetlifyConfig(netlifyUrl, bearerToken) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_netlify_config_button")
                        ) {
                            Text("Save HTTPS Config")
                        }
                        Button(
                            onClick = { viewModel.requestDashboardSyncWithConfirmation() },
                            enabled = !isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_netlify_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.CloudSync, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync Now")
                            }
                        }
                    }
                }
            }
        }

        // Pending Remote Commands from Web Dashboard
        if (remoteCommands.isNotEmpty()) {
            item {
                Text(
                    text = "Remote Commands from Netlify (${remoteCommands.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = ElectricCyan
                )
            }
            items(remoteCommands, key = { it.commandId }) { cmd ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${cmd.actionType} -> ${cmd.target}", style = MaterialTheme.typography.titleMedium)
                            Text(cmd.payload, style = MaterialTheme.typography.bodyMedium)
                        }
                        Button(onClick = { viewModel.executeRemoteCommandWithSafetyGate(cmd) }) {
                            Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Review")
                        }
                    }
                }
            }
        }

        // Official WhatsApp Integration (Intent + Cloud API)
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
                        Icon(Icons.Filled.Message, null, tint = EmeraldActive)
                        Spacer(Modifier.width(8.dp))
                        Text("WhatsApp Official Integration", style = MaterialTheme.typography.titleLarge)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use Meta WhatsApp Cloud API (Netlify)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useWaCloudApi, onCheckedChange = { useWaCloudApi = it })
                    }
                    if (useWaCloudApi) {
                        OutlinedTextField(
                            value = waPhoneId,
                            onValueChange = { waPhoneId = it },
                            label = { Text("Meta Phone Number ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = waRecipient,
                        onValueChange = { waRecipient = it },
                        label = { Text("Recipient phone (with country code)") },
                        placeholder = { Text("+919876543210") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = waMessage,
                        onValueChange = { waMessage = it },
                        label = { Text("Message text") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (useWaCloudApi) viewModel.saveMetaIds(waPhoneId, igBusinessId)
                            viewModel.requestWhatsAppConfirmation(
                                recipientName = waRecipient.ifBlank { "WhatsApp" },
                                phoneNumber = waRecipient,
                                message = waMessage.ifBlank { "Namaste from AI Mobile Agent 2.0" },
                                useCloudApi = useWaCloudApi
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prepare_whatsapp_button")
                    ) {
                        Text("Review & Send WhatsApp (Confirm Required)")
                    }
                }
            }
        }

        // Official Instagram Integration (Share Intent + Graph API)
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
                        Icon(Icons.Filled.Share, null, tint = ElectricCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Instagram Official Integration", style = MaterialTheme.typography.titleLarge)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use Instagram Graph API (Business)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useIgGraphApi, onCheckedChange = { useIgGraphApi = it })
                    }
                    if (useIgGraphApi) {
                        OutlinedTextField(
                            value = igBusinessId,
                            onValueChange = { igBusinessId = it },
                            label = { Text("Instagram Business User ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = igPublicImageUrl,
                            onValueChange = { igPublicImageUrl = it },
                            label = { Text("Public HTTPS Image URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = igCaption,
                        onValueChange = { igCaption = it },
                        label = { Text("Post caption") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (useIgGraphApi) viewModel.saveMetaIds(waPhoneId, igBusinessId)
                            viewModel.requestInstagramConfirmation(
                                caption = igCaption.ifBlank { "Posted via AI Mobile Agent 2.0" },
                                useGraphApi = useIgGraphApi,
                                imagePublicUrl = igPublicImageUrl
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prepare_instagram_button")
                    ) {
                        Text("Review & Publish Instagram (Confirm Required)")
                    }
                }
            }
        }

        // Audit Activity Log
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.History, null, tint = ElectricCyan)
                Spacer(Modifier.width(8.dp))
                Text("Action Audit Log (${logs.size})", style = MaterialTheme.typography.titleLarge)
            }
        }

        items(logs.take(15), key = { it.id }) { log ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${log.category} • ${log.status}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        text = timeFormat.format(Date(log.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
