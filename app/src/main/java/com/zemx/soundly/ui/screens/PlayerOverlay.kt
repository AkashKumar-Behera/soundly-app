package com.zemx.soundly.ui.screens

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
import com.zemx.soundly.AppVm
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
        if (offset.value < hPx - 1f) {
            val progress = (1f - offset.value / hPx).coerceIn(0f, 1f)
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize()
                    .offset { IntOffset(0, offset.value.roundToInt()) }
                    .graphicsLayer { alpha = (0.35f + progress * 0.65f).coerceIn(0f, 1f) }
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
                            onMenu = { vm.optionsSong = vm.player.ui.value.song },
                        )
                    }
                }
            }
        }
    }
}
