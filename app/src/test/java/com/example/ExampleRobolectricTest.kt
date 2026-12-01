package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.network.NetlifyClientFactory
import com.example.system.PermissionInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
    fun `permission inspector returns valid snapshot`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val snapshot = PermissionInspector.inspect(context)
        assertEquals(8, snapshot.totalCount)
    }
}
