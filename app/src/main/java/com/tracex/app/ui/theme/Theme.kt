package com.tracex.app.ui.theme

import android.app.Activity
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class AppThemeMode { DARK, AMOLED, LIGHT }

private val DarkColors = darkColorScheme(
    primary = TraceXPrimaryDark,
    onPrimary = Color(0xFF061322),
    primaryContainer = Color(0xFF163252),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = TraceXSecondaryDark,
    onSecondary = Color(0xFF061322),
    secondaryContainer = Color(0xFF1A3554),
    onSecondaryContainer = Color(0xFFE0F2FE),
    background = TraceXBgDark,
    onBackground = Color(0xFFF8FAFC),
    surface = TraceXSurfaceDark,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = TraceXSurfaceElevatedDark,
    onSurfaceVariant = Color(0xFFCBD5E1),
    surfaceContainerLowest = Color(0xFF080E1A),
    surfaceContainerLow = Color(0xFF0F192B),
    surfaceContainer = TraceXSurfaceDark,
    surfaceContainerHigh = TraceXSurfaceElevatedDark,
    surfaceContainerHighest = Color(0xFF243756),
    outline = TraceXBorderDark,
    outlineVariant = Color(0xFF1D2D48),
    error = StatusRed,
    onError = Color.White
)

private val AmoledColors = DarkColors.copy(
    background = TraceXBgAmoled,
    onBackground = Color.White,
    surface = TraceXSurfaceAmoled,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF142033),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF070C16),
    surfaceContainer = TraceXSurfaceAmoled,
    surfaceContainerHigh = Color(0xFF142033),
    surfaceContainerHighest = Color(0xFF1E2D45),
    outline = Color(0xFF253552)
)

private val LightColors = lightColorScheme(
    primary = TraceXPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E9FC),
    onPrimaryContainer = Color(0xFF0C2D59),
    secondary = TraceXSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E9FC),
    onSecondaryContainer = Color(0xFF0C2D59),
    background = TraceXBgLight,
    onBackground = Color(0xFF0F172A),
    surface = TraceXSurfaceLight,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = TraceXSurfaceElevatedLight,
    onSurfaceVariant = Color(0xFF334155),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = TraceXSurfaceLight,
    surfaceContainerHigh = Color(0xFFEAF3FC),
    surfaceContainerHighest = TraceXSurfaceElevatedLight,
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = StatusRed,
    onError = Color.White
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
                val ctrl = WindowCompat.getInsetsController(window, view)
                ctrl.isAppearanceLightStatusBars = themeMode == AppThemeMode.LIGHT
                ctrl.isAppearanceLightNavigationBars = themeMode == AppThemeMode.LIGHT
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = TraceXTypography
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
            content()
        }
    }
}

@Composable
fun traceXFilterChipColors(): SelectableChipColors = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    labelColor = MaterialTheme.colorScheme.onSurface,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
)

@Composable
fun traceXOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary
)

@Composable
fun traceXSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline
)

@Composable
fun traceXPrimaryButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary
)

@Composable
fun traceXOutlinedButtonColors(): ButtonColors = ButtonDefaults.outlinedButtonColors(
    contentColor = MaterialTheme.colorScheme.onSurface
)
