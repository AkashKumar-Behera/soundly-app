package com.zemx.soundly.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.Song
import com.zemx.soundly.ui.components.Avatar
import com.zemx.soundly.ui.components.Cover
import com.zemx.soundly.ui.components.HueBox
import com.zemx.soundly.ui.components.LargeHeader
import com.zemx.soundly.ui.components.PlaylistCover
import com.zemx.soundly.ui.components.SectionTitle
import com.zemx.soundly.ui.components.ShelfCard
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.songCountText
import com.zemx.soundly.ui.components.tap
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme
import java.util.Calendar

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when { h < 5 -> "Good evening"; h < 12 -> "Good morning"; h < 18 -> "Good afternoon"; else -> "Good evening" }
}

@Composable
fun HomeScreen(vm: AppVm, onProfile: () -> Unit, onPlaylist: (String) -> Unit, onSeeAllPlaylists: () -> Unit, onSeeAllRecent: () -> Unit) {
    val first = vm.user.name.substringBefore(' ').ifBlank { "there" }
    HomeContent(
        greeting = "${greeting()}, $first",
        avatarName = first, avatarUrl = vm.user.avatarUrl,
        quick = vm.quickPicks, recent = vm.recent, playlists = vm.homePlaylists.map { it },
        made = vm.madeForYou,
        onProfile = onProfile,
        onPlay = { list, i, src -> vm.player.play(list, i, src) },
        onPlaylist = { onPlaylist(it.id) },
        playlistContent = { pl -> PlaylistCover(pl, Modifier.size(144.dp), SS.Lg) },
        onSeeAllPlaylists = onSeeAllPlaylists, onSeeAllRecent = onSeeAllRecent,
        playlistSongs = { pl -> songCountText(pl.songCount) },
        demoMade = vm.madeForYou.isEmpty() && !vm.live,
        playlistsFor = vm.homePlaylists,
    )
}

@Composable
private fun HomeContent(
    greeting: String, avatarName: String, avatarUrl: String?,
    quick: List<Song>, recent: List<Song>, playlists: List<com.zemx.soundly.data.Playlist>, made: List<Song>,
    onProfile: () -> Unit,
    onPlay: (List<Song>, Int, String) -> Unit,
    onPlaylist: (com.zemx.soundly.data.Playlist) -> Unit,
    playlistContent: @Composable (com.zemx.soundly.data.Playlist) -> Unit,
    onSeeAllPlaylists: () -> Unit, onSeeAllRecent: () -> Unit,
    playlistSongs: (com.zemx.soundly.data.Playlist) -> String,
    demoMade: Boolean,
    playlistsFor: List<com.zemx.soundly.data.Playlist>,
) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        item {
            LargeHeader(greeting, end = {
                Box(Modifier.size(48.dp).tap(onProfile, 0.9f, desc = "Open profile"), contentAlignment = Alignment.Center) {
                    Avatar(avatarName, avatarUrl, Modifier.size(40.dp), hue = 150)
                }
            })
        }
        if (quick.isNotEmpty()) item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quick.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { s ->
                            Row(
                                Modifier.weight(1f).height(56.dp).clip(SS.Lg).background(SC.Surface).tap({ onPlay(quick, quick.indexOf(s), "Quick picks") }, 0.95f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Cover(s, Modifier.size(56.dp), androidx.compose.ui.graphics.RectangleShape)
                                Spacer(Modifier.width(8.dp))
                                Txt(s.title, ST.LabelLg, modifier = Modifier.weight(1f).padding(end = 8.dp))
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (recent.isNotEmpty()) item {
            Shelf("Recently played", "See all", onSeeAllRecent) {
                items(recent) { s -> ShelfCard(s.title, s.artist, { onPlay(recent, recent.indexOf(s), "Recently played") }) { Cover(s, Modifier.size(144.dp), SS.Lg) } }
            }
        }
        if (playlistsFor.isNotEmpty()) item {
            Shelf("Your playlists", "See all", onSeeAllPlaylists) {
                items(playlists) { pl -> ShelfCard(pl.title, playlistSongs(pl), { onPlaylist(pl) }) { playlistContent(pl) } }
            }
        }
        if (made.isNotEmpty() || demoMade) item {
            Shelf("Made for you", null, {}) {
                if (demoMade) {
                    items(Demo.madeForYou.size) { i ->
                        val (t, sub) = Demo.madeForYou[i]
                        ShelfCard(t, sub, { onPlay(Demo.songs, i, t) }) { HueBox(listOf(150, 200)[i], Modifier.size(144.dp), SS.Lg) }
                    }
                } else items(made) { s -> ShelfCard(s.title, s.artist, { onPlay(made, made.indexOf(s), "Made for you") }) { Cover(s, Modifier.size(144.dp), SS.Lg) } }
            }
        }
    }
}

@Composable
private fun Shelf(title: String, action: String?, onAction: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(title)
            if (action != null) Txt(action, ST.LabelMd, SC.OnSurfaceVariant, Modifier.tap(onAction, 0.95f).padding(vertical = 8.dp))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun HomePreview() = SoundlyTheme {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) {
            HomeContent(
                "Good evening, Akash", "Akash", null, Demo.quickPicks, Demo.recent, Demo.homePlaylists, emptyList(), {}, { _, _, _ -> }, {},
                { pl -> HueBox(pl.hue, Modifier.size(144.dp), SS.Lg) }, {}, {}, { songCountText(it.songCount) }, true, Demo.homePlaylists,
            )
        }
        com.zemx.soundly.ui.components.BottomChrome(
            com.zemx.soundly.player.PlayerUi(listOf(Demo.afterglow), 0, true, 126_000, 252_000), "home", true, {}, {}, {}, {},
        )
    }
}
