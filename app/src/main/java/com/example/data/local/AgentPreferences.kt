package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.agentDataStore: DataStore<Preferences> by preferencesDataStore(name = "agent_prefs")

data class AgentSettings(
    val netlifyBaseUrl: String = "",
    val netlifyBearerToken: String = "",
    val deviceId: String = "",
    val voiceLanguageMode: String = "AUTO", // AUTO, HI, EN
    val ttsEnabled: Boolean = true,
    val whatsappPhoneNumberId: String = "",
    val instagramBusinessId: String = "",
    val lastSyncTimestamp: Long = 0L,
    val githubRepo: String = "",
    val githubToken: String = "",
    val directApkUrl: String = "",
    val targetPackageName: String = "com.nasim.aimobileagent"
)

class AgentPreferences(private val context: Context) {

    private object Keys {
        val NETLIFY_BASE_URL = stringPreferencesKey("netlify_base_url")
        val NETLIFY_BEARER_TOKEN = stringPreferencesKey("netlify_bearer_token")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val VOICE_LANGUAGE_MODE = stringPreferencesKey("voice_language_mode")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val WHATSAPP_PHONE_ID = stringPreferencesKey("whatsapp_phone_id")
        val INSTAGRAM_BUSINESS_ID = stringPreferencesKey("instagram_business_id")
        val LAST_SYNC_TS = longPreferencesKey("last_sync_ts")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val DIRECT_APK_URL = stringPreferencesKey("direct_apk_url")
        val TARGET_PACKAGE_NAME = stringPreferencesKey("target_package_name")
    }

    val settingsFlow: Flow<AgentSettings> = context.agentDataStore.data.map { prefs ->
        AgentSettings(
            netlifyBaseUrl = prefs[Keys.NETLIFY_BASE_URL].orEmpty(),
            netlifyBearerToken = prefs[Keys.NETLIFY_BEARER_TOKEN].orEmpty(),
            deviceId = prefs[Keys.DEVICE_ID].orEmpty(),
            voiceLanguageMode = prefs[Keys.VOICE_LANGUAGE_MODE] ?: "AUTO",
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            whatsappPhoneNumberId = prefs[Keys.WHATSAPP_PHONE_ID].orEmpty(),
            instagramBusinessId = prefs[Keys.INSTAGRAM_BUSINESS_ID].orEmpty(),
            lastSyncTimestamp = prefs[Keys.LAST_SYNC_TS] ?: 0L,
            githubRepo = prefs[Keys.GITHUB_REPO].orEmpty(),
            githubToken = prefs[Keys.GITHUB_TOKEN].orEmpty(),
            directApkUrl = prefs[Keys.DIRECT_APK_URL].orEmpty(),
            targetPackageName = prefs[Keys.TARGET_PACKAGE_NAME]?.ifBlank { "com.nasim.aimobileagent" }
                ?: "com.nasim.aimobileagent"
        )
    }

    suspend fun ensureDeviceId(): String {
        val current = context.agentDataStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val generated = "android-${UUID.randomUUID().toString().take(8)}"
        context.agentDataStore.edit { it[Keys.DEVICE_ID] = generated }
        return generated
    }

    suspend fun getSettingsOnce(): AgentSettings {
        ensureDeviceId()
        return settingsFlow.first()
    }

    suspend fun updateNetlifyConfig(baseUrl: String, bearerToken: String) {
        context.agentDataStore.edit { prefs ->
            prefs[Keys.NETLIFY_BASE_URL] = baseUrl.trim().trimEnd('/')
            prefs[Keys.NETLIFY_BEARER_TOKEN] = bearerToken.trim()
        }
    }

    suspend fun updateMetaIds(whatsappPhoneId: String, instagramBusinessId: String) {
        context.agentDataStore.edit { prefs ->
            prefs[Keys.WHATSAPP_PHONE_ID] = whatsappPhoneId.trim()
            prefs[Keys.INSTAGRAM_BUSINESS_ID] = instagramBusinessId.trim()
        }
    }

    suspend fun updateVoiceLanguage(mode: String) {
        context.agentDataStore.edit { it[Keys.VOICE_LANGUAGE_MODE] = mode }
    }

    suspend fun updateTtsEnabled(enabled: Boolean) {
        context.agentDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun updateLastSyncTimestamp(ts: Long) {
        context.agentDataStore.edit { it[Keys.LAST_SYNC_TS] = ts }
    }

    suspend fun updateInstallerConfig(
        githubRepo: String,
        githubToken: String,
        directApkUrl: String,
        targetPackageName: String
    ) {
        context.agentDataStore.edit { prefs ->
            prefs[Keys.GITHUB_REPO] = githubRepo.trim().removePrefix("https://github.com/").trim('/')
            prefs[Keys.GITHUB_TOKEN] = githubToken.trim()
            prefs[Keys.DIRECT_APK_URL] = directApkUrl.trim()
            prefs[Keys.TARGET_PACKAGE_NAME] = targetPackageName.trim().ifBlank { "com.nasim.aimobileagent" }
        }
    }
}
