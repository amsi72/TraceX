package com.tracex.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tracex_settings")

enum class AutoBackupFrequency(val key: String) {
    OFF("off"),
    HOURLY("hourly"),
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    ON_CHANGE("on_change");

    companion object {
        fun fromKey(key: String?): AutoBackupFrequency =
            entries.firstOrNull { it.key == key } ?: OFF
    }
}

data class UserSettings(
    val languageCode: String = "pt",
    val themeMode: String = "dark",
    val autoUpdateCheck: Boolean = true,
    val lastUpdateCheckEpochMs: Long = 0L,
    val defaultPingCount: Int = 4,
    val defaultTimeoutMs: Int = 1500,
    val autoBackupFrequency: AutoBackupFrequency = AutoBackupFrequency.OFF,
    val lastAutoBackupEpochMs: Long = 0L
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val THEME = stringPreferencesKey("theme_mode")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update_check")
        val LAST_UPDATE_CHECK = intPreferencesKey("last_update_check_sec")
        val PING_COUNT = intPreferencesKey("default_ping_count")
        val TIMEOUT_MS = intPreferencesKey("default_timeout_ms")
        val AUTO_BACKUP_FREQ = stringPreferencesKey("auto_backup_frequency")
        val LAST_AUTO_BACKUP_SEC = intPreferencesKey("last_auto_backup_sec")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            languageCode = prefs[Keys.LANGUAGE] ?: "pt",
            themeMode = prefs[Keys.THEME] ?: "dark",
            autoUpdateCheck = prefs[Keys.AUTO_UPDATE] ?: true,
            lastUpdateCheckEpochMs = (prefs[Keys.LAST_UPDATE_CHECK] ?: 0).toLong() * 1000L,
            defaultPingCount = prefs[Keys.PING_COUNT] ?: 4,
            defaultTimeoutMs = prefs[Keys.TIMEOUT_MS] ?: 1500,
            autoBackupFrequency = AutoBackupFrequency.fromKey(prefs[Keys.AUTO_BACKUP_FREQ]),
            lastAutoBackupEpochMs = (prefs[Keys.LAST_AUTO_BACKUP_SEC] ?: 0).toLong() * 1000L
        )
    }

    suspend fun setLanguageCode(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME] = mode }
    }

    suspend fun setAutoUpdateCheck(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_UPDATE] = enabled }
    }

    suspend fun setLastUpdateCheckEpochMs(epochMs: Long) {
        context.dataStore.edit { it[Keys.LAST_UPDATE_CHECK] = (epochMs / 1000L).toInt() }
    }

    suspend fun setDefaultPingCount(count: Int) {
        context.dataStore.edit { it[Keys.PING_COUNT] = count.coerceIn(1, 50) }
    }

    suspend fun setDefaultTimeoutMs(timeoutMs: Int) {
        context.dataStore.edit { it[Keys.TIMEOUT_MS] = timeoutMs.coerceIn(300, 10000) }
    }

    suspend fun setAutoBackupFrequency(freq: AutoBackupFrequency) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_FREQ] = freq.key }
    }

    suspend fun setLastAutoBackupEpochMs(epochMs: Long) {
        context.dataStore.edit { it[Keys.LAST_AUTO_BACKUP_SEC] = (epochMs / 1000L).toInt() }
    }

    companion object {
        fun getSavedLanguageSync(context: Context): String {
            return runCatching {
                val prefs = context.getSharedPreferences("tracex_lang_cache", Context.MODE_PRIVATE)
                prefs.getString("lang", "pt") ?: "pt"
            }.getOrDefault("pt")
        }

        fun saveLanguageCacheSync(context: Context, lang: String) {
            runCatching {
                context.getSharedPreferences("tracex_lang_cache", Context.MODE_PRIVATE)
                    .edit()
                    .putString("lang", lang)
                    .apply()
            }
        }
    }
}
