package com.zemx.soundly.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.Playlist
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.YtResult
import com.zemx.soundly.nav.Routes
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme

private fun numberOf(i: Int, pad: Boolean) = if (pad) (i + 1).toString().padStart(2, '0') else (i + 1).toString()

private fun totalDuration(songs: List<Song>): String {
    val m = songs.sumOf { it.durationSec } / 60
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

@Composable
private fun DetailFrame(content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize().background(SC.Graphite), contentPadding = PaddingValues(bottom = 180.dp), content = content)
}

@Composable
private fun TopBarBack(onBack: () -> Unit, menu: List<MenuEntry>?) {
    TopRow(Modifier.statusBarsPadding().padding(top = 16.dp), start = { BackBtn(onBack) }, end = { if (!menu.isNullOrEmpty()) MoreMenu("More options", menu, tint = SC.OnSurface) else Box(Modifier.size(48.dp)) })
}

// ---------- Artist ----------
@Composable
fun ArtistScreen(vm: AppVm, name: String, go: (String) -> Unit, onBack: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val songs by produceState<List<Song>?>(null, name) { value = vm.artistSongs(name) }
    val info = vm.artists.firstOrNull { it.name.equals(name, true) }
    val canAsk = vm.live && vm.user.role != "listener" && info?.browseId != null
    val yt by produceState<List<YtResult>>(emptyList(), info?.browseId) { value = if (canAsk) vm.artistYoutube(info?.browseId!!) else emptyList() }
    ArtistContent(
        name, info?.imageUrl, songs, vm.live, canAsk, yt.filter { it.songId == null && it.requestStatus == null }.take(12), onBack,
        onPlay = { i -> songs?.let { vm.player.play(it, i, name) } }, onMenu = { vm.optionsSong = it },
        onAlbum = { a, ar -> go(Routes.album(a, ar)) },
        onRequestAll = { vm.requestArtist(info?.browseId ?: "", name, info?.imageUrl) },
        onPlayYt = { vm.player.play(listOf(com.zemx.soundly.player.YtEngine.song(it)), 0, name) },
        onShuffle = { songs?.let { vm.player.setShuffle(true); vm.player.play(it.shuffled(), 0, name) } },
        onShare = {
            val url = "${vm.api.base}/s/artist/${android.net.Uri.encode(name)}"
            val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "$name on Soundly\n$url")
            ctx.startActivity(android.content.Intent.createChooser(i, "Share artist"))
        },
    )
}

@Composable
fun ArtistContent(
    name: String, imageUrl: String?, songs: List<Song>?, live: Boolean, canRequest: Boolean, ytMore: List<YtResult>, onBack: () -> Unit,
    onPlay: (Int) -> Unit, onMenu: (Song) -> Unit, onAlbum: (String, String) -> Unit, onRequestAll: () -> Unit = {}, onPlayYt: (YtResult) -> Unit = {}, onShuffle: () -> Unit = {}, onShare: () -> Unit = {},
) {
    val list = songs.orEmpty()
    val albums = list.filter { it.album.isNotBlank() }.distinctBy { it.album }
    DetailFrame {
        item { TopBarBack(onBack, listOf(MenuEntry("Share artist", "share", onShare))) }
        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name, imageUrl, Modifier.size(96.dp), hue = (name.hashCode() and 0xffff) % 360)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(name, ST.DisplayLgMobile, maxLines = 2)
                        Txt(songCountText(list.size) + " in Soundly", ST.LabelMd, SC.OnSurfaceVariant)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Pill("Shuffle", onShuffle, kind = 2, hPad = 16.dp, icon = "shuffle")
                    SplitPlay({ if (list.isNotEmpty()) onPlay(0) })
                }
            }
        }
        if (songs == null) item { Box(Modifier.padding(24.dp)) { LoadingCard("Loading songs", "Fetching $name's tracks") } }
        else {
            item { Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp)) { SectionTitle("Popular") } }
            if (list.isEmpty()) item { Txt("No songs by $name in the library yet.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(24.dp), maxLines = 2) }
            itemsIndexed(list.take(10), key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, s ->
                Column(Modifier.padding(horizontal = 24.dp)) {
                    if (i > 0) Divider()
                    SongRow(
                        s, { onPlay(i) }, subtitle = s.plays.ifBlank { com.zemx.soundly.data.formatTime(s.durationSec) },
                        lead = { Txt((i + 1).toString(), ST.MonoSm, if (i == 0) SC.Primary else SC.OnSurfaceVariant, Modifier.width(16.dp)) },
                    ) { MoreBtn("Song options") { onMenu(s) } }
                }
            }
            if (albums.isNotEmpty()) {
                item { Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp)) { SectionTitle("Discography") } }
                item {
                    Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        albums.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                pair.forEach { a ->
                                    Column(Modifier.weight(1f).tap({ onAlbum(a.album, a.artist) }, 0.95f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Cover(a, Modifier.fillMaxWidth().aspectRatio(1f), SS.Lg)
                                        Column { Txt(a.album, ST.TitleMd); Txt("Album", ST.LabelMd, SC.OnSurfaceVariant) }
                                    }
                                }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (canRequest) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 32.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("On YouTube")
                        Pill("Request all", onRequestAll, kind = 2, hPad = 16.dp, height = 40.dp, textStyle = ST.LabelMd)
                    }
                }
                items2(ytMore) { r ->
                    Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().heightIn2(64).tap({ onPlayYt(r) }, 0.99f, desc = "Play ${r.title}").padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (r.thumbnail.isNotBlank()) coil.compose.AsyncImage(r.thumbnail, r.title, Modifier.size(48.dp).clip(SS.Md), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            Column(Modifier.weight(1f)) { Txt(r.title, ST.TitleMd); Txt(com.zemx.soundly.data.formatTime(r.durationSec), ST.LabelMd, SC.OnSurfaceVariant) }
                        }
                        MoreBtn("More options for ${r.title}") { onMenu(com.zemx.soundly.player.YtEngine.song(r)) }
                    }
                }
            }
        }
    }
}

private fun Modifier.heightIn2(min: Int) = this.then(Modifier.height(min.dp))
private fun <T> LazyListScope.items2(list: List<T>, content: @Composable (T) -> Unit) = items(list.size) { content(list[it]) }

// ---------- Album ----------
@Composable
fun AlbumScreen(vm: AppVm, album: String, artist: String, go: (String) -> Unit, onBack: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val songs by produceState<List<Song>?>(null, album, artist) { value = vm.albumSongs(album, artist) }
    val playing = vm.player.ui.collectAsStateCompat().song?.id
    var shuffle by remember { mutableStateOf(false) }
    AlbumContent(
        album.ifBlank { "Songs" }, artist, songs, playing, shuffle, onBack, { vm.optionsSong = it },
        onPlay = { i -> songs?.let { vm.player.setShuffle(shuffle); vm.player.play(it, i, album.ifBlank { artist }) } },
        onShuffle = { shuffle = !shuffle },
        onDownload = { songs?.let(vm::saveAllOffline) },
        onArtist = { go(Routes.artist(artist)) },
        onShare = {
            val slug = if (artist.isNotBlank()) "$album::$artist" else album
            val url = "${vm.api.base}/s/album/${android.net.Uri.encode(slug)}"
            val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "$album · $artist on Soundly\n$url")
            ctx.startActivity(android.content.Intent.createChooser(i, "Share album"))
        },
    )
}

@Composable
fun AlbumContent(album: String, artist: String, songs: List<Song>?, playingId: String?, shuffle: Boolean, onBack: () -> Unit, onMenu: (Song) -> Unit, onPlay: (Int) -> Unit, onShuffle: () -> Unit, onDownload: () -> Unit, onArtist: () -> Unit, onShare: () -> Unit = {}) {
    val list = songs.orEmpty()
    DetailFrame {
        item { TopBarBack(onBack, listOf(MenuEntry("Share album", "share", onShare), MenuEntry("Go to artist", "person", onArtist), MenuEntry("Save all offline", "download", onDownload))) }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Cover(list.firstOrNull(), Modifier.size(224.dp), SS.Expressive)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(album, ST.HeadlineLg, align = TextAlign.Center, maxLines = 2)
                    Txt("$artist · Album${if (list.isNotEmpty()) " · ${songCountText(list.size)}" else ""}", ST.BodyMd, SC.OnSurfaceVariant, align = TextAlign.Center)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconBtn("shuffle", "Shuffle", onShuffle, bg = SC.Surface, tint = if (shuffle) SC.Primary else SC.OnSurface, iconSize = 20.dp)
                    IconBtn("download", "Save album offline", onDownload, bg = SC.Surface, iconSize = 20.dp)
                }
                SplitPlay({ if (list.isNotEmpty()) onPlay(0) })
            }
        }
        if (songs == null) item { Box(Modifier.padding(24.dp)) { LoadingCard("Loading album", "Fetching tracks") } }
        itemsIndexed(list) { i, s ->
            Column(Modifier.padding(horizontal = 24.dp).padding(top = if (i == 0) 24.dp else 0.dp)) {
                if (i > 0) Divider()
                val active = s.id == playingId || (playingId == null && i == 0)
                MediaRow(
                    s.title, s.artist, onClick = { onPlay(i) }, minHeight = 60.dp, titleColor = if (active) SC.Primary else SC.OnSurface, hasCover = false,
                    lead = { Txt(numberOf(i, true), ST.MonoSm, if (active) SC.Primary else SC.OnSurfaceVariant, Modifier.width(20.dp)) },
                ) { MoreBtn("Track options") { onMenu(s) } }
            }
        }
    }
}

// ---------- Playlist ----------
@Composable
fun PlaylistScreen(vm: AppVm, id: String, go: (String) -> Unit, onBack: () -> Unit) {
    val pl by produceState<Playlist?>(vm.playlists.firstOrNull { it.id == id } ?: if (id == "liked") Playlist("liked", "Liked Songs", vm.likes.size, hue = 340, owner = vm.user.name) else null, id, vm.playlists) {
        value = if (id == "liked") Playlist("liked", "Liked Songs", vm.likes.size, hue = 340, owner = vm.user.name) else vm.playlistById(id) ?: value
    }
    val p = pl ?: Playlist(id, "Playlist", 0, demo = !vm.live)
    val songs = remember(id) { mutableStateListOf<Song>() }
    var loaded by remember(id) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(id, vm.live, vm.likes.size) {
        val l = vm.loadPlaylist(p)
        songs.clear(); songs.addAll(l); loaded = true
    }
    val playing = vm.player.ui.collectAsStateCompat().song?.id
    var shuffle by remember { mutableStateOf(false) }
    var reorder by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val mine = (p.isOwner || vm.user.isAdmin) && id != "liked"
    val menu = buildList {
        add(MenuEntry("Share playlist", "share", {
            val url = "${vm.api.base}/s/playlist/${android.net.Uri.encode(p.id)}"
            val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${p.title} on Soundly\n$url")
            ctx.startActivity(android.content.Intent.createChooser(i, "Share playlist"))
        }))
        add(MenuEntry("Save all offline", "download", { vm.saveAllOffline(songs.toList()) }))
        add(MenuEntry("Add songs", "add", { go(Routes.Search) }))
        if (mine) {
            add(MenuEntry("Rename", "edit", { renaming = true }))
            add(MenuEntry(if (reorder) "Done reordering" else "Reorder songs", "swap_vert", { reorder = !reorder }, reorder))
            add(MenuEntry(if (p.isPublic) "Make private" else "Make public", if (p.isPublic) "lock" else "public", { vm.setPlaylistPublic(p, !p.isPublic) }))
            add(MenuEntry("Delete playlist", "delete", { deleting = true }))
        }
    }
    PlaylistContent(
        p, if (loaded) songs.toList() else null, playing, shuffle, onBack, { shuffle = !shuffle }, { vm.optionsSong = it }, menu = menu,
        onPlay = { i -> vm.player.setShuffle(shuffle); vm.player.play(songs.toList(), i, p.title) },
        onAddSongs = { go(Routes.Search) },
        owner = p.owner.ifBlank { vm.user.name },
        reorder = reorder, onMove = { i, d ->
            val j = i + d
            if (j in songs.indices) { val s = songs.removeAt(i); songs.add(j, s); vm.saveOrder(p, songs.map { it.id }) }
        },
        onRemove = { s -> songs.remove(s); vm.removeFromPlaylist(p, s) },
        canEdit = mine,
    )
    if (renaming) RenameDialog(p.title, { renaming = false }) { vm.renamePlaylist(p, it); renaming = false }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false }, containerColor = SC.SurfaceHigh, shape = SS.Xl,
        title = { Txt("Delete ${p.title}?", ST.HeadlineMd, maxLines = 2) }, text = { Txt("The songs stay in your library. Only the playlist is removed.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3) },
        confirmButton = { Txt("Delete", ST.LabelLg, SC.Error, Modifier.tap({ deleting = false; vm.deletePlaylist(p) { onBack() } }, 0.95f).padding(12.dp)) },
        dismissButton = { Txt("Cancel", ST.LabelLg, SC.OnSurface, Modifier.tap({ deleting = false }, 0.95f).padding(12.dp)) },
    )
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = SC.SurfaceHigh, shape = SS.Xl,
        title = { Txt("Rename playlist", ST.HeadlineMd) },
        text = {
            Box(Modifier.fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.Surface).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                androidx.compose.foundation.text.BasicTextField(text, { text = it }, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = androidx.compose.ui.graphics.SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Txt("Save", ST.LabelLg, SC.Primary, Modifier.tap({ onSave(text) }, 0.95f).padding(12.dp)) },
        dismissButton = { Txt("Cancel", ST.LabelLg, SC.OnSurface, Modifier.tap(onDismiss, 0.95f).padding(12.dp)) },
    )
}

@Composable
fun PlaylistContent(
    pl: Playlist, songs: List<Song>?, playingId: String?, shuffle: Boolean, onBack: () -> Unit, onShuffle: () -> Unit, onMenu: (Song) -> Unit, onPlay: (Int) -> Unit, onAddSongs: () -> Unit, owner: String,
    menu: List<MenuEntry> = emptyList(), reorder: Boolean = false, onMove: (Int, Int) -> Unit = { _, _ -> }, onRemove: (Song) -> Unit = {}, canEdit: Boolean = false,
) {
    val list = songs.orEmpty()
    if (isLandscape()) {
        Column(Modifier.fillMaxSize().background(SC.Graphite)) {
            TopBarBack(onBack, menu)
            Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(0.38f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlaylistCover(pl, Modifier.size(180.dp), SS.Expressive)
                    Txt(pl.title, ST.HeadlineMd, align = TextAlign.Center, maxLines = 2)
                    Txt("By $owner · ${songCountText(if (songs == null) pl.songCount else list.size)}", ST.LabelMd, SC.OnSurfaceVariant, align = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pill("Shuffle", onShuffle, kind = if (shuffle) 0 else 2, icon = "shuffle", hPad = 14.dp)
                        SplitPlay({ if (list.isNotEmpty()) onPlay(0) })
                    }
                }
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(0.62f).fillMaxSize(), contentPadding = PaddingValues(bottom = 180.dp)) {
                    if (songs == null) item { LoadingCard("Loading playlist", pl.title) }
                    else if (list.isEmpty()) item { EmptyBlock("queue_music", "No songs yet", "Add songs to build this playlist.", "Add songs", onAddSongs) }
                    itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
                        Column {
                            if (i > 0) Divider()
                            SongRow(s, { onPlay(i) }, active = s.id == playingId) { MoreBtn("Song options") { onMenu(s) } }
                        }
                    }
                }
            }
        }
        return
    }
    DetailFrame {
        item { TopBarBack(onBack, menu) }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PlaylistCover(pl, Modifier.size(224.dp), SS.Expressive)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(pl.title, ST.HeadlineLg, align = TextAlign.Center, maxLines = 2)
                    Txt("By $owner · ${songCountText(if (songs == null) pl.songCount else list.size)}${if (list.isNotEmpty()) " · " + totalDuration(list) else ""}", ST.BodyMd, SC.OnSurfaceVariant, align = TextAlign.Center)
                    if (pl.description.isNotBlank()) Txt(pl.description, ST.BodyMd, SC.OnSurfaceVariant, align = TextAlign.Center, maxLines = 2)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.height(48.dp).clip(SS.Full).background(SC.Surface).tap(onShuffle, 0.95f, desc = "Shuffle").padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    MIcon("shuffle", 20.dp, if (shuffle) SC.Primary else SC.OnSurfaceVariant)
                    Txt("Shuffle", ST.LabelLg, if (shuffle) SC.Primary else SC.OnSurfaceVariant)
                }
                SplitPlay({ if (list.isNotEmpty()) onPlay(0) })
            }
        }
        if (songs == null) item { Box(Modifier.padding(24.dp)) { LoadingCard("Loading playlist", "Fetching songs") } }
        else if (list.isEmpty()) item { Box(Modifier.padding(24.dp)) { EmptyBlock("queue_music", "This playlist is empty", "Search for tracks or import from YouTube to get started.", "Add songs", onAddSongs, primary = false) } }
        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
            Column(Modifier.padding(horizontal = 24.dp).padding(top = if (i == 0) 24.dp else 0.dp).animateItem()) {
                if (i > 0) Divider()
                SongRow(s, { onPlay(i) }, active = s.id == playingId) {
                    if (reorder) Row {
                        IconBtn("keyboard_arrow_up", "Move up", { onMove(i, -1) }, box = 40.dp, tint = SC.OnSurfaceVariant)
                        IconBtn("keyboard_arrow_down", "Move down", { onMove(i, 1) }, box = 40.dp, tint = SC.OnSurfaceVariant)
                    } else Row {
                        if (canEdit) IconBtn("remove_circle_outline", "Remove from playlist", { onRemove(s) }, box = 40.dp, tint = SC.OnSurfaceVariant, iconSize = 20.dp)
                        MoreBtn("Track options") { onMenu(s) }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun ArtistPreview() = SoundlyTheme { ArtistContent("Kiasmos", null, listOf(Demo.afterglow, Demo.looped, Demo.blurred), false, false, emptyList(), {}, {}, {}, { _, _ -> }) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun AlbumPreview() = SoundlyTheme { AlbumContent("Blurred Lights LP", "Kiasmos", listOf(Demo.afterglow, Demo.harbour, Demo.staticDawn), null, false, {}, {}, {}, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun PlaylistPreview() = SoundlyTheme { PlaylistContent(Demo.playlists.first(), listOf(Demo.afterglow, Demo.velvet, Demo.nocturne), null, true, {}, {}, {}, {}, {}, "Akash") }
