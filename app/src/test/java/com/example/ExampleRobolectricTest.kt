package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.network.NetlifyClientFactory
import com.example.system.PermissionInspector
import com.example.updater.GitHubCICDClient
import com.example.updater.InstalledAppStatus
import com.example.updater.RemoteApkRelease
import com.example.updater.isRemoteNewer
import com.example.updater.compareSemVer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric's CI SDK image is stable on API 35; app compilation still targets API 36.
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches AI Mobile Agent 2_0`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AI Mobile Agent 2.0", appName)
    }

    @Test
    fun `netlify client factory enforces https and blocks localhost`() {
        assertTrue(NetlifyClientFactory.validateHttpsBaseUrl("https://my-agent.netlify.app").isSuccess)
        assertTrue(NetlifyClientFactory.validateHttpsBaseUrl("http://my-agent.netlify.app").isFailure)
        assertTrue(NetlifyClientFactory.validateHttpsBaseUrl("https://localhost:8888").isFailure)
        assertTrue(NetlifyClientFactory.validateHttpsBaseUrl("https://127.0.0.1").isFailure)
    }

    @Test
    fun `permission inspector returns 9 capabilities`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val snapshot = PermissionInspector.inspect(context)
        assertEquals(9, snapshot.totalCount)
    }

    @Test
    fun `github client validates repo slug and https apk url`() {
        assertEquals("nasim/ai-mobile-agent", GitHubCICDClient.validateRepoSlug("https://github.com/nasim/ai-mobile-agent.git").getOrNull())
        assertTrue(GitHubCICDClient.validateRepoSlug("invalid-slug").isFailure)
        assertTrue(GitHubCICDClient.validateDirectApkUrl("https://github.com/nasim/app/releases/download/v2.0/app.apk").isSuccess)
        assertTrue(GitHubCICDClient.validateDirectApkUrl("http://insecure.example.com/app.apk").isFailure)
        assertTrue(GitHubCICDClient.validateDirectApkUrl("https://127.0.0.1/app.apk").isFailure)
    }

    @Test
    fun `version comparison detects newer apk updates accurately`() {
        assertTrue(compareSemVer("2.1.0", "2.0.0") > 0)
        assertEquals(0, compareSemVer("v2.0.0", "2.0.0"))
        assertTrue(compareSemVer("1.9.5", "2.0.0") < 0)

        val installed = InstalledAppStatus(
            packageName = "com.nasim.aimobileagent",
            isInstalled = true,
            versionCode = 200L,
            versionName = "2.0.0"
        )
        val newerRelease = RemoteApkRelease(
            tagName = "v2.0.1",
            releaseTitle = "2.0.1",
            packageName = "com.nasim.aimobileagent",
            versionCode = 201L,
            versionName = "2.0.1",
            apkFileName = "app.apk",
            apkDownloadUrl = "https://example.com/app.apk",
            sizeBytes = 1024L
        )
        val sameRelease = newerRelease.copy(versionCode = 200L, versionName = "2.0.0")

        assertTrue(isRemoteNewer(installed, newerRelease))
        assertFalse(isRemoteNewer(installed, sameRelease))
    }
}
