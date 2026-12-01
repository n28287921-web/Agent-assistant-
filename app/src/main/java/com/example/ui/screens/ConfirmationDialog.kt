package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.PendingAction
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldActive

@Composable
fun SafetyConfirmationDialog(
    action: PendingAction,
    onConfirm: (editedText: String?) -> Unit,
    onCancel: () -> Unit
) {
    val initialEditable = when (action) {
        is PendingAction.ConfirmWhatsApp -> action.message
        is PendingAction.ConfirmPhoneCall -> action.phoneNumber
        is PendingAction.ConfirmInstagramShare -> action.caption
        else -> null
    }
    var editableValue by remember(action) { mutableStateOf(initialEditable.orEmpty()) }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = "Action confirmation required",
                tint = AmberWarning,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = action.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = AmberWarning.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = action.warningNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                when (action) {
                    is PendingAction.ConfirmWhatsApp -> {
                        Text(
                            text = "Recipient: ${action.recipientName}" +
                                if (action.phoneNumber.isNotBlank()) " (${action.phoneNumber})" else "",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (action.mediaUri != null) {
                            AsyncImage(
                                model = action.mediaUri,
                                contentDescription = "Attached WhatsApp photo",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                        OutlinedTextField(
                            value = editableValue,
                            onValueChange = { editableValue = it },
                            label = { Text("Message to send") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_whatsapp_message_input")
                        )
                    }

                    is PendingAction.ConfirmPhoneCall -> {
                        Text(
                            text = "Contact: ${action.contactName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = editableValue,
                            onValueChange = { editableValue = it },
                            label = { Text("Phone number") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_call_number_input")
                        )
                    }

                    is PendingAction.ConfirmInstagramShare -> {
                        if (action.imageUri != null) {
                            AsyncImage(
                                model = action.imageUri,
                                contentDescription = "Photo to share on Instagram",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                        OutlinedTextField(
                            value = editableValue,
                            onValueChange = { editableValue = it },
                            label = { Text("Instagram caption") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_instagram_caption_input")
                        )
                    }

                    is PendingAction.ConfirmAccessibilityAction -> {
                        Text(
                            text = "Action: ${action.actionLabel}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = action.description,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    is PendingAction.ConfirmDashboardUpload -> {
                        Text(
                            text = action.summary,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = action.payloadPreview,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(if (initialEditable != null) editableValue else null)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldActive,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("safety_confirm_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Confirm & Execute")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.testTag("safety_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
