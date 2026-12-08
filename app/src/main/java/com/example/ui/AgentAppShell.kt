package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.firebase.FirestoreAgentRepository
import com.example.ui.auth.AuthManager
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.DashboardConnectScreen
import com.example.ui.screens.InstallerScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SafetyConfirmationDialog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private data class AgentTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val agentTabs = listOf(
    AgentTab("agent", "Agent", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    AgentTab("installer", "Install", Icons.Filled.SystemUpdate, Icons.Outlined.SystemUpdate),
    AgentTab("automate", "Automate", Icons.Filled.Schedule, Icons.Outlined.Schedule),
    AgentTab("permissions", "Permissions", Icons.Filled.Security, Icons.Outlined.Security),
    AgentTab("connect", "Connect", Icons.Filled.Hub, Icons.Outlined.Hub)
)

@Composable
fun AgentAppShell() {
    val authUser by remember { AuthManager.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = authUser
    if (user == null) {
        AuthScreen()
    } else {
        key(user.uid) {
            AuthenticatedAgentShell(user = user)
        }
    }
}

@Composable
private fun AuthenticatedAgentShell(
    user: FirebaseUser,
    viewModel: AgentViewModel = viewModel(key = user.uid),
    installerViewModel: InstallerViewModel = viewModel(key = user.uid)
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()

    val cloudViewModel: CloudSyncViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(
                    appContext.getString(R.string.firestore_database_id)
                )
                CloudSyncViewModel(
                    repository = FirestoreAgentRepository(db = db),
                    currentUserId = user.uid
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "agent"

    val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val cloudNotice by cloudViewModel.syncNotice.collectAsStateWithLifecycle()
    val cloudTasksState by cloudViewModel.cloudTasksState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Mirror local AgentViewModel events to user-scoped Firestore collections
    LaunchedEffect(user.uid, viewModel, cloudViewModel) {
        viewModel.cloudEvents.collect { event ->
            when (event) {
                is CloudMirrorEvent.LanguageChanged ->
                    cloudViewModel.syncLanguagePreference(event.languageCode)
                is CloudMirrorEvent.MessageAdded ->
                    cloudViewModel.syncMessageAdded(
                        role = event.role,
                        text = event.text,
                        languageCode = event.languageCode,
                        actionTag = event.actionTag
                    )
                CloudMirrorEvent.MessagesCleared ->
                    cloudViewModel.clearCloudMessages()
                is CloudMirrorEvent.TaskUpserted ->
                    cloudViewModel.syncTaskCreatedOrUpdated(
                        localTaskId = event.localTaskId,
                        title = event.title,
                        actionType = event.actionType,
                        payload = event.payload,
                        scheduleType = event.scheduleType,
                        status = event.status
                    )
                is CloudMirrorEvent.TaskStatusUpdated ->
                    cloudViewModel.syncTaskStatus(
                        localTaskId = event.localTaskId,
                        status = event.status,
                        resultSummary = event.resultSummary
                    )
                is CloudMirrorEvent.TaskDeleted ->
                    cloudViewModel.syncTaskDeleted(event.localTaskId)
                is CloudMirrorEvent.LogAdded ->
                    cloudViewModel.syncLogAdded(event.category, event.summary, event.status)
            }
        }
    }

    // Refresh permissions, system services, and APK installation verification on resume
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemState()
                installerViewModel.onResumeRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(banner) {
        val msg = banner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    LaunchedEffect(cloudNotice) {
        val msg = cloudNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            cloudViewModel.dismissNotice()
        }
    }

    pendingAction?.let { action ->
        SafetyConfirmationDialog(
            action = action,
            onConfirm = { edited -> viewModel.confirmAndExecutePendingAction(edited) },
            onCancel = { viewModel.cancelPendingAction() }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        agentTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo("agent") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        agentTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo("agent") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = "agent",
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 860.dp)
                        .align(Alignment.CenterVertically)
                ) {
                    composable("agent") { AssistantScreen(viewModel = viewModel) }
                    composable("installer") { InstallerScreen(viewModel = installerViewModel) }
                    composable("automate") {
                        AutomationScreen(
                            viewModel = viewModel,
                            cloudTasksState = cloudTasksState
                        )
                    }
                    composable("permissions") { PermissionsScreen(viewModel = viewModel) }
                    composable("connect") {
                        DashboardConnectScreen(
                            viewModel = viewModel,
                            cloudViewModel = cloudViewModel,
                            userDisplayName = user.displayName.orEmpty(),
                            userEmail = user.email.orEmpty(),
                            userPhotoUrl = user.photoUrl?.toString(),
                            onSignOut = {
                                scope.launch {
                                    AuthManager.signOut(context)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
