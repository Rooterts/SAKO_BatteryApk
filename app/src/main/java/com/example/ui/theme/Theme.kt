package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalDarkTheme = staticCompositionLocalOf { false }

private val AppleLightColorScheme = lightColorScheme(
    primary = AppleBlueLight,
    onPrimary = CrispWhite,
    primaryContainer = AppleBlueLight.copy(alpha = 0.12f),
    onPrimaryContainer = AppleBlueLight,
    secondary = AppleGreenLight,
    onSecondary = CrispWhite,
    secondaryContainer = AppleGreenLight.copy(alpha = 0.14f),
    onSecondaryContainer = AppleGreenLight,
    tertiary = AppleOrangeLight,
    onTertiary = CrispWhite,
    tertiaryContainer = AppleOrangeLight.copy(alpha = 0.14f),
    onTertiaryContainer = AppleOrangeLight,
    error = AppleRedLight,
    onError = CrispWhite,
    errorContainer = AppleRedLight.copy(alpha = 0.14f),
    onErrorContainer = AppleRedLight,
    background = IosLightBackground,
    onBackground = IosLightInk,
    surface = IosLightSurface,
    onSurface = IosLightInk,
    surfaceVariant = IosLightWell,
    onSurfaceVariant = IosLightSecondary,
    surfaceContainerLowest = IosLightSurface,
    surfaceContainerLow = IosLightSurface,
    surfaceContainer = IosLightElevated,
    surfaceContainerHigh = IosLightWell,
    outline = IosLightTertiary,
    outlineVariant = IosLightSeparator
)

private val AppleDarkColorScheme = darkColorScheme(
    primary = AppleBlueDark,
    onPrimary = CrispWhite,
    primaryContainer = AppleBlueDark.copy(alpha = 0.18f),
    onPrimaryContainer = AppleBlueDark,
    secondary = AppleGreenDark,
    onSecondary = ObsidianBackground,
    secondaryContainer = EmeraldDim,
    onSecondaryContainer = AppleGreenDark,
    tertiary = AppleOrangeDark,
    onTertiary = ObsidianBackground,
    tertiaryContainer = AmberDim,
    onTertiaryContainer = AppleOrangeDark,
    error = AppleRedDark,
    onError = CrispWhite,
    errorContainer = CrimsonDim,
    onErrorContainer = AppleRedDark,
    background = ObsidianBackground,
    onBackground = CrispWhite,
    surface = GraphiteSurface,
    onSurface = CrispWhite,
    surfaceVariant = RecessedWell,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = GraphiteSurface,
    surfaceContainer = GraphiteElevated,
    surfaceContainerHigh = RecessedWell,
    outline = SlateSubtle,
    outlineVariant = HairlineBorder
)

val SakoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SakoEnergyTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) AppleDarkColorScheme else AppleLightColorScheme
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = scheme,
            typography = SakoTypography,
            shapes = SakoShapes,
            content = content
        )
    }
}
