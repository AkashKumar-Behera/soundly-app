package com.zemx.soundly.ui.components

import android.media.audiofx.Visualizer
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Behind the full player. "animated": slow drifting blobs of the cover colour (no permission, cheap). "visualizer": bars from the
 * player's audio session (needs the microphone permission Android requires for the Visualizer API; asked only when turned on).
 * Nothing draws while paused, and data saver turns both off.
 */
@Composable
fun PlayerBackdrop(mode: String, color: Color, playing: Boolean, audioSessionId: Int, modifier: Modifier = Modifier.fillMaxSize()) {
    if (mode == "animated" && playing) {
        val t = rememberInfiniteTransition(label = "backdrop")
        val phase by t.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Restart), label = "p")
        Canvas(modifier) {
            val w = size.width; val h = size.height
            listOf(0f to 0.3f, 2.1f to 0.5f, 4.2f to 0.4f).forEachIndexed { i, (off, a) ->
                val cx = w * (0.5f + 0.35f * cos(phase + off)); val cy = h * (0.3f + 0.2f * sin(phase * (1 + i * 0.3f) + off))
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a * 0.55f), Color.Transparent), Offset(cx, cy), w * 0.7f), w * 0.7f, Offset(cx, cy))
            }
        }
    } else if (mode == "visualizer" && playing && audioSessionId != 0) {
        var bars by remember { mutableStateOf(FloatArray(32)) }
        var viz by remember { mutableStateOf<Visualizer?>(null) }
        DisposableEffect(audioSessionId) {
            val v = runCatching { Visualizer(audioSessionId).apply { captureSize = Visualizer.getCaptureSizeRange()[0]; enabled = true } }.getOrNull()
            viz = v
            onDispose { runCatching { v?.enabled = false; v?.release() }; if (viz === v) viz = null }
        }
        LaunchedEffect(viz) {
            val v = viz ?: return@LaunchedEffect
            val size = runCatching { v.captureSize }.getOrDefault(128).coerceAtLeast(128)
            val fft = ByteArray(size)
            while (true) {
                if (runCatching { v.getFft(fft) }.getOrDefault(-1) == Visualizer.SUCCESS) {
                    bars = FloatArray(32) { i ->
                        val idx = 2 * (i + 2)
                        if (idx + 1 < fft.size) {
                            val re = fft[idx].toInt(); val im = fft[idx + 1].toInt()
                            (kotlin.math.sqrt((re * re + im * im).toFloat()) / 90f).coerceIn(0f, 1f)
                        } else 0f
                    }
                }
                delay(60)
            }
        }
        Canvas(modifier) {
            val bw = size.width / bars.size
            bars.forEachIndexed { i, b -> val bh = size.height * 0.32f * (0.06f + b); drawRect(color.copy(alpha = 0.35f), Offset(i * bw + bw * 0.18f, size.height * 0.4f - bh), androidx.compose.ui.geometry.Size(bw * 0.64f, bh)) }
        }
    }
}
