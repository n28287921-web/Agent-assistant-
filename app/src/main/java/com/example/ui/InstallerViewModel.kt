package com.example.ui

import android.app.Application
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AgentDatabase
import com.example.data.local.AgentPreferences
import com.example.data.local.AgentSettings
import com.example.updater.ApkInstallerManager
import com.example.updater.GitHubCICDClient
import com.example.updater.InstallerPipelineState
import com.example.updater.PipelineStage
import com.example.updater.RemoteApkRelease
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "InstallerViewModel"

class InstallerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = AgentPreferences(appContext)
    private val dao = AgentDatabase.getInstance(appContext).agentDao()
    private val installerManager = ApkInstallerManager(appContext)

    val settings: StateFlow<AgentSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AgentSettings())

    private val _state = MutableStateFlow(
        InstallerPipelineState(
            installedStatus = installerManager.inspectInstalledApp(appContext.packageName),
            canRequestPackageInstalls = installerManager.canRequestPackageInstalls()
        )
    )
    val state: StateFlow<InstallerPipelineState> = _state.asStateFlow()

    private var activeBuildJob: Job? = null
    private var activeDownloadJob: Job? = null
    private var installReceiver: BroadcastReceiver? = null
    private var awaitingPermissionAutoOpen = false

    init {
        installReceiver = installerManager.registerPackageInstallReceiver { pkg, isReplaced ->
            val expectedPkg = _state.value.downloadedApk?.packageName
                ?: settings.value.targetPackageName
            if (pkg == expectedPkg) {
                viewModelScope.launch {
                    verifyRealInstallation(
                        pkgName = pkg,
                        triggeredByBroadcast = true,
                        wasUpdate = isReplaced
                    )
                }
            }
        }
        viewModelScope.launch {
            val saved = prefs.getSettingsOnce()
            refreshLocalStatus(saved.targetPackageName)
            if (saved.githubRepo.isNotBlank()) {
                checkLatestBuildAndRelease(silent = true)
            }
        }
    }

    fun saveConfig(
        githubRepo: String,
        githubToken: String,
        directApkUrl: String,
        targetPackageName: String
    ) {
        viewModelScope.launch {
            if (githubRepo.isNotBlank()) {
                val repoCheck = GitHubCICDClient.validateRepoSlug(githubRepo)
                if (repoCheck.isFailure) {
                    _state.update {
                        it.copy(
                            stage = PipelineStage.ERROR,
                            errorMessage = repoCheck.exceptionOrNull()?.message
                        )
                    }
                    return@launch
                }
            }
            if (directApkUrl.isNotBlank()) {
                val urlCheck = GitHubCICDClient.validateDirectApkUrl(directApkUrl)
                if (urlCheck.isFailure) {
                    _state.update {
                        it.copy(
                            stage = PipelineStage.ERROR,
                            errorMessage = urlCheck.exceptionOrNull()?.message
                        )
                    }
                    return@launch
                }
            }
            prefs.updateInstallerConfig(githubRepo, githubToken, directApkUrl, targetPackageName)
            refreshLocalStatus(targetPackageName.ifBlank { appContext.packageName })
            _state.update {
                it.copy(
                    errorMessage = null,
                    statusMessage = "Saved CI/CD & APK configuration."
                )
            }
            if (githubRepo.isNotBlank()) {
                checkLatestBuildAndRelease(silent = false)
            }
        }
    }

    fun refreshLocalStatus(targetPkgOverride: String? = null) {
        val pkg = targetPkgOverride?.ifBlank { appContext.packageName }
            ?: settings.value.targetPackageName.ifBlank { appContext.packageName }
        val installed = installerManager.inspectInstalledApp(pkg)
        val canInstall = installerManager.canRequestPackageInstalls()
        _state.update {
            it.copy(
                installedStatus = installed,
                canRequestPackageInstalls = canInstall
            )
        }
    }

    fun onResumeRefresh() {
        val prevStage = _state.value.stage
        val prevCanInstall = _state.value.canRequestPackageInstalls
        refreshLocalStatus()
        val current = _state.value

        if (!prevCanInstall && current.canRequestPackageInstalls && awaitingPermissionAutoOpen && current.downloadedApk != null) {
            awaitingPermissionAutoOpen = false
            openOfficialPackageInstaller()
            return
        }

        if (prevStage == PipelineStage.WAITING_CONFIRMATION) {
            val targetPkg = current.downloadedApk?.packageName ?: current.installedStatus.packageName
            viewModelScope.launch {
                verifyRealInstallation(pkgName = targetPkg, triggeredByBroadcast = false, wasUpdate = false)
            }
        }
    }

    fun checkLatestBuildAndRelease(silent: Boolean = false) {
        viewModelScope.launch {
            val cfg = prefs.getSettingsOnce()
            refreshLocalStatus(cfg.targetPackageName)
            if (cfg.githubRepo.isBlank()) {
                if (!silent) {
                    _state.update {
                        it.copy(
                            stage = PipelineStage.ERROR,
                            errorMessage = "Enter your GitHub repository (owner/repo) or use a Direct HTTPS APK Link."
                        )
                    }
                }
                return@launch
            }

            _state.update { it.copy(isCheckingRemote = true, errorMessage = null) }

            val runResult = GitHubCICDClient.fetchLatestWorkflowRun(cfg.githubRepo, cfg.githubToken)
            val releaseResult = GitHubCICDClient.fetchLatestRelease(cfg.githubRepo, cfg.githubToken)

            val runSummary = runResult.getOrNull()
            val release = releaseResult.getOrNull()

            if (release != null) {
                val installed = installerManager.inspectInstalledApp(release.packageName)
                _state.update {
                    it.copy(
                        isCheckingRemote = false,
                        installedStatus = installed,
                        remoteRelease = release,
                        latestWorkflowRun = runSummary,
                        errorMessage = null,
                        statusMessage = "Detected release ${release.tagName} (v${release.versionName})."
                    )
                }
            } else {
                val err = releaseResult.exceptionOrNull()?.message
                    ?: runResult.exceptionOrNull()?.message
                    ?: "No GitHub Release APK found yet."
                _state.update {
                    it.copy(
                        isCheckingRemote = false,
                        latestWorkflowRun = runSummary,
                        errorMessage = if (silent) null else err,
                        statusMessage = if (runSummary != null) {
                            "Latest workflow: ${runSummary.status} (${runSummary.conclusion.ifBlank { "running" }})"
                        } else {
                            it.statusMessage
                        }
                    )
                }
            }
        }
    }

    /**
     * Full 5-step pipeline starting from STEP 1 (GitHub Actions Build).
     */
    fun triggerBuildAndAutoInstall() {
        activeBuildJob?.cancel()
        activeBuildJob = viewModelScope.launch {
            val cfg = prefs.getSettingsOnce()
            if (cfg.githubRepo.isBlank()) {
                _state.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = "Configure your GitHub repository (owner/repo) first."
                    )
                }
                return@launch
            }

            _state.update {
                it.copy(
                    stage = PipelineStage.BUILDING,
                    errorMessage = null,
                    pendingAutoDownloadAfterBuild = true,
                    statusMessage = "Step 1/5: Dispatching GitHub Actions APK build (main.yml)..."
                )
            }
            logEvent("CI_BUILD", "Dispatching GitHub Actions workflow for ${cfg.githubRepo}", "INFO")

            val dispatchResult = GitHubCICDClient.triggerBuildWorkflow(
                repoSlug = cfg.githubRepo,
                token = cfg.githubToken
            )
            if (dispatchResult.isFailure) {
                val msg = dispatchResult.exceptionOrNull()?.message ?: "Failed to start GitHub Actions build."
                _state.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        pendingAutoDownloadAfterBuild = false,
                        errorMessage = msg
                    )
                }
                logEvent("CI_BUILD", msg, "ERROR")
                return@launch
            }

            val baselineRunId = _state.value.latestWorkflowRun?.id ?: 0L
            var attempts = 0
            val maxAttempts = 90 // Up to ~12 minutes

            while (isActive && attempts < maxAttempts) {
                delay(8_000L)
                attempts++
                val runResp = GitHubCICDClient.fetchLatestWorkflowRun(cfg.githubRepo, cfg.githubToken)
                val run = runResp.getOrNull()
                if (run != null) {
                    _state.update { it.copy(latestWorkflowRun = run) }
                    val isNewOrActive = run.id != baselineRunId || run.status != "completed"
                    if (isNewOrActive) {
                        _state.update {
                            it.copy(
                                statusMessage = "Step 1/5: Building APK on GitHub Actions • ${run.status}" +
                                    if (run.conclusion.isNotBlank()) " (${run.conclusion})" else "..."
                            )
                        }
                    }
                    if (run.id != baselineRunId && run.status == "completed") {
                        if (run.conclusion == "success") {
                            logEvent("CI_BUILD", "GitHub Actions build #${run.id} succeeded", "SUCCESS")
                            // Small delay for GitHub Release asset propagation
                            delay(2_500L)
                            val relRes = GitHubCICDClient.fetchLatestRelease(cfg.githubRepo, cfg.githubToken)
                            val rel = relRes.getOrNull()
                            if (rel != null) {
                                _state.update {
                                    it.copy(
                                        remoteRelease = rel,
                                        pendingAutoDownloadAfterBuild = false
                                    )
                                }
                                startAutoDownload(rel)
                                return@launch
                            } else {
                                _state.update {
                                    it.copy(
                                        stage = PipelineStage.ERROR,
                                        pendingAutoDownloadAfterBuild = false,
                                        errorMessage = relRes.exceptionOrNull()?.message
                                            ?: "Build succeeded, but no Release APK asset was found."
                                    )
                                }
                                return@launch
                            }
                        } else {
                            val failMsg = "GitHub Actions build failed (conclusion: ${run.conclusion})."
                            _state.update {
                                it.copy(
                                    stage = PipelineStage.ERROR,
                                    pendingAutoDownloadAfterBuild = false,
                                    errorMessage = failMsg
                                )
                            }
                            logEvent("CI_BUILD", failMsg, "ERROR")
                            return@launch
                        }
                    }
                }
            }

            _state.update {
                it.copy(
                    stage = PipelineStage.ERROR,
                    pendingAutoDownloadAfterBuild = false,
                    errorMessage = "Timed out waiting for GitHub Actions build to complete. Tap Refresh Build Status to check."
                )
            }
        }
    }

    /**
     * STEP 2 → STEP 3 → STEP 4 from latest GitHub Release (Install App / Update App buttons).
     */
    fun installOrUpdateFromLatestRelease() {
        val release = _state.value.remoteRelease
        if (release != null) {
            startAutoDownload(release)
            return
        }
        viewModelScope.launch {
            val cfg = prefs.getSettingsOnce()
            if (cfg.directApkUrl.isNotBlank()) {
                downloadAndInstallDirectUrl(cfg.directApkUrl)
            } else if (cfg.githubRepo.isNotBlank()) {
                _state.update { it.copy(isCheckingRemote = true, errorMessage = null) }
                val res = GitHubCICDClient.fetchLatestRelease(cfg.githubRepo, cfg.githubToken)
                _state.update { it.copy(isCheckingRemote = false) }
                res.onSuccess { rel ->
                    _state.update { it.copy(remoteRelease = rel) }
                    startAutoDownload(rel)
                }.onFailure { err ->
                    _state.update {
                        it.copy(
                            stage = PipelineStage.ERROR,
                            errorMessage = err.message ?: "No release APK available."
                        )
                    }
                }
            } else {
                _state.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = "Configure a GitHub repository or direct HTTPS APK link first."
                    )
                }
            }
        }
    }

    fun downloadAndInstallDirectUrl(rawUrl: String) {
        val valid = GitHubCICDClient.validateDirectApkUrl(rawUrl)
        if (valid.isFailure) {
            _state.update {
                it.copy(
                    stage = PipelineStage.ERROR,
                    errorMessage = valid.exceptionOrNull()?.message ?: "Invalid APK URL."
                )
            }
            return
        }
        val cleanUrl = valid.getOrThrow()
        val inferredName = cleanUrl.substringAfterLast('/').substringBefore('?')
            .takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "ai-mobile-agent-direct.apk"

        val syntheticRelease = RemoteApkRelease(
            tagName = "direct",
            releaseTitle = "Direct APK Download",
            packageName = settings.value.targetPackageName,
            versionCode = 0L,
            versionName = "direct",
            apkFileName = inferredName,
            apkDownloadUrl = cleanUrl,
            sizeBytes = 0L
        )
        startAutoDownload(syntheticRelease)
    }

    private fun startAutoDownload(release: RemoteApkRelease) {
        activeDownloadJob?.cancel()
        activeDownloadJob = viewModelScope.launch {
            val cfg = prefs.getSettingsOnce()
            _state.update {
                it.copy(
                    stage = PipelineStage.DOWNLOADING,
                    downloadProgress = 0f,
                    bytesDownloaded = 0L,
                    totalBytes = release.sizeBytes,
                    errorMessage = null,
                    downloadedApk = null,
                    statusMessage = "Step 2/5: Downloading ${release.apkFileName} to Downloads folder..."
                )
            }

            val enqueueRes = installerManager.enqueueDownloadToDownloads(
                apkUrl = release.apkDownloadUrl,
                requestedFileName = release.apkFileName,
                notificationTitle = "AI Mobile Agent ${release.tagName}",
                bearerToken = cfg.githubToken
            )

            if (enqueueRes.isFailure) {
                val msg = enqueueRes.exceptionOrNull()?.message ?: "Failed to start APK download."
                _state.update { it.copy(stage = PipelineStage.ERROR, errorMessage = msg) }
                logEvent("APK_DOWNLOAD", msg, "ERROR")
                return@launch
            }

            val (downloadId, downloadsDisplayPath) = enqueueRes.getOrThrow()
            logEvent("APK_DOWNLOAD", "Started DownloadManager #$downloadId -> $downloadsDisplayPath", "INFO")

            while (isActive) {
                val snap = installerManager.queryDownloadProgress(downloadId)
                when (snap.status) {
                    DownloadManager.STATUS_PENDING,
                    DownloadManager.STATUS_PAUSED,
                    DownloadManager.STATUS_RUNNING -> {
                        val total = if (snap.totalBytes > 0) snap.totalBytes else release.sizeBytes
                        val progress = if (total > 0) {
                            (snap.bytesDownloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        _state.update {
                            it.copy(
                                downloadProgress = progress,
                                bytesDownloaded = snap.bytesDownloaded,
                                totalBytes = total,
                                statusMessage = "Step 2/5: Downloading to $downloadsDisplayPath (${(progress * 100).toInt()}%)..."
                            )
                        }
                    }

                    DownloadManager.STATUS_SUCCESSFUL -> {
                        _state.update {
                            it.copy(
                                downloadProgress = 1f,
                                statusMessage = "Step 2/5: Verifying APK integrity & preparing FileProvider..."
                            )
                        }
                        val prepRes = installerManager.verifyAndPrepareFileProviderApk(
                            downloadId = downloadId,
                            downloadsDisplayPath = downloadsDisplayPath,
                            expectedSha256 = release.expectedSha256
                        )
                        prepRes.onSuccess { apkInfo ->
                            logEvent(
                                "APK_DOWNLOAD",
                                "Verified ${apkInfo.fileName} (${apkInfo.packageName} v${apkInfo.versionName})",
                                "SUCCESS"
                            )
                            _state.update {
                                it.copy(
                                    stage = PipelineStage.INSTALLER_READY,
                                    downloadedApk = apkInfo,
                                    statusMessage = "Step 3/5: Downloaded to $downloadsDisplayPath. Opening Android Package Installer..."
                                )
                            }
                            openOfficialPackageInstaller()
                        }.onFailure { err ->
                            val msg = err.message ?: "APK verification failed."
                            _state.update { it.copy(stage = PipelineStage.ERROR, errorMessage = msg) }
                            logEvent("APK_DOWNLOAD", msg, "ERROR")
                        }
                        return@launch
                    }

                    DownloadManager.STATUS_FAILED -> {
                        val msg = installerManager.mapDownloadErrorReason(snap.reason)
                        _state.update { it.copy(stage = PipelineStage.ERROR, errorMessage = msg) }
                        logEvent("APK_DOWNLOAD", msg, "ERROR")
                        return@launch
                    }
                }
                delay(400L)
            }
        }
    }

    /**
     * STEP 3 → STEP 4: Open official Android Package Installer using FileProvider URI.
     */
    fun openOfficialPackageInstaller() {
        val apk = _state.value.downloadedApk ?: run {
            _state.update {
                it.copy(
                    stage = PipelineStage.ERROR,
                    errorMessage = "No verified APK downloaded yet."
                )
            }
            return
        }

        val canInstall = installerManager.canRequestPackageInstalls()
        _state.update { it.copy(canRequestPackageInstalls = canInstall) }

        if (!canInstall) {
            awaitingPermissionAutoOpen = true
            _state.update {
                it.copy(
                    stage = PipelineStage.INSTALLER_READY,
                    errorMessage = null,
                    statusMessage = "Step 3/5: Enable \"Install unknown apps\" for AI Mobile Agent 2.0 to open the Package Installer."
                )
            }
            return
        }

        val launchRes = installerManager.launchOfficialPackageInstaller(apk.contentUriString)
        launchRes.onSuccess {
            val now = System.currentTimeMillis()
            _state.update {
                it.copy(
                    stage = PipelineStage.WAITING_CONFIRMATION,
                    installLaunchedAtMs = now,
                    errorMessage = null,
                    statusMessage = "Step 4/5: Official Android installation confirmation opened. Approve Install/Update to finish."
                )
            }
            viewModelScope.launch {
                logEvent("APK_INSTALL", "Opened official Android Package Installer for ${apk.fileName}", "INFO")
            }
        }.onFailure { err ->
            val msg = err.message ?: "Could not open Android Package Installer."
            _state.update { it.copy(stage = PipelineStage.ERROR, errorMessage = msg) }
            viewModelScope.launch { logEvent("APK_INSTALL", msg, "ERROR") }
        }
    }

    fun markPermissionSettingsRequested() {
        awaitingPermissionAutoOpen = true
    }

    private suspend fun verifyRealInstallation(
        pkgName: String,
        triggeredByBroadcast: Boolean,
        wasUpdate: Boolean
    ) {
        val current = _state.value
        val apk = current.downloadedApk
        val installed = installerManager.inspectInstalledApp(pkgName)
        val launchedAt = current.installLaunchedAtMs

        val versionMatches = apk != null &&
            apk.versionCode > 0L &&
            installed.versionCode >= apk.versionCode

        val timestampMatches = installed.isInstalled &&
            launchedAt > 0L &&
            installed.lastUpdateTime >= (launchedAt - 1500L)

        if (installed.isInstalled && (triggeredByBroadcast || timestampMatches || versionMatches)) {
            val verb = if (wasUpdate || current.installedStatus.isInstalled) "Updated" else "Installed"
            val msg = "Step 5/5: App $verb! ${installed.packageName} v${installed.versionName} (code ${installed.versionCode}) verified."
            _state.update {
                it.copy(
                    stage = PipelineStage.INSTALLED,
                    installedStatus = installed,
                    errorMessage = null,
                    statusMessage = msg
                )
            }
            logEvent("APK_INSTALL", msg, "SUCCESS")
        } else if (current.stage == PipelineStage.WAITING_CONFIRMATION) {
            // User cancelled on the Android confirmation dialog or installation did not complete
            _state.update {
                it.copy(
                    stage = PipelineStage.INSTALLER_READY,
                    installedStatus = installed,
                    errorMessage = "Installation was not confirmed or did not complete. Tap \"Open Package Installer\" to retry.",
                    statusMessage = "Step 4/5: Waiting for your approval on the official Android installer."
                )
            }
            logEvent("APK_INSTALL", "Installer closed without completing installation", "CANCELLED")
        }
    }

    fun launchTargetApp() {
        val pkg = _state.value.installedStatus.packageName
        installerManager.launchInstalledApp(pkg).onFailure { err ->
            _state.update {
                it.copy(errorMessage = err.message ?: "Unable to open $pkg")
            }
        }
    }

    fun resetError() {
        _state.update {
            it.copy(
                errorMessage = null,
                stage = if (it.downloadedApk != null) PipelineStage.INSTALLER_READY else PipelineStage.IDLE
            )
        }
    }

    private suspend fun logEvent(category: String, summary: String, status: String) {
        runCatching {
            dao.insertLog(ActivityLogEntity(category = category, summary = summary, status = status))
        }.onFailure { Log.e(TAG, "Failed to log event", it) }
    }

    override fun onCleared() {
        installReceiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        installReceiver = null
        super.onCleared()
    }
}
