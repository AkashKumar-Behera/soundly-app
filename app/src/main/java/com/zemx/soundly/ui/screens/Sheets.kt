package com.zemx.soundly.ui.screens

import com.zemx.soundly.data.friends
import com.zemx.soundly.nav.Routes
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.Playlist
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.formatTime
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme

private val NoInsets: @Composable () -> WindowInsets = { WindowInsets(0, 0, 0, 0) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongOptionsSheet(song: Song, vm: AppVm, onDismiss: () -> Unit, go: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val saved by vm.offline.songs.collectAsState()
    val busy by vm.offline.busy.collectAsState()
    // Pick up the freshest copy (liked state and cover flag) of the song while the sheet is open.
    val liked = vm.likes.any { it.id == song.id } || song.liked
    val sleepLabel = vm.player.ui.collectAsState().value.sleep
    val isYt = com.zemx.soundly.player.YtEngine.isYt(song.id)
    val ytId = if (isYt) com.zemx.soundly.player.YtEngine.videoId(song.id) else song.youtubeId
    val alreadyRequested = ytId != null && (vm.ytResults.any { it.youtubeId == ytId && it.requestStatus != null } || vm.requests.any { it.youtubeId == ytId })
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f),
        dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        val sheetScope = androidx.compose.runtime.rememberCoroutineScope()
        SongOptionsContent(
            song, downloaded = song.demo || saved.any { it.id == song.id }, saving = busy[song.id], liked = liked,
            inPlayer = vm.optionsFromPlayer, sleepLabel = sleepLabel,
            canRequestSong = isYt && vm.live && vm.user.role != "listener",
            requested = alreadyRequested,
            onRequestSong = {
                if (ytId != null && !alreadyRequested) {
                    vm.requestSong(com.zemx.soundly.data.YtResult(ytId, song.title, song.artist, song.durationSec, com.zemx.soundly.player.YtEngine.thumb(song.id), null, null))
                } else if (alreadyRequested) {
                    vm.say("Already requested", "View", Routes.Requests)
                }
                onDismiss()
            },
            onSleep = { onDismiss(); vm.sleepOpen = true },
            onEqualizer = { onDismiss(); vm.playbackOpen = true },
            onAddPlaylist = { onDismiss(); vm.playlistPickerSong = song },
            onPlayNext = { vm.player.playNext(song); vm.say("Playing next"); onDismiss() },
            onQueue = { if (vm.jam != null && vm.live) vm.jamEnqueue(song) else vm.player.enqueue(song); vm.say(if (vm.jam != null) "Added to the Jam" else "Added to queue"); onDismiss() },
            onRadio = { onDismiss(); vm.playRadio(song) },
            onLike = { vm.toggleLike(song); onDismiss() },
            onArtist = { onDismiss(); go(Routes.artist(song.artist)) },
            onAlbum = { onDismiss(); go(Routes.album(song.album, song.artist)) },
            onShare = {
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${song.title} · ${song.artist} on Soundly" + (if (song.demo) "" else "\n${vm.api.base}/s/song/${song.id}"))
                ctx.startActivity(android.content.Intent.createChooser(i, "Share")); onDismiss()
            },
            onShareToFriend = if (vm.live && !song.demo) {
                { friend ->
                    sheetScope.launch {
                        val payload = kotlinx.serialization.json.buildJsonObject {
                            put("id", kotlinx.serialization.json.JsonPrimitive(song.id))
                            put("title", kotlinx.serialization.json.JsonPrimitive(song.title))
                            put("artist", kotlinx.serialization.json.JsonPrimitive(song.artist))
                        }
                        vm.chatRepo.sendRich(vm.user.id, friend.id, "song", "${song.title} · ${song.artist}", payload)
                        vm.say("Sent to ${friend.name}")
                    }
                    onDismiss()
                }
            } else null,
            loadFriends = { runCatching { vm.api.friends() }.getOrDefault(emptyList()) },
            onRepair = if (vm.live && !song.demo && !com.zemx.soundly.player.YtEngine.isYt(song.id)) {
                {
                    if (vm.offline.isSaved(song.id)) vm.offline.remove(song.id)
                    if (vm.player.ui.value.song?.id == song.id) vm.player.play(listOf(song), 0, "Retry")
                    sheetScope.launch {
                        val el = runCatching { vm.api.call("POST", "/api/songs/${song.id}/repair") }.getOrNull()
                        val obj = el as? kotlinx.serialization.json.JsonObject
                        val st = (obj?.get("status") as? kotlinx.serialization.json.JsonPrimitive)?.content
                        when (st) {
                            "re-downloading" -> vm.say("Broken file detected — queued for re-download")
                            "retry only" -> vm.say("Retried playback (server file looks fine)")
                            null -> vm.say("Could not report song right now")
                            else -> vm.say("Repair status: $st")
                        }
                    }
                    onDismiss()
                }
            } else null,
            onDownload = { if (!song.demo) vm.saveOffline(song) else vm.say("Demo songs have no audio to save"); onDismiss() },
            onInfo = { onDismiss(); vm.infoSong = song },
        )
    }
}

@Composable
fun SongOptionsContent(
    song: Song, downloaded: Boolean, saving: Float? = null, liked: Boolean = song.liked,
    onAddPlaylist: () -> Unit, onQueue: () -> Unit, onPlayNext: () -> Unit = {}, onRadio: () -> Unit = {}, onLike: () -> Unit = {}, onArtist: () -> Unit, onAlbum: () -> Unit, onShare: () -> Unit, onDownload: () -> Unit, onInfo: () -> Unit,
    inPlayer: Boolean = false, sleepLabel: String? = null, onSleep: () -> Unit = {}, onEqualizer: () -> Unit = {},
    canRequestSong: Boolean = false, requested: Boolean = false, onRequestSong: () -> Unit = {},
    onShareToFriend: ((com.zemx.soundly.data.FriendUser) -> Unit)? = null,
    loadFriends: (suspend () -> List<com.zemx.soundly.data.FriendUser>)? = null,
    onRepair: (() -> Unit)? = null,
) {
    var pickingFriend by remember { mutableStateOf(false) }
    var friends by remember { mutableStateOf<List<com.zemx.soundly.data.FriendUser>>(emptyList()) }
    var loadingFriends by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            // A key on the id makes the cover reload with the song instead of keeping the previous state.
            androidx.compose.runtime.key(song.id) { Cover(song, Modifier.size(56.dp), SS.Md) }
            Column(Modifier.weight(1f)) {
                Txt(song.title, ST.TitleLg)
                Txt(listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "), ST.BodyMd, SC.OnSurfaceVariant)
            }
            if (onRepair != null) {
                IconBtn("refresh", "Refresh / Repair song", onRepair, bg = SC.SurfaceHigh, iconSize = 20.dp)
            }
        }
        Divider()
        if (pickingFriend && onShareToFriend != null) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Share to friend", ST.TitleMd)
                    Txt("Back", ST.LabelLg, SC.Primary, Modifier.tap({ pickingFriend = false }))
                }
                when {
                    loadingFriends -> Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) { LoadingBlob(size = 24.dp) }
                    friends.isEmpty() -> Txt("No friends found yet.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(vertical = 12.dp))
                    else -> friends.forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().clip(SS.Md).tap({ onShareToFriend(f) }, 0.97f).padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(f.name, f.avatarUrl, Modifier.size(38.dp), hue = (f.name.hashCode() and 0xffff) % 360)
                            Txt(f.name, ST.TitleMd, modifier = Modifier.weight(1f))
                            MIcon("send", 18.dp, SC.Primary)
                        }
                    }
                }
            }
        } else {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OptionItem(if (liked) "heart_minus" else "favorite", if (liked) "Remove from liked songs" else "Add to liked songs", onLike)
                OptionItem("playlist_add", "Add to playlist", onAddPlaylist)
                OptionItem("queue_play_next", "Play next", onPlayNext)
                OptionItem("add_to_queue", "Add to queue", onQueue)
                if (canRequestSong) {
                    OptionItem(if (requested) "check_circle" else "download_for_offline", if (requested) "Requested" else "Request song", onRequestSong)
                }
                OptionItem("radio", "Play similar songs", onRadio)
                if (inPlayer) {
                    OptionItem("bedtime", if (sleepLabel != null) "Sleep timer · $sleepLabel" else "Sleep timer", onSleep)
                    OptionItem("equalizer", "Equalizer & sound", onEqualizer)
                }
                OptionItem("person", "Go to artist", onArtist)
                OptionItem("album", "Go to album", onAlbum)
                if (onShareToFriend != null) {
                    OptionItem("send", "Share to friend", {
                        pickingFriend = true
                        if (friends.isEmpty() && loadFriends != null) {
                            loadingFriends = true
                            scope.launch {
                                friends = loadFriends()
                                loadingFriends = false
                            }
                        }
                    })
                }
                OptionItem("share", "Share", onShare)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(onDownload, 0.98f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        MIcon(if (downloaded) "download_done" else "download", 24.dp, if (downloaded) SC.Primary else SC.OnSurfaceVariant)
                        Txt(if (downloaded && !song.demo) "Remove from this device" else "Save for offline", ST.BodyLg)
                    }
                    if (saving != null) Txt("${(saving * 100).toInt()}%", ST.LabelMd, SC.Primary) else if (downloaded) Txt("Saved", ST.LabelMd, SC.Primary)
                }
                OptionItem("info", "Song info", onInfo)
            }
        }
    }
}

@Composable
private fun OptionItem(icon: String, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(onClick, 0.98f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        MIcon(icon, 24.dp, SC.OnSurfaceVariant)
        Txt(label, ST.BodyLg)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(song: Song, vm: AppVm, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Graphite, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        val selected = remember { mutableStateListOf<String>() }
        AddToPlaylistContent(
            vm.playlists.filter { it.isOwner || vm.live.not() }, selected, onBack = onDismiss,
            onNew = { onDismiss(); vm.createPlaylistOpen = true },
            onToggle = { id -> if (id in selected) selected.remove(id) else selected.add(id) },
            onDone = {
                vm.playlists.filter { it.id in selected }.forEach { vm.addToPlaylist(it, song) }
                onDismiss()
            },
        )
    }
}

@Composable
fun AddToPlaylistContent(playlists: List<Playlist>, selected: List<String>, onBack: () -> Unit, onNew: () -> Unit, onToggle: (String) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(Modifier.fillMaxWidth().layoutBleedSheet(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BackBtn(onBack)
            Txt("Add to playlist", ST.TitleLg)
            IconBtn("add", "New playlist", onNew, tint = SC.Primary)
        }
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            playlists.forEachIndexed { i, pl ->
                if (i > 0) Divider()
                val on = pl.id in selected
                MediaRow(pl.title, songCountText(pl.songCount), onClick = { onToggle(pl.id) }, cover = { PlaylistCover(pl, Modifier.size(48.dp), SS.Md) }) {
                    MIcon(if (on) "check_circle" else "radio_button_unchecked", 24.dp, if (on) SC.Primary else SC.OnSurfaceVariant, filled = on)
                }
            }
            if (playlists.isEmpty()) Txt("You have no playlists yet. Tap + to create one.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(vertical = 16.dp), maxLines = 3)
        }
        Pill("Done", onDone, Modifier.fillMaxWidth())
    }
}

private fun Modifier.layoutBleedSheet(): Modifier = this.then(
    Modifier.layout { m, c ->
        val w = c.maxWidth + 24.dp.roundToPx()
        val p = m.measure(c.copy(minWidth = w, maxWidth = w))
        layout(c.maxWidth, p.height) { p.place(-12.dp.roundToPx(), 0) }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePlaylistSheet(vm: AppVm, thenAdd: Song?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        var name by remember { mutableStateOf("") }
        CreatePlaylistContent(name, { name = it }, onClose = onDismiss, onCreate = { vm.createPlaylist(name, thenAdd); onDismiss() })
    }
}

@Composable
fun CreatePlaylistContent(name: String, onName: (String) -> Unit, onClose: () -> Unit, onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt("New playlist", ST.HeadlineMd)
            IconBtn("close", "Close", onClose, Modifier.offset(x = 12.dp), tint = SC.OnSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.size(144.dp).clip(SS.Expressive).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Expressive),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                MIcon("grid_view", 30.dp, SC.OnSurfaceVariant)
                Txt("Cover builds itself", ST.LabelMd, SC.OnSurfaceVariant)
                Txt("from the first songs", ST.LabelSm, SC.OnSurfaceVariant)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt("Playlist name", ST.LabelMd, SC.OnSurfaceVariant)
            Box(Modifier.fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (name.isEmpty()) Txt("Give your playlist a name", ST.BodyLg, SC.OnSurfaceVariant)
                BasicTextField(name, onName, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Cancel", onClose, Modifier.weight(1f), kind = 1)
            Pill("Create", onCreate, Modifier.weight(1f), kind = 0)
        }
    }
}


@Preview(showBackground = true, backgroundColor = 0xFF1C1C20, widthDp = 412)
@Composable
internal fun OptionsPreview() = SoundlyTheme { SongOptionsContent(Demo.velvet, true, onAddPlaylist = {}, onQueue = {}, onArtist = {}, onAlbum = {}, onShare = {}, onDownload = {}, onInfo = {}) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 700)
@Composable
internal fun AddPreview() = SoundlyTheme { AddToPlaylistContent(Demo.playlists.take(3), listOf("demo-pl-1"), {}, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF1C1C20, widthDp = 412)
@Composable
internal fun CreatePreview() = SoundlyTheme { CreatePlaylistContent("Midnight Transit", {}, {}, {}) }


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongInfoSheet(song: Song, vm: AppVm, onDismiss: () -> Unit) {
    var detail by remember(song.id) { mutableStateOf(song) }
    var extra by remember(song.id) { mutableStateOf<com.zemx.soundly.data.SongStats?>(null) }
    val saved by vm.offline.songs.collectAsState()
    LaunchedEffect(song.id) {
        if (!song.demo && vm.live) {
            vm.songDetail(song.id)?.let { detail = it.copy(hue = song.hue) }
            if (vm.user.isAdmin) extra = vm.songStats(song)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(detail, Modifier.size(72.dp), SS.Md)
                Column { Txt(detail.title, ST.HeadlineMd, maxLines = 2); Txt(detail.artist, ST.BodyLg, SC.OnSurfaceVariant) }
            }
            Divider()
            val rows = buildList {
                add("Title" to detail.title); add("Artist" to detail.artist)
                add("Album" to detail.album.ifBlank { "Single or unknown" })
                add("Duration" to if (detail.durationSec > 0) formatTime(detail.durationSec) else "Unknown")
                if (!detail.demo) add("Format" to if (detail.aac) "AAC (.m4a)" else "MP3")
                extra?.let { add("Plays" to it.plays.toString()); add("Liked by" to "${it.likes} people"); add("File size" to formatBytes(it.sizeBytes)); add("Added" to it.addedAt.take(10) + if (it.addedBy.isNotBlank()) " by ${it.addedBy}" else "") }
                saved.firstOrNull { it.id == song.id }?.let { add("On this device" to "Saved · ${formatBytes(vm.offline.sizeOf(song.id))}") }
                detail.youtubeId?.let { add("YouTube" to it) }
                if (detail.demo) add("Source" to "Demo song")
            }
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt(k, ST.LabelMd, SC.OnSurfaceVariant)
                    Txt(v, ST.BodyMd, modifier = Modifier.weight(1f).padding(start = 24.dp), maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

/** Paste a YouTube playlist link, pick the songs, and Soundly builds a playlist (what is missing is requested). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSheet(vm: AppVm, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    var link by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<com.zemx.soundly.data.PlaylistPreview?>(null) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt("Import a YouTube playlist", ST.HeadlineMd)
            Txt("Songs already in Soundly join it right away. The rest are requested like any other song.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
            Box(Modifier.fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (link.isEmpty()) Txt("Paste the playlist link", ST.BodyLg, SC.OnSurfaceVariant)
                BasicTextField(link, { link = it; err = null }, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
            }
            err?.let { Txt(it, ST.LabelMd, SC.Error, maxLines = 3) }
            val pv = preview
            if (pv == null) Pill(if (busy) "Looking…" else "Find songs", {
                val id = Regex("[?&]list=([\\w-]{10,64})").find(link)?.groupValues?.get(1)
                if (id == null) { err = "That does not look like a YouTube playlist link"; return@Pill }
                busy = true
                scope.launch {
                    when (val r = vm.previewPlaylist(id)) { null -> err = "Could not read that playlist"; else -> { preview = r; picked = r.items.map { it.youtubeId }.toSet() } }
                    busy = false
                }
            }, Modifier.fillMaxWidth())
            else {
                Txt("${pv.title} · ${pv.items.size} songs", ST.TitleLg, maxLines = 2)
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    pv.items.forEach { it0 ->
                        val on = it0.youtubeId in picked
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap({ picked = if (on) picked - it0.youtubeId else picked + it0.youtubeId }, 0.99f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            MIcon(if (on) "check_circle" else "radio_button_unchecked", 22.dp, if (on) SC.Primary else SC.OnSurfaceVariant, filled = on)
                            Column(Modifier.weight(1f)) { Txt(it0.title, ST.TitleMd); Txt(it0.channel + if (it0.songId != null) " · In library" else "", ST.LabelMd, SC.OnSurfaceVariant) }
                        }
                    }
                }
                Pill(if (busy) "Importing…" else "Import ${picked.size} songs", {
                    if (picked.isEmpty() || busy) return@Pill
                    busy = true
                    scope.launch {
                        val id = vm.importPlaylist(pv.listId, picked.toList(), pv.title)
                        busy = false
                        if (id == null) err = "Import failed" else { vm.say("Playlist imported", "Open"); onOpen(id) }
                    }
                }, Modifier.fillMaxWidth())
            }
        }
    }
}
