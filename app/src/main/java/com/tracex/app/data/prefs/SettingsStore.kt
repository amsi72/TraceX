package com.tracex.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.traceXDataStore by preferencesDataStore(name = "tracex_settings")

data class UserSettings(
    val themeMode: String = "dark",
    val languageCode: String = "pt",
    val autoCheckUpdates: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val defaultPingCount: Int = 4,
    val defaultTimeoutMs: Int = 1500
)

class SettingsStore(private val context: Context) {

    private val syncPrefs = context.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)

    val settingsFlow: Flow<UserSettings> = context.traceXDataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[KEY_THEME_MODE] ?: "dark",
            languageCode = prefs[KEY_LANGUAGE_CODE] ?: getSavedLanguageSync(context),
            autoCheckUpdates = prefs[KEY_AUTO_CHECK_UPDATES] ?: true,
            lastUpdateCheckMs = prefs[KEY_LAST_UPDATE_CHECK_MS] ?: 0L,
            defaultPingCount = prefs[KEY_PING_COUNT] ?: 4,
            defaultTimeoutMs = prefs[KEY_TIMEOUT_MS] ?: 1500
        )
    }

    suspend fun setThemeMode(mode: String) {
        context.traceXDataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun setLanguageCode(lang: String) {
        syncPrefs.edit().putString(KEY_SYNC_LANGUAGE, lang).apply()
        context.traceXDataStore.edit { it[KEY_LANGUAGE_CODE] = lang }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.traceXDataStore.edit { it[KEY_AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.traceXDataStore.edit { it[KEY_LAST_UPDATE_CHECK_MS] = timestampMs }
    }

    suspend fun setDefaultPingCount(count: Int) {
        context.traceXDataStore.edit { it[KEY_PING_COUNT] = count.coerceIn(1, 100) }
    }

    suspend fun setDefaultTimeoutMs(timeoutMs: Int) {
        context.traceXDataStore.edit { it[KEY_TIMEOUT_MS] = timeoutMs.coerceIn(200, 10000) }
    }

    companion object {
        private const val SYNC_PREFS_NAME = "tracex_locale_sync"
        private const val KEY_SYNC_LANGUAGE = "language_code"

        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LANGUAGE_CODE = stringPreferencesKey("language_code")
        private val KEY_AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        private val KEY_LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        private val KEY_PING_COUNT = intPreferencesKey("default_ping_count")
        private val KEY_TIMEOUT_MS = intPreferencesKey("default_timeout_ms")

        fun getSavedLanguageSync(context: Context): String {
            return context.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SYNC_LANGUAGE, "pt") ?: "pt"
        }
    }
}
