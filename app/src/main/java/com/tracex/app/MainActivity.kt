package com.tracex.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.compose.rememberNavController
import com.tracex.app.data.prefs.SettingsStore
import com.tracex.app.data.prefs.UserSettings
import com.tracex.app.engine.UpdateChecker
import com.tracex.app.navigation.AppNavGraph
import com.tracex.app.ui.theme.TraceXTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val lang = SettingsStore.getSavedLanguageSync(newBase)
        val locale = when (lang) {
            "en" -> Locale.ENGLISH
            "es" -> Locale("es")
            else -> Locale("pt", "BR")
        }
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        val app = application as TraceXApp
        val startRoute = intent?.getStringExtra("start_route")

        setContent {
            val settings by app.settingsStore.settingsFlow.collectAsState(initial = UserSettings())
            val navController = rememberNavController()

            LaunchedEffect(settings.autoUpdateCheck, settings.lastUpdateCheckEpochMs) {
                val now = System.currentTimeMillis()
                val twentyFourHoursMs = 24L * 60L * 60L * 1000L
                if (settings.autoUpdateCheck && (now - settings.lastUpdateCheckEpochMs) >= twentyFourHoursMs) {
                    app.settingsStore.setLastUpdateCheckEpochMs(now)
                    UpdateChecker.checkLatestRelease()
                }
            }

            TraceXTheme(themeMode = settings.themeMode) {
                AppNavGraph(
                    navController = navController,
                    app = app,
                    settings = settings,
                    initialRouteOverride = startRoute,
                    onLanguageChanged = { newLang ->
                        SettingsStore.saveLanguageCacheSync(this@MainActivity, newLang)
                        recreate()
                    }
                )
            }
        }
    }
}
