package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.ai.AgentIntentType
import com.example.ai.GeminiAgentEngine
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AgentDatabase
import com.example.data.local.AgentPreferences
import com.example.data.local.AgentSettings
import com.example.data.local.AutomationTaskEntity
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ChatMessageEntity
import com.example.network.AgentSyncRequest
import com.example.network.InstagramPublishRequest
import com.example.network.NetlifyClientFactory
import com.example.network.RemoteDashboardCommand
import com.example.network.SyncNotificationItem
import com.example.network.SyncTaskItem
import com.example.network.WhatsAppCloudRequest
import com.example.services.AgentAccessibilityService
import com.example.services.AgentNotificationListenerService
import com.example.system.ContactMatch
import com.example.system.DeviceActionExecutor
import com.example.system.InstalledAppInfo
import com.example.system.PermissionInspector
import com.example.system.PermissionStatusSnapshot
import com.example.voice.BilingualVoiceManager
import com.example.worker.AutomationTaskWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "AgentViewModel"

sealed interface CloudMirrorEvent {
    data class LanguageChanged(val languageCode: String) : CloudMirrorEvent
    data class MessageAdded(
        val role: String,
        val text: String,
        val languageCode: String,
        val actionTag: String? = null
    ) : CloudMirrorEvent
    data object MessagesCleared : CloudMirrorEvent
    data class TaskUpserted(
        val localTaskId: Long,
        val title: String,
        val actionType: String,
        val payload: String,
        val scheduleType: String,
        val status: String
    ) : CloudMirrorEvent
    data class TaskStatusUpdated(
        val localTaskId: Long,
        val status: String,
        val resultSummary: String? = null
    ) : CloudMirrorEvent
    data class TaskDeleted(val localTaskId: Long) : CloudMirrorEvent
    data class LogAdded(
        val category: String,
        val summary: String,
        val status: String
    ) : CloudMirrorEvent
}

sealed interface AgentUiState {
    data object Idle : AgentUiState
    data object Processing : AgentUiState
    data class Streaming(val partialText: String) : AgentUiState
    data class Error(val message: String) : AgentUiState
}

class AgentViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val dao = AgentDatabase.getInstance(appContext).agentDao()
    private val prefs = AgentPreferences(appContext)
    private val gemini = GeminiAgentEngine()
    val voiceManager = BilingualVoiceManager(appContext)
    private val workManager = WorkManager.getInstance(appContext)

    private val _uiState = MutableStateFlow<AgentUiState>(AgentUiState.Idle)
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    private val _permissionSnapshot = MutableStateFlow(PermissionInspector.inspect(appContext))
    val permissionSnapshot: StateFlow<PermissionStatusSnapshot> = _permissionSnapshot.asStateFlow()

    private val _pendingAction = MutableStateFlow<PendingAction?>(null)
    val pendingAction: StateFlow<PendingAction?> = _pendingAction.asStateFlow()

    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri.asStateFlow()

    private val _selectedBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedBitmap: StateFlow<Bitmap?> = _selectedBitmap.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _remoteCommands = MutableStateFlow<List<RemoteDashboardCommand>>(emptyList())
    val remoteCommands: StateFlow<List<RemoteDashboardCommand>> = _remoteCommands.asStateFlow()

    private val _contactMatches = MutableStateFlow<List<ContactMatch>>(emptyList())
    val contactMatches: StateFlow<List<ContactMatch>> = _contactMatches.asStateFlow()

    private val _launchableApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val launchableApps: StateFlow<List<InstalledAppInfo>> = _launchableApps.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _cloudEvents = MutableSharedFlow<CloudMirrorEvent>(extraBufferCapacity = 64)
    val cloudEvents: SharedFlow<CloudMirrorEvent> = _cloudEvents.asSharedFlow()

    val settings: StateFlow<AgentSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AgentSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = dao.observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tasks: StateFlow<List<AutomationTaskEntity>> = dao.observeTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<CapturedNotificationEntity>> = dao.observeNotifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<ActivityLogEntity>> = dao.observeLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accessibilityActive: StateFlow<Boolean> = AgentAccessibilityService.isServiceActive
    val notificationServiceActive: StateFlow<Boolean> = AgentNotificationListenerService.isConnected
    val activePackageName: StateFlow<String> = AgentAccessibilityService.activePackageName

    init {
        viewModelScope.launch {
            prefs.ensureDeviceId()
            refreshSystemState()
        }
    }

    fun refreshSystemState() {
        _permissionSnapshot.value = PermissionInspector.inspect(appContext)
        viewModelScope.launch(Dispatchers.IO) {
            _launchableApps.value = DeviceActionExecutor.getLaunchableApps(appContext).take(24)
            if (_permissionSnapshot.value.contactsGranted) {
                _contactMatches.value = DeviceActionExecutor.searchContacts(appContext, "")
            }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun setVoiceLanguageMode(mode: String) {
        viewModelScope.launch {
            prefs.updateVoiceLanguage(mode)
            _cloudEvents.tryEmit(CloudMirrorEvent.LanguageChanged(mode))
            _statusBanner.value = when (mode) {
                "HI" -> "Voice set to Hindi (Female)"
                "EN" -> "Voice set to English (Female)"
                else -> "Voice set to Bilingual Auto (Hindi + English)"
            }
        }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateTtsEnabled(enabled)
            if (!enabled) voiceManager.stopSpeaking()
        }
    }

    fun startVoiceCommand() {
        if (!_permissionSnapshot.value.microphoneGranted) {
            _statusBanner.value = "Please grant Microphone permission in the Permissions tab first."
            return
        }
        val mode = settings.value.voiceLanguageMode
        voiceManager.startListening(languageMode = mode) { transcript ->
            submitUserPrompt(transcript, fromVoice = true)
        }
    }

    fun onPhotoSelected(uri: Uri?) {
        if (uri == null) return
        _selectedImageUri.value = uri
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { decodeScaledBitmap(uri) }
                .onSuccess { bmp -> _selectedBitmap.value = bmp }
                .onFailure { e ->
                    Log.e(TAG, "Failed to decode image", e)
                    _statusBanner.value = "Could not load selected image."
                }
        }
    }

    fun clearSelectedPhoto() {
        _selectedImageUri.value = null
        _selectedBitmap.value = null
    }

    fun analyzeAttachedPhoto(question: String = "") {
        val bmp = _selectedBitmap.value ?: run {
            _statusBanner.value = "Select or capture a photo first."
            return
        }
        viewModelScope.launch {
            val langMode = settings.value.voiceLanguageMode
            val userText = question.ifBlank { "Analyze attached photo and draft caption" }
            dao.insertMessage(ChatMessageEntity(role = "USER", text = userText, languageCode = langMode))
            _cloudEvents.tryEmit(CloudMirrorEvent.MessageAdded("USER", userText, langMode))
            _uiState.value = AgentUiState.Processing
            try {
                val reply = gemini.analyzeImage(bmp, question, langMode)
                dao.insertMessage(
                    ChatMessageEntity(
                        role = "ASSISTANT",
                        text = reply,
                        languageCode = langMode,
                        actionTag = "VISION"
                    )
                )
                _cloudEvents.tryEmit(CloudMirrorEvent.MessageAdded("ASSISTANT", reply, langMode, "VISION"))
                _uiState.value = AgentUiState.Idle
                if (settings.value.ttsEnabled) voiceManager.speak(reply, langMode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TimeoutCancellationException) {
                _uiState.value = AgentUiState.Error("Vision analysis timed out. Please retry.")
            } catch (e: Exception) {
                Log.e(TAG, "Image analysis failed", e)
                _uiState.value = AgentUiState.Error(e.localizedMessage ?: "Vision analysis failed.")
            }
        }
    }

    fun submitUserPrompt(rawPrompt: String, fromVoice: Boolean = false) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return

        viewModelScope.launch {
            val currentSettings = settings.value
            val actionTag = if (fromVoice) "VOICE" else null
            dao.insertMessage(
                ChatMessageEntity(
                    role = "USER",
                    text = prompt,
                    languageCode = currentSettings.voiceLanguageMode,
                    actionTag = actionTag
                )
            )
            _cloudEvents.tryEmit(
                CloudMirrorEvent.MessageAdded("USER", prompt, currentSettings.voiceLanguageMode, actionTag)
            )

            // If an image is attached and user didn't explicitly ask to share, run multimodal Vision Q&A
            if (_selectedBitmap.value != null &&
                !prompt.contains("instagram", ignoreCase = true) &&
                !prompt.contains("whatsapp", ignoreCase = true)
            ) {
                analyzeAttachedPhoto(prompt)
                return@launch
            }

            _uiState.value = AgentUiState.Processing
            try {
                val activeCtx = buildString {
                    val pkg = activePackageName.value
                    if (pkg.isNotBlank()) append("Package=$pkg; ")
                    val labels = AgentAccessibilityService.instance?.captureVisibleLabels(10).orEmpty()
                    if (labels.isNotEmpty()) append("Visible=${labels.joinToString(", ")}")
                }

                val plan = gemini.parseCommand(
                    userPrompt = prompt,
                    preferredLanguageMode = currentSettings.voiceLanguageMode,
                    activeScreenContext = activeCtx
                )

                var finalReply = plan.assistantReply
                if (plan.intentType == AgentIntentType.CHAT) {
                    // Use streaming reply for rich conversational responses
                    val streamSb = StringBuilder()
                    gemini.streamChatReply(prompt, currentSettings.voiceLanguageMode).collect { partial ->
                        streamSb.clear()
                        streamSb.append(partial)
                        _uiState.value = AgentUiState.Streaming(partial)
                    }
                    if (streamSb.isNotBlank()) finalReply = streamSb.toString()
                }

                dao.insertMessage(
                    ChatMessageEntity(
                        role = "ASSISTANT",
                        text = finalReply,
                        languageCode = plan.detectedLanguage,
                        actionTag = plan.intentType.name
                    )
                )
                _cloudEvents.tryEmit(
                    CloudMirrorEvent.MessageAdded(
                        role = "ASSISTANT",
                        text = finalReply,
                        languageCode = plan.detectedLanguage,
                        actionTag = plan.intentType.name
                    )
                )
                _uiState.value = AgentUiState.Idle

                if (currentSettings.ttsEnabled) {
                    voiceManager.speak(finalReply, plan.detectedLanguage)
                }

                handlePlannedIntent(plan.intentType, plan.targetAppOrContact, plan.messageOrCaption)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TimeoutCancellationException) {
                _uiState.value = AgentUiState.Error("Gemini request timed out after 45s. Please try again.")
            } catch (e: Exception) {
                Log.e(TAG, "Command processing failed", e)
                _uiState.value = AgentUiState.Error(
                    e.localizedMessage ?: "Gemini AI failed to process request."
                )
            }
        }
    }

    private suspend fun handlePlannedIntent(
        intent: AgentIntentType,
        target: String,
        payload: String
    ) {
        when (intent) {
            AgentIntentType.CHAT -> Unit
            AgentIntentType.LAUNCH_APP -> {
                val res = DeviceActionExecutor.launchAppByName(appContext, target)
                res.onSuccess { msg ->
                    _statusBanner.value = msg
                    logEvent("APP_LAUNCH", msg, "SUCCESS")
                }.onFailure { err ->
                    _statusBanner.value = err.message ?: "Unable to launch $target"
                    logEvent("APP_LAUNCH", err.message ?: "Failed", "ERROR")
                }
            }
            AgentIntentType.WHATSAPP_MESSAGE -> {
                val contact = resolveContactOrNumber(target)
                _pendingAction.value = PendingAction.ConfirmWhatsApp(
                    recipientName = contact.first,
                    phoneNumber = contact.second,
                    message = payload.ifBlank { "Namaste!" },
                    mediaUri = _selectedImageUri.value,
                    useCloudApi = false
                )
            }
            AgentIntentType.PHONE_CALL -> {
                val contact = resolveContactOrNumber(target)
                _pendingAction.value = PendingAction.ConfirmPhoneCall(
                    contactName = contact.first,
                    phoneNumber = contact.second
                )
            }
            AgentIntentType.INSTAGRAM_SHARE -> {
                _pendingAction.value = PendingAction.ConfirmInstagramShare(
                    caption = payload.ifBlank { "Shared via AI Mobile Agent 2.0" },
                    imageUri = _selectedImageUri.value
                )
            }
            AgentIntentType.CAMERA_ANALYZE -> {
                _statusBanner.value = "Tap the Camera button to capture a photo for Gemini Vision."
            }
            AgentIntentType.PICK_PHOTO -> {
                _statusBanner.value = "Tap the Photo button to pick an image securely."
            }
            AgentIntentType.CREATE_TASK -> {
                scheduleAutomationTask(
                    title = target.ifBlank { "AI Scheduled Task" },
                    actionType = "REMINDER",
                    payload = payload.ifBlank { target },
                    scheduleType = "ONE_TIME"
                )
            }
            AgentIntentType.UI_AUTOMATION -> {
                val normalized = target.uppercase()
                val actionType = when {
                    normalized.contains("BACK") -> "GLOBAL_BACK"
                    normalized.contains("HOME") -> "GLOBAL_HOME"
                    normalized.contains("RECENT") -> "GLOBAL_RECENTS"
                    else -> "CLICK_TEXT"
                }
                _pendingAction.value = PendingAction.ConfirmAccessibilityAction(
                    actionLabel = target.ifBlank { "UI Action" },
                    description = payload.ifBlank { "Perform accessibility action: $target" },
                    actionType = actionType,
                    targetText = target
                )
            }
            AgentIntentType.SUMMARIZE_NOTIFICATIONS -> summarizeNotificationsWithGemini()
            AgentIntentType.SYNC_DASHBOARD -> requestDashboardSyncWithConfirmation()
        }
    }

    private suspend fun resolveContactOrNumber(query: String): Pair<String, String> {
        val clean = query.trim()
        if (clean.count { it.isDigit() } >= 6) {
            return clean to clean
        }
        val matches = withContext(Dispatchers.IO) {
            DeviceActionExecutor.searchContacts(appContext, clean)
        }
        val first = matches.firstOrNull()
        return if (first != null) {
            first.name to first.phoneNumber
        } else {
            clean.ifBlank { "Contact" } to ""
        }
    }

    fun requestWhatsAppConfirmation(
        recipientName: String,
        phoneNumber: String,
        message: String,
        useCloudApi: Boolean = false
    ) {
        _pendingAction.value = PendingAction.ConfirmWhatsApp(
            recipientName = recipientName.ifBlank { phoneNumber },
            phoneNumber = phoneNumber,
            message = message,
            mediaUri = _selectedImageUri.value,
            useCloudApi = useCloudApi
        )
    }

    fun requestCallConfirmation(contactName: String, phoneNumber: String) {
        _pendingAction.value = PendingAction.ConfirmPhoneCall(
            contactName = contactName.ifBlank { phoneNumber },
            phoneNumber = phoneNumber
        )
    }

    fun requestInstagramConfirmation(
        caption: String,
        useGraphApi: Boolean = false,
        imagePublicUrl: String = ""
    ) {
        _pendingAction.value = PendingAction.ConfirmInstagramShare(
            caption = caption,
            imageUri = _selectedImageUri.value,
            useGraphApi = useGraphApi,
            imagePublicUrl = imagePublicUrl
        )
    }

    fun requestAccessibilityConfirmation(actionLabel: String, actionType: String, targetText: String = "") {
        _pendingAction.value = PendingAction.ConfirmAccessibilityAction(
            actionLabel = actionLabel,
            description = "Execute $actionLabel via Accessibility Service",
            actionType = actionType,
            targetText = targetText
        )
    }

    fun requestDashboardSyncWithConfirmation() {
        val taskCount = tasks.value.size
        val notifCount = notifications.value.size
        _pendingAction.value = PendingAction.ConfirmDashboardUpload(
            summary = "Sync device telemetry to Netlify HTTPS backend",
            payloadPreview = "Tasks: $taskCount • Notifications: $notifCount • Device: ${settings.value.deviceId}"
        )
    }

    fun cancelPendingAction() {
        val cancelled = _pendingAction.value ?: return
        _pendingAction.value = null
        viewModelScope.launch {
            logEvent("SAFETY_GATE", "Cancelled: ${cancelled.title}", "CANCELLED")
            _statusBanner.value = "Action cancelled by user."
        }
    }

    fun confirmAndExecutePendingAction(editedText: String? = null) {
        val action = _pendingAction.value ?: return
        _pendingAction.value = null

        viewModelScope.launch {
            when (action) {
                is PendingAction.ConfirmWhatsApp -> {
                    val finalMessage = editedText?.ifBlank { action.message } ?: action.message
                    if (action.useCloudApi) {
                        executeWhatsAppCloudApi(action.phoneNumber, finalMessage)
                    } else {
                        val res = DeviceActionExecutor.launchWhatsAppConfirmed(
                            appContext,
                            action.phoneNumber,
                            finalMessage,
                            action.mediaUri
                        )
                        res.onSuccess {
                            _statusBanner.value = it
                            logEvent("WHATSAPP", "$it (${action.recipientName})", "CONFIRMED")
                        }.onFailure {
                            _statusBanner.value = it.message ?: "WhatsApp unavailable."
                            logEvent("WHATSAPP", it.message ?: "Failed", "ERROR")
                        }
                    }
                }
                is PendingAction.ConfirmPhoneCall -> {
                    val number = editedText?.ifBlank { action.phoneNumber } ?: action.phoneNumber
                    val res = DeviceActionExecutor.placeConfirmedPhoneCall(appContext, number)
                    res.onSuccess {
                        _statusBanner.value = it
                        logEvent("CALL", "$it (${action.contactName})", "CONFIRMED")
                    }.onFailure {
                        _statusBanner.value = it.message ?: "Could not start call."
                        logEvent("CALL", it.message ?: "Failed", "ERROR")
                    }
                }
                is PendingAction.ConfirmInstagramShare -> {
                    val finalCaption = editedText?.ifBlank { action.caption } ?: action.caption
                    if (action.useGraphApi) {
                        executeInstagramGraphApi(action.imagePublicUrl, finalCaption)
                    } else {
                        val res = DeviceActionExecutor.launchInstagramShareConfirmed(
                            appContext,
                            finalCaption,
                            action.imageUri
                        )
                        res.onSuccess {
                            _statusBanner.value = it
                            logEvent("INSTAGRAM", it, "CONFIRMED")
                        }.onFailure {
                            _statusBanner.value = it.message ?: "Instagram share failed."
                            logEvent("INSTAGRAM", it.message ?: "Failed", "ERROR")
                        }
                    }
                }
                is PendingAction.ConfirmAccessibilityAction -> {
                    val svc = AgentAccessibilityService.instance
                    if (svc == null) {
                        _statusBanner.value = "Enable Accessibility Service in Permissions tab first."
                        logEvent("ACCESSIBILITY", "Service not enabled", "ERROR")
                        return@launch
                    }
                    val ok = when (action.actionType) {
                        "GLOBAL_BACK" -> svc.executeGlobalNavigation("BACK")
                        "GLOBAL_HOME" -> svc.executeGlobalNavigation("HOME")
                        "GLOBAL_RECENTS" -> svc.executeGlobalNavigation("RECENTS")
                        "CLICK_TEXT" -> svc.clickNodeWithText(action.targetText)
                        else -> false
                    }
                    val msg = if (ok) "Executed ${action.actionLabel}" else "Target UI element not found."
                    _statusBanner.value = msg
                    logEvent("ACCESSIBILITY", msg, if (ok) "CONFIRMED" else "ERROR")
                }
                is PendingAction.ConfirmDashboardUpload -> {
                    syncWithNetlifyNow()
                }
            }
        }
    }

    private suspend fun executeWhatsAppCloudApi(recipientPhone: String, message: String) {
        val current = settings.value
        if (current.netlifyBaseUrl.isBlank() || current.whatsappPhoneNumberId.isBlank()) {
            _statusBanner.value = "Configure Netlify URL and WhatsApp Phone Number ID in Connect tab."
            return
        }
        runCatching {
            val api = NetlifyClientFactory.create(
                current.netlifyBaseUrl,
                current.netlifyBearerToken,
                current.deviceId
            )
            api.sendWhatsAppCloud(
                WhatsAppCloudRequest(
                    phoneNumberId = current.whatsappPhoneNumberId,
                    recipientPhone = recipientPhone,
                    messageBody = message
                )
            )
        }.onSuccess { resp ->
            _statusBanner.value = resp.message.ifBlank { "WhatsApp Cloud API message sent." }
            logEvent("WHATSAPP", "Cloud API sent to $recipientPhone", "CONFIRMED")
        }.onFailure { e ->
            _statusBanner.value = e.localizedMessage ?: "WhatsApp Cloud API call failed."
            logEvent("WHATSAPP", e.localizedMessage ?: "Cloud API error", "ERROR")
        }
    }

    private suspend fun executeInstagramGraphApi(imageUrl: String, caption: String) {
        val current = settings.value
        if (current.netlifyBaseUrl.isBlank() || current.instagramBusinessId.isBlank() || imageUrl.isBlank()) {
            _statusBanner.value = "Configure Netlify URL, IG Business ID, and HTTPS image URL."
            return
        }
        runCatching {
            val api = NetlifyClientFactory.create(
                current.netlifyBaseUrl,
                current.netlifyBearerToken,
                current.deviceId
            )
            api.publishInstagramGraph(
                InstagramPublishRequest(
                    igUserId = current.instagramBusinessId,
                    imageUrl = imageUrl,
                    caption = caption
                )
            )
        }.onSuccess { resp ->
            _statusBanner.value = resp.message.ifBlank { "Instagram Graph post published." }
            logEvent("INSTAGRAM", "Graph API published", "CONFIRMED")
        }.onFailure { e ->
            _statusBanner.value = e.localizedMessage ?: "Instagram Graph API call failed."
            logEvent("INSTAGRAM", e.localizedMessage ?: "Graph API error", "ERROR")
        }
    }

    fun summarizeNotificationsWithGemini() {
        viewModelScope.launch {
            _uiState.value = AgentUiState.Processing
            try {
                val recent = dao.getRecentNotificationsOnce()
                val lang = settings.value.voiceLanguageMode
                val summary = gemini.summarizeNotifications(recent, lang)
                dao.insertMessage(
                    ChatMessageEntity(
                        role = "ASSISTANT",
                        text = summary,
                        languageCode = lang,
                        actionTag = "NOTIF_DIGEST"
                    )
                )
                _cloudEvents.tryEmit(
                    CloudMirrorEvent.MessageAdded("ASSISTANT", summary, lang, "NOTIF_DIGEST")
                )
                _uiState.value = AgentUiState.Idle
                if (settings.value.ttsEnabled) voiceManager.speak(summary, lang)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = AgentUiState.Error(e.localizedMessage ?: "Summary failed.")
            }
        }
    }

    fun scheduleAutomationTask(
        title: String,
        actionType: String,
        payload: String,
        scheduleType: String
    ) {
        viewModelScope.launch {
            val id = dao.insertTask(
                AutomationTaskEntity(
                    title = title,
                    actionType = actionType,
                    payload = payload,
                    scheduleType = scheduleType,
                    status = "SCHEDULED"
                )
            )

            val constraints = Constraints.Builder()
                .apply {
                    if (actionType == "NETLIFY_SYNC") {
                        setRequiredNetworkType(NetworkType.CONNECTED)
                    }
                }
                .setRequiresBatteryNotLow(scheduleType != "ONE_TIME")
                .build()

            val input = workDataOf(
                AutomationTaskWorker.KEY_TASK_ID to id,
                AutomationTaskWorker.KEY_TASK_TITLE to title,
                AutomationTaskWorker.KEY_ACTION_TYPE to actionType,
                AutomationTaskWorker.KEY_PAYLOAD to payload
            )

            val workId: String
            if (scheduleType == "PERIODIC_15M") {
                val req = PeriodicWorkRequestBuilder<AutomationTaskWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .setInputData(input)
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    "agent_periodic_$id",
                    ExistingPeriodicWorkPolicy.UPDATE,
                    req
                )
                workId = req.id.toString()
            } else {
                val delayMinutes = if (scheduleType == "DAILY") 60L else 0L
                val req = OneTimeWorkRequestBuilder<AutomationTaskWorker>()
                    .setConstraints(constraints)
                    .setInputData(input)
                    .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                    .build()
                workManager.enqueue(req)
                workId = req.id.toString()
            }

            dao.updateTaskWorkId(id, workId)
            _cloudEvents.tryEmit(
                CloudMirrorEvent.TaskUpserted(id, title, actionType, payload, scheduleType, "SCHEDULED")
            )
            logEvent("WORKER", "Scheduled task: $title ($scheduleType)", "SUCCESS")
            _statusBanner.value = "Scheduled \"$title\" via WorkManager."
        }
    }

    fun cancelAutomationTask(task: AutomationTaskEntity) {
        viewModelScope.launch {
            if (task.workRequestId.isNotBlank()) {
                runCatching { workManager.cancelWorkById(UUID.fromString(task.workRequestId)) }
            }
            dao.updateTaskStatus(task.id, "CANCELLED", System.currentTimeMillis(), "Cancelled by user")
            _cloudEvents.tryEmit(
                CloudMirrorEvent.TaskStatusUpdated(task.id, "CANCELLED", "Cancelled by user")
            )
            logEvent("WORKER", "Cancelled task: ${task.title}", "CANCELLED")
        }
    }

    fun deleteAutomationTask(id: Long) {
        viewModelScope.launch {
            dao.deleteTask(id)
            _cloudEvents.tryEmit(CloudMirrorEvent.TaskDeleted(id))
        }
    }

    fun saveNetlifyConfig(baseUrl: String, bearerToken: String) {
        viewModelScope.launch {
            val check = NetlifyClientFactory.validateHttpsBaseUrl(baseUrl)
            if (check.isFailure) {
                _statusBanner.value = check.exceptionOrNull()?.message ?: "Invalid HTTPS URL"
                return@launch
            }
            prefs.updateNetlifyConfig(baseUrl, bearerToken)
            logEvent("NETLIFY", "Saved HTTPS endpoint config", "INFO")
            _statusBanner.value = "Netlify HTTPS config saved."
        }
    }

    fun saveMetaIds(whatsappPhoneId: String, instagramBusinessId: String) {
        viewModelScope.launch {
            prefs.updateMetaIds(whatsappPhoneId, instagramBusinessId)
            _statusBanner.value = "Official Meta API IDs saved."
        }
    }

    fun syncWithNetlifyNow(acknowledgedIds: List<String> = emptyList()) {
        viewModelScope.launch {
            val current = settings.value
            if (current.netlifyBaseUrl.isBlank()) {
                _statusBanner.value = "Enter your Netlify HTTPS URL first."
                return@launch
            }
            _isSyncing.value = true
            runCatching {
                val api = NetlifyClientFactory.create(
                    current.netlifyBaseUrl,
                    current.netlifyBearerToken,
                    current.deviceId
                )
                val perms = PermissionInspector.inspect(appContext).toSummaryMap()
                val taskList = dao.getTasksOnce().take(20).map {
                    SyncTaskItem(it.id, it.title, it.actionType, it.scheduleType, it.status)
                }
                val notifList = dao.getRecentNotificationsOnce().take(15).map {
                    SyncNotificationItem(it.appLabel, it.title, it.content, it.timestamp)
                }
                api.syncAgentState(
                    AgentSyncRequest(
                        deviceId = current.deviceId,
                        deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                        androidVersion = "Android ${Build.VERSION.RELEASE}",
                        appVersion = "2.0",
                        permissionsSummary = perms,
                        tasks = taskList,
                        recentNotifications = notifList,
                        acknowledgedCommandIds = acknowledgedIds
                    )
                )
            }.onSuccess { resp ->
                prefs.updateLastSyncTimestamp(System.currentTimeMillis())
                _remoteCommands.value = resp.pendingCommands
                logEvent("NETLIFY", "Sync OK • ${resp.pendingCommands.size} remote cmd(s)", "SUCCESS")
                _statusBanner.value = resp.message.ifBlank {
                    "Synced with Netlify (${resp.pendingCommands.size} remote command(s))"
                }
            }.onFailure { e ->
                Log.e(TAG, "Netlify sync error", e)
                val msg = e.localizedMessage ?: "HTTPS sync failed"
                logEvent("NETLIFY", msg, "ERROR")
                _statusBanner.value = msg
            }
            _isSyncing.value = false
        }
    }

    fun executeRemoteCommandWithSafetyGate(cmd: RemoteDashboardCommand) {
        when (cmd.actionType.uppercase()) {
            "WHATSAPP" -> requestWhatsAppConfirmation(cmd.target, cmd.target, cmd.payload)
            "CALL" -> requestCallConfirmation(cmd.target, cmd.target)
            "INSTAGRAM" -> requestInstagramConfirmation(cmd.payload)
            "LAUNCH_APP" -> {
                val res = DeviceActionExecutor.launchAppByName(appContext, cmd.target)
                _statusBanner.value = res.getOrElse { it.message ?: "App launch failed" }
            }
            "SPEAK" -> {
                if (settings.value.ttsEnabled) {
                    voiceManager.speak(cmd.payload, settings.value.voiceLanguageMode)
                }
            }
            else -> scheduleAutomationTask(
                title = cmd.target.ifBlank { "Remote Task" },
                actionType = "REMINDER",
                payload = cmd.payload,
                scheduleType = "ONE_TIME"
            )
        }
        // Remove from local pending list and acknowledge on next sync
        _remoteCommands.value = _remoteCommands.value.filterNot { it.commandId == cmd.commandId }
    }

    fun launchApp(appNameOrPackage: String) {
        val res = DeviceActionExecutor.launchAppByName(appContext, appNameOrPackage)
        viewModelScope.launch {
            res.onSuccess { msg ->
                _statusBanner.value = msg
                logEvent("APP_LAUNCH", msg, "SUCCESS")
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Could not open $appNameOrPackage"
                logEvent("APP_LAUNCH", err.message ?: "Failed", "ERROR")
            }
        }
    }

    fun searchContacts(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _contactMatches.value = DeviceActionExecutor.searchContacts(appContext, query)
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            dao.clearMessages()
            _cloudEvents.tryEmit(CloudMirrorEvent.MessagesCleared)
        }
    }

    fun clearNotifications() {
        viewModelScope.launch { dao.clearNotifications() }
    }

    private suspend fun logEvent(category: String, summary: String, status: String) {
        dao.insertLog(ActivityLogEntity(category = category, summary = summary, status = status))
        _cloudEvents.tryEmit(CloudMirrorEvent.LogAdded(category, summary, status))
    }

    private fun decodeScaledBitmap(uri: Uri): Bitmap {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(appContext.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(appContext.contentResolver, uri)
        }
        val maxDim = 1024
        if (raw.width <= maxDim && raw.height <= maxDim) return raw
        val scale = maxDim.toFloat() / maxOf(raw.width, raw.height)
        return Bitmap.createScaledBitmap(
            raw,
            (raw.width * scale).toInt().coerceAtLeast(1),
            (raw.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    override fun onCleared() {
        voiceManager.release()
        super.onCleared()
    }
}
