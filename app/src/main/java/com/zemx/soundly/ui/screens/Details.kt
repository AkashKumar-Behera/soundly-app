package com.zemx.soundly.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
private fun DetailFrame(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize().background(SC.Graphite), contentPadding = PaddingValues(bottom = 32.dp), content = content)
}

@Composable
private fun TopBarBack(onBack: () -> Unit, onMore: (() -> Unit)?) {
    TopRow(Modifier.statusBarsPadding().padding(top = 16.dp), start = { BackBtn(onBack) }, end = { if (onMore != null) IconBtn("more_vert", "More options", onMore) else Box(Modifier.size(48.dp)) })
}

// ---------- Artist ----------
@Composable
fun ArtistScreen(vm: AppVm, name: String, onBack: () -> Unit, onAlbum: (String, String) -> Unit, onMenu: (Song) -> Unit) {
    val songs by produceState<List<Song>?>(null, name) { value = vm.artistSongs(name) }
    val info = vm.artists.firstOrNull { it.name.equals(name, true) }
    var following by remember { mutableStateOf(true) }
    ArtistContent(
        name, info?.imageUrl, songs, following, vm.live, onBack, { following = !following },
        onPlay = { i -> songs?.let { vm.player.play(it, i, name) } }, onMenu = onMenu, onAlbum = onAlbum,
    )
}

@Composable
fun ArtistContent(name: String, imageUrl: String?, songs: List<Song>?, following: Boolean, live: Boolean, onBack: () -> Unit, onFollow: () -> Unit, onPlay: (Int) -> Unit, onMenu: (Song) -> Unit, onAlbum: (String, String) -> Unit) {
    val list = songs.orEmpty()
    val albums = list.filter { it.album.isNotBlank() }.distinctBy { it.album }
    DetailFrame {
        item { TopBarBack(onBack, {}) }
        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name, imageUrl, Modifier.size(96.dp), hue = (name.hashCode() and 0xffff) % 360)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(name, ST.DisplayLgMobile, maxLines = 2)
                        Txt(if (live) songCountText(list.size) + " in Soundly" else "1,420,800 monthly listeners", ST.LabelMd, SC.OnSurfaceVariant)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Pill(if (following) "Following" else "Follow", onFollow, kind = 2, hPad = 16.dp)
                    SplitPlay({ if (list.isNotEmpty()) onPlay(0) })
                }
            }
        }
        if (songs == null) item { Box(Modifier.padding(24.dp)) { LoadingCard("Loading songs", "Fetching $name's tracks") } }
        else {
            item { Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp)) { SectionTitle("Popular") } }
            itemsIndexed(list.take(10)) { i, s ->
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
                                        Column {
                                            Txt(a.album, ST.TitleMd)
                                            Txt("Album", ST.LabelMd, SC.OnSurfaceVariant)
                                        }
                                    }
                                }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Album ----------
@Composable
fun AlbumScreen(vm: AppVm, album: String, artist: String, onBack: () -> Unit, onMenu: (Song) -> Unit) {
    val songs by produceState<List<Song>?>(null, album, artist) { value = vm.albumSongs(album, artist) }
    val playing = vm.player.ui.collectAsStateCompat().song?.id
    AlbumContent(
        album.ifBlank { "Songs" }, artist, songs, playing, onBack, onMenu,
        onPlay = { i -> songs?.let { vm.player.play(it, i, album.ifBlank { artist }) } },
        onLike = { vm.toast = "Saved to your library" }, onDownload = { vm.toast = "Offline downloads are not available yet" },
    )
}

@Composable
fun AlbumContent(album: String, artist: String, songs: List<Song>?, playingId: String?, onBack: () -> Unit, onMenu: (Song) -> Unit, onPlay: (Int) -> Unit, onLike: () -> Unit, onDownload: () -> Unit) {
    val list = songs.orEmpty()
    DetailFrame {
        item { TopBarBack(onBack, {}) }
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
                    IconBtn("favorite", "Save album", onLike, bg = SC.Surface, tint = SC.Primary, iconSize = 20.dp, filled = true)
                    IconBtn("download", "Download album", onDownload, bg = SC.Surface, iconSize = 20.dp)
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
fun PlaylistScreen(vm: AppVm, id: String, onBack: () -> Unit, onMenu: (Song) -> Unit) {
    val pl = (vm.playlists + vm.homePlaylists).firstOrNull { it.id == id } ?: Demo.playlists.first()
    val songs by produceState<List<Song>?>(null, id, vm.live) { value = vm.loadPlaylist(pl) }
    val playing = vm.player.ui.collectAsStateCompat().song?.id
    var shuffle by remember { mutableStateOf(true) }
    PlaylistContent(
        pl, songs, playing, shuffle, onBack, { shuffle = !shuffle }, onMenu,
        onPlay = { i -> songs?.let { l -> vm.player.setShuffle(shuffle); vm.player.play(l, i, pl.title) } },
        onAddSongs = { vm.toast = "Open a song's menu and choose Add to playlist" },
        owner = pl.owner.ifBlank { vm.user.name },
    )
}

@Composable
fun PlaylistContent(pl: Playlist, songs: List<Song>?, playingId: String?, shuffle: Boolean, onBack: () -> Unit, onShuffle: () -> Unit, onMenu: (Song) -> Unit, onPlay: (Int) -> Unit, onAddSongs: () -> Unit, owner: String) {
    val list = songs.orEmpty()
    DetailFrame {
        item { TopBarBack(onBack, {}) }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PlaylistCover(pl, Modifier.size(224.dp), SS.Expressive)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(pl.title, ST.HeadlineLg, align = TextAlign.Center, maxLines = 2)
                    Txt("By $owner · ${songCountText(if (songs == null) pl.songCount else list.size)}${if (list.isNotEmpty()) " · " + totalDuration(list) else ""}", ST.BodyMd, SC.OnSurfaceVariant, align = TextAlign.Center)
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
        itemsIndexed(list) { i, s ->
            Column(Modifier.padding(horizontal = 24.dp).padding(top = if (i == 0) 24.dp else 0.dp)) {
                if (i > 0) Divider()
                SongRow(s, { onPlay(i) }, active = s.id == playingId) { MoreBtn("Track options") { onMenu(s) } }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun ArtistPreview() = SoundlyTheme { ArtistContent("Kiasmos", null, listOf(Demo.afterglow, Demo.looped, Demo.blurred), true, false, {}, {}, {}, {}, { _, _ -> }) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun AlbumPreview() = SoundlyTheme { AlbumContent("Blurred Lights LP", "Kiasmos", listOf(Demo.afterglow, Demo.harbour, Demo.staticDawn), null, {}, {}, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun PlaylistPreview() = SoundlyTheme { PlaylistContent(Demo.playlists.first(), listOf(Demo.afterglow, Demo.velvet, Demo.nocturne), null, true, {}, {}, {}, {}, {}, "Akash") }
