package net.no_12.stempler.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = DarkNavyPrimary,
    onPrimary = NavyOnPrimaryContainer,
    primaryContainer = DarkNavyPrimaryContainer,
    secondary = DarkCyanSecondary,
    // The default is hardly visible on the cards
    secondaryContainer = DarkCyanSecondaryContainer,
    onSecondaryContainer = DarkCyanOnSecondaryContainer,
    tertiary = DarkTealTertiary,
    tertiaryContainer = DarkTealTertiaryContainer,
    onTertiaryContainer = DarkTealOnTertiaryContainer,
    background = BlackBackgroundDark,
    surface = SlateSurfaceDark,
    onPrimaryContainer = NavyPrimaryContainer,
    onSecondary = CyanOnSecondaryContainer,
    onTertiary = TealOnTertiaryContainer,
    onBackground = Slate200,
    onSurface = Slate200,
    surfaceVariant = Slate700,
    onSurfaceVariant = Slate300,
    surfaceTint = DarkNavyPrimary,
    outline = Slate400,
    outlineVariant = Slate600,
    surfaceBright = Slate700,
    surfaceDim = Slate900,
    surfaceContainerLowest = BlackBackgroundDark,
    surfaceContainerLow = Slate900,
    surfaceContainer = Slate850,
    surfaceContainerHigh = SlateSurfaceDark,
    surfaceContainerHighest = Slate750,
    inverseSurface = Slate200,
    inverseOnSurface = Slate900,
    inversePrimary = NavyPrimary
)

private val LightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = NavyOnPrimary,
    primaryContainer = NavyPrimaryContainer,
    onPrimaryContainer = NavyOnPrimaryContainer,
    secondary = CyanSecondary,
    secondaryContainer = CyanSecondaryContainer,
    onSecondaryContainer = CyanOnSecondaryContainer,
    tertiary = TealTertiary,
    tertiaryContainer = TealTertiaryContainer,
    onTertiaryContainer = TealOnTertiaryContainer,
    background = SlateBackgroundLight,
    surface = SlateSurfaceLight,
    onBackground = Slate900,
    onSurface = Slate900,
    surfaceVariant = Slate200,
    onSurfaceVariant = Slate600,
    surfaceTint = NavyPrimary,
    outline = Slate500,
    outlineVariant = Slate300,
    surfaceBright = SlateSurfaceLight,
    surfaceDim = Slate300,
    surfaceContainerLowest = SlateSurfaceLight,
    surfaceContainerLow = SlateBackgroundLight,
    surfaceContainer = Slate50,
    surfaceContainerHigh = Slate100,
    surfaceContainerHighest = Slate200,
    inverseSurface = SlateSurfaceDark,
    inverseOnSurface = Slate50,
    inversePrimary = DarkNavyPrimary
)

@Composable
fun StemplerTheme(darkTheme: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme, content = content)
