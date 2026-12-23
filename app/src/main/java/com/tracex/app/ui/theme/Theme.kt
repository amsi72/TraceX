package com.tracex.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class AppThemeMode { DARK, AMOLED, LIGHT }

private val DarkColors = darkColorScheme(
    primary = TraceXPrimaryDark,
    secondary = TraceXSecondaryDark,
    background = TraceXBgDark,
    surface = TraceXSurfaceDark,
    surfaceVariant = TraceXSurfaceElevatedDark,
    onPrimary = Color(0xFF061322),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = TraceXBorderDark,
    error = StatusRed
)

private val AmoledColors = DarkColors.copy(
    background = TraceXBgAmoled,
    surface = TraceXSurfaceAmoled,
    surfaceVariant = Color(0xFF142033)
)

private val LightColors = lightColorScheme(
    primary = TraceXPrimaryLight,
    secondary = TraceXSecondaryLight,
    background = TraceXBgLight,
    surface = TraceXSurfaceLight,
    surfaceVariant = TraceXSurfaceElevatedLight,
    onPrimary = Color.White,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = StatusRed
)

@Composable
fun TraceXTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val colors = when (themeMode) {
        AppThemeMode.DARK -> DarkColors
        AppThemeMode.AMOLED -> AmoledColors
        AppThemeMode.LIGHT -> LightColors
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = colors.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = colors.surface.toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars =
                    themeMode == AppThemeMode.LIGHT
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = TraceXTypography,
        content = content
    )
}
