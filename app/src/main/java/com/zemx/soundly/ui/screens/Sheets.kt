package com.zemx.soundly.ui.screens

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
fun SongOptionsSheet(song: Song, vm: AppVm, onDismiss: () -> Unit, onArtist: (String) -> Unit, onAlbum: (String, String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f),
        dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        SongOptionsContent(
            song, downloaded = song.demo,
            onAddPlaylist = { onDismiss(); vm.playlistPickerSong = song },
            onQueue = { vm.player.enqueue(song); vm.toast = "Added to queue"; onDismiss() },
            onArtist = { onDismiss(); onArtist(song.artist) },
            onAlbum = { onDismiss(); onAlbum(song.album, song.artist) },
            onShare = {
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${song.title} · ${song.artist} on Soundly")
                ctx.startActivity(android.content.Intent.createChooser(i, "Share")); onDismiss()
            },
            onDownload = { vm.toast = "Offline downloads are not available yet"; onDismiss() },
            onInfo = { vm.toast = "${song.title} · ${song.artist}${if (song.album.isNotBlank()) " · ${song.album}" else ""} · ${formatTime(song.durationSec)}"; onDismiss() },
        )
    }
}

@Composable
fun SongOptionsContent(
    song: Song, downloaded: Boolean,
    onAddPlaylist: () -> Unit, onQueue: () -> Unit, onArtist: () -> Unit, onAlbum: () -> Unit, onShare: () -> Unit, onDownload: () -> Unit, onInfo: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(song, Modifier.size(56.dp), SS.Md)
            Column(Modifier.weight(1f)) {
                Txt(song.title, ST.TitleLg)
                Txt(listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "), ST.BodyMd, SC.OnSurfaceVariant)
            }
        }
        Divider()
        Column {
            OptionItem("playlist_add", "Add to playlist", onAddPlaylist)
            OptionItem("add_to_queue", "Add to queue", onQueue)
            OptionItem("person", "Go to artist", onArtist)
            OptionItem("album", "Go to album", onAlbum)
            OptionItem("share", "Share", onShare)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(onDownload, 0.98f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    MIcon(if (downloaded) "download_done" else "download", 24.dp, if (downloaded) SC.Primary else SC.OnSurfaceVariant)
                    Txt("Download", ST.BodyLg)
                }
                if (downloaded) Txt("Downloaded", ST.LabelMd, SC.Primary)
            }
            OptionItem("info", "Song info", onInfo)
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
        CreatePlaylistContent(name, { name = it }, onClose = onDismiss, onCover = { vm.toast = "A playlist cover comes from its first songs" }, onCreate = { vm.createPlaylist(name, thenAdd); onDismiss() })
    }
}

@Composable
fun CreatePlaylistContent(name: String, onName: (String) -> Unit, onClose: () -> Unit, onCover: () -> Unit, onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt("New playlist", ST.HeadlineMd)
            IconBtn("close", "Close", onClose, Modifier.offset(x = 12.dp), tint = SC.OnSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.size(144.dp).clip(SS.Expressive).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Expressive).tap(onCover, 0.95f, desc = "Choose playlist cover"),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                MIcon("add_photo_alternate", 30.dp, SC.OnSurfaceVariant)
                Txt("Add cover", ST.LabelMd, SC.OnSurfaceVariant)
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
internal fun OptionsPreview() = SoundlyTheme { SongOptionsContent(Demo.velvet, true, {}, {}, {}, {}, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 700)
@Composable
internal fun AddPreview() = SoundlyTheme { AddToPlaylistContent(Demo.playlists.take(3), listOf("demo-pl-1"), {}, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF1C1C20, widthDp = 412)
@Composable
internal fun CreatePreview() = SoundlyTheme { CreatePlaylistContent("Midnight Transit", {}, {}, {}, {}) }
