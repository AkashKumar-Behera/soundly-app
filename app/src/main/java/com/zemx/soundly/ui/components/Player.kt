package com.zemx.soundly.ui.components

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zemx.soundly.data.Song
import com.zemx.soundly.player.PlayerUi
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.Tint

/**
 * The squiggly part of the M3 Expressive slider. The HTML draws `M0 8 Q 10 2, 20 8 T ...` in a 160x16 box;
 * here the half wavelength is [halfWave] and the control point sits 2x the amplitude off the centre line.
 */
fun wavePath(width: Float, centerY: Float, amplitude: Float, halfWave: Float, phase: Float): Path {
    val path = Path()
    var x = -phase
    var up = true
    path.moveTo(x, centerY)
    while (x < width + halfWave) {
        val cy = centerY + (if (up) -2 else 2) * amplitude
        path.quadraticTo(x + halfWave / 2, cy, x + halfWave, centerY)
        x += halfWave
        up = !up
    }
    return path
}

/** Wavy seek bar: wave while playing, then the tall rounded handle, then the flat remaining track. */
@Composable
fun WavySeekBar(
    progress: Float,
    playing: Boolean,
    tint: Color,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phaseAnim by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)
    val ampTarget by animateDpAsState(if (playing) 3.dp else 0.dp, spring(stiffness = Spring.StiffnessLow), label = "amp")

    Canvas(
        modifier.fillMaxWidth().height(28.dp)
            .pointerInput(Unit) { detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o -> dragging = true; dragValue = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragging = false; onSeek(dragValue) },
                    onDragCancel = { dragging = false },
                ) { change, _ -> change.consume(); dragValue = (change.position.x / size.width).coerceIn(0f, 1f) }
            },
    ) {
        val d = density
        val handleW = 6f * d
        val handleH = 24f * d
        val gap = 4f * d
        val total = size.width
        val usable = total - handleW - gap
        val playedW = (usable * shown).coerceAtLeast(0f)
        val cy = size.height / 2
        val stroke = 3.5f * d
        // played wave
        if (playedW > 0f) {
            val halfWave = 21f * d
            val path = wavePath(playedW, cy, ampTarget.toPx(), halfWave, phaseAnim * halfWave * 2)
            clipRect(0f, 0f, playedW + 2f * d, size.height) {
                drawPath(path, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
            }
        }
        // handle
        val hx = playedW
        drawRoundRect(tint, Offset(hx, cy - handleH / 2), Size(handleW, handleH), androidx.compose.ui.geometry.CornerRadius(handleW / 2))
        // remaining track
        val tx = hx + handleW + gap
        if (tx < total) drawRoundRect(SC.SurfaceHighest, Offset(tx, cy - 2f * d), Size(total - tx, 4f * d), androidx.compose.ui.geometry.CornerRadius(2f * d))
    }
}

/** A static squiggle with a flat remainder, used for import progress (68%). */
@Composable
fun SquiggleProgress(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.fillMaxWidth(fraction.coerceIn(0.05f, 1f)).height(12.dp)) {
            val d = density
            val path = wavePath(size.width, size.height / 2, 2.5f * d, size.width * 0.08f, 0f)
            drawPath(path, color, style = Stroke(width = 3f * d, cap = StrokeCap.Round))
        }
        Box(Modifier.padding(start = 8.dp).weight(1f).height(4.dp).clip(CircleShape).background(SC.SurfaceHighest))
    }
}

/** Shape-morphing play/pause: a pill while paused, a rounded square (20dp radius) while playing. */
@Composable
fun MorphPlay(
    playing: Boolean,
    onClick: () -> Unit,
    tint: Tint,
    modifier: Modifier = Modifier,
    width: Dp = 80.dp,
    height: Dp = 64.dp,
    iconSize: Dp = 30.dp,
    squareRadius: Dp = 20.dp,
) {
    val r by animateDpAsState(if (playing) squareRadius else height / 2, spring(0.5f, Spring.StiffnessMediumLow), label = "morph")
    Box(
        modifier.size(width, height).clip(RoundedCornerShape(r)).background(tint.color).tap(onClick, 0.9f, desc = if (playing) "Pause" else "Play"),
        contentAlignment = Alignment.Center,
    ) { MIcon(if (playing) "pause" else "play_arrow", iconSize, tint.on, filled = true) }
}

/** Previous / play-pause / next group from the master player. */
@Composable
fun TransportGroup(ui: PlayerUi, tint: Tint, onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp, 56.dp).clip(SS.GroupStart).background(SC.Surface).tap(onPrev, 0.9f, desc = "Previous track"), contentAlignment = Alignment.Center) {
            MIcon("skip_previous", 30.dp, SC.OnSurface, filled = true)
        }
        MorphPlay(ui.playing, onToggle, tint)
        Box(Modifier.size(64.dp, 56.dp).clip(SS.GroupEnd).background(SC.Surface).tap(onNext, 0.9f, desc = "Next track"), contentAlignment = Alignment.Center) {
            MIcon("skip_next", 30.dp, SC.OnSurface, filled = true)
        }
    }
}

/** Seek bar plus the two timestamps. Reads the clock itself so only this leaf redraws four times a second. */
@Composable
fun SeekBlock(pos: () -> Long, durationMs: Long, playing: Boolean, tint: Color, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    val p = pos()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        WavySeekBar(if (durationMs > 0) p.toFloat() / durationMs else 0f, playing, tint, onSeek)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt(com.zemx.soundly.data.formatTime((p / 1000).toInt()), ST.MonoSm, SC.OnSurfaceVariant)
            Txt(com.zemx.soundly.data.formatTime((durationMs / 1000).toInt()), ST.MonoSm, SC.OnSurfaceVariant)
        }
    }
}

/** The thin progress line along the mini player. Its own leaf, so the clock never recomposes the mini player itself. */
@Composable
private fun MiniProgress(pos: () -> Long, durationMs: Long, modifier: Modifier) {
    val frac = if (durationMs > 0) (pos().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(modifier.fillMaxWidth().height(3.dp).background(SC.SurfaceHighest)) { Box(Modifier.fillMaxWidth(frac).height(3.dp).background(SC.Primary)) }
}

/**
 * Floating Musify-style mini player card: 24dp rounded, inset 12dp, 72dp tall, 52dp cover, marquee title,
 * scalloped cookie progress ring play/pause, skip-next. No 3-dot button: long-press opens the menu sheet,
 * swipe left/right skips next/prev, swipe up or tap opens full player.
 */
@Composable
fun MiniPlayer(
    ui: PlayerUi,
    pos: () -> Long,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onPrev: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onRepeat: (() -> Unit)? = null,
    onSleep: (() -> Unit)? = null,
    onDevices: (() -> Unit)? = null,
    onFriends: (() -> Unit)? = null,
) {
    val song = ui.song ?: return
    val cardShape = RoundedCornerShape(20.dp)
    val ds = com.zemx.soundly.ui.theme.DynamicStyle.of(com.zemx.soundly.SoundlyApp.instance.session.dynamicStyle)
    val isDyn = com.zemx.soundly.ui.theme.ThemeMode.of(com.zemx.soundly.SoundlyApp.instance.session.theme) == com.zemx.soundly.ui.theme.ThemeMode.Dynamic
    val haptics = LocalHapticFeedback.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val dragX = remember { androidx.compose.animation.core.Animatable(0f) }
    var menuOpen by remember { mutableStateOf(false) }

    Box(
        modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .graphicsLayer { translationX = dragX.value }
            .height(68.dp)
            .shadow(10.dp, cardShape, clip = false)
            .clip(cardShape)
            .background(SC.Surface.copy(alpha = 0.78f))
            .background(SC.Primary.copy(alpha = 0.14f))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)), cardShape)
            .pointerInput(song.id) {
                detectTapGestures(
                    onTap = { onOpen() },
                    onLongPress = {
                        if (onShuffle != null || onRepeat != null || onSleep != null || onDevices != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuOpen = true
                        }
                    },
                )
            }
            .pointerInput(song.id) {
                var totalX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalX = 0f },
                    onDragCancel = { scope.launch { dragX.animateTo(0f, spring(0.8f, Spring.StiffnessMedium)) } },
                    onDragEnd = {
                        val thresh = 72.dp.toPx()
                        when {
                            totalX < -thresh -> onNext()
                            totalX > thresh -> onPrev?.invoke()
                        }
                        scope.launch { dragX.animateTo(0f, spring(0.8f, Spring.StiffnessMedium)) }
                    },
                ) { change, d ->
                    change.consume()
                    totalX += d
                    scope.launch { dragX.snapTo((totalX * 0.65f).coerceIn(-140.dp.toPx(), 140.dp.toPx())) }
                }
            }
            .pointerInput(song.id) {
                var totalY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalY = 0f },
                    onDragEnd = { if (totalY < -44.dp.toPx()) onOpen() },
                ) { _, d -> totalY += d }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isDyn && ds != com.zemx.soundly.ui.theme.DynamicStyle.Classic) {
            DynamicArtBackground(song, ds, Tint(SC.Primary, SC.OnPrimary), ui.playing, Modifier.fillMaxSize(), scrimAlpha = 0.62f)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 8.dp, bottom = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Cover(song, Modifier.size(48.dp).androidx_onPos { CoverMorph.mini = it }, RoundedCornerShape(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(song.title, ST.TitleMd, Color.White, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE), maxLines = 1)
                    Txt(if (ui.device != null) "Playing on ${ui.device}" else song.artist, ST.LabelMd, if (ui.device != null) SC.Primary else Color.White.copy(alpha = 0.72f), maxLines = 1)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onFriends != null) {
                    IconBtn("group", "Listen together", onFriends, box = 34.dp, iconSize = 19.dp, tint = Color.White.copy(alpha = 0.8f))
                }
                if (onDevices != null) {
                    IconBtn("devices", "Devices", onDevices, box = 34.dp, iconSize = 19.dp, tint = if (ui.device != null) SC.Primary else Color.White.copy(alpha = 0.8f))
                }
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .tap(onToggle, 0.9f, desc = if (ui.playing) "Pause" else "Play"),
                    contentAlignment = Alignment.Center,
                ) {
                    MIcon(if (ui.playing) "pause" else "play_arrow", 22.dp, Color(0xFF0A0A0B), filled = true)
                }
                IconBtn("skip_next", "Next track", onNext, box = 36.dp, iconSize = 22.dp, tint = Color.White)
            }
        }
        MiniProgress(pos, ui.durationMs, Modifier.align(Alignment.BottomCenter))
    }

    if (menuOpen) {
        MiniPlayerMenuSheet(
            ui = ui,
            onDismiss = { menuOpen = false },
            onShuffle = onShuffle,
            onRepeat = onRepeat,
            onSleep = onSleep,
            onDevices = onDevices,
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MiniPlayerMenuSheet(
    ui: PlayerUi,
    onDismiss: () -> Unit,
    onShuffle: (() -> Unit)?,
    onRepeat: (() -> Unit)?,
    onSleep: (() -> Unit)?,
    onDevices: (() -> Unit)?,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SC.Surface,
        shape = SS.SheetTop,
        scrimColor = SC.Scrim.copy(alpha = 0.55f),
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            val repLabel = when (ui.repeatMode) { 1 -> "Repeat: All"; 2 -> "Repeat: One"; else -> "Repeat: Off" }
            if (onShuffle != null) SettingRow("shuffle", if (ui.shuffle) "Shuffle: On" else "Shuffle: Off", "Toggle queue shuffle", { onShuffle(); onDismiss() })
            if (onRepeat != null) SettingRow(if (ui.repeatMode == 2) "repeat_one" else "repeat", repLabel, "Cycle off, all, or one", { onRepeat(); onDismiss() })
            if (onSleep != null) SettingRow("bedtime", ui.sleep?.let { "Sleep timer · $it" } ?: "Sleep timer", "Stop playback automatically", { onDismiss(); onSleep() })
            if (onDevices != null) SettingRow("cast", "Devices", "Play on or control another device", { onDismiss(); onDevices() })
        }
    }
}

/** Musify-style scalloped "cookie" progress ring: full 12-bump cookie outline as dim track, played progress drawn on the exact same cookie path clockwise from 12 o'clock. */
@Composable
fun WavyProgressRing(pos: () -> Long, durationMs: Long, playing: Boolean, loading: Boolean, modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "cookie")
    val spin by t.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(tween(900, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
    val color = SC.Primary
    val track = SC.Primary.copy(alpha = 0.25f)
    androidx.compose.foundation.Canvas(modifier) {
        val stroke = 2.8.dp.toPx()
        val amp = 1.4.dp.toPx()
        val r = size.minDimension / 2 - stroke - amp
        val c = center
        val bumps = 12
        fun cookiePath(from: Float, to: Float, close: Boolean = false): androidx.compose.ui.graphics.Path {
            val p = androidx.compose.ui.graphics.Path()
            val steps = 120
            var first = true
            for (i in 0..steps) {
                val f = from + (to - from) * i / steps
                val a = f * 2 * Math.PI.toFloat() - Math.PI.toFloat() / 2
                val rr = r + amp * kotlin.math.cos(f * bumps * 2 * Math.PI.toFloat())
                val x = c.x + rr * kotlin.math.cos(a)
                val y = c.y + rr * kotlin.math.sin(a)
                if (first) { p.moveTo(x, y); first = false } else p.lineTo(x, y)
            }
            if (close) p.close()
            return p
        }
        // Full scalloped cookie outline as dim track
        drawPath(cookiePath(0f, 1f, close = true), track, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        if (loading) {
            drawArc(color, spin, 100f, false, androidx.compose.ui.geometry.Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            return@Canvas
        }
        val frac = if (durationMs > 0) (pos().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        if (frac > 0.004f) {
            drawPath(cookiePath(0f, frac, close = false), color, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/** Where the cover sits in the full player and in the mini player: the collapse animation flies one cover between them. */
object CoverMorph {
    var big by androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var mini by androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    /** True while the sheet is moving: the full player hides its own cover and the flying one is drawn instead. */
    var flying by androidx.compose.runtime.mutableStateOf(false)
}

data class NavItem(val route: String, val label: String, val icon: String)

val NavItems = listOf(
    NavItem("home", "Home", "home"),
    NavItem("search", "Search", "search"),
    NavItem("library", "Library", "library_music"),
    NavItem("jam", "Jam", "group"),
)

/** Each item is one tap target: the whole quarter of the bar (icon, label and the space around them) with a ripple. */
@Composable
fun BottomNav(current: String?, onSelect: (String) -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var barWidthPx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var dragOffsetX by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var isDragging by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var lastCrossedIdx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    val activeIdx = NavItems.indexOfFirst { it.route == current }.coerceAtLeast(0)

    Column(Modifier.fillMaxWidth().background(SC.SurfaceLow.copy(alpha = 0.96f)).navigationBarsPadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .onSizeChanged { barWidthPx = it.width.toFloat() },
        ) {
            NavItems.forEachIndexed { idx, item ->
                val active = current == item.route
                val pill by androidx.compose.animation.animateColorAsState(if (active) SC.Primary.copy(alpha = 0.2f) else Color.Transparent, tween(220), label = "pill")
                val fg by androidx.compose.animation.animateColorAsState(if (active) SC.Primary else SC.OnSurfaceVariant, tween(220), label = "fg")
                val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val weight by androidx.compose.animation.core.animateFloatAsState(if (active) 1.55f else 1f, tween(240), label = "tabWeight")
                Column(
                    Modifier.weight(weight).fillMaxHeight()
                        .clickable(interactionSource = src, indication = null, role = androidx.compose.ui.semantics.Role.Tab) { onSelect(item.route) }
                        .semantics { contentDescription = item.label },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    val dragMod = if (active) {
                        Modifier
                            .graphicsLayer { translationX = if (isDragging) dragOffsetX else 0f }
                            .pointerInput(activeIdx, barWidthPx) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        isDragging = true
                                        dragOffsetX = 0f
                                        lastCrossedIdx = activeIdx
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val tabW = (barWidthPx / NavItems.size.coerceAtLeast(1)).coerceAtLeast(1f)
                                        val minOff = -activeIdx * tabW
                                        val maxOff = (NavItems.lastIndex - activeIdx) * tabW
                                        dragOffsetX = (dragOffsetX + dragAmount).coerceIn(minOff, maxOff)
                                        val hovered = ((activeIdx * tabW + tabW / 2f + dragOffsetX) / tabW)
                                            .toInt().coerceIn(0, NavItems.lastIndex)
                                        if (hovered != lastCrossedIdx) {
                                            lastCrossedIdx = hovered
                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = {
                                        val target = lastCrossedIdx.coerceIn(0, NavItems.lastIndex)
                                        isDragging = false
                                        dragOffsetX = 0f
                                        if (target != activeIdx) onSelect(NavItems[target].route)
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        dragOffsetX = 0f
                                    },
                                )
                            }
                    } else Modifier

                    Box(
                        Modifier
                            .then(dragMod)
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(pill)
                            .indication(src, androidx.compose.material3.ripple(bounded = true, color = SC.Primary))
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MIcon(item.icon, 22.dp, fg, filled = active)
                    }
                    Txt(item.label, ST.LabelSm, fg, maxLines = 1)
                }
            }
        }
    }
}

/** True when the device is in landscape orientation (or wide >= 600dp). */
@Composable
fun isLandscape(): Boolean {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    return cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE || cfg.screenWidthDp >= 600
}

/** Vertical navigation rail used on the left in landscape mode. */
@Composable
fun NavRail(current: String?, onSelect: (String) -> Unit) {
    Column(
        Modifier
            .width(84.dp)
            .fillMaxHeight()
            .background(SC.SurfaceLow)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        NavItems.forEach { item ->
            val active = current == item.route
            val pill by androidx.compose.animation.animateColorAsState(if (active) SC.Primary.copy(alpha = 0.2f) else Color.Transparent, tween(220), label = "rpill")
            val fg by androidx.compose.animation.animateColorAsState(if (active) SC.Primary else SC.OnSurfaceVariant, tween(220), label = "rfg")
            val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = src, indication = null, role = androidx.compose.ui.semantics.Role.Tab) { onSelect(item.route) }
                    .semantics { contentDescription = item.label }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .size(56.dp, 32.dp)
                        .clip(CircleShape)
                        .background(pill)
                        .indication(src, androidx.compose.material3.ripple(bounded = true, color = SC.Primary)),
                    contentAlignment = Alignment.Center,
                ) {
                    MIcon(item.icon, 22.dp, fg, filled = active)
                }
                Txt(item.label, ST.LabelSm, fg, maxLines = 1)
            }
        }
    }
}

/** Mini player on top of the nav bar, both on the same low surface, with the nav-bar inset below. */
@Composable
fun BottomChrome(
    ui: PlayerUi,
    player: com.zemx.soundly.player.PlayerController?,
    route: String?,
    showNav: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onNav: (String) -> Unit,
    onSleep: (() -> Unit)? = null,
    onDevices: (() -> Unit)? = null,
) {
    val posState = player?.pos?.collectAsState()
    Column(
        Modifier.fillMaxWidth().background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.Transparent,
                0.35f to SC.SurfaceLow.copy(alpha = 0.72f),
                0.70f to SC.SurfaceLow.copy(alpha = 0.95f),
                1f to SC.SurfaceLow.copy(alpha = 0.98f),
            )
        )
    ) {
        androidx.compose.animation.AnimatedVisibility(ui.song != null, enter = androidx.compose.animation.expandVertically(tween(260)) + fadeIn(tween(200)), exit = androidx.compose.animation.shrinkVertically(tween(200)) + fadeOut(tween(150))) {
            MiniPlayer(
                ui, { posState?.value ?: ui.positionMs }, onOpen, onToggle, onNext,
                onPrev = player?.let { p -> { p.previous() } },
                onShuffle = player?.let { p -> { p.setShuffle(!ui.shuffle) } },
                onRepeat = player?.let { p -> { p.cycleRepeat() } },
                onSleep = onSleep,
                onDevices = onDevices,
                onFriends = { onNav("jam") },
            )
        }
        if (showNav) BottomNav(route, onNav)
    }
}

internal fun Modifier.androidx_onPos(f: (androidx.compose.ui.geometry.Rect) -> Unit): Modifier = this.then(Modifier.onGloballyPositioned { f(it.boundsInRoot()) })
