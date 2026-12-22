package com.sakana.timetable.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "sakana_timetable_prefs")

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showWeekend: Boolean = true,
    val showNonCurrentWeekCourses: Boolean = true,
    val serverPort: Int = 8765,
    val serverAutoStart: Boolean = false,
    val requireApprovalForAllAi: Boolean = false,
    // Cloudflare Workers + D1 Cloud Sync (24/7 public HTTPS access for Muse / external AIs)
    val cloudSyncEnabled: Boolean = false,
    val cloudBaseUrl: String = "",
    val cloudAdminSecret: String = "",
    val cloudLastRevision: Long = 0L,
    val cloudLastSyncAt: Long = 0L,
    // School Educational Portal WebView import settings
    val savedPortalUrl: String = "https://jwgl.cwxu.edu.cn/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html",
    val portalDesktopMode: Boolean = false,
    // In-app multimodal AI provider config (for screenshot / PDF / text smart import)
    val aiProviderPreset: String = "OPENAI",
    val aiBaseUrl: String = "https://api.openai.com/v1",
    val aiApiKey: String = "",
    val aiModel: String = "gpt-4.1-mini",
    // First-launch beginner onboarding guide state
    val onboardingCompleted: Boolean = false,
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SHOW_WEEKEND = booleanPreferencesKey("show_weekend")
        val SHOW_NON_CURRENT_WEEK = booleanPreferencesKey("show_non_current_week")
        val SERVER_PORT = intPreferencesKey("server_port")
        val SERVER_AUTO_START = booleanPreferencesKey("server_auto_start")
        val REQUIRE_APPROVAL_ALL_AI = booleanPreferencesKey("require_approval_all_ai")
        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val CLOUD_BASE_URL = stringPreferencesKey("cloud_base_url")
        val CLOUD_ADMIN_SECRET = stringPreferencesKey("cloud_admin_secret")
        val CLOUD_LAST_REVISION = longPreferencesKey("cloud_last_revision")
        val CLOUD_LAST_SYNC_AT = longPreferencesKey("cloud_last_sync_at")
        val SAVED_PORTAL_URL = stringPreferencesKey("saved_portal_url")
        val PORTAL_DESKTOP_MODE = booleanPreferencesKey("portal_desktop_mode")
        val AI_PROVIDER_PRESET = stringPreferencesKey("ai_provider_preset")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val preferencesFlow: Flow<UserPreferences> = context.appDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            showWeekend = prefs[Keys.SHOW_WEEKEND] ?: true,
            showNonCurrentWeekCourses = prefs[Keys.SHOW_NON_CURRENT_WEEK] ?: true,
            serverPort = (prefs[Keys.SERVER_PORT] ?: 8765).coerceIn(1024, 65535),
            serverAutoStart = prefs[Keys.SERVER_AUTO_START] ?: false,
            requireApprovalForAllAi = prefs[Keys.REQUIRE_APPROVAL_ALL_AI] ?: false,
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC_ENABLED] ?: false,
            cloudBaseUrl = prefs[Keys.CLOUD_BASE_URL] ?: "",
            cloudAdminSecret = prefs[Keys.CLOUD_ADMIN_SECRET] ?: "",
            cloudLastRevision = prefs[Keys.CLOUD_LAST_REVISION] ?: 0L,
            cloudLastSyncAt = prefs[Keys.CLOUD_LAST_SYNC_AT] ?: 0L,
            savedPortalUrl = prefs[Keys.SAVED_PORTAL_URL] ?: "https://jwgl.cwxu.edu.cn/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html",
            portalDesktopMode = prefs[Keys.PORTAL_DESKTOP_MODE] ?: false,
            aiProviderPreset = prefs[Keys.AI_PROVIDER_PRESET] ?: "OPENAI",
            aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "https://api.openai.com/v1",
            aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
            aiModel = prefs[Keys.AI_MODEL] ?: "gpt-4.1-mini",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.appDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setShowWeekend(show: Boolean) {
        context.appDataStore.edit { it[Keys.SHOW_WEEKEND] = show }
    }

    suspend fun setShowNonCurrentWeekCourses(show: Boolean) {
        context.appDataStore.edit { it[Keys.SHOW_NON_CURRENT_WEEK] = show }
    }

    suspend fun setServerPort(port: Int) {
        context.appDataStore.edit { it[Keys.SERVER_PORT] = port.coerceIn(1024, 65535) }
    }

    suspend fun setServerAutoStart(autoStart: Boolean) {
        context.appDataStore.edit { it[Keys.SERVER_AUTO_START] = autoStart }
    }

    suspend fun setRequireApprovalForAllAi(require: Boolean) {
        context.appDataStore.edit { it[Keys.REQUIRE_APPROVAL_ALL_AI] = require }
    }

    suspend fun updateCloudSyncConfig(enabled: Boolean, baseUrl: String, adminSecret: String) {
        context.appDataStore.edit {
            it[Keys.CLOUD_SYNC_ENABLED] = enabled
            it[Keys.CLOUD_BASE_URL] = baseUrl.trim().trimEnd('/')
            it[Keys.CLOUD_ADMIN_SECRET] = adminSecret.trim()
        }
    }

    suspend fun updateCloudSyncCheckpoint(revision: Long, syncedAt: Long = System.currentTimeMillis()) {
        context.appDataStore.edit {
            it[Keys.CLOUD_LAST_REVISION] = revision
            it[Keys.CLOUD_LAST_SYNC_AT] = syncedAt
        }
    }

    suspend fun savePortalUrl(url: String) {
        val cleaned = url.trim()
        if (cleaned.isNotBlank()) {
            context.appDataStore.edit { it[Keys.SAVED_PORTAL_URL] = cleaned }
        }
    }

    suspend fun setPortalDesktopMode(desktop: Boolean) {
        context.appDataStore.edit { it[Keys.PORTAL_DESKTOP_MODE] = desktop }
    }

    suspend fun updateAiImportConfig(preset: String, baseUrl: String, apiKey: String, model: String) {
        context.appDataStore.edit {
            it[Keys.AI_PROVIDER_PRESET] = preset
            it[Keys.AI_BASE_URL] = baseUrl.trim()
            it[Keys.AI_API_KEY] = apiKey.trim()
            it[Keys.AI_MODEL] = model.trim()
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.appDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }
}
