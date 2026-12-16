package com.zemx.soundly.ui.screens

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.graphicsLayer
import com.zemx.soundly.ui.components.CoverMorph
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.formatTime
import com.zemx.soundly.player.PlayerUi
import com.zemx.soundly.ui.components.*
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import com.zemx.soundly.ui.theme.LocalTint
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme
import com.zemx.soundly.ui.theme.Tint

private fun tintName(tint: Tint): String = when {
    tint.color == com.zemx.soundly.ui.theme.DarkPal.primary -> "Soundly green"
    else -> {
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV((tint.color.red * 255).toInt(), (tint.color.green * 255).toInt(), (tint.color.blue * 255).toInt(), hsv)
        when {
            hsv[0] < 15 || hsv[0] >= 345 -> "Crimson"
            hsv[0] < 45 -> "Amber"
            hsv[0] < 70 -> "Gold"
            hsv[0] < 165 -> "Green"
            hsv[0] < 200 -> "Teal"
            hsv[0] < 260 -> "Blue"
            hsv[0] < 310 -> "Violet"
            else -> "Rose"
        }
    }
}

/** What the player needs to show karaoke: its status for this song, the live mix and the actions. */
data class KaraokeUi(val status: String, val on: Boolean, val loading: Boolean, val mix: Float, val canRequest: Boolean, val onToggle: () -> Unit, val onMix: (Float) -> Unit, val onRequest: () -> Unit)

@Composable
fun NowPlayingScreen(vm: AppVm, onBack: () -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit, onMenu: () -> Unit) {
    val ui = vm.shownPlayer(vm.player.ui.collectAsStateCompat())
    val tint = rememberTint(ui.song, true)
    val ctx = LocalContext.current
    val posState = vm.player.pos.collectAsState()
    val kar by vm.player.karaoke.collectAsState()
    var kStatus by remember(ui.song?.id) { mutableStateOf("none") }
    var confirmKaraoke by remember { mutableStateOf(false) }
    LaunchedEffect(ui.song?.id) { kStatus = ui.song?.let { vm.karaokeStatus(it) } ?: "none" }
    val song = ui.song
    val karaoke = KaraokeUi(
        kStatus, kar.on && kar.songId == song?.id, kar.loading, kar.mix, vm.user.role != "listener" && !(song?.demo ?: true),
        onToggle = { song?.let { if (kar.on) vm.player.stopKaraoke() else vm.player.startKaraoke(it.id) } },
        onMix = vm.player::setKaraokeMix,
        onRequest = { if (song != null) confirmKaraoke = true },
    )
    if (confirmKaraoke && song != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmKaraoke = false },
            containerColor = SC.Surface,
            title = { Txt("Request karaoke version?", ST.TitleLg) },
            text = { Txt("Send a karaoke request for \"${song.title}\"?", ST.BodyMd, SC.OnSurfaceVariant) },
            confirmButton = {
                Pill("Request", {
                    confirmKaraoke = false
                    vm.requestKaraoke(song) { kStatus = it }
                }, kind = 0, height = 38.dp, hPad = 18.dp, textStyle = ST.LabelLg)
            },
            dismissButton = {
                Pill("Cancel", { confirmKaraoke = false }, kind = 2, height = 38.dp, hPad = 16.dp, textStyle = ST.LabelLg)
            },
        )
    }
    NowPlayingContent(
        ui = ui, pos = { posState.value }, tint = tint, dynamic = vm.themeMode == com.zemx.soundly.ui.theme.ThemeMode.Dynamic, karaoke = karaoke,
        dynamicStyle = vm.dynamicStyle, visualMode = if (vm.dataSaver) "off" else vm.visualMode, audioSessionId = vm.player.exo.audioSessionId,
        onBack = onBack, onMenu = onMenu, onLyrics = onLyrics, onQueue = onQueue,
        onLike = { ui.song?.let(vm::toggleLike) },
        onSeek = { f -> vm.player.seekTo((f * ui.durationMs).toLong()) },
        onPrev = vm.player::previous, onToggle = vm.player::toggle, onNext = vm.player::next,
        onShuffle = { vm.player.setShuffle(!ui.shuffle) }, onRepeat = { vm.player.cycleRepeat() },
        onShare = {
            ui.song?.let { s ->
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${s.title} · ${s.artist} on Soundly\n${vm.api.base}/s/song/${s.id}")
                ctx.startActivity(android.content.Intent.createChooser(i, "Share"))
            }
        },
        onCast = { vm.devicesOpen = true }, onSleep = { vm.sleepOpen = true },
    )
}

@Composable
fun NowPlayingContent(
    ui: PlayerUi, pos: () -> Long, tint: Tint, dynamic: Boolean, karaoke: KaraokeUi?,
    onBack: () -> Unit, onMenu: () -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit, onLike: () -> Unit, onSeek: (Float) -> Unit,
    onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit, onShuffle: () -> Unit, onRepeat: () -> Unit, onShare: () -> Unit, onCast: () -> Unit, onSleep: () -> Unit = {},
    dynamicStyle: com.zemx.soundly.ui.theme.DynamicStyle = com.zemx.soundly.ui.theme.DynamicStyle.Classic, visualMode: String = "off", audioSessionId: Int = 0,
) {
    val song = ui.song
    CompositionLocalProvider(LocalTint provides tint) {
        Box(Modifier.fillMaxSize().background(SC.Graphite)) {
            DynamicArtBackground(
                song = song,
                style = if (dynamic) dynamicStyle else com.zemx.soundly.ui.theme.DynamicStyle.Classic,
                tint = tint,
                playing = ui.playing,
                modifier = if (dynamic && dynamicStyle != com.zemx.soundly.ui.theme.DynamicStyle.Classic) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(420.dp),
            )
            com.zemx.soundly.ui.components.PlayerBackdrop(visualMode, tint.color, ui.playing, audioSessionId)
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)) {
                TopRow(
                    Modifier.offset12(), horizontalPadding = 0.dp,
                    start = { IconBtn("keyboard_arrow_down", "Minimise player", onBack) },
                    center = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Txt(if (ui.device != null) "Playing on ${ui.device}" else "Playing from ${ui.source.ifBlank { "your library" }}", ST.LabelMd, if (ui.device != null) SC.Primary else SC.OnSurfaceVariant)
                            Txt(if (dynamic) "Dynamic colour · ${tintName(tint)}" else "Soundly", ST.LabelSm)
                        }
                    },
                    end = { IconBtn("more_vert", "More options", onMenu) },
                )
                if (isLandscape()) {
                    Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                        BoxWithConstraints(Modifier.weight(0.46f).fillMaxSize(), contentAlignment = Alignment.Center) {
                            val cover = minOf(maxWidth, maxHeight).coerceAtLeast(140.dp)
                            Cover(song, Modifier.size(cover).onGloballyPositioned { if (!CoverMorph.flying) CoverMorph.big = it.boundsInRoot() }.graphicsLayer { alpha = if (CoverMorph.flying) 0f else 1f }, SS.Expressive)
                        }
                        Column(Modifier.weight(0.54f), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Txt(song?.title ?: "Nothing playing", ST.HeadlineMd, maxLines = 1)
                                    Txt(song?.artist ?: "", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 1)
                                }
                                val liked = song?.liked == true
                                Box(Modifier.size(44.dp).clip(SS.Morph).background(SC.Surface).tap(onLike, 0.9f, desc = "Like song"), contentAlignment = Alignment.Center) {
                                    MIcon("favorite", 22.dp, if (liked) tint.color else SC.OnSurfaceVariant, filled = liked)
                                }
                            }
                            SeekBlock(pos, ui.durationMs, ui.playing, tint.color, onSeek)
                            TransportGroup(ui, tint, onPrev, onToggle, onNext)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ToggleHalf("shuffle", "Shuffle", ui.shuffle, tint, SS.GroupStartSm, onShuffle)
                                ToggleHalf(if (ui.repeatMode == 2) "repeat_one" else "repeat", if (ui.repeatMode == 2) "Repeat one" else "Repeat", ui.repeat, tint, SS.GroupEndSm, onRepeat)
                            }
                            Row(Modifier.clip(SS.Full).background(SC.Surface).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ToolbarBtn("lyrics", "Lyrics", onLyrics)
                                ToolbarBtn("queue_music", "Queue", onQueue)
                                ToolbarBtn("bedtime", "Sleep timer", onSleep)
                                ToolbarBtn("share", "Share", onShare)
                                ToolbarBtn("cast", "Cast", onCast)
                            }
                        }
                    }
                } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val extra = if (karaoke?.on == true) 400.dp else 340.dp
                    val cover = minOf(maxWidth, (maxHeight - extra)).coerceAtLeast(120.dp)
                    Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Cover(song, Modifier.size(cover).onGloballyPositioned { if (!CoverMorph.flying) CoverMorph.big = it.boundsInRoot() }.graphicsLayer { alpha = if (CoverMorph.flying) 0f else 1f }, SS.Expressive)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Txt(song?.title ?: "Nothing playing", ST.HeadlineLg)
                                Txt(song?.artist ?: "", ST.BodyLg, SC.OnSurfaceVariant)
                            }
                            val liked = song?.liked == true
                            Box(Modifier.size(48.dp).clip(SS.Morph).background(SC.Surface).tap(onLike, 0.9f, desc = "Like song"), contentAlignment = Alignment.Center) {
                                MIcon("favorite", 24.dp, if (liked) tint.color else SC.OnSurfaceVariant, filled = liked)
                            }
                        }
                        SeekBlock(pos, ui.durationMs, ui.playing, tint.color, onSeek)
                        TransportGroup(ui, tint, onPrev, onToggle, onNext)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ToggleHalf("shuffle", "Shuffle", ui.shuffle, tint, SS.GroupStartSm, onShuffle)
                            ToggleHalf(if (ui.repeatMode == 2) "repeat_one" else "repeat", if (ui.repeatMode == 2) "Repeat one" else "Repeat", ui.repeat, tint, SS.GroupEndSm, onRepeat)
                        }
                        androidx.compose.animation.AnimatedVisibility(karaoke?.on == true) { if (karaoke != null) KaraokeMix(karaoke, tint) }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                    Row(Modifier.clip(SS.Full).background(SC.Surface).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ToolbarBtn("lyrics", "Lyrics", onLyrics)
                        ToolbarBtn("queue_music", "Queue", onQueue)
                        if (karaoke != null && (karaoke.status == "done" || karaoke.canRequest)) {
                            val on = karaoke.on
                            Box(Modifier.size(48.dp, 44.dp).clip(SS.Full).background(if (on) tint.color else Color.Transparent).tap(if (karaoke.status == "done") karaoke.onToggle else karaoke.onRequest, 0.9f, desc = "Karaoke"), contentAlignment = Alignment.Center) {
                                MIcon("mic", 20.dp, if (on) tint.on else if (karaoke.status == "done") SC.OnSurface else SC.OnSurfaceVariant, filled = on)
                            }
                        }
                        ToolbarBtn("bedtime", "Sleep timer", onSleep)
                        ToolbarBtn("share", "Share", onShare)
                        ToolbarBtn("cast", "Cast", onCast)
                    }
                }
                }
            }
        }
    }
}

/** Vocals on the left, music on the right: one slider decides the mix. */
@Composable
private fun KaraokeMix(k: KaraokeUi, tint: Tint) {
    Column(Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt(if (k.loading) "Loading karaoke…" else "Vocals", ST.LabelMd, SC.OnSurfaceVariant)
            Txt("Music", ST.LabelMd, SC.OnSurfaceVariant)
        }
        androidx.compose.material3.Slider(
            value = k.mix, onValueChange = k.onMix, valueRange = -1f..1f,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = tint.color, activeTrackColor = tint.color, inactiveTrackColor = SC.SurfaceHighest),
        )
    }
}

private fun Modifier.offset12(): Modifier = this.then(Modifier.layoutNegative())

/** The header bleeds 12dp past the 24dp page padding (`-mx-3`), so its buttons start at x = 12. */
private fun Modifier.layoutNegative(): Modifier = this.then(
    Modifier.layout { m, c ->
        val w = c.maxWidth + 24.dp.roundToPx()
        val p = m.measure(c.copy(minWidth = w, maxWidth = w))
        layout(c.maxWidth, p.height) { p.place(-12.dp.roundToPx(), 0) }
    },
)

@Composable
private fun ToggleHalf(icon: String, label: String, active: Boolean, tint: Tint, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    Row(
        Modifier.height(44.dp).clip(shape).background(if (active) tint.color else SC.Surface).tap(onClick, 0.95f, desc = label).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MIcon(icon, 18.dp, if (active) tint.on else SC.OnSurfaceVariant)
        Txt(label, ST.LabelMd, if (active) tint.on else SC.OnSurfaceVariant)
    }
}

@Composable
private fun ToolbarBtn(icon: String, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp, 44.dp).clip(SS.Full).tap(onClick, 0.9f, desc = desc), contentAlignment = Alignment.Center) { MIcon(icon, 20.dp, SC.OnSurface) }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun NowPlayingPreview() = SoundlyTheme {
    NowPlayingContent(
        PlayerUi(listOf(Demo.velvet), 0, true, 114_000, 228_000, false, 1, source = "Velvet Hours"), { 114_000 },
        Tint(SC.TintCrimson, SC.OnTintCrimson), true, null, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun NowPlayingAmberPreview() = SoundlyTheme {
    NowPlayingContent(
        PlayerUi(listOf(Demo.nocturne), 0, true, 204_000, 312_000, false, 1, source = "Analog Warmth"), { 204_000 },
        Tint(SC.TintAmber, SC.OnTintAmber), true, null, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
    )
}
