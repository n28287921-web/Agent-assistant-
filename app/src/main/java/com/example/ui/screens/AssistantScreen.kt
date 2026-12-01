package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.system.DeviceActionExecutor
import com.example.ui.AgentUiState
import com.example.ui.AgentViewModel
import com.example.ui.theme.AssistantRose
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeuralViolet

@Composable
fun AssistantScreen(
    viewModel: AgentViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionSnapshot.collectAsStateWithLifecycle()
    val selectedUri by viewModel.selectedImageUri.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceManager.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceManager.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceManager.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceManager.voiceError.collectAsStateWithLifecycle()
    val activeVoiceInfo by viewModel.voiceManager.activeVoiceInfo.collectAsStateWithLifecycle()
    val contacts by viewModel.contactMatches.collectAsStateWithLifecycle()
    val apps by viewModel.launchableApps.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemState()
        if (granted) viewModel.startVoiceCommand()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.onPhotoSelected(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            viewModel.onPhotoSelected(pendingCameraUri)
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemState()
        if (granted) {
            val uri = DeviceActionExecutor.createCameraPhotoUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    val quickPrompts = remember {
        listOf(
            "Namaste, aaj ka schedule kya hai?",
            "Open WhatsApp",
            "WhatsApp par Rahul ko message bhejo Hi",
            "Instagram kholo",
            "Summarize my notifications",
            "Sync with Netlify dashboard"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Hero Banner + Bilingual Female Voice Orb
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_agent_banner),
                            contentDescription = "AI Mobile Agent 2.0 neural banner",
                            contentScale = ContentScale.Crop,
                            alpha = 0.42f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.55f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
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
                                    VoiceAvatarOrb(
                                        isListening = isListening,
                                        isSpeaking = isSpeaking,
                                        onClick = {
                                            if (isListening) {
                                                viewModel.voiceManager.stopListening()
                                            } else if (permissions.microphoneGranted) {
                                                viewModel.startVoiceCommand()
                                            } else {
                                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = "AI Mobile Agent 2.0",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when {
                                                isListening -> "Listening… ${partialTranscript.ifBlank { "Speak Hindi or English" }}"
                                                isSpeaking -> "Speaking (Female Assistant)…"
                                                else -> "Hindi + English Female Assistant"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isListening) ElectricCyan else AssistantRose,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { viewModel.setTtsEnabled(!settings.ttsEnabled) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("toggle_tts_button")
                                ) {
                                    Icon(
                                        imageVector = if (settings.ttsEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                        contentDescription = if (settings.ttsEnabled) "Mute voice replies" else "Enable voice replies",
                                        tint = if (settings.ttsEnabled) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Language mode selector + status
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("AUTO" to "Auto HI+EN", "HI" to "हिंदी", "EN" to "English").forEach { (code, label) ->
                                    FilterChip(
                                        selected = settings.voiceLanguageMode == code,
                                        onClick = { viewModel.setVoiceLanguageMode(code) },
                                        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                                        modifier = Modifier.testTag("lang_chip_${code.lowercase()}")
                                    )
                                }
                            }

                            Text(
                                text = activeVoiceInfo,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Voice error notice if any
            if (!voiceError.isNullOrBlank()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = voiceError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.voiceManager.clearError() }) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            // Quick Bilingual Voice & App Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickPrompts) { sample ->
                        AssistChip(
                            onClick = { viewModel.submitUserPrompt(sample) },
                            label = { Text(sample, maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = ElectricCyan
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    }
                }
            }

            // Quick Installed Apps & Contacts Strip
            if (apps.isNotEmpty() || contacts.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (apps.isNotEmpty()) {
                            Text(
                                text = "Quick App Launch",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(apps.take(10)) { app ->
                                    AssistChip(
                                        onClick = { viewModel.launchApp(app.label) },
                                        label = { Text(app.label, maxLines = 1) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Launch,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                        if (contacts.isNotEmpty()) {
                            Text(
                                text = "Contacts Quick Call / WhatsApp (Confirm Required)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(contacts.take(8)) { contact ->
                                    AssistChip(
                                        onClick = {
                                            viewModel.requestCallConfirmation(contact.name, contact.phoneNumber)
                                        },
                                        label = { Text(contact.name, maxLines = 1) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Call,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = EmeraldActive
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Attached Photo Card (Camera / Photo Picker)
            if (selectedUri != null) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = selectedUri,
                                        contentDescription = "Selected photo preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("Photo Ready", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Analyze with Gemini or share after confirmation",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.clearSelectedPhoto() }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove attached photo")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(
                                    onClick = { viewModel.analyzeAttachedPhoto() },
                                    label = { Text("Analyze Vision") },
                                    leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("analyze_photo_chip")
                                )
                                AssistChip(
                                    onClick = {
                                        viewModel.requestInstagramConfirmation(
                                            caption = "Shared via AI Mobile Agent 2.0"
                                        )
                                    },
                                    label = { Text("Instagram") },
                                    leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("share_instagram_chip")
                                )
                                AssistChip(
                                    onClick = {
                                        viewModel.requestWhatsAppConfirmation(
                                            recipientName = "WhatsApp Contact",
                                            phoneNumber = "",
                                            message = "Check out this photo!"
                                        )
                                    },
                                    label = { Text("WhatsApp") },
                                    leadingIcon = { Icon(Icons.Filled.Image, null, Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("share_whatsapp_chip")
                                )
                            }
                        }
                    }
                }
            }

            // Empty Chat Hint
            if (messages.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Namaste! Main aapki AI Mobile Agent 2.0 hoon.",
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan
                            )
                            Text(
                                text = "Tap the glowing orb to speak in Hindi or English, attach a photo for Gemini Vision, or ask me to open apps, draft WhatsApp/Instagram posts, or place confirmed calls.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Chat History
            items(messages, key = { it.id }) { msg ->
                ChatBubble(msg)
            }

            // Streaming / Processing Indicator
            when (val state = uiState) {
                is AgentUiState.Processing -> {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Gemini AI thinking…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricCyan
                            )
                        }
                    }
                }
                is AgentUiState.Streaming -> {
                    item {
                        ChatBubble(
                            ChatMessageEntity(
                                role = "ASSISTANT",
                                text = state.partialText,
                                actionTag = "STREAMING"
                            )
                        )
                    }
                }
                is AgentUiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
                AgentUiState.Idle -> Unit
            }
        }

        // Bottom Composer Row (Camera + Photo Picker + Text Input + Mic + Send)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = {
                        if (permissions.cameraGranted) {
                            val uri = DeviceActionExecutor.createCameraPhotoUri(context)
                            pendingCameraUri = uri
                            takePictureLauncher.launch(uri)
                        } else {
                            cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("camera_button")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = "Capture photo with camera")
                }

                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("photo_picker_button")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = "Pick photo securely")
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask in Hindi or English…", maxLines = 1) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("agent_command_input")
                )

                Spacer(Modifier.width(6.dp))

                FilledIconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            val query = inputText
                            inputText = ""
                            viewModel.submitUserPrompt(query)
                        } else if (isListening) {
                            viewModel.voiceManager.stopListening()
                        } else if (permissions.microphoneGranted) {
                            viewModel.startVoiceCommand()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) AssistantRose else ElectricCyan,
                        contentColor = Color(0xFF06101E)
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mic_or_send_button")
                ) {
                    Icon(
                        imageVector = when {
                            inputText.isNotBlank() -> Icons.AutoMirrored.Filled.Send
                            isListening -> Icons.Filled.Stop
                            else -> Icons.Filled.Mic
                        },
                        contentDescription = if (inputText.isNotBlank()) "Send command" else "Speak voice command"
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceAvatarOrb(
    isListening: Boolean,
    isSpeaking: Boolean,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening || isSpeaking) 1.16f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 650 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val ringColor = when {
        isListening -> ElectricCyan
        isSpeaking -> AssistantRose
        else -> NeuralViolet
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(66.dp)
            .scale(pulse)
            .clip(CircleShape)
            .border(2.dp, ringColor, CircleShape)
            .clickable(onClick = onClick)
            .testTag("voice_orb_button")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_assistant_orb),
            contentDescription = "Tap to speak to Hindi and English female voice assistant",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
        )
        AnimatedVisibility(visible = isListening || isSpeaking) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(22.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .padding(3.dp)
            )
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessageEntity) {
    val isUser = message.role == "USER"
    Row(
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!message.actionTag.isNullOrBlank()) {
                    Text(
                        text = message.actionTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) ElectricCyan else AssistantRose
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
