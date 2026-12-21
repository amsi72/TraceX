package com.tracex.app.ui.system

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tracex.app.R
import com.tracex.app.data.prefs.AutoBackupFrequency
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.data.prefs.UserSettings
import com.tracex.app.ui.components.TraceXStandardTopBar
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: UserSettings,
    settingsStore: SettingsStore,
    onLanguageChanged: (String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TraceXStandardTopBar(
                title = stringResource(R.string.menu_settings),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val themeOptions = listOf(
                        "dark" to stringResource(R.string.settings_theme_dark),
                        "amoled" to stringResource(R.string.settings_theme_amoled),
                        "light" to stringResource(R.string.settings_theme_light),
                        "system" to stringResource(R.string.settings_theme_system)
                    )
                    themeOptions.forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { scope.launch { settingsStore.setThemeMode(key) } }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.themeMode == key,
                                onClick = { scope.launch { settingsStore.setThemeMode(key) } }
                            )
                            Text(text = label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.backup_auto_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val backupOptions = listOf(
                        AutoBackupFrequency.OFF to stringResource(R.string.backup_freq_off),
                        AutoBackupFrequency.HOURLY to stringResource(R.string.backup_freq_hourly),
                        AutoBackupFrequency.DAILY to stringResource(R.string.backup_freq_daily),
                        AutoBackupFrequency.WEEKLY to stringResource(R.string.backup_freq_weekly),
                        AutoBackupFrequency.MONTHLY to stringResource(R.string.backup_freq_monthly),
                        AutoBackupFrequency.ON_CHANGE to stringResource(R.string.backup_freq_onchange)
                    )
                    backupOptions.forEach { (freq, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { scope.launch { settingsStore.setAutoBackupFrequency(freq) } }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.autoBackupFrequency == freq,
                                onClick = { scope.launch { settingsStore.setAutoBackupFrequency(freq) } }
                            )
                            Text(text = label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.language_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val langOptions = listOf(
                        "pt" to stringResource(R.string.language_pt),
                        "en" to stringResource(R.string.language_en),
                        "es" to stringResource(R.string.language_es)
                    )
                    langOptions.forEach { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        settingsStore.setLanguageCode(code)
                                        onLanguageChanged(code)
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.languageCode == code,
                                onClick = {
                                    scope.launch {
                                        settingsStore.setLanguageCode(code)
                                        onLanguageChanged(code)
                                    }
                                }
                            )
                            Text(text = label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = "${stringResource(R.string.settings_ping_count)}: ${settings.defaultPingCount}", style = MaterialTheme.typography.titleMedium)
                    Slider(
                        value = settings.defaultPingCount.toFloat(),
                        onValueChange = { value -> scope.launch { settingsStore.setDefaultPingCount(value.toInt()) } },
                        valueRange = 1f..20f
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = "${stringResource(R.string.settings_timeout_ms)}: ${settings.defaultTimeoutMs} ms", style = MaterialTheme.typography.titleMedium)
                    Slider(
                        value = settings.defaultTimeoutMs.toFloat(),
                        onValueChange = { value -> scope.launch { settingsStore.setDefaultTimeoutMs(value.toInt()) } },
                        valueRange = 500f..5000f
                    )
                }
            }
        }
    }
}
