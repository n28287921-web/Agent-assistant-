package com.example.updater

enum class PipelineStage {
    IDLE,
    BUILDING,
    DOWNLOADING,
    INSTALLER_READY,
    WAITING_CONFIRMATION,
    INSTALLED,
    ERROR
}

enum class UpdateAvailability {
    NOT_INSTALLED,
    UPDATE_AVAILABLE,
    UP_TO_DATE,
    UNKNOWN_REMOTE
}

data class InstalledAppStatus(
    val packageName: String,
    val isInstalled: Boolean,
    val versionCode: Long = 0L,
    val versionName: String = "",
    val lastUpdateTime: Long = 0L
)

data class RemoteApkRelease(
    val tagName: String,
    val releaseTitle: String,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val apkFileName: String,
    val apkDownloadUrl: String,
    val sizeBytes: Long,
    val expectedSha256: String = "",
    val releaseNotes: String = "",
    val publishedAt: String = ""
)

data class WorkflowRunSummary(
    val id: Long,
    val name: String,
    val status: String,     // queued, in_progress, completed
    val conclusion: String, // success, failure, cancelled, ""
    val headBranch: String,
    val createdAt: String,
    val htmlUrl: String
)

data class DownloadedApkInfo(
    val fileName: String,
    val downloadsDisplayPath: String,
    val localFilePath: String,
    val contentUriString: String,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val sha256: String,
    val sizeBytes: Long
)

data class InstallerPipelineState(
    val stage: PipelineStage = PipelineStage.IDLE,
    val statusMessage: String = "Ready to check GitHub CI/CD build or download direct APK.",
    val errorMessage: String? = null,
    val isCheckingRemote: Boolean = false,
    val downloadProgress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val installedStatus: InstalledAppStatus = InstalledAppStatus(
        packageName = "com.nasim.aimobileagent",
        isInstalled = false
    ),
    val remoteRelease: RemoteApkRelease? = null,
    val latestWorkflowRun: WorkflowRunSummary? = null,
    val downloadedApk: DownloadedApkInfo? = null,
    val canRequestPackageInstalls: Boolean = false,
    val installLaunchedAtMs: Long = 0L,
    val pendingAutoDownloadAfterBuild: Boolean = false
) {
    val availability: UpdateAvailability
        get() {
            val remote = remoteRelease ?: return UpdateAvailability.UNKNOWN_REMOTE
            if (!installedStatus.isInstalled) return UpdateAvailability.NOT_INSTALLED
            return if (isRemoteNewer(installedStatus, remote)) {
                UpdateAvailability.UPDATE_AVAILABLE
            } else {
                UpdateAvailability.UP_TO_DATE
            }
        }
}

fun isRemoteNewer(installed: InstalledAppStatus, remote: RemoteApkRelease): Boolean {
    if (!installed.isInstalled) return true
    if (remote.versionCode > 0L && installed.versionCode > 0L) {
        if (remote.versionCode > installed.versionCode) return true
        if (remote.versionCode < installed.versionCode) return false
    }
    return compareSemVer(remote.versionName, installed.versionName) > 0
}

fun compareSemVer(remoteVersion: String, localVersion: String): Int {
    val rParts = remoteVersion.trim().removePrefix("v").split(".", "-", "_")
        .mapNotNull { it.toIntOrNull() }
    val lParts = localVersion.trim().removePrefix("v").split(".", "-", "_")
        .mapNotNull { it.toIntOrNull() }
    val maxLen = maxOf(rParts.size, lParts.size)
    for (i in 0 until maxLen) {
        val r = rParts.getOrElse(i) { 0 }
        val l = lParts.getOrElse(i) { 0 }
        if (r != l) return r.compareTo(l)
    }
    return 0
}
