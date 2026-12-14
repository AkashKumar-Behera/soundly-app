package com.zemx.soundly.ui.screens

import androidx.compose.foundation.layout.size
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import androidx.compose.runtime.collectAsState
import com.zemx.soundly.ui.components.Cover
import com.zemx.soundly.ui.components.CoverMorph
import com.zemx.soundly.ui.theme.SC
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The full player as a sheet that follows the finger: drag it down and it shrinks back to the mini player, with the release
 * velocity carried into the spring. Lyrics and the queue are panels inside it.
 */
@Composable
fun PlayerOverlay(vm: AppVm, go: (String) -> Unit) {
    val open = vm.playerOpen
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hPx = with(LocalDensity.current) { maxHeight.toPx() }
        val offset = remember { Animatable(hPx) }
        var velocity by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(open, hPx) {
            val v = velocity; velocity = 0f
            if (open) offset.animateTo(0f, spring(0.86f, Spring.StiffnessMediumLow), initialVelocity = v)
            else offset.animateTo(hPx, spring(0.95f, Spring.StiffnessMedium), initialVelocity = v)
        }
        androidx.compose.runtime.LaunchedEffect(open) { if (!open) { kotlinx.coroutines.delay(450); vm.playerPanel = null } }
        BackHandler(open) { if (vm.playerPanel != null) vm.playerPanel = null else vm.playerOpen = false }
        val moving = offset.value > 1f && offset.value < hPx - 1f
        androidx.compose.runtime.SideEffect { CoverMorph.flying = moving && vm.playerPanel == null && CoverMorph.big != null && CoverMorph.mini != null }
        if (offset.value < hPx - 1f) {
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize()
                    .offset { IntOffset(0, offset.value.roundToInt()) }
                    .background(SC.Graphite)
                    .draggable(
                        rememberDraggableState { d -> scope.launch { offset.snapTo((offset.value + d).coerceIn(0f, hPx)) } },
                        Orientation.Vertical,
                        onDragStopped = { v ->
                            velocity = v
                            if (v > 1400f || (offset.value > hPx * 0.28f && v > -800f)) vm.playerOpen = false
                            else if (open) scope.launch { offset.animateTo(0f, spring(0.86f, Spring.StiffnessMediumLow), initialVelocity = v) }
                            else vm.playerOpen = true
                        },
                    ),
            ) {
                AnimatedContent(
                    vm.playerPanel, label = "panel",
                    transitionSpec = {
                        if (targetState != null) (slideInHorizontally(tween(280)) { it / 5 } + fadeIn(tween(240))) togetherWith (fadeOut(tween(160)))
                        else fadeIn(tween(240)) togetherWith (slideOutHorizontally(tween(280)) { it / 5 } + fadeOut(tween(200)))
                    },
                ) { panel ->
                    when (panel) {
                        "lyrics" -> LyricsScreen(vm, onBack = { vm.playerPanel = null }, onMenu = { vm.optionsSong = vm.player.ui.value.song })
                        "queue" -> QueueScreen(vm, onBack = { vm.playerPanel = null })
                        else -> NowPlayingScreen(
                            vm, onBack = { vm.playerOpen = false }, onLyrics = { vm.playerPanel = "lyrics" }, onQueue = { vm.playerPanel = "queue" },
                            onMenu = { vm.optionsFromPlayer = true; vm.optionsSong = vm.player.ui.value.song },
                        )
                    }
                }
            }
        }
        // One solid cover flies from its place in the full player to its place in the mini player, following the finger.
        val big = CoverMorph.big; val mini = CoverMorph.mini; val song = vm.player.ui.collectAsState().value.song
        if (CoverMorph.flying && big != null && mini != null) {
            val t = (offset.value / (hPx * 0.55f)).coerceIn(0f, 1f)
            fun l(a: Float, b: Float) = a + (b - a) * t
            val w = l(big.width, mini.width); val h = l(big.height, mini.height)
            val corner = androidx.compose.foundation.shape.RoundedCornerShape(l(28f, 12f).dp)
            Cover(song, Modifier.offset { IntOffset(l(big.left, mini.left).roundToInt(), l(big.top, mini.top).roundToInt()) }.size(with(LocalDensity.current) { w.toDp() }, with(LocalDensity.current) { h.toDp() }), corner)
        }
    }
}
