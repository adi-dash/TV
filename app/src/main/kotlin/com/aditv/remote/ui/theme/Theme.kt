package com.aditv.remote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val OledDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = SurfacePressed,
    onPrimaryContainer = ElectricCyan,
    secondary = TextSecondary,
    onSecondary = OledCanvas,
    secondaryContainer = SurfacePressed,
    onSecondaryContainer = TextPrimary,
    background = OledCanvas,
    onBackground = TextPrimary,
    surface = SurfaceContainer,
    onSurface = TextPrimary,
    surfaceVariant = SurfacePressed,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = OledCanvas,
    surfaceContainerLow = SurfaceContainer,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfacePressed,
    surfaceContainerHighest = SurfacePressed,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = CrimsonDanger,
    onError = OnCrimsonDanger,
    errorContainer = CrimsonDangerSubtle,
    onErrorContainer = CrimsonDanger,
)

@Composable
fun AdiTvTheme(
    content: @Composable () -> Unit,
) {
    // Dynamic color is intentionally disabled to preserve dark-room OLED contrast calibration.
    MaterialTheme(
        colorScheme = OledDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
