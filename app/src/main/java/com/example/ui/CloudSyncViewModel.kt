package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.AgentCloudLog
import com.example.data.firebase.AgentCloudMessage
import com.example.data.firebase.AgentCloudTask
import com.example.data.firebase.FirestoreAgentRepository
import com.example.data.firebase.OperationType
import com.example.data.firebase.UserProfile
import com.example.data.firebase.logFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

class CloudSyncViewModel(
    private val repository: FirestoreAgentRepository,
    val currentUserId: String
) : ViewModel() {

    private val _syncNotice = MutableStateFlow<String?>(null)
    val syncNotice: StateFlow<String?> = _syncNotice.asStateFlow()

    val profileState: StateFlow<CloudUiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, CloudUiState<UserProfile?>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreError == null) {
                    throw error
                }
                val resolved = firestoreError ?: error
                logFirestoreError(resolved, OperationType.GET, "users/$currentUserId")
                emit(CloudUiState.Error(resolved.message ?: "Failed to load profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CloudUiState.Loading)

    val cloudTasksState: StateFlow<CloudUiState<List<AgentCloudTask>>> =
        repository.observeTasks(currentUserId)
            .map<List<AgentCloudTask>, CloudUiState<List<AgentCloudTask>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreError == null) {
                    throw error
                }
                val resolved = firestoreError ?: error
                logFirestoreError(resolved, OperationType.LIST, "users/$currentUserId/tasks")
                emit(CloudUiState.Error(resolved.message ?: "Failed to sync cloud tasks"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CloudUiState.Loading)

    val cloudMessagesState: StateFlow<CloudUiState<List<AgentCloudMessage>>> =
        repository.observeMessages(currentUserId)
            .map<List<AgentCloudMessage>, CloudUiState<List<AgentCloudMessage>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreError == null) {
                    throw error
                }
                val resolved = firestoreError ?: error
                logFirestoreError(resolved, OperationType.LIST, "users/$currentUserId/messages")
                emit(CloudUiState.Error(resolved.message ?: "Failed to sync cloud messages"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CloudUiState.Loading)

    val cloudLogsState: StateFlow<CloudUiState<List<AgentCloudLog>>> =
        repository.observeLogs(currentUserId)
            .map<List<AgentCloudLog>, CloudUiState<List<AgentCloudLog>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreError == null) {
                    throw error
                }
                val resolved = firestoreError ?: error
                logFirestoreError(resolved, OperationType.LIST, "users/$currentUserId/logs")
                emit(CloudUiState.Error(resolved.message ?: "Failed to sync cloud logs"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CloudUiState.Loading)

    init {
        viewModelScope.launch {
            repository.upsertUserProfile().onFailure { err ->
                _syncNotice.value = err.localizedMessage ?: "Could not initialize cloud profile."
            }
        }
    }

    fun dismissNotice() {
        _syncNotice.value = null
    }

    fun syncLanguagePreference(languageCode: String) {
        viewModelScope.launch {
            repository.updatePreferredLanguage(languageCode).onFailure { err ->
                _syncNotice.value = err.localizedMessage ?: "Cloud language update failed."
            }
        }
    }

    fun syncTaskCreatedOrUpdated(
        localTaskId: Long,
        title: String,
        actionType: String,
        payload: String,
        scheduleType: String,
        status: String,
        resultSummary: String? = null
    ) {
        viewModelScope.launch {
            repository.upsertTask(
                taskId = "task_$localTaskId",
                title = title,
                actionType = actionType,
                payload = payload,
                scheduleType = scheduleType,
                status = status,
                resultSummary = resultSummary
            ).onFailure { err ->
                _syncNotice.value = err.localizedMessage ?: "Cloud task sync failed."
            }
        }
    }

    fun syncTaskStatus(localTaskId: Long, status: String, resultSummary: String? = null) {
        viewModelScope.launch {
            repository.updateTaskStatus(
                taskId = "task_$localTaskId",
                status = status,
                resultSummary = resultSummary
            ).onFailure { err ->
                _syncNotice.value = err.localizedMessage ?: "Cloud task status update failed."
            }
        }
    }

    fun syncTaskDeleted(localTaskId: Long) {
        viewModelScope.launch {
            repository.deleteTask("task_$localTaskId").onFailure { err ->
                _syncNotice.value = err.localizedMessage ?: "Cloud task deletion failed."
            }
        }
    }

    fun syncMessageAdded(role: String, text: String, languageCode: String, actionTag: String? = null) {
        viewModelScope.launch {
            repository.addMessage(role, text, languageCode, actionTag).onFailure { err ->
                _syncNotice.value = err.localizedMessage ?: "Cloud message sync failed."
            }
        }
    }

    fun clearCloudMessages() {
        viewModelScope.launch {
            repository.clearMessages().onFailure { err ->
                _syncNotice.value = err.localizedMessage ?: "Failed to clear cloud chat history."
            }
        }
    }

    fun syncLogAdded(category: String, summary: String, status: String) {
        viewModelScope.launch {
            repository.addLog(category, summary, status)
        }
    }
}
