package com.tracex.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tracex.app.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "tracex_settings")

class SettingsStore(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_LANG = stringPreferencesKey("language_code")
        private val KEY_AUTO_UPDATE = booleanPreferencesKey("auto_update")
        private val KEY_LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        private val KEY_SPEED_VIEW_MODE = stringPreferencesKey("speed_view_mode")
        private val KEY_WIFI_BEEP = booleanPreferencesKey("wifi_beep")
        private val KEY_WIFI_MONITOR = booleanPreferencesKey("wifi_monitor")
        private const val SYNC_PREFS = "tracex_sync_prefs"

        fun getLanguageCodeSync(context: Context): String {
            return runCatching {
                context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE)
                    .getString("language_code", "pt") ?: "pt"
            }.getOrDefault("pt")
        }
    }

    val themeMode: Flow<AppThemeMode>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs ->
                when (prefs[KEY_THEME]) {
                    "AMOLED" -> AppThemeMode.AMOLED
                    "LIGHT" -> AppThemeMode.LIGHT
                    else -> AppThemeMode.DARK
                }
            }

    val languageCode: Flow<String>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs -> prefs[KEY_LANG] ?: "pt" }

    val autoUpdateEnabled: Flow<Boolean>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs -> prefs[KEY_AUTO_UPDATE] ?: true }

    val lastUpdateCheck: Flow<Long>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs -> prefs[KEY_LAST_UPDATE_CHECK] ?: 0L }

    val speedViewMode: Flow<String>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs -> prefs[KEY_SPEED_VIEW_MODE] ?: "CHARTS" }

    val wifiBeepEnabled: Flow<Boolean>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs -> prefs[KEY_WIFI_BEEP] ?: false }

    val wifiMonitorEnabled: Flow<Boolean>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs -> prefs[KEY_WIFI_MONITOR] ?: false }

    suspend fun setThemeMode(mode: AppThemeMode) {
        appContext.dataStore.edit { it[KEY_THEME] = mode.name }
    }

    suspend fun setLanguageCode(code: String) {
        appContext.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE)
            .edit().putString("language_code", code).apply()
        appContext.dataStore.edit { it[KEY_LANG] = code }
    }

    fun getLanguageCodeSync(): String = getLanguageCodeSync(appContext)

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        appContext.dataStore.edit { it[KEY_AUTO_UPDATE] = enabled }
    }

    suspend fun setLastUpdateCheck(ts: Long) {
        appContext.dataStore.edit { it[KEY_LAST_UPDATE_CHECK] = ts }
    }

    suspend fun setSpeedViewMode(mode: String) {
        appContext.dataStore.edit { it[KEY_SPEED_VIEW_MODE] = mode }
    }

    suspend fun setWifiBeepEnabled(enabled: Boolean) {
        appContext.dataStore.edit { it[KEY_WIFI_BEEP] = enabled }
    }

    suspend fun setWifiMonitorEnabled(enabled: Boolean) {
        appContext.dataStore.edit { it[KEY_WIFI_MONITOR] = enabled }
    }
}
