package com.contest.net.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ConTestDarkColorScheme = darkColorScheme(
    primary = TechColors.CyanAccent,
    onPrimary = TechColors.BgObsidian,
    primaryContainer = TechColors.CyanDim,
    onPrimaryContainer = TechColors.CyanAccent,
    secondary = TechColors.EmeraldOk,
    onSecondary = TechColors.BgObsidian,
    secondaryContainer = TechColors.EmeraldDim,
    onSecondaryContainer = TechColors.EmeraldOk,
    tertiary = TechColors.AmberWarn,
    error = TechColors.CrimsonAlert,
    onError = TechColors.TextPrimary,
    errorContainer = TechColors.CrimsonDim,
    onErrorContainer = TechColors.CrimsonAlert,
    background = TechColors.BgObsidian,
    onBackground = TechColors.TextPrimary,
    surface = TechColors.SurfaceCard,
    onSurface = TechColors.TextPrimary,
    surfaceVariant = TechColors.SurfaceElevated,
    onSurfaceVariant = TechColors.TextSecondary,
    outline = TechColors.BorderSubtle,
    outlineVariant = TechColors.BorderStrong
)

@Composable
fun ConTestTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ConTestDarkColorScheme,
        typography = ConTestTypography,
        content = content
    )
}
