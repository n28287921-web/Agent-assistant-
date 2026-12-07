package com.example.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object GitHubCICDClient {

    private val repoRegex = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun validateRepoSlug(raw: String): Result<String> {
        val clean = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
            .removeSuffix(".git")
        if (!repoRegex.matches(clean)) {
            return Result.failure(
                IllegalArgumentException("Enter GitHub repository as owner/repo (e.g. nasim/ai-mobile-agent-2).")
            )
        }
        return Result.success(clean)
    }

    fun validateDirectApkUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a direct HTTPS APK URL."))
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid APK URL format."))
        if (!parsed.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only secure https:// APK links are allowed."))
        }
        val host = parsed.host.lowercase()
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
            return Result.failure(IllegalArgumentException("Localhost and private hosts are blocked."))
        }
        val ipCheck = runCatching { InetAddress.getByName(host) }.getOrNull()
        if (ipCheck != null && (ipCheck.isLoopbackAddress || ipCheck.isSiteLocalAddress || ipCheck.isLinkLocalAddress)) {
            return Result.failure(IllegalArgumentException("Private IP addresses are blocked."))
        }
        return Result.success(trimmed)
    }

    suspend fun fetchLatestRelease(repoSlug: String, token: String): Result<RemoteApkRelease> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = validateRepoSlug(repoSlug).getOrThrow()
                val req = Request.Builder()
                    .url("https://api.github.com/repos/$slug/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "AI-Mobile-Agent-2.0")
                    .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
                    .get()
                    .build()

                val bodyStr = httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = runCatching { JSONObject(raw).optString("message") }.getOrNull()
                        throw IllegalStateException("GitHub Release HTTP ${resp.code}: ${msg ?: resp.message}")
                    }
                    raw
                }

                val json = JSONObject(bodyStr)
                val tagName = json.optString("tag_name", "v1.0.0")
                val releaseTitle = json.optString("name", tagName)
                val notes = json.optString("body", "")
                val publishedAt = json.optString("published_at", "")
                val assets = json.optJSONArray("assets")
                    ?: throw IllegalStateException("Release has no downloadable assets.")

                var apkUrl = ""
                var apkName = ""
                var apkSize = 0L
                var versionJsonUrl = ""

                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    val downloadUrl = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && apkUrl.isEmpty()) {
                        apkUrl = downloadUrl
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                    } else if (name.equals("version.json", ignoreCase = true)) {
                        versionJsonUrl = downloadUrl
                    }
                }

                if (apkUrl.isBlank()) {
                    throw IllegalStateException("Latest GitHub Release ($tagName) does not contain an .apk file.")
                }

                var pkgName = "com.nasim.aimobileagent"
                var vCode = 0L
                var vName = tagName.removePrefix("v").trim()
                var sha256 = ""

                if (versionJsonUrl.isNotBlank()) {
                    runCatching {
                        val vReq = Request.Builder()
                            .url(versionJsonUrl)
                            .header("User-Agent", "AI-Mobile-Agent-2.0")
                            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
                            .get()
                            .build()
                        httpClient.newCall(vReq).execute().use { vResp ->
                            if (vResp.isSuccessful) {
                                val vj = JSONObject(vResp.body?.string().orEmpty())
                                pkgName = vj.optString("packageName", pkgName).ifBlank { pkgName }
                                vCode = vj.optLong("versionCode", 0L)
                                vName = vj.optString("versionName", vName).ifBlank { vName }
                                sha256 = vj.optString("sha256", "")
                            }
                        }
                    }
                }

                RemoteApkRelease(
                    tagName = tagName,
                    releaseTitle = releaseTitle,
                    packageName = pkgName,
                    versionCode = vCode,
                    versionName = vName,
                    apkFileName = apkName,
                    apkDownloadUrl = apkUrl,
                    sizeBytes = apkSize,
                    expectedSha256 = sha256,
                    releaseNotes = notes,
                    publishedAt = publishedAt
                )
            }
        }

    suspend fun fetchLatestWorkflowRun(
        repoSlug: String,
        token: String,
        workflowFile: String = "main.yml"
    ): Result<WorkflowRunSummary?> = withContext(Dispatchers.IO) {
        runCatching {
            val slug = validateRepoSlug(repoSlug).getOrThrow()
            val req = Request.Builder()
                .url("https://api.github.com/repos/$slug/actions/workflows/$workflowFile/runs?per_page=1")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AI-Mobile-Agent-2.0")
                .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
                .get()
                .build()

            val bodyStr = httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = runCatching { JSONObject(raw).optString("message") }.getOrNull()
                    throw IllegalStateException("GitHub Actions HTTP ${resp.code}: ${msg ?: resp.message}")
                }
                raw
            }

            val runs = JSONObject(bodyStr).optJSONArray("workflow_runs") ?: return@runCatching null
            if (runs.length() == 0) return@runCatching null
            val r = runs.getJSONObject(0)
            WorkflowRunSummary(
                id = r.optLong("id", 0L),
                name = r.optString("name", workflowFile),
                status = r.optString("status", "unknown"),
                conclusion = r.optString("conclusion", "").let { if (it == "null") "" else it },
                headBranch = r.optString("head_branch", "main"),
                createdAt = r.optString("created_at", ""),
                htmlUrl = r.optString("html_url", "")
            )
        }
    }

    suspend fun triggerBuildWorkflow(
        repoSlug: String,
        token: String,
        branch: String = "main",
        workflowFile: String = "main.yml"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val slug = validateRepoSlug(repoSlug).getOrThrow()
            if (token.isBlank()) {
                throw IllegalStateException("A GitHub Token (actions:write) is required to trigger a new CI/CD build from the phone.")
            }
            val payload = JSONObject().put("ref", branch.ifBlank { "main" }).toString()
            val req = Request.Builder()
                .url("https://api.github.com/repos/$slug/actions/workflows/$workflowFile/dispatches")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AI-Mobile-Agent-2.0")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    val msg = runCatching { JSONObject(raw).optString("message") }.getOrNull()
                    throw IllegalStateException("Build dispatch failed (HTTP ${resp.code}): ${msg ?: resp.message}")
                }
            }
        }
    }
}
