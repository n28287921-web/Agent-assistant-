package com.example

import com.example.data.firebase.AgentCloudLog
import com.example.data.firebase.AgentCloudMessage
import com.example.data.firebase.AgentCloudTask
import com.example.data.firebase.CloudEnumUtils
import com.example.data.firebase.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun cloudEnumUtils_normalizesToAllowlistedUppercase() {
        assertEquals("AUTO", CloudEnumUtils.normalizeLanguageCode("invalid"))
        assertEquals("HI", CloudEnumUtils.normalizeLanguageCode(" hi "))
        assertEquals("SCHEDULED", CloudEnumUtils.normalizeTaskStatus("unknown"))
        assertEquals("COMPLETED", CloudEnumUtils.normalizeTaskStatus("completed"))
        assertEquals("NETLIFY_SYNC", CloudEnumUtils.normalizeTaskActionType("netlify_sync"))
        assertEquals("REMINDER", CloudEnumUtils.normalizeTaskActionType("anything"))
        assertEquals("USER", CloudEnumUtils.normalizeMessageRole("bad_role"))
        assertEquals("CONFIRMED", CloudEnumUtils.normalizeLogStatus("confirmed"))
    }

    @Test
    fun cloudModels_toCreateMap_excludesDocumentIdAndNulls() {
        val profile = UserProfile(
            id = "uid_123",
            userId = "uid_123",
            displayName = "Nasim",
            email = "nasim@example.com",
            photoUrl = null,
            preferredLanguage = "HI"
        ).toCreateMap()
        assertFalse(profile.containsKey("id"))
        assertFalse(profile.containsKey("photoUrl"))
        assertTrue(profile.containsKey("createdAt"))
        assertTrue(profile.containsKey("updatedAt"))

        val task = AgentCloudTask(
            id = "task_1",
            userId = "uid_123",
            title = "Sync",
            actionType = "NETLIFY_SYNC",
            payload = "test",
            scheduleType = "ONE_TIME",
            status = "SCHEDULED",
            resultSummary = null
        ).toCreateMap()
        assertFalse(task.containsKey("id"))
        assertFalse(task.containsKey("resultSummary"))

        val msg = AgentCloudMessage(
            id = "msg_1",
            userId = "uid_123",
            role = "USER",
            text = "Namaste",
            languageCode = "HI",
            actionTag = null
        ).toCreateMap()
        assertFalse(msg.containsKey("id"))
        assertFalse(msg.containsKey("actionTag"))

        val log = AgentCloudLog(
            id = "log_1",
            userId = "uid_123",
            category = "AUTH",
            summary = "Signed in",
            status = "SUCCESS"
        ).toCreateMap()
        assertFalse(log.containsKey("id"))
    }
}
