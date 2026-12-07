package com.example.updater

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

private const val TAG = "ApkInstallerManager"

data class DownloadProgressSnapshot(
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val reason: Int
)

class ApkInstallerManager(private val context: Context) {

    private val downloadManager =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun inspectInstalledApp(packageName: String): InstalledAppStatus {
        val cleanPkg = packageName.trim().ifBlank { context.packageName }
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    cleanPkg,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(cleanPkg, 0)
            }
            InstalledAppStatus(
                packageName = cleanPkg,
                isInstalled = true,
                versionCode = PackageInfoCompat.getLongVersionCode(info),
                versionName = info.versionName.orEmpty(),
                lastUpdateTime = info.lastUpdateTime
            )
        } catch (_: PackageManager.NameNotFoundException) {
            InstalledAppStatus(packageName = cleanPkg, isInstalled = false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect installed package $cleanPkg", e)
            InstalledAppStatus(packageName = cleanPkg, isInstalled = false)
        }
    }

    fun enqueueDownloadToDownloads(
        apkUrl: String,
        requestedFileName: String,
        notificationTitle: String,
        bearerToken: String = ""
    ): Result<Pair<Long, String>> = runCatching {
        val safeUrl = GitHubCICDClient.validateDirectApkUrl(apkUrl).getOrThrow()
        val cleanName = sanitizeApkFileName(requestedFileName)

        val request = DownloadManager.Request(Uri.parse(safeUrl)).apply {
            setTitle(notificationTitle.ifBlank { cleanName })
            setDescription("Downloading Android APK to Downloads folder")
            setMimeType("application/vnd.android.package-archive")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, cleanName)
            addRequestHeader("User-Agent", "AI-Mobile-Agent-2.0")
            if (bearerToken.isNotBlank() && safeUrl.startsWith("https://api.github.com/")) {
                addRequestHeader("Authorization", "Bearer $bearerToken")
            }
        }

        val id = downloadManager.enqueue(request)
        id to "Downloads/$cleanName"
    }

    fun queryDownloadProgress(downloadId: Long): DownloadProgressSnapshot {
        val query = DownloadManager.Query().setFilterById(downloadId)
        downloadManager.query(query)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val soFarIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

                val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_FAILED
                val soFar = if (soFarIdx >= 0) cursor.getLong(soFarIdx).coerceAtLeast(0L) else 0L
                val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
                val reason = if (reasonIdx >= 0) cursor.getInt(reasonIdx) else 0
                return DownloadProgressSnapshot(status, soFar, total, reason)
            }
        }
        return DownloadProgressSnapshot(DownloadManager.STATUS_FAILED, 0L, 0L, DownloadManager.ERROR_UNKNOWN)
    }

    fun mapDownloadErrorReason(reason: Int): String = when (reason) {
        DownloadManager.ERROR_CANNOT_RESUME -> "Download could not resume."
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Downloads storage is unavailable."
        DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "APK file already exists in Downloads."
        DownloadManager.ERROR_FILE_ERROR -> "Storage write error while saving APK."
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "HTTP data transfer error while downloading APK."
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough free storage space for APK."
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "Too many HTTP redirects from APK link."
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "Server returned an unexpected HTTP status."
        else -> if (reason in 400..599) "Server returned HTTP $reason for APK link." else "APK download failed (code $reason)."
    }

    suspend fun verifyAndPrepareFileProviderApk(
        downloadId: Long,
        downloadsDisplayPath: String,
        expectedSha256: String = ""
    ): Result<DownloadedApkInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = downloadManager.openDownloadedFile(downloadId)
                ?: throw IllegalStateException("Downloaded APK file could not be opened.")

            val updatesDir = File(context.filesDir, "apk_updates").apply { mkdirs() }
            // Keep folder clean before writing verified package
            updatesDir.listFiles()?.forEach { it.delete() }

            val baseName = downloadsDisplayPath.substringAfterLast('/').ifBlank { "ai-mobile-agent.apk" }
            val stagedFile = File(updatesDir, baseName)

            val digest = MessageDigest.getInstance("SHA-256")
            var totalCopied = 0L

            pfd.use { parcelFd ->
                FileInputStream(parcelFd.fileDescriptor).use { input ->
                    FileOutputStream(stagedFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            totalCopied += read
                        }
                        output.flush()
                    }
                }
            }

            if (totalCopied < 1024L) {
                stagedFile.delete()
                throw IllegalStateException("Downloaded file is too small ($totalCopied bytes) to be a valid APK.")
            }

            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (expectedSha256.isNotBlank() && !expectedSha256.equals(actualSha, ignoreCase = true)) {
                stagedFile.delete()
                throw IllegalStateException("SHA-256 verification failed! APK integrity check did not match.")
            }

            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    stagedFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(stagedFile.absolutePath, 0)
            } ?: run {
                stagedFile.delete()
                throw IllegalStateException("Downloaded file is not a valid Android APK package (check direct link or auth).")
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                stagedFile
            )

            DownloadedApkInfo(
                fileName = baseName,
                downloadsDisplayPath = downloadsDisplayPath,
                localFilePath = stagedFile.absolutePath,
                contentUriString = contentUri.toString(),
                packageName = archiveInfo.packageName.orEmpty(),
                versionCode = PackageInfoCompat.getLongVersionCode(archiveInfo),
                versionName = archiveInfo.versionName.orEmpty(),
                sha256 = actualSha,
                sizeBytes = totalCopied
            )
        }
    }

    fun launchOfficialPackageInstaller(contentUriString: String): Result<Unit> = runCatching {
        if (!canRequestPackageInstalls()) {
            throw SecurityException("Install Unknown Apps permission is disabled. Enable it in System Settings first.")
        }
        val uri = Uri.parse(contentUriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            throw IllegalStateException("No Android Package Installer activity found on this device.")
        }
        context.startActivity(intent)
    }

    fun launchInstalledApp(packageName: String): Result<Unit> = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: throw IllegalStateException("App $packageName has no launchable activity.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun registerPackageInstallReceiver(
        onPackageChanged: (packageName: String, isReplaced: Boolean) -> Unit
    ): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val pkg = intent.data?.schemeSpecificPart.orEmpty()
                if (pkg.isNotBlank()) {
                    onPackageChanged(pkg, action == Intent.ACTION_PACKAGE_REPLACED)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        return receiver
    }

    private fun sanitizeApkFileName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        val withExt = if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
        return withExt.ifBlank { "ai-mobile-agent-update.apk" }
    }
}
