package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val JzDarkColorScheme = darkColorScheme(
    primary = JzDarkColors.cyanPrimary,
    onPrimary = JzDarkColors.obsidianBg,
    primaryContainer = JzDarkColors.cyanContainer,
    onPrimaryContainer = JzDarkColors.cyanPrimary,
    secondary = CoralAccent,
    onSecondary = Color.White,
    tertiary = EmeraldLive,
    background = JzDarkColors.obsidianBg,
    onBackground = JzDarkColors.textPrimary,
    surface = JzDarkColors.surfaceDock,
    onSurface = JzDarkColors.textPrimary,
    surfaceVariant = JzDarkColors.surfaceCard,
    onSurfaceVariant = JzDarkColors.textSecondary,
    outline = JzDarkColors.borderSubtle,
    error = CrimsonDanger,
    onError = Color.White
)

private val JzLightColorScheme = lightColorScheme(
    primary = JzLightColors.cyanPrimary,
    onPrimary = Color.White,
    primaryContainer = JzLightColors.cyanContainer,
    onPrimaryContainer = JzLightColors.cyanPrimary,
    secondary = CoralAccent,
    onSecondary = Color.White,
    tertiary = EmeraldLive,
    background = JzLightColors.obsidianBg,
    onBackground = JzLightColors.textPrimary,
    surface = JzLightColors.surfaceDock,
    onSurface = JzLightColors.textPrimary,
    surfaceVariant = JzLightColors.surfaceCard,
    onSurfaceVariant = JzLightColors.textSecondary,
    outline = JzLightColors.borderSubtle,
    error = CrimsonDanger,
    onError = Color.White
)

val JzShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun JzProTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) JzDarkColors else JzLightColors
    val colorScheme = if (darkTheme) JzDarkColorScheme else JzLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    CompositionLocalProvider(LocalJzColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = JzShapes,
            content = content
        )
    }
}
