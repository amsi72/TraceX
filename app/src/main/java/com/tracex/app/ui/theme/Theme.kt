package com.tracex.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColors = darkColorScheme(
    primary = BluePrimaryDark,
    onPrimary = Color(0xFF041C2C),
    secondary = BlueSecondaryDark,
    onSecondary = Color(0xFF041C2C),
    tertiary = StatusGreen,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = StatusRed,
    onError = Color.White
)

private val AmoledColors = darkColorScheme(
    primary = BluePrimaryDark,
    onPrimary = Color(0xFF041C2C),
    secondary = BlueSecondaryDark,
    onSecondary = Color(0xFF041C2C),
    tertiary = StatusGreen,
    background = AmoledBackground,
    onBackground = DarkOnBackground,
    surface = AmoledSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = AmoledOutline,
    error = StatusRed,
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = BluePrimaryLight,
    onPrimary = Color.White,
    secondary = BlueSecondaryLight,
    onSecondary = Color.White,
    tertiary = StatusGreen,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = StatusRed,
    onError = Color.White
)

@Composable
fun TraceXTheme(
    themeMode: String = "dark",
    content: @Composable () -> Unit
) {
    val isAmoled = themeMode == "amoled"
    val useDarkTheme = when (themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    val colorScheme = when {
        isAmoled -> AmoledColors
        useDarkTheme -> DarkColors
        else -> LightColors
    }
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = colorScheme.surface.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = colorScheme.background.toArgb()
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !useDarkTheme
                insetsController.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TraceXTypography,
        content = content
    )
}
