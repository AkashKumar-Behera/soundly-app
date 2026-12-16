package com.zemx.soundly.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/** One complete set of surface and accent colours. The app is re-themed by swapping [SC.pal]. */
class Pal(
    val graphite: Color, val lowest: Color, val low: Color, val surface: Color, val high: Color, val highest: Color,
    val primary: Color, val onPrimary: Color, val onSurface: Color, val onVariant: Color, val outline: Color, val outlineVariant: Color,
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

val DarkPal = Pal(c(0x121214), c(0x0E0E10), c(0x161619), c(0x1C1C20), c(0x242429), c(0x2E2E34), c(0x1DB954), c(0x08140C), Color.White, c(0xA1A1AA), c(0x71717A), c(0x27272D))
val AmoledPal = Pal(c(0x000000), c(0x000000), c(0x060606), c(0x0C0C0C), c(0x161616), c(0x222222), c(0x1DB954), c(0x08140C), Color.White, c(0xA1A1AA), c(0x71717A), c(0x1F1F1F))
/** Web Halloween: --bg #0b0612, --panel #130a1e, --panel-2 #1e1132, --hover #2d1a4a, --accent #ff7a18. */
val HalloweenPal = Pal(c(0x0B0612), c(0x08040E), c(0x130A1E), c(0x190E29), c(0x1E1132), c(0x2D1A4A), c(0xFF7A18), c(0x1A0A00), c(0xF7EDFF), c(0xB9A4D6), c(0x8B77AA), c(0x3A2230))
/** Web Batman: --bg #07080b, --panel #0e1015, --panel-2 #171a22, --hover #242836, --accent #ffd400. */
val BatmanPal = Pal(c(0x07080B), c(0x050609), c(0x0E1015), c(0x131620), c(0x171A22), c(0x242836), c(0xFFD400), c(0x111111), c(0xF1F1EE), c(0x9A9FB0), c(0x6B7084), c(0x2B2A1A))

/** Christmas / New Year: dark pine-graphite base, gold accent, deep red for the lights. */
val ChristmasPal = Pal(c(0x0E1411), c(0x0A100D), c(0x131B16), c(0x18221C), c(0x1E2B23), c(0x2A3B30), c(0xE6B450), c(0x1C1400), c(0xFBF5E9), c(0xB5C4B8), c(0x7C9082), c(0x2E3A2C))

/** Dynamic: the whole palette is built from one colour taken from the cover of the song that is playing. */
fun dynamicPal(accent: Color): Pal {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(accent.toArgb(), hsl)
    fun tone(s: Float, l: Float) = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], s, l)))
    val vividAccent = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceIn(0.55f, 0.95f), hsl[2].coerceIn(0.54f, 0.68f))))
    val sat = (hsl[1] * 0.68f).coerceIn(0.26f, 0.62f)
    return Pal(
        graphite = tone(sat, 0.08f),
        lowest = tone(sat, 0.055f),
        low = tone(sat, 0.10f),
        surface = tone(sat, 0.145f),
        high = tone(sat, 0.19f),
        highest = tone(sat, 0.25f),
        primary = vividAccent,
        onPrimary = Color(0xFF0A0A0B),
        onSurface = Color.White,
        onVariant = Color.White.copy(alpha = 0.72f),
        outline = Color.White.copy(alpha = 0.24f),
        outlineVariant = Color.White.copy(alpha = 0.12f),
    )
}


/**
 * Tokens copied 1:1 from the Stitch tailwind config. The surface colours read the active palette from snapshot state,
 * so switching theme (or the playing song's colour in Dynamic) recomposes everything that draws with them.
 */
object SC {
    var pal by mutableStateOf(DarkPal)

    val Graphite get() = pal.graphite
    val Background get() = pal.graphite
    val OnSurface get() = pal.onSurface
    val OnSurfaceVariant get() = pal.onVariant
    val SurfaceLowest get() = pal.lowest
    val SurfaceLow get() = pal.low
    val Surface get() = pal.surface
    val SurfaceHigh get() = pal.high
    val SurfaceHighest get() = pal.highest
    val Primary get() = pal.primary
    val OnPrimary get() = pal.onPrimary
    val Outline get() = pal.outline
    val OutlineVariant get() = pal.outlineVariant

    val TintCrimson = Color(0xFFD64A55)
    val OnTintCrimson = Color(0xFF101011)
    val TintAmber = Color(0xFFD99B38)
    val OnTintAmber = Color(0xFF121214)
    val Error = Color(0xFFF87171)
    val OnError = Color(0xFF121214)
    val ErrorContainer = Color(0xFF450A0A)
    val OnErrorContainer = Color(0xFFFEE2E2)
    val Scrim = Color(0xFF000000)
}
