package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val OledIosColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = OnElectricViolet,
    primaryContainer = ElectricVioletContainer,
    onPrimaryContainer = TextPrimary,
    secondary = NeonMint,
    onSecondary = OnNeonMint,
    secondaryContainer = NeonMintContainer,
    onSecondaryContainer = NeonMint,
    tertiary = SolarGold,
    onTertiary = OnSolarGold,
    tertiaryContainer = SolarGoldContainer,
    onTertiaryContainer = SolarGold,
    error = CoralRed,
    onError = OnElectricViolet,
    errorContainer = CoralRedContainer,
    onErrorContainer = OnCoralRed,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCardElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorderBright,
    outlineVariant = ObsidianBorder,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardElevated,
    surfaceContainerHighest = ObsidianBorder
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = OledIosColorScheme,
        typography = Typography,
        content = content
    )
}
