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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.components.Cover
import com.zemx.soundly.ui.components.CoverMorph
import com.zemx.soundly.ui.components.IconBtn
import com.zemx.soundly.ui.components.SheetHandle
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.collectAsStateCompat
import com.zemx.soundly.ui.components.tap
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class QueueAnchor { Hidden, Half, Full }

/**
 * Full player sheet: drag down to minimize to the mini player (solid background + flying cover),
 * or swipe up (or tap Queue) to raise the 3-anchor Queue bottom sheet (Hidden / Half / Full).
 */
@Composable
fun PlayerOverlay(vm: AppVm, go: (String) -> Unit) {
    val open = vm.playerOpen
    val scope = rememberCoroutineScope()
    val queueSpring = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
        val halfY = hPx * 0.48f
        val offset = remember { Animatable(hPx) }
        val queueY = remember { Animatable(hPx) }
        var queueAnchor by remember { mutableStateOf(QueueAnchor.Hidden) }
        var velocity by remember { mutableFloatStateOf(0f) }

        fun targetY(a: QueueAnchor) = when (a) {
            QueueAnchor.Hidden -> hPx
            QueueAnchor.Half -> halfY
            QueueAnchor.Full -> 0f
        }

        fun snapQueue(a: QueueAnchor, v: Float = 0f) {
            queueAnchor = a
            scope.launch { queueY.animateTo(targetY(a), queueSpring, initialVelocity = v) }
        }

        LaunchedEffect(open, hPx) {
            val v = velocity; velocity = 0f
            if (open) offset.animateTo(0f, spring(0.86f, Spring.StiffnessMediumLow), initialVelocity = v)
            else {
                queueAnchor = QueueAnchor.Hidden
                queueY.snapTo(hPx)
                offset.animateTo(hPx, spring(0.95f, Spring.StiffnessMedium), initialVelocity = v)
            }
        }
        LaunchedEffect(hPx) { queueY.snapTo(targetY(queueAnchor)) }
        LaunchedEffect(open) { if (!open) { kotlinx.coroutines.delay(450); vm.playerPanel = null } }
        BackHandler(open) {
            when {
                queueAnchor != QueueAnchor.Hidden -> snapQueue(QueueAnchor.Hidden)
                vm.playerPanel != null -> vm.playerPanel = null
                else -> vm.playerOpen = false
            }
        }

        val moving = offset.value > 1f && offset.value < hPx - 1f
        androidx.compose.runtime.SideEffect { CoverMorph.flying = moving && vm.playerPanel == null && queueAnchor == QueueAnchor.Hidden && CoverMorph.big != null && CoverMorph.mini != null }

        if (offset.value < hPx - 1f) {
            val qProgress = ((hPx - queueY.value) / hPx).coerceIn(0f, 1f)
            val fullProgress = ((halfY - queueY.value) / halfY.coerceAtLeast(1f)).coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxSize()
                    .offset { IntOffset(0, offset.value.roundToInt()) }
                    .background(SC.Graphite)
                    .draggable(
                        rememberDraggableState { d ->
                            if (queueAnchor == QueueAnchor.Hidden && vm.playerPanel == null) {
                                // Dragging down minimizes player; dragging up raises Queue sheet
                                if (offset.value == 0f && (d < 0f || queueY.value < hPx)) {
                                    scope.launch { queueY.snapTo((queueY.value + d).coerceIn(0f, hPx)) }
                                } else {
                                    scope.launch { offset.snapTo((offset.value + d).coerceIn(0f, hPx)) }
                                }
                            } else if (queueAnchor == QueueAnchor.Hidden) {
                                scope.launch { offset.snapTo((offset.value + d).coerceIn(0f, hPx)) }
                            }
                        },
                        Orientation.Vertical,
                        onDragStopped = { v ->
                            if (queueY.value < hPx - 4f && offset.value == 0f) {
                                val next = when {
                                    v < -900f -> if (queueY.value < halfY * 0.8f) QueueAnchor.Full else QueueAnchor.Half
                                    v > 900f -> QueueAnchor.Hidden
                                    queueY.value < halfY * 0.5f -> QueueAnchor.Full
                                    queueY.value < hPx * 0.82f -> QueueAnchor.Half
                                    else -> QueueAnchor.Hidden
                                }
                                snapQueue(next, v)
                            } else {
                                velocity = v
                                if (v > 1400f || (offset.value > hPx * 0.28f && v > -800f)) vm.playerOpen = false
                                else if (open) scope.launch { offset.animateTo(0f, spring(0.86f, Spring.StiffnessMediumLow), initialVelocity = v) }
                                else vm.playerOpen = true
                            }
                        },
                    ),
            ) {
                // Player content subtly shrinks & shifts up as Queue sheet rises
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val sc = 1f - 0.08f * qProgress
                        scaleX = sc; scaleY = sc
                        translationY = -20.dp.toPx() * qProgress
                    },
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
                            else -> NowPlayingScreen(
                                vm,
                                onBack = { vm.playerOpen = false },
                                onLyrics = { vm.playerPanel = "lyrics" },
                                onQueue = { snapQueue(QueueAnchor.Half) },
                                onMenu = { vm.optionsFromPlayer = true; vm.optionsSong = vm.player.ui.value.song },
                            )
                        }
                    }
                }

                // Scrim dimming behind the Queue sheet (up to 40%)
                if (qProgress > 0.01f) {
                    Box(Modifier.fillMaxSize().background(SC.Scrim.copy(alpha = 0.4f * qProgress)).tap({ snapQueue(QueueAnchor.Hidden) }, 1f))
                }

                // 3-anchor Queue Bottom Sheet (Hidden / Half / Full)
                if (queueY.value < hPx - 1f) {
                    val ui = vm.player.ui.collectAsStateCompat()
                    val cornerDp = (28f * (1f - fullProgress)).dp
                    Column(
                        Modifier
                            .fillMaxSize()
                            .offset { IntOffset(0, queueY.value.roundToInt()) }
                            .clip(RoundedCornerShape(topStart = cornerDp, topEnd = cornerDp))
                            .background(SC.Surface)
                            .then(if (fullProgress > 0.5f) Modifier.statusBarsPadding() else Modifier)
                            .navigationBarsPadding(),
                    ) {
                        // Draggable header: handle pill + mini-header at Full + "Up next" / Clear row
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .draggable(
                                    rememberDraggableState { d -> scope.launch { queueY.snapTo((queueY.value + d).coerceIn(0f, hPx)) } },
                                    Orientation.Vertical,
                                    onDragStopped = { v ->
                                        val next = when {
                                            v < -900f -> if (queueAnchor == QueueAnchor.Half || queueY.value < halfY) QueueAnchor.Full else QueueAnchor.Half
                                            v > 900f -> if (queueY.value > halfY * 0.85f) QueueAnchor.Hidden else QueueAnchor.Half
                                            queueY.value < halfY * 0.5f -> QueueAnchor.Full
                                            queueY.value < (halfY + hPx) * 0.5f -> QueueAnchor.Half
                                            else -> QueueAnchor.Hidden
                                        }
                                        snapQueue(next, v)
                                    },
                                )
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
                            if (fullProgress > 0.45f) {
                                ui.song?.let { s ->
                                    Row(
                                        Modifier.fillMaxWidth().graphicsLayer { alpha = ((fullProgress - 0.45f) / 0.55f).coerceIn(0f, 1f) },
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Cover(s, Modifier.size(40.dp), SS.Md)
                                        Column(Modifier.weight(1f)) {
                                            Txt(s.title, ST.TitleMd, maxLines = 1)
                                            Txt(s.artist, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                                        }
                                        IconBtn(if (ui.playing) "pause" else "play_arrow", if (ui.playing) "Pause" else "Play", vm.player::toggle, tint = SC.Primary, box = 40.dp)
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Txt("Up next", ST.TitleLg)
                                Box(Modifier.heightIn(min = 36.dp).tap(vm.player::clearUpNext, 0.95f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                                    Txt("Clear", ST.LabelLg, SC.Primary)
                                }
                            }
                        }
                        QueueUpNextList(
                            ui = ui,
                            onJump = vm.player::jumpTo,
                            onRemove = vm.player::removeAt,
                            onMove = vm.player::move,
                            userQueued = vm.player.userQueued,
                            modifier = Modifier.weight(1f).fillMaxWidth().background(SC.Graphite),
                            showNowPlaying = false,
                            onLoadMore = vm.player::loadMoreUpNext,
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
            val corner = RoundedCornerShape(l(28f, 12f).dp)
            Cover(song, Modifier.offset { IntOffset(l(big.left, mini.left).roundToInt(), l(big.top, mini.top).roundToInt()) }.size(with(LocalDensity.current) { w.toDp() }, with(LocalDensity.current) { h.toDp() }), corner)
        }
    }
}
