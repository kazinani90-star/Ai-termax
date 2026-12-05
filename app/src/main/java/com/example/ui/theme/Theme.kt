package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RunnerDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = BgMidnight,
    primaryContainer = SurfaceElevated,
    onPrimaryContainer = TextPrimary,
    secondary = NeonPurple,
    onSecondary = TextPrimary,
    secondaryContainer = ColorTokens.PurpleContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = NeonGreen,
    onTertiary = BgMidnight,
    tertiaryContainer = NeonGreenDark,
    onTertiaryContainer = NeonGreen,
    background = BgMidnight,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceBorder,
    error = CrimsonError,
    onError = TextPrimary,
    errorContainer = CrimsonDark,
    onErrorContainer = CrimsonError
)

private object ColorTokens {
    val PurpleContainer = androidx.compose.ui.graphics.Color(0xFF2B184F)
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AiRunnerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RunnerDarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
