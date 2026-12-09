package com.tunez.lifetree.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LifeTreeLightColors = lightColorScheme(
    primary = LightAccent,
    onPrimary = LightSurface,
    primaryContainer = LightAccentSoft,
    onPrimaryContainer = LightAccentOnContainer,
    inversePrimary = DarkAccent,

    secondary = LightAccentHover,
    onSecondary = LightSurface,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightText,

    tertiary = LightAccentHover,
    onTertiary = LightSurface,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightText,

    background = LightBackground,
    onBackground = LightText,

    surface = LightSurface,
    onSurface = LightText,
    surfaceTint = LightAccent,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurface,
    surfaceContainerLowest = LightSurfaceLowest,
    surfaceContainerLow = LightSurfaceSoft,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    inverseSurface = DarkSurface,
    inverseOnSurface = DarkText,

    surfaceVariant = LightSurfaceSoft,
    onSurfaceVariant = LightTextSecondary,

    error = Error,
    onError = LightSurface,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    outline = LightBorder,
    outlineVariant = LightBorderLight
)

private val LifeTreeDarkColors = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkBackground,
    primaryContainer = DarkAccentSoft,
    onPrimaryContainer = DarkAccentOnContainer,
    inversePrimary = LightAccent,

    secondary = DarkAccentHover,
    onSecondary = DarkBackground,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkText,

    tertiary = DarkAccentHover,
    onTertiary = DarkBackground,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkText,

    background = DarkBackground,
    onBackground = DarkText,

    surface = DarkSurface,
    onSurface = DarkText,
    surfaceTint = DarkAccent,
    surfaceDim = DarkBackground,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceLowest,
    surfaceContainerLow = DarkSurfaceSoft,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    inverseSurface = LightSurface,
    inverseOnSurface = LightText,

    surfaceVariant = DarkSurfaceSoft,
    onSurfaceVariant = DarkTextSecondary,

    error = DarkError,
    onError = DarkBackground,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    outline = DarkBorder,
    outlineVariant = DarkBorderLight
)

@Composable
fun LifeTreeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) {
        LifeTreeDarkColors
    } else {
        LifeTreeLightColors
    }

    MaterialTheme(
        colorScheme = colors,
        typography = LifeTreeTypography,
        content = content
    )
}