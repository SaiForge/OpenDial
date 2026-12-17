package com.example.dialpad.ui.theme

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
import com.example.dialpad.data.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = OpenDialRed,
    onPrimary = Color.White,
    primaryContainer = OpenDialRedSoft,
    onPrimaryContainer = OpenDialRed,
    secondary = OpenDialGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E7EC),
    onSecondaryContainer = LightOnBackground,
    tertiary = OpenDialRed,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = Color(0xFFE2E5EC),
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = OpenDialRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = OpenDialRedDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1816),
    onPrimaryContainer = Color(0xFFFFB4AB),
    secondary = OpenDialGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2B2E37),
    onSecondaryContainer = DarkOnBackground,
    tertiary = OpenDialRedDark,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF313540),
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = OpenDialRedDark,
    onError = Color.White
)

private val AmoledColorScheme = darkColorScheme(
    primary = OpenDialRedDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF341412),
    onPrimaryContainer = Color(0xFFFFB4AB),
    secondary = OpenDialGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF22242B),
    onSecondaryContainer = Color.White,
    tertiary = OpenDialRedDark,
    onTertiary = Color.White,
    background = AmoledBackground,
    onBackground = Color.White,
    surface = AmoledSurface,
    onSurface = Color.White,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurface,
    surfaceContainerHigh = AmoledSurfaceVariant,
    surfaceContainerHighest = Color(0xFF262932),
    outline = AmoledOutline,
    outlineVariant = AmoledOutline,
    error = OpenDialRedDark,
    onError = Color.White
)

@Composable
fun OpenDialTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val colorScheme = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemDark) DarkColorScheme else LightColorScheme
        ThemeMode.LIGHT -> LightColorScheme
        ThemeMode.DARK -> DarkColorScheme
        ThemeMode.AMOLED -> AmoledColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !useDark
                insetsController.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
