package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val JzDarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanPrimary,
    secondary = CoralAccent,
    onSecondary = TextPrimary,
    tertiary = EmeraldLive,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDock,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = CrimsonDanger,
    onError = TextPrimary
)

val JzShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun JzProTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JzDarkColorScheme,
        typography = Typography,
        shapes = JzShapes,
        content = content
    )
}
