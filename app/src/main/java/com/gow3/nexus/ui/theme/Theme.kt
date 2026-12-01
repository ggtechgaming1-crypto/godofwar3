package com.gow3.nexus.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NexusDarkScheme = darkColorScheme(
    primary = Ember,
    onPrimary = Bone,
    primaryContainer = EmberDark,
    onPrimaryContainer = Bone,
    secondary = Gold,
    onSecondary = Obsidian,
    secondaryContainer = Bronze,
    onSecondaryContainer = Bone,
    tertiary = Bronze,
    onTertiary = Bone,
    background = Obsidian,
    onBackground = Bone,
    surface = SurfaceDark,
    onSurface = Bone,
    surfaceVariant = SurfaceDarkAlt,
    onSurfaceVariant = BoneDim,
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceDarkAlt,
    outline = Bronze,
    outlineVariant = Color(0xFF2C2F38),
    error = Danger,
    onError = Bone,
)

@Composable
internal fun Gow3NexusTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // The launcher is intentionally dark-only: it mirrors the game's tone.
    MaterialTheme(
        colorScheme = NexusDarkScheme,
        typography = NexusTypography,
        content = content,
    )
}
