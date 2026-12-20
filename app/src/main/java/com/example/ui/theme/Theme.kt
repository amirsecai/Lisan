package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LisanDarkScheme = darkColorScheme(
    primary = TealAccent,
    onPrimary = TealInk,
    primaryContainer = ActiveRowBg,
    onPrimaryContainer = TealAccent,
    secondary = AmberAccent,
    onSecondary = AmberInk,
    tertiary = AmberAccent,
    onTertiary = AmberInk,
    background = BgCanvas,
    onBackground = TextPrimary,
    surface = PanelSurface,
    onSurface = TextPrimary,
    surfaceVariant = WellSurface,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = WellSurface,
    surfaceContainerLow = BgCanvas,
    surfaceContainer = PanelSurface,
    surfaceContainerHigh = PanelSurface,
    outline = BorderLine,
    outlineVariant = BorderLine,
    error = DangerTint,
    onError = TextPrimary,
    errorContainer = DangerSurface,
    onErrorContainer = DangerTint
)

private val SharpShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(3.dp),
    large = RoundedCornerShape(3.dp),
    extraLarge = RoundedCornerShape(3.dp)
)

@Composable
fun LisanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LisanDarkScheme,
        typography = LisanTypography,
        shapes = SharpShapes,
        content = content
    )
}
