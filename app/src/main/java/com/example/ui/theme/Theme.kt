package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudyTvDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyanBright,
    secondary = WarmAmber,
    onSecondary = OnWarmAmber,
    secondaryContainer = WarmAmberContainer,
    onSecondaryContainer = WarmAmberSoft,
    tertiary = EmeraldLive,
    onTertiary = OnElectricCyan,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldLive,
    background = MidnightCanvas,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = MidnightSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = MidnightSurfaceLowest,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = MidnightSurfaceHigh,
    surfaceContainerHighest = MidnightSurfaceHighest,
    outline = MidnightBorder,
    outlineVariant = MidnightBorderSubtle,
    error = CoralError,
    onError = MidnightCanvas,
    errorContainer = CoralErrorContainer,
    onErrorContainer = CoralError,
)

val StudyTvShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun StudyTvTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StudyTvDarkColorScheme,
        typography = StudyTvTypography,
        shapes = StudyTvShapes,
        content = content,
    )
}
