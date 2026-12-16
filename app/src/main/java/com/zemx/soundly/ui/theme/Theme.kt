package com.zemx.soundly.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** The colour pulled from the current cover. Everything that is "tinted" in the design reads this. */
data class Tint(val color: Color, val on: Color)

val LocalTint = compositionLocalOf { Tint(SC.Primary, SC.OnPrimary) }

/** The five looks the web app has. */
enum class ThemeMode(val key: String, val label: String, val blurb: String) {
    Dark("dark", "Dark", "Graphite and Soundly green"),
    Dynamic("dynamic", "Dynamic", "Colours from the song that is playing, across the whole app"),
    Amoled("amoled", "Amoled", "Pure black, saves battery on OLED"),
    Halloween("halloween", "Halloween", "Purple night, pumpkin light, bats and cobwebs"),
    Batman("batman", "Batman", "Gotham night, Bat-Signal yellow, rain and lightning"),
    Christmas("christmas", "Christmas", "Pine night, gold and red lights, falling snow");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Dark
    }
}

/** Sub-styles when [ThemeMode.Dynamic] is selected. */
enum class DynamicStyle(val key: String, val label: String, val blurb: String) {
    Classic("classic", "Single colour", "Clean tonal tint from the cover"),
    Gradient("gradient", "Gradient", "3 drifting colour blobs from the art"),
    Blurred("blurred", "Blurred art", "Softly blurred album art with dark scrim");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Classic
    }
}

private fun scheme(p: Pal) = darkColorScheme(
    primary = p.primary, onPrimary = p.onPrimary,
    primaryContainer = p.primary, onPrimaryContainer = p.onPrimary,
    secondary = p.onVariant, onSecondary = p.graphite,
    secondaryContainer = p.high, onSecondaryContainer = p.onSurface,
    tertiary = p.primary, onTertiary = p.onPrimary,
    tertiaryContainer = p.high, onTertiaryContainer = p.onSurface,
    background = p.graphite, onBackground = p.onSurface,
    surface = p.graphite, onSurface = p.onSurface, onSurfaceVariant = p.onVariant,
    surfaceContainerLowest = p.lowest, surfaceContainerLow = p.low,
    surfaceContainer = p.surface, surfaceContainerHigh = p.high, surfaceContainerHighest = p.highest,
    outline = p.outline, outlineVariant = p.outlineVariant,
    error = SC.Error, onError = SC.OnError, errorContainer = SC.ErrorContainer, onErrorContainer = SC.OnErrorContainer,
    scrim = SC.Scrim,
)

/** Dark only (the web's Light and System are gone too), with the web's themes. [accent] is the playing song's colour for Dynamic. */
/** Lets tests (and nothing else) force a theme on previews that wrap themselves in the default one. */
val LocalThemeOverride = androidx.compose.runtime.staticCompositionLocalOf<ThemeMode?> { null }

/** Parse a #RRGGBB hex string into a Compose Color, or null if invalid. */
fun parseHexColorOrNull(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

/** Built-in seed colour presets for the Dynamic theme custom colour picker. */
val DynamicSeedPresets: List<Pair<String, String>> = listOf(
    "Soundly Green" to "#1DB954",
    "Sunset Coral" to "#FF6B4A",
    "Electric Violet" to "#8B5CF6",
    "Ocean Cyan" to "#06B6D4",
    "Amber Gold" to "#F59E0B",
    "Rose Pink" to "#EC4899",
)

@Composable
fun SoundlyTheme(requested: ThemeMode = ThemeMode.Dark, accent: Color? = null, content: @Composable () -> Unit) {
    val mode = LocalThemeOverride.current ?: requested
    val pal = remember(mode, accent) { when (mode) {
        ThemeMode.Dark -> DarkPal
        ThemeMode.Amoled -> AmoledPal
        ThemeMode.Halloween -> HalloweenPal
        ThemeMode.Batman -> BatmanPal
        ThemeMode.Christmas -> ChristmasPal
        ThemeMode.Dynamic -> if (accent != null) dynamicPal(accent) else DarkPal
    } }
    // Written during composition on purpose: every child composes after this and must already see the new palette.
    if (SC.pal !== pal) SC.pal = pal
    val cs = remember(pal) { scheme(pal) }
    MaterialTheme(colorScheme = cs) {
        CompositionLocalProvider(LocalContentColor provides pal.onSurface) {
            Box(Modifier.background(pal.graphite)) { content() }
        }
    }
}
