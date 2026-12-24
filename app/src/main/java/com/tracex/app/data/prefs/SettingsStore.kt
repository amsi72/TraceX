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

data class LatencyHostEntry(
    val label: String,
    val host: String,
    val isCustom: Boolean = false
)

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
        private val KEY_WEB_TEST_CUSTOM_URL = stringPreferencesKey("web_test_custom_url")
        private val KEY_LATENCY_CUSTOM_HOSTS = stringPreferencesKey("latency_custom_hosts")
        private val KEY_LATENCY_PINNED_HOSTS = stringPreferencesKey("latency_pinned_hosts")
        private val KEY_STATUS_CUSTOM_SITES = stringPreferencesKey("status_custom_sites")
        private const val SYNC_PREFS = "tracex_sync_prefs"

        val DEFAULT_LATENCY_PINNED = listOf("GATEWAY", "8.8.8.8", "1.1.1.1", "facebook.com")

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

    val webTestCustomUrl: Flow<String>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs -> prefs[KEY_WEB_TEST_CUSTOM_URL] ?: "" }

    val latencyCustomHosts: Flow<List<LatencyHostEntry>>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs ->
                val raw = prefs[KEY_LATENCY_CUSTOM_HOSTS].orEmpty()
                if (raw.isBlank()) emptyList()
                else raw.split("\n").mapNotNull { line ->
                    val parts = line.split("|")
                    val host = parts.getOrNull(1)?.trim().orEmpty()
                    val label = parts.getOrNull(0)?.trim()?.ifBlank { host }.orEmpty()
                    if (host.isNotBlank()) LatencyHostEntry(label = label, host = host, isCustom = true) else null
                }
            }

    val latencyPinnedHosts: Flow<List<String>>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs ->
                val raw = prefs[KEY_LATENCY_PINNED_HOSTS]
                if (raw.isNullOrBlank()) DEFAULT_LATENCY_PINNED
                else raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
            }

    val statusCustomSites: Flow<List<String>>
        get() = appContext.dataStore.data
            .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
            .map { prefs ->
                val raw = prefs[KEY_STATUS_CUSTOM_SITES].orEmpty()
                if (raw.isBlank()) listOf("https://www.google.com", "https://www.cloudflare.com")
                else raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }
            }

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

    suspend fun setWebTestCustomUrl(url: String) {
        appContext.dataStore.edit { it[KEY_WEB_TEST_CUSTOM_URL] = url.trim() }
    }

    suspend fun setLatencyCustomHosts(hosts: List<LatencyHostEntry>) {
        val serialized = hosts.joinToString("\n") { "${it.label.replace("|", "")}|${it.host.replace("|", "")}" }
        appContext.dataStore.edit { it[KEY_LATENCY_CUSTOM_HOSTS] = serialized }
    }

    suspend fun setLatencyPinnedHosts(pinned: List<String>) {
        appContext.dataStore.edit { it[KEY_LATENCY_PINNED_HOSTS] = pinned.joinToString(",") }
    }

    suspend fun setStatusCustomSites(sites: List<String>) {
        appContext.dataStore.edit { it[KEY_STATUS_CUSTOM_SITES] = sites.distinct().joinToString("\n") }
    }
}
