package com.zemx.soundly.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST

private const val BLOB = "M24 5 C27 5, 29 8.5, 32.5 9.5 C36 10.5, 39.5 8.5, 41.5 11.5 C43.5 14.5, 40.5 18, 41.5 21.5 C42.5 25, 45.5 27, 44.5 30.5 C43.5 34, 39.5 34.5, 37.5 37.5 C35.5 40.5, 36.5 44, 33 45 C29.5 46, 27.5 42.5, 24 42.5 C20.5 42.5, 18.5 46, 15 45 C11.5 44, 12.5 40.5, 10.5 37.5 C8.5 34.5, 4.5 34, 3.5 30.5 C2.5 27, 5.5 25, 6.5 21.5 C7.5 18, 4.5 14.5, 6.5 11.5 C8.5 8.5, 12 10.5, 15.5 9.5 C19 8.5, 21 5, 24 5 Z"

/** The expressive loading blob from the empty/loading screen: a scalloped shape that slowly turns. */
@Composable
fun LoadingBlob(modifier: Modifier = Modifier, color: Color = SC.Primary, size: androidx.compose.ui.unit.Dp = 48.dp) {
    val rot by rememberInfiniteTransition(label = "blob").animateFloat(0f, 360f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "r")
    val path: Path = PathParser().parsePathString(BLOB).toPath()
    Canvas(modifier.size(size).rotate(rot)) {
        val k = this.size.width / 48f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(path, color) }
    }
}

@Composable
fun SkeletonRow(titleFraction: Float = 0.75f, subFraction: Float = 0.5f) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(SS.Md).background(SC.SurfaceHigh))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(titleFraction).height(14.dp).clip(CircleShape).background(SC.SurfaceHigh))
            Box(Modifier.fillMaxWidth(subFraction).height(12.dp).clip(CircleShape).background(SC.SurfaceHighest))
        }
    }
}

@Composable
fun LoadingCard(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LoadingBlob()
            Txt(title, ST.TitleMd, align = TextAlign.Center)
            Txt(subtitle, ST.LabelMd, SC.OnSurfaceVariant, align = TextAlign.Center)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonRow(0.75f, 0.5f)
            SkeletonRow(0.66f, 0.4f)
        }
    }
}

@Composable
fun EmptyBlock(icon: String, title: String, body: String, action: String? = null, onAction: () -> Unit = {}, primary: Boolean = true, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(64.dp).clip(SS.Morph).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) {
            MIcon(icon, 30.dp, if (primary) SC.Primary else SC.OnSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt(title, ST.HeadlineMd, align = TextAlign.Center, maxLines = 2)
            Txt(body, ST.BodyMd, SC.OnSurfaceVariant, align = TextAlign.Center, maxLines = 3)
        }
        if (action != null) Pill(action, onAction, kind = if (primary) 0 else 1)
    }
}

/** A soft highlight that travels across skeleton blocks, in the current theme's surface colours. The phase is read while drawing, so nothing recomposes. */
fun Modifier.shimmerBlock(phase: androidx.compose.runtime.State<Float>, shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.clip(shape).drawBehind {
        val w = size.width.coerceAtLeast(1f)
        val x = (phase.value * 3f - 1f) * 600f
        drawRect(SC.SurfaceHigh)
        drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(Color.Transparent, SC.SurfaceHighest.copy(alpha = 0.9f), Color.Transparent),
                startX = x - 200f - 0f * w, endX = x + 200f,
            ),
        )
    }

/** The Home layout in outline: quick-pick tiles, then two rows of square covers. Same sizes as the real thing so nothing jumps when it loads. */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val phase = rememberInfiniteTransition(label = "shimmer").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) { Box(Modifier.weight(1f).height(56.dp).shimmerBlock(phase, SS.Lg)) }
                }
            }
        }
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.padding(horizontal = 24.dp).width(180.dp).height(24.dp).shimmerBlock(phase, CircleShape))
                Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(3) {
                        Column(Modifier.width(144.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(144.dp).shimmerBlock(phase, SS.Lg))
                            Box(Modifier.fillMaxWidth(0.8f).height(14.dp).shimmerBlock(phase, CircleShape))
                            Box(Modifier.fillMaxWidth(0.5f).height(12.dp).shimmerBlock(phase, CircleShape))
                        }
                    }
                }
            }
        }
    }
}
