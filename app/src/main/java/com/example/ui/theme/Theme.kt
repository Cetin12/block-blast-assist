package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val ColorBorderSubtle = ObsidianCardBorder.copy(alpha = 0.6f)

private val BlokAsistanColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyanText,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = TacticalAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = TacticalAmberContainer,
    onSecondaryContainer = TacticalAmber,
    tertiary = EmeraldPulse,
    onTertiary = ObsidianBg,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldPulse,
    error = CoralDanger,
    onError = ObsidianBg,
    errorContainer = CoralContainer,
    onErrorContainer = CoralDanger,
    background = ObsidianBg,
    onBackground = OnDarkPrimaryText,
    surface = ObsidianSurface,
    onSurface = OnDarkPrimaryText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = OnDarkSecondaryText,
    outline = ObsidianCardBorder,
    outlineVariant = ColorBorderSubtle
)

val BlokAsistanShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BlokAsistanTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BlokAsistanColorScheme,
        typography = AppTypography,
        shapes = BlokAsistanShapes,
        content = content
    )
}
