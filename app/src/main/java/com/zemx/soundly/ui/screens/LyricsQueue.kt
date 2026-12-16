package com.zemx.soundly.ui.screens

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.LyricLine
import com.zemx.soundly.data.LyricWord
import com.zemx.soundly.data.Lyrics
import com.zemx.soundly.data.Song
import com.zemx.soundly.player.PlayerUi
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.LocalTint
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme
import com.zemx.soundly.ui.theme.Tint

private fun resolveLineWords(lines: List<LyricLine>, index: Int): List<LyricWord> {
    val line = lines.getOrNull(index) ?: return emptyList()
    if (line.words.isNotEmpty()) return line.words
    val start = line.timeSec ?: return emptyList()
    val nextT = lines.getOrNull(index + 1)?.timeSec
    val dur = (if (nextT != null) nextT - start else 4f).coerceIn(0.8f, 8f)
    val span = dur * 0.9f
    val tokens = line.text.ifBlank { "♪" }.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    fun weight(w: String): Int = w.count { it.isLetterOrDigit() } + 1
    val total = tokens.sumOf { weight(it) }.coerceAtLeast(1)
    var acc = 0
    return tokens.map { token ->
        val wt = start + (acc.toFloat() / total) * span
        val wWeight = weight(token)
        acc += wWeight
        val wd = ((wWeight.toFloat() / total) * span).coerceAtLeast(0.22f)
        LyricWord(wt, wd, token)
    }
}

@Composable
fun LyricsScreen(vm: AppVm, onBack: () -> Unit, onMenu: () -> Unit) {
    val ui = vm.player.ui.collectAsStateCompat()
    val tint = rememberTint(ui.song, true)
    val posState = vm.player.pos.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val lyrics by produceState<Lyrics?>(null, ui.song?.id) { value = null; ui.song?.let { value = vm.loadLyrics(it) } }
    LyricsContent(
        ui = ui,
        pos = { posState.value },
        tint = tint,
        lyrics = lyrics,
        onBack = onBack,
        onMenu = onMenu,
        onToggle = { vm.player.toggle() },
        onSeek = { f -> vm.player.seekTo((f * ui.durationMs).toLong()) },
        onShare = {
            val s = ui.song
            val text = lyrics?.lines?.joinToString("\n") { it.text }.orEmpty()
            val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${s?.title} · ${s?.artist}\n\n$text")
            ctx.startActivity(android.content.Intent.createChooser(i, "Share lyrics"))
        },
        onLineTap = { vm.player.seekTo(it) },
        queueContent = {
            QueueUpNextList(
                ui = ui,
                onJump = vm.player::jumpTo,
                onRemove = vm.player::removeAt,
                onMove = vm.player::move,
                userQueued = vm.player.userQueued,
                modifier = Modifier.fillMaxSize(),
                showNowPlaying = true,
                onLoadMore = vm.player::loadMoreUpNext,
            )
        },
    )
}

@Composable
fun LyricsContent(
    ui: PlayerUi,
    pos: () -> Long,
    tint: Tint,
    lyrics: Lyrics?,
    onBack: () -> Unit,
    onMenu: () -> Unit,
    onToggle: () -> Unit,
    onSeek: (Float) -> Unit,
    onShare: () -> Unit,
    onLineTap: (Long) -> Unit = {},
    queueContent: (@Composable () -> Unit)? = null,
) {
    val song = ui.song
    val lines = lyrics?.lines.orEmpty()
    val synced = lyrics?.synced == true
    var activeTab by remember { mutableStateOf("lyrics") }
    // The line index only changes a few times a minute, so derive it and let the clock read stay inside this one State.
    val current by remember(lines, synced) {
        androidx.compose.runtime.derivedStateOf {
            if (!synced) return@derivedStateOf -1
            val t = pos() / 1000f + 0.25f
            lines.indexOfLast { (it.timeSec ?: Float.MAX_VALUE) <= t }.coerceAtLeast(-1)
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(current, activeTab) {
        if (activeTab == "lyrics" && current >= 0) {
            list.animateScrollToItem(current, scrollOffset = -280)
        }
    }
    CompositionLocalProvider(LocalTint provides tint) {
        Box(Modifier.fillMaxSize().background(SC.Graphite)) {
            Box(Modifier.fillMaxSize().background(tint.color.copy(alpha = 0.18f)))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)) {
                Row(Modifier.fillMaxWidth().layoutBleed(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    BackBtn(onBack)
                    Row(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        Cover(song, Modifier.size(36.dp), SS.Default)
                        Column {
                            Txt(song?.title ?: "", ST.LabelLg)
                            Txt(song?.artist ?: "", ST.LabelMd, SC.OnSurfaceVariant)
                        }
                    }
                    IconBtn("more_vert", "More options", onMenu)
                }
                if (queueContent != null) {
                    Row(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 12.dp, bottom = 8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("lyrics" to "Lyrics", "queue" to "Queue").forEach { (id, label) ->
                            val selected = activeTab == id
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                                    .tap({ activeTab = id }, 0.96f)
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Txt(label, ST.LabelLg, if (selected) Color.White else Color.White.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (activeTab == "queue" && queueContent != null) {
                        queueContent()
                    } else {
                        when {
                            lyrics == null -> LoadingBlob(Modifier.align(Alignment.Center), tint.color)
                            lines.isEmpty() -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                MIcon("lyrics", 30.dp, SC.OnSurfaceVariant)
                                Txt("No lyrics for this song yet", ST.TitleMd, SC.OnSurfaceVariant)
                            }
                            else -> LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(vertical = 140.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                                itemsIndexed(lines, contentType = { _, _ -> "line" }) { i, l ->
                                    val isCurrent = synced && i == current
                                    val isPast = synced && current >= 0 && i < current
                                    val tapAction = l.timeSec?.let { t -> { onLineTap((t * 1000).toLong()) } }
                                    if (isCurrent) {
                                        val words = remember(lines, i) { resolveLineWords(lines, i) }
                                        val nowSec = pos() / 1000f + 0.25f
                                        val styled = buildAnnotatedString {
                                            if (words.isNotEmpty()) {
                                                words.forEachIndexed { idx, w ->
                                                    val progress = when {
                                                        nowSec >= w.timeSec + w.durationSec -> 1f
                                                        nowSec <= w.timeSec -> 0f
                                                        else -> ((nowSec - w.timeSec) / w.durationSec).coerceIn(0f, 1f)
                                                    }
                                                    val wordAlpha = 0.36f + 0.64f * progress
                                                    val glowAlpha = if (progress > 0.15f) 0.45f * progress else 0f
                                                    withStyle(
                                                        SpanStyle(
                                                            color = Color.White.copy(alpha = wordAlpha),
                                                            fontWeight = if (progress > 0.2f) FontWeight.Bold else FontWeight.SemiBold,
                                                            shadow = if (glowAlpha > 0f) Shadow(color = Color.White.copy(alpha = glowAlpha), offset = Offset.Zero, blurRadius = 16f) else null,
                                                        ),
                                                    ) {
                                                        append(w.text)
                                                    }
                                                    if (idx < words.lastIndex) append(" ")
                                                }
                                            } else {
                                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) {
                                                    append(l.text)
                                                }
                                            }
                                        }
                                        Text(
                                            text = styled,
                                            style = ST.HeadlineLg,
                                            maxLines = 6,
                                            modifier = Modifier.fillMaxWidth().tap(tapAction, 0.99f),
                                        )
                                    } else {
                                        val targetColor = when {
                                            !synced -> Color.White.copy(alpha = 0.85f)
                                            isPast -> Color.White.copy(alpha = 0.30f)
                                            else -> Color.White.copy(alpha = 0.42f)
                                        }
                                        val color by animateColorAsState(targetColor, label = "line")
                                        Txt(l.text, ST.HeadlineMd, color, Modifier.fillMaxWidth().tap(tapAction, 0.99f), maxLines = 6)
                                    }
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SeekBlock(pos, ui.durationMs, ui.playing, tint.color, onSeek)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconBtn("share", "Share lyric", onShare, bg = SC.Surface, iconSize = 20.dp)
                        MorphPlay(ui.playing, onToggle, tint, width = 64.dp, height = 56.dp)
                        IconBtn("close", "Close lyrics", onBack, bg = SC.Surface, iconSize = 20.dp)
                    }
                }
            }
        }
    }
}

private fun Modifier.layoutBleed(): Modifier = this.then(
    Modifier.layout { m, c ->
        val w = c.maxWidth + 24.dp.roundToPx()
        val p = m.measure(c.copy(minWidth = w, maxWidth = w))
        layout(c.maxWidth, p.height) { p.place(-12.dp.roundToPx(), 0) }
    },
)

@Composable
fun QueueScreen(vm: AppVm, onBack: () -> Unit) {
    val ui = vm.player.ui.collectAsStateCompat()
    QueueContent(ui, onBack, onClear = vm.player::clearUpNext, onJump = vm.player::jumpTo, onRemove = vm.player::removeAt, onMove = vm.player::move, userQueued = vm.player.userQueued, landscape = isLandscape(), onLoadMore = vm.player::loadMoreUpNext)
}

@Composable
fun QueueContent(ui: PlayerUi, onBack: () -> Unit, onClear: () -> Unit, onJump: (Int) -> Unit, onRemove: (Int) -> Unit, onMove: (Int, Int) -> Unit = { _, _ -> }, userQueued: Set<String> = emptySet(), landscape: Boolean = false, onLoadMore: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(SC.Graphite).statusBarsPadding().navigationBarsPadding().padding(top = 16.dp)) {
        TopRow(
            start = { BackBtn(onBack) },
            center = { Txt("Queue", ST.TitleLg) },
            end = { Box(Modifier.heightIn(min = 48.dp).tap(onClear, 0.95f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { Txt("Clear", ST.LabelLg, SC.Primary) } },
        )
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(0.42f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Txt("Now playing", ST.LabelMd, SC.OnSurfaceVariant)
                    ui.song?.let { s ->
                        Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Cover(s, Modifier.size(160.dp), SS.Lg)
                            Txt(s.title, ST.HeadlineMd, SC.Primary, maxLines = 2)
                            Txt(s.artist, ST.BodyMd, SC.OnSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                QueueUpNextList(ui, onJump, onRemove, onMove, userQueued, Modifier.weight(0.58f), showNowPlaying = false, onLoadMore = onLoadMore)
            }
        } else {
            QueueUpNextList(ui, onJump, onRemove, onMove, userQueued, Modifier.fillMaxSize(), showNowPlaying = true, onLoadMore = onLoadMore)
        }
    }
}

@Composable
fun QueueUpNextList(
    ui: PlayerUi,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    userQueued: Set<String>,
    modifier: Modifier = Modifier,
    showNowPlaying: Boolean = true,
    onLoadMore: () -> Unit = {},
) {
    LazyColumn(modifier, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 32.dp)) {
        if (showNowPlaying) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Now playing", ST.LabelMd, SC.OnSurfaceVariant)
                ui.song?.let { s ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(SS.Lg).background(SC.Surface).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(s, Modifier.size(48.dp), SS.Md)
                            Column {
                                Txt(s.title, ST.TitleMd, SC.Primary)
                                Txt(s.artist, ST.LabelMd, SC.OnSurfaceVariant)
                            }
                        }
                        MIcon("graphic_eq", 20.dp, SC.Primary)
                    }
                }
            }
        }
        val next = ui.upNext
        val manual = next.takeWhile { it.id in userQueued }.size
        item { Txt(if (manual > 0) "Playing next" else "Next from: ${ui.source.ifBlank { "your library" }}", ST.LabelMd, SC.OnSurfaceVariant, Modifier.padding(top = if (showNowPlaying) 24.dp else 4.dp, bottom = 8.dp)) }
        if (next.isEmpty()) item { Txt("Nothing queued after this song.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(vertical = 16.dp)) }
        itemsIndexed(next, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, s ->
            val idx = ui.index + 1 + i
            val currentIdx by androidx.compose.runtime.rememberUpdatedState(idx)
            val queueSize by androidx.compose.runtime.rememberUpdatedState(ui.queue.size)
            val playingIdx by androidx.compose.runtime.rememberUpdatedState(ui.index)
            val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
            var drag by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
            val dismiss = androidx.compose.material3.rememberSwipeToDismissBoxState(confirmValueChange = { v -> if (v != androidx.compose.material3.SwipeToDismissBoxValue.Settled) { onRemove(currentIdx); true } else false })
            Column(Modifier.animateItem()) {
                if (manual > 0 && i == manual) Txt("From ${ui.source.ifBlank { "your library" }}", ST.LabelMd, SC.OnSurfaceVariant, Modifier.padding(top = 16.dp, bottom = 8.dp))
                else if (i > 0) Divider()
                androidx.compose.material3.SwipeToDismissBox(dismiss, backgroundContent = { Box(Modifier.fillMaxSize().background(SC.Error.copy(alpha = 0.25f)), contentAlignment = Alignment.CenterEnd) { MIcon("delete", 22.dp, SC.Error, modifier = Modifier.padding(end = 16.dp)) } }) {
                    Box(Modifier.background(SC.Graphite)) {
                        SongRow(s, { onJump(currentIdx) }) {
                            Box(
                                Modifier.size(40.dp).androidx_graphicsY { drag }.pointerInput(s.id) {
                                    detectVerticalDragGestures(onDragEnd = { drag = 0f }, onDragCancel = { drag = 0f }) { change, d ->
                                        change.consume(); drag += d
                                        if (drag > rowPx * 0.6f && currentIdx + 1 < queueSize) { onMove(currentIdx, currentIdx + 1); drag -= rowPx }
                                        else if (drag < -rowPx * 0.6f && currentIdx - 1 > playingIdx) { onMove(currentIdx, currentIdx - 1); drag += rowPx }
                                    }
                                },
                                contentAlignment = Alignment.Center,
                            ) { MIcon("drag_handle", 22.dp, SC.OnSurfaceVariant) }
                        }
                    }
                }
                if (i >= next.lastIndex - 2) LaunchedEffect(next.size) { onLoadMore() }
            }
        }
        if (ui.loadingMore) item(key = "loading_more") {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                LoadingBlob(size = 18.dp)
                Txt("Loading more…", ST.LabelMd, SC.OnSurfaceVariant)
            }
        }
    }
}

private val previewUi = PlayerUi(listOf(Demo.afterglow, Demo.nocturne, Demo.velvet, Demo.midnight), 0, true, 20_000, 252_000, false, 0, source = "Night Drive")

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun QueuePreview() = SoundlyTheme { QueueContent(previewUi, {}, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun LyricsPreview() = SoundlyTheme {
    LyricsContent(PlayerUi(listOf(Demo.velvet), 0, true, 14_000, 228_000), { 14_000 }, Tint(SC.TintCrimson, SC.OnTintCrimson), Demo.lyrics, {}, {}, {}, {}, {})
}

private fun Modifier.androidx_graphicsY(y: () -> Float): Modifier = this.then(Modifier.graphicsLayer { translationY = y() })
