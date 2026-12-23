package com.tracex.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tracex.app.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "tracex_settings")

class SettingsStore(private val context: Context) {

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_LANG = stringPreferencesKey("language_code")
        private val KEY_AUTO_UPDATE = booleanPreferencesKey("auto_update")
        private val KEY_LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        private val KEY_SPEED_VIEW_MODE = stringPreferencesKey("speed_view_mode")
        private val KEY_WIFI_BEEP = booleanPreferencesKey("wifi_beep")
        private val KEY_WIFI_MONITOR = booleanPreferencesKey("wifi_monitor")
        private const val SYNC_PREFS = "tracex_sync_prefs"
    }

    val themeMode: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        when (prefs[KEY_THEME]) {
            "AMOLED" -> AppThemeMode.AMOLED
            "LIGHT" -> AppThemeMode.LIGHT
            else -> AppThemeMode.DARK
        }
    }

    val languageCode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_LANG] ?: "pt"
    }

    val autoUpdateEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_UPDATE] ?: true
    }

    val lastUpdateCheck: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_UPDATE_CHECK] ?: 0L
    }

    val speedViewMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_SPEED_VIEW_MODE] ?: "GAUGE"
    }

    val wifiBeepEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_WIFI_BEEP] ?: false
    }

    val wifiMonitorEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_WIFI_MONITOR] ?: false
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[KEY_THEME] = mode.name }
    }

    suspend fun setLanguageCode(code: String) {
        context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE)
            .edit().putString("language_code", code).apply()
        context.dataStore.edit { it[KEY_LANG] = code }
    }

    fun getLanguageCodeSync(): String {
        return context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE)
            .getString("language_code", "pt") ?: "pt"
    }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_UPDATE] = enabled }
    }

    suspend fun setLastUpdateCheck(ts: Long) {
        context.dataStore.edit { it[KEY_LAST_UPDATE_CHECK] = ts }
    }

    suspend fun setSpeedViewMode(mode: String) {
        context.dataStore.edit { it[KEY_SPEED_VIEW_MODE] = mode }
    }

    suspend fun setWifiBeepEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_WIFI_BEEP] = enabled }
    }

    suspend fun setWifiMonitorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_WIFI_MONITOR] = enabled }
    }
}
