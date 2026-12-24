package com.tracex.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.navigation.AppNavGraph
import com.tracex.app.navigation.TargetHostHolder
import com.tracex.app.shizuku.ShizukuManager
import com.tracex.app.ui.theme.AppThemeMode
import com.tracex.app.ui.theme.TraceXTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val externalRouteFlow = MutableStateFlow<String?>(null)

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
        runCatching { ShizukuManager.init(this) }
        requestCorePermissions()
        handleIncomingIntent(intent)

        val initialRoute = intent?.getStringExtra("route")?.takeIf { it.isNotBlank() } ?: "home"

        setContent {
            val settings = remember { SettingsStore(applicationContext) }
            val themeMode by settings.themeMode.collectAsState(initial = AppThemeMode.DARK)
            val pendingExternalRoute by externalRouteFlow.collectAsState()
            val scope = rememberCoroutineScope()

            TraceXTheme(themeMode = themeMode) {
                AppNavGraph(
                    startRoute = initialRoute,
                    externalRoute = pendingExternalRoute,
                    onConsumeExternalRoute = { externalRouteFlow.value = null },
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
        val newRoute = intent.getStringExtra("route")?.takeIf { it.isNotBlank() }
        if (newRoute != null) {
            externalRouteFlow.value = newRoute
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            TargetHostHolder.publishSharedText(shared)
        }
    }

    private fun requestCorePermissions() {
        val required = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            required.add(Manifest.permission.POST_NOTIFICATIONS)
            required.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permLauncher.launch(missing.toTypedArray())
        }
    }
}
