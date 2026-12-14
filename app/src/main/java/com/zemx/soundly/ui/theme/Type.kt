@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
package com.zemx.soundly.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.zemx.soundly.R

private fun variable(res: Int, vararg weights: Int) = FontFamily(
    weights.map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

val Inter = variable(R.font.inter, 400, 500, 600, 700)
val JetBrainsMono = variable(R.font.jetbrains_mono, 400, 500)

private val symbolFamilies = java.util.concurrent.ConcurrentHashMap<Int, FontFamily>()

/** Material Symbols Rounded (variable), weight 400, optical size matched to the icon size (20 to 48), filled or outlined. One family per combination, cached. */
fun symbolsFamily(filled: Boolean, opsz: Int): FontFamily = symbolFamilies.getOrPut(opsz * 2 + if (filled) 1 else 0) {
    FontFamily(Font(R.font.material_symbols, variationSettings = FontVariation.Settings(FontVariation.Setting("FILL", if (filled) 1f else 0f), FontVariation.weight(400), FontVariation.Setting("GRAD", 0f), FontVariation.Setting("opsz", opsz.toFloat()))))
}

/** Material Symbols (variable). The HTML draws icons with the same font. */
val SymbolsOutlined = FontFamily(
    Font(
        R.font.material_symbols,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("FILL", 0f), FontVariation.weight(400),
            FontVariation.Setting("GRAD", 0f), FontVariation.Setting("opsz", 24f),
        ),
    ),
)
val SymbolsFilled = FontFamily(
    Font(
        R.font.material_symbols,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("FILL", 1f), FontVariation.weight(400),
            FontVariation.Setting("GRAD", 0f), FontVariation.Setting("opsz", 24f),
        ),
    ),
)

private val Lh = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun t(size: Int, line: Int, spacing: Float, weight: Int, family: FontFamily = Inter) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
    fontWeight = FontWeight(weight),
    lineHeightStyle = Lh,
)

/** Names follow the Stitch tailwind fontSize scale. */
object ST {
    val DisplayLg = t(34, 40, -0.7f, 700)
    val DisplayLgMobile = t(28, 34, -0.5f, 700)
    val HeadlineLg = t(24, 30, -0.4f, 700)
    val HeadlineMd = t(20, 26, -0.3f, 600)
    val TitleLg = t(16, 22, -0.1f, 600)
    val TitleMd = t(15, 20, 0f, 500)
    val BodyLg = t(15, 22, 0f, 400)
    val BodyMd = t(14, 20, 0f, 400)
    val LabelLg = t(14, 18, 0.1f, 600)
    val LabelMd = t(12, 16, 0.2f, 500)
    val LabelSm = t(12, 16, 0.2f, 500)
    val MonoSm = t(12, 16, 0.2f, 500, JetBrainsMono)
}
