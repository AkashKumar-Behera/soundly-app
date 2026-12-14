package com.zemx.soundly.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zemx.soundly.ui.theme.ThemeMode
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private fun asset(name: String) = "file:///android_asset/decor/$name"

/** One SVG loader of our own so the decor renders wherever it is composed (the app's loader is not available in tests). */
@Composable
private fun Svg(name: String, modifier: Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val loader = remember(ctx) { coil.ImageLoader.Builder(ctx).components { add(coil.decode.SvgDecoder.Factory()) }.build() }
    AsyncImage(model = asset(name), contentDescription = null, imageLoader = loader, modifier = modifier, contentScale = contentScale)
}

/** The seasonal scenery of the web themes. Never touchable: nothing here handles pointer input. */
@Composable
fun ThemeDecor(mode: ThemeMode, modifier: Modifier = Modifier) {
    when (mode) {
        ThemeMode.Halloween -> HalloweenDecor(modifier)
        ThemeMode.Batman -> BatmanDecor(modifier)
        ThemeMode.Christmas -> ChristmasDecor(modifier)
        else -> {}
    }
}

@Composable
private fun loop(ms: Int, from: Float = 0f, to: Float = 1f, reverse: Boolean = false, label: String = "d") =
    rememberInfiniteTransition(label = label).animateFloat(from, to, infiniteRepeatable(tween(ms, easing = LinearEasing), if (reverse) RepeatMode.Reverse else RepeatMode.Restart), label = label)

@Composable
private fun HalloweenDecor(modifier: Modifier) {
    val w = LocalConfiguration.current.screenWidthDp
    val glow by loop(7000, 0.75f, 1f, true, "moon")
    val swing by loop(3600, -9f, 9f, true, "spider")
    Box(modifier.fillMaxSize()) {
        Svg("moon.svg", Modifier.align(Alignment.TopEnd).offset(x = 28.dp, y = 8.dp).size(118.dp).graphicsLayer { alpha = glow * 0.9f })
        Svg("web.svg", Modifier.align(Alignment.TopStart).size(104.dp).alpha(0.5f))
        Svg("web.svg", Modifier.align(Alignment.TopEnd).size(104.dp).graphicsLayer { scaleX = -1f; alpha = 0.35f })
        Box(Modifier.align(Alignment.TopStart).offset(x = (w * 0.22f).dp).graphicsLayer { rotationZ = swing; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f) }) {
            Svg("spider.svg", Modifier.height(84.dp).width(36.dp).alpha(0.9f))
        }
        // bats crossing the screen at different speeds and heights
        listOf(Triple(14000, 70, 0f), Triple(19000, 190, 0.45f), Triple(24000, 120, 0.7f)).forEachIndexed { i, (ms, y, phase) ->
            val t by loop(ms, phase, phase + 1f, false, "bat$i")
            val x = (t % 1f) * (w + 80) - 40
            Box(Modifier.offset(x = x.dp, y = (y + 14 * sin(t * 2f * PI.toFloat() * 3f)).dp)) { Svg("bat.svg", Modifier.size(if (i == 1) 26.dp else 34.dp).alpha(0.8f).rotate(if (i == 1) 8f else -6f)) }
        }
        val g by loop(42000, 0f, 1f, false, "ghost")
        Svg("ghost.svg", Modifier.align(Alignment.BottomStart).offset(x = ((g * 1.2f - 0.1f) * w).dp, y = (-170 + 20 * sin(g * 2f * PI.toFloat() * 5f)).dp).size(48.dp).alpha(0.22f))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x33B58CFF)))))
    }
}

@Composable
private fun BatmanDecor(modifier: Modifier) {
    val rain by loop(800, 0f, 1f, false, "rain")
    // lightning: a short double flash every ~17 s, which also shows the silhouette on the rooftop
    val cycle by loop(17000, 0f, 1f, false, "flash")
    val flash = when { cycle in 0.60f..0.612f -> 1f; cycle in 0.625f..0.64f -> 0.7f; cycle in 0.64f..0.70f -> 0.5f * (1f - (cycle - 0.64f) / 0.06f); else -> 0f }
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = rain * 240.dp.toPx() - 240.dp.toPx() }.alpha(0.45f)) {
            Svg("bm_rain.svg", Modifier.fillMaxSize().height(1200.dp), contentScale = ContentScale.FillBounds)
        }
        Box(Modifier.fillMaxSize().background(Color(0xFFBCD2FF).copy(alpha = 0.16f * flash)))
        Svg("bm_batman.svg", Modifier.align(Alignment.BottomStart).offset(x = 18.dp, y = (-150).dp).height(110.dp).alpha(0.14f))
        if (flash > 0f) {
            Svg("bm_bolt.svg", Modifier.align(Alignment.TopEnd).offset(x = (-30).dp, y = 20.dp).height(190.dp).alpha(flash))
            Svg("bm_batman.svg", Modifier.align(Alignment.BottomStart).offset(x = 18.dp, y = (-150).dp).height(110.dp).alpha(flash * 0.8f))
        }
    }
}

private class Flake(val x: Float, val speed: Float, val size: Float, val phase: Float, val drift: Float)

@Composable
private fun ChristmasDecor(modifier: Modifier) {
    val flakes = remember { val r = Random(7); List(34) { Flake(r.nextFloat(), 0.4f + r.nextFloat() * 0.9f, 1.2f + r.nextFloat() * 2.6f, r.nextFloat(), 8f + r.nextFloat() * 20f) } }
    val t by loop(30000, 0f, 1f, false, "snow")
    val twinkle by loop(2400, 0f, 1f, false, "lights")
    val lights = remember { listOf(Color(0xFFE5484D), Color(0xFFE6B450), Color(0xFF3FA36B), Color(0xFFF5E6C8)) }
    Canvas(modifier.fillMaxSize()) {
        val d = density
        // a string of lights that sags between a few points along the top edge
        val wire = Path().apply {
            moveTo(0f, 6f * d)
            var x = 0f
            while (x < size.width) { quadraticTo(x + 50f * d, 26f * d, x + 100f * d, 6f * d); x += 100f * d }
        }
        drawPath(wire, Color(0x33FFFFFF), style = Stroke(1.2f * d))
        var i = 0
        var x = 18f * d
        while (x < size.width) {
            val seg = (x % (100f * d)) / (100f * d)
            val y = (6f + 20f * (4f * seg * (1f - seg))) * d
            val on = ((twinkle * 4f + i * 0.35f) % 1f)
            val a = 0.45f + 0.55f * kotlin.math.abs(sin(on * PI.toFloat()))
            val c = lights[i % lights.size]
            drawCircle(c.copy(alpha = a * 0.25f), 9f * d, Offset(x, y + 6f * d))
            drawCircle(c.copy(alpha = a), 3.2f * d, Offset(x, y + 6f * d))
            x += 34f * d; i++
        }
        for (f in flakes) {
            val y = ((t * f.speed * 3f + f.phase) % 1f) * (size.height + 20f * d) - 10f * d
            val fx = f.x * size.width + sin((t * 12f + f.phase * 6f).toDouble() * PI).toFloat() * f.drift * d
            drawCircle(Color.White.copy(alpha = 0.35f + 0.3f * f.size / 4f), f.size * d, Offset(fx, y))
        }
    }
}
