package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HydraColorScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = OledBlack,
    primaryContainer = OledSurfaceHigh,
    onPrimaryContainer = AccentCyan,
    secondary = AccentViolet,
    onSecondary = OledBlack,
    secondaryContainer = OledSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = AccentEmerald,
    onTertiary = OledBlack,
    background = OledBlack,
    onBackground = TextPrimary,
    surface = OledBlack,
    onSurface = TextPrimary,
    surfaceVariant = OledSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = OledBorder,
    outlineVariant = OledBorderActive,
    error = StatusDanger,
    onError = OledBlack
)

private val HydraShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun HydraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = HydraColorScheme,
        typography = HydraTypography,
        shapes = HydraShapes,
        content = content
    )
}
