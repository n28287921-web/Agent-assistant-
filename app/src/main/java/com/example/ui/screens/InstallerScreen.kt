package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.system.PermissionInspector
import com.example.ui.InstallerViewModel
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeuralViolet
import com.example.updater.PipelineStage
import com.example.updater.UpdateAvailability

@Composable
fun InstallerScreen(
    viewModel: InstallerViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var repoInput by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var tokenInput by remember(settings.githubToken) { mutableStateOf(settings.githubToken) }
    var directUrlInput by remember(settings.directApkUrl) { mutableStateOf(settings.directApkUrl) }
    var targetPkgInput by remember(settings.targetPackageName) { mutableStateOf(settings.targetPackageName) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 5-Step Workflow Pipeline Stepper
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.SystemUpdate, null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "APK Build & Install Pipeline",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        IconButton(
                            onClick = { viewModel.checkLatestBuildAndRelease(silent = false) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("installer_refresh_button")
                        ) {
                            if (state.isCheckingRemote) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = "Check GitHub build & version")
                            }
                        }
                    }

                    FiveStepPipelineBar(stage = state.stage)

                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (state.stage) {
                            PipelineStage.INSTALLED -> EmeraldActive
                            PipelineStage.ERROR -> MaterialTheme.colorScheme.error
                            else -> ElectricCyan
                        }
                    )

                    AnimatedVisibility(visible = state.stage == PipelineStage.DOWNLOADING) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { state.downloadProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            val dlMb = state.bytesDownloaded / (1024f * 1024f)
                            val totMb = state.totalBytes / (1024f * 1024f)
                            Text(
                                text = if (state.totalBytes > 0) {
                                    String.format("%.2f MB / %.2f MB (%d%%)", dlMb, totMb, (state.downloadProgress * 100).toInt())
                                } else {
                                    String.format("%.2f MB downloaded…", dlMb)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.resetError() }) {
                                    Text("Clear")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Version Detection + Install App / Update App Buttons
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
                    Text("Version Detection & Action", style = MaterialTheme.typography.titleLarge)

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Package: ${state.installedStatus.packageName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                            Text(
                                text = if (state.installedStatus.isInstalled) {
                                    "Installed: v${state.installedStatus.versionName} (code ${state.installedStatus.versionCode})"
                                } else {
                                    "Installed: Not installed on this device"
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = state.remoteRelease?.let { rel ->
                                    "Latest Release: ${rel.tagName} • v${rel.versionName}" +
                                        if (rel.versionCode > 0) " (code ${rel.versionCode})" else ""
                                } ?: "Latest Release: Not checked yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Permission Gate Check for Unknown App Sources
                    if (!state.canRequestPackageInstalls) {
                        Surface(
                            color = AmberWarning.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Security, null, tint = AmberWarning)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Android Security Permission Required",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AmberWarning
                                    )
                                }
                                Text(
                                    text = "Authorize \"Install unknown apps\" for AI Mobile Agent 2.0 so Android can open the official Package Installer.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                OutlinedButton(
                                    onClick = {
                                        viewModel.markPermissionSettingsRequested()
                                        PermissionInspector.openInstallUnknownAppsSettings(context)
                                    },
                                    modifier = Modifier.testTag("authorize_install_unknown_apps_button")
                                ) {
                                    Text("Allow Install Unknown Apps")
                                }
                            }
                        }
                    }

                    val isBusy = state.stage == PipelineStage.BUILDING || state.stage == PipelineStage.DOWNLOADING
                    val availability = state.availability

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Install App Button
                        Button(
                            onClick = { viewModel.installOrUpdateFromLatestRelease() },
                            enabled = !isBusy && availability != UpdateAvailability.UPDATE_AVAILABLE,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldActive,
                                contentColor = Color(0xFF031A12)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("install_app_button")
                        ) {
                            Icon(Icons.Filled.InstallMobile, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Install App", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        // Update App Button
                        Button(
                            onClick = { viewModel.installOrUpdateFromLatestRelease() },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = Color(0xFF04141C)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("update_app_button")
                        ) {
                            Icon(Icons.Filled.SystemUpdate, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (availability == UpdateAvailability.UPDATE_AVAILABLE) "Update App (New)" else "Update App",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Trigger Full CI/CD Pipeline (STEP 1 -> STEP 5)
                    Button(
                        onClick = { viewModel.triggerBuildAndAutoInstall() },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeuralViolet,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("build_and_install_pipeline_button")
                    ) {
                        Icon(Icons.Filled.Build, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Step 1: Build via GitHub Actions & Auto-Install")
                    }

                    // Downloaded APK Ready -> Re-open Official Android Package Installer (Steps 3 & 4)
                    state.downloadedApk?.let { apk ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Verified APK in ${apk.downloadsDisplayPath}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = "FileProvider URI Ready • ${apk.packageName} v${apk.versionName} (code ${apk.versionCode})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "SHA-256: ${apk.sha256.take(24)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { viewModel.openOfficialPackageInstaller() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_package_installer_button")
                                ) {
                                    Icon(Icons.Filled.VerifiedUser, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Android Package Installer (Confirm)")
                                }
                            }
                        }
                    }

                    // Step 5: Verified App Installed Success Card
                    if (state.stage == PipelineStage.INSTALLED) {
                        Surface(
                            color = EmeraldActive.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, null, tint = EmeraldActive)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "App Installed!",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = EmeraldActive,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Verified v${state.installedStatus.versionName} (code ${state.installedStatus.versionCode})",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                Button(
                                    onClick = { viewModel.launchTargetApp() },
                                    modifier = Modifier.testTag("launch_installed_app_button")
                                ) {
                                    Icon(Icons.Filled.Launch, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Direct APK HTTPS Link Card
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
                        Icon(Icons.Filled.Download, null, tint = ElectricCyan)
                        Spacer(Modifier.width(8.dp))
                        Text("Direct HTTPS APK Link", style = MaterialTheme.typography.titleLarge)
                    }
                    OutlinedTextField(
                        value = directUrlInput,
                        onValueChange = { directUrlInput = it },
                        label = { Text("Direct HTTPS .apk URL") },
                        placeholder = { Text("https://github.com/owner/repo/releases/latest/download/app.apk") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("direct_apk_url_input")
                    )
                    Button(
                        onClick = { viewModel.downloadAndInstallDirectUrl(directUrlInput) },
                        enabled = state.stage != PipelineStage.DOWNLOADING,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_direct_apk_button")
                    ) {
                        Text("Download & Open Installer from Direct Link")
                    }
                }
            }
        }

        // GitHub Actions CI/CD Configuration Card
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
                    Text("GitHub Actions CI/CD Settings", style = MaterialTheme.typography.titleLarge)

                    state.latestWorkflowRun?.let { run ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Latest Run #${run.id}: ${run.name}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = "Status: ${run.status} • Conclusion: ${run.conclusion.ifBlank { "in progress" }} • Branch: ${run.headBranch}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("GitHub Repository (owner/repo)") },
                        placeholder = { Text("nasim/ai-mobile-agent-2") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )

                    OutlinedTextField(
                        value = targetPkgInput,
                        onValueChange = { targetPkgInput = it },
                        label = { Text("Target Android Package Name") },
                        placeholder = { Text("com.nasim.aimobileagent") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("target_package_input")
                    )

                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("GitHub Token (optional for private repos / dispatch)") },
                        leadingIcon = { Icon(Icons.Filled.Lock, null) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_token_input")
                    )

                    OutlinedButton(
                        onClick = {
                            viewModel.saveConfig(
                                githubRepo = repoInput,
                                githubToken = tokenInput,
                                directApkUrl = directUrlInput,
                                targetPackageName = targetPkgInput
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_installer_config_button")
                    ) {
                        Text("Save CI/CD & Check Latest Release")
                    }
                }
            }
        }
    }
}

@Composable
private fun FiveStepPipelineBar(stage: PipelineStage) {
    val activeStep = when (stage) {
        PipelineStage.IDLE -> 0
        PipelineStage.BUILDING -> 1
        PipelineStage.DOWNLOADING -> 2
        PipelineStage.INSTALLER_READY -> 3
        PipelineStage.WAITING_CONFIRMATION -> 4
        PipelineStage.INSTALLED -> 5
        PipelineStage.ERROR -> -1
    }
    val steps = listOf(
        1 to "Build",
        2 to "Download",
        3 to "Installer",
        4 to "Confirm",
        5 to "Installed"
    )

    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        steps.forEach { (num, label) ->
            val done = activeStep > num || (num == 5 && activeStep == 5)
            val current = activeStep == num && num != 5
            val dotColor = when {
                done -> EmeraldActive
                current -> ElectricCyan
                stage == PipelineStage.ERROR -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                ) {
                    Text(
                        text = if (done) "✓" else num.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (done || current) Color(0xFF041018) else MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (done || current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
