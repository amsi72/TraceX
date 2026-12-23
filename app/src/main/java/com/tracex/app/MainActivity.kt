package com.tracex.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.engine.UpdateChecker
import com.tracex.app.navigation.AppNavGraph
import com.tracex.app.ui.theme.AppThemeMode
import com.tracex.app.ui.theme.TraceXTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    override fun attachBaseContext(newBase: Context) {
        val localizedContext = runCatching {
            val code = SettingsStore.getLanguageCodeSync(newBase)
            val locale = Locale(code)
            Locale.setDefault(locale)
            val cfg = Configuration(newBase.resources.configuration)
            cfg.setLocale(locale)
            newBase.createConfigurationContext(cfg)
        }.getOrDefault(newBase)
        super.attachBaseContext(localizedContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestCorePermissions()

        val initialRoute = intent?.getStringExtra("route")?.takeIf { it.isNotBlank() } ?: "home"

        setContent {
            val settings = remember { SettingsStore(applicationContext) }
            val themeMode by settings.themeMode.collectAsState(initial = AppThemeMode.DARK)
            val autoUpdate by settings.autoUpdateEnabled.collectAsState(initial = true)
            val scope = rememberCoroutineScope()

            LaunchedEffect(autoUpdate) {
                if (autoUpdate) {
                    runCatching {
                        val lastCheck = settings.lastUpdateCheck.first()
                        val now = System.currentTimeMillis()
                        if (now - lastCheck >= 24L * 60L * 60L * 1000L) {
                            settings.setLastUpdateCheck(now)
                            UpdateChecker.checkLatestRelease().onSuccess { rel ->
                                if (rel.isNewer) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        getString(R.string.update_available, rel.versionTag),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    }
                }
            }

            TraceXTheme(themeMode = themeMode) {
                AppNavGraph(
                    startRoute = initialRoute,
                    onChangeLanguage = { code ->
                        scope.launch {
                            settings.setLanguageCode(code)
                            recreate()
                        }
                    }
                )
            }
        }
    }

    private fun requestCorePermissions() {
        val required = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            required.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permLauncher.launch(missing.toTypedArray())
        }
    }
}
