package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val GolMetricsDarkColorScheme = darkColorScheme(
    primary = TurfEmerald,
    onPrimary = PitchObsidian,
    primaryContainer = TurfEmeraldContainer,
    onPrimaryContainer = TurfEmerald,
    secondary = TacticalCyan,
    onSecondary = PitchObsidian,
    secondaryContainer = TacticalCyanContainer,
    onSecondaryContainer = TacticalCyan,
    tertiary = AmberGold,
    onTertiary = PitchObsidian,
    tertiaryContainer = AmberGoldContainer,
    onTertiaryContainer = AmberGold,
    error = LiveCrimson,
    onError = TextPrimary,
    errorContainer = LiveCrimsonContainer,
    onErrorContainer = LiveCrimson,
    background = PitchObsidian,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonElevated,
    surfaceContainerHigh = CarbonHighlight,
    outline = BorderSubtle,
    outlineVariant = BorderSubtle
)

val GolMetricsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GolMetricsTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = GolMetricsDarkColorScheme,
        typography = GolMetricsTypography,
        shapes = GolMetricsShapes,
        content = content
    )
}
