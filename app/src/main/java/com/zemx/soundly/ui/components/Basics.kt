package com.zemx.soundly.ui.components

import androidx.compose.foundation.layout.offset

import com.zemx.soundly.ui.theme.symbolsFamily
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zemx.soundly.ui.theme.LocalTint
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SymbolsFilled
import com.zemx.soundly.ui.theme.SymbolsOutlined

/** Material Symbols glyph by ligature name, drawn with the same font as the Stitch HTML. */
@Composable
fun MIcon(name: String, size: Dp = 24.dp, tint: Color = LocalContentColor.current, filled: Boolean = false, modifier: Modifier = Modifier) {
    val sp = with(LocalDensity.current) { size.toSp() }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Text(
            text = name,
            color = tint,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.wrapContentSize(Alignment.Center, unbounded = true),
            style = TextStyle(
                fontFamily = symbolsFamily(filled, size.value.toInt().coerceIn(20, 48)),
                fontSize = sp,
                lineHeight = sp,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                fontFeatureSettings = "liga",
            ),
        )
    }
}

/** Press feedback as a spring scale drawn by a node: no recomposition and no `composed` allocation per item. */
private data class ScaleIndication(val scale: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = ScaleNode(interactionSource, scale)
}

private class ScaleNode(private val source: InteractionSource, private val to: Float) : Modifier.Node(), DrawModifierNode {
    private val anim = Animatable(1f)

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press -> launch { anim.animateTo(to, spring(0.6f, Spring.StiffnessMedium)) }
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch { anim.animateTo(1f, spring(0.5f, Spring.StiffnessMediumLow)) }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = anim.value
        if (s == 1f) drawContent() else scale(s, s, center) { this@draw.drawContent() }
    }
}

/** Click with the Stitch "active:scale-*" feedback instead of a ripple. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.tap(onClick: (() -> Unit)?, scale: Float = 0.95f, enabled: Boolean = true, desc: String? = null, onLongClick: (() -> Unit)? = null): Modifier =
    this
        .then(if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier)
        .then(if (onClick != null) Modifier.combinedClickable(interactionSource = null, indication = ScaleIndication(scale), enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick) else Modifier)

@Composable
fun IconBtn(
    icon: String,
    desc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = SC.OnSurface,
    bg: Color = Color.Transparent,
    box: Dp = 48.dp,
    boxH: Dp = box,
    iconSize: Dp = 24.dp,
    shape: Shape = CircleShape,
    filled: Boolean = false,
    press: Float = 0.9f,
) {
    Box(
        modifier.size(box, boxH).clip(shape).background(bg).tap(onClick, press, desc = desc),
        contentAlignment = Alignment.Center,
    ) { MIcon(icon, iconSize, tint, filled) }
}

@Composable
fun Txt(text: String, style: TextStyle, color: Color = SC.OnSurface, modifier: Modifier = Modifier, maxLines: Int = 1, overflow: TextOverflow = TextOverflow.Ellipsis, align: androidx.compose.ui.text.style.TextAlign? = null) {
    Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = overflow, textAlign = align)
}

@Composable
fun Divider() = HorizontalDivider(thickness = 1.dp, color = SC.OutlineVariant)

/** `-mx-3` header row used by every sub page: 48dp buttons starting 12dp from the edge. */
@Composable
fun TopRow(
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 12.dp,
    start: @Composable () -> Unit = {},
    center: @Composable () -> Unit = {},
    end: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) { start(); center(); end() }
}

@Composable
fun BackBtn(onClick: () -> Unit) = IconBtn("arrow_back", "Back", onClick)

/** "Large top app bar": big title left, action right. px-24, pt-32, pb-16. */
@Composable
fun LargeHeader(title: String, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(title, ST.DisplayLgMobile, modifier = Modifier.weight(1f, fill = false), maxLines = 2)
        Box(Modifier.padding(start = 16.dp)) { end() }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Txt(text, ST.HeadlineMd, modifier = modifier)

/** Pill button. kind: 0 primary, 1 soft (surface-container-high), 2 surface-container. */
@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: Int = 0,
    icon: String? = null,
    filledIcon: Boolean = false,
    height: Dp = 48.dp,
    hPad: Dp = 24.dp,
    textStyle: TextStyle = ST.LabelLg,
    shape: Shape = SS.Full,
    iconSize: Dp = 20.dp,
    iconGap: Dp = 8.dp,
) {
    val (bg, fg) = when (kind) {
        0 -> SC.Primary to SC.OnPrimary
        1 -> SC.SurfaceHigh to SC.OnSurface
        else -> SC.Surface to SC.OnSurface
    }
    Row(
        modifier.heightIn(min = height).clip(shape).background(bg).tap(onClick, 0.95f).padding(horizontal = hPad),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { MIcon(icon, iconSize, fg, filledIcon); Box(Modifier.width(iconGap)) }
        Txt(text, textStyle, fg)
    }
}

/** Primary "Play" with its attached dropdown, the split button from the artist/album/playlist screens. */
@Composable
fun SplitPlay(onPlay: () -> Unit, onMore: () -> Unit = {}, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            Modifier.height(48.dp).clip(SS.GroupStartSm).background(SC.Primary).tap(onPlay, 0.95f).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MIcon("play_arrow", 20.dp, SC.OnPrimary, filled = true)
            Box(Modifier.width(4.dp))
            Txt("Play", ST.LabelLg, SC.OnPrimary)
        }
        Box(
            Modifier.height(48.dp).width(44.dp).clip(SS.GroupEndSm).background(SC.Primary).tap(onMore, 0.95f, desc = "Play options"),
            contentAlignment = Alignment.Center,
        ) { MIcon("keyboard_arrow_down", 20.dp, SC.OnPrimary) }
    }
}

@Composable
fun SheetHandle(width: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(modifier.width(width).height(4.dp).clip(CircleShape).background(SC.Outline))
}

/** The 52x32 switch from the settings and downloads screens. */
@Composable
fun SoundlySwitch(checked: Boolean, onChange: (Boolean) -> Unit, desc: String) {
    val pos by animateFloatAsState(if (checked) 1f else 0f, spring(0.6f, Spring.StiffnessMedium), label = "sw")
    Box(
        Modifier.size(52.dp, 32.dp).clip(CircleShape)
            .background(if (checked) SC.Primary else SC.SurfaceHighest)
            .tap({ onChange(!checked) }, 0.95f, desc = desc)
            .padding(4.dp),
    ) {
        Box(
            Modifier.offset(x = 20.dp * pos).size(24.dp).clip(CircleShape).background(if (checked) SC.OnPrimary else SC.OnSurfaceVariant),
            contentAlignment = Alignment.Center,
        ) { if (checked) MIcon("check", 14.dp, SC.Primary) }
    }
}

@Composable
fun StatusChip(text: String, icon: String, bg: Color, fg: Color, iconTint: Color = fg) {
    Row(
        Modifier.clip(CircleShape).background(bg).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MIcon(icon, 16.dp, iconTint)
        Box(Modifier.width(6.dp))
        Txt(text, ST.LabelMd, fg)
    }
}

@Composable
fun tintColor() = LocalTint.current
