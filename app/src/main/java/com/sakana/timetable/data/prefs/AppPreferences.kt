package com.sakana.timetable.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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
    // In-app multimodal AI provider config (for screenshot / PDF / text smart import)
    val aiProviderPreset: String = "OPENAI",
    val aiBaseUrl: String = "https://api.openai.com/v1",
    val aiApiKey: String = "",
    val aiModel: String = "gpt-4.1-mini",
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SHOW_WEEKEND = booleanPreferencesKey("show_weekend")
        val SHOW_NON_CURRENT_WEEK = booleanPreferencesKey("show_non_current_week")
        val SERVER_PORT = intPreferencesKey("server_port")
        val SERVER_AUTO_START = booleanPreferencesKey("server_auto_start")
        val REQUIRE_APPROVAL_ALL_AI = booleanPreferencesKey("require_approval_all_ai")
        val AI_PROVIDER_PRESET = stringPreferencesKey("ai_provider_preset")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")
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
            aiProviderPreset = prefs[Keys.AI_PROVIDER_PRESET] ?: "OPENAI",
            aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "https://api.openai.com/v1",
            aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
            aiModel = prefs[Keys.AI_MODEL] ?: "gpt-4.1-mini",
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

    suspend fun updateAiImportConfig(preset: String, baseUrl: String, apiKey: String, model: String) {
        context.appDataStore.edit {
            it[Keys.AI_PROVIDER_PRESET] = preset
            it[Keys.AI_BASE_URL] = baseUrl.trim()
            it[Keys.AI_API_KEY] = apiKey.trim()
            it[Keys.AI_MODEL] = model.trim()
        }
    }
}
