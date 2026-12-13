package com.zemx.soundly.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colour pulled from the current cover. Everything that is "tinted" in the design reads this. */
data class Tint(val color: Color, val on: Color)

val LocalTint = compositionLocalOf { Tint(SC.Primary, SC.OnPrimary) }

private val Scheme = darkColorScheme(
    primary = SC.Primary, onPrimary = SC.OnPrimary,
    primaryContainer = SC.Primary, onPrimaryContainer = SC.OnPrimary,
    secondary = SC.OnSurfaceVariant, onSecondary = SC.Graphite,
    secondaryContainer = SC.SurfaceHigh, onSecondaryContainer = SC.OnSurface,
    tertiary = SC.Primary, onTertiary = SC.OnPrimary,
    tertiaryContainer = SC.SurfaceHigh, onTertiaryContainer = SC.OnSurface,
    background = SC.Background, onBackground = SC.OnSurface,
    surface = SC.Graphite, onSurface = SC.OnSurface, onSurfaceVariant = SC.OnSurfaceVariant,
    surfaceContainerLowest = SC.SurfaceLowest, surfaceContainerLow = SC.SurfaceLow,
    surfaceContainer = SC.Surface, surfaceContainerHigh = SC.SurfaceHigh, surfaceContainerHighest = SC.SurfaceHighest,
    outline = SC.Outline, outlineVariant = SC.OutlineVariant,
    error = SC.Error, onError = SC.OnError, errorContainer = SC.ErrorContainer, onErrorContainer = SC.OnErrorContainer,
    scrim = SC.Scrim,
)

/** Dark only. There is no light theme. */
@Composable
fun SoundlyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme) {
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides SC.OnSurface) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(SC.Graphite)) { content() }
        }
    }
}
