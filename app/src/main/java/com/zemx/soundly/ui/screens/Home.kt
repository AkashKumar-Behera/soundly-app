package com.zemx.soundly.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.Playlist
import com.zemx.soundly.data.Song
import com.zemx.soundly.nav.Routes
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme
import java.util.Calendar

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when { h < 5 -> "Good evening"; h < 12 -> "Good morning"; h < 18 -> "Good afternoon"; else -> "Good evening" }
}

/** One tile of the quick grid: a cover, a title, an action. */
class Quick(val title: String, val cover: @Composable () -> Unit, val onClick: () -> Unit)

class HomeState(
    val greeting: String, val avatarName: String, val avatarUrl: String?, val live: Boolean,
    val quick: List<Quick>, val recent: List<Song>, val playlists: List<Playlist>, val made: List<Song>, val added: List<Song>,
    val similarA: Pair<Song, List<Song>>?, val similarB: Pair<Song, List<Song>>?, val loading: Boolean, val wrappedYear: Int? = null, val moods: List<com.zemx.soundly.data.MoodMix> = emptyList(),
    val friends: List<com.zemx.soundly.data.FriendNow> = emptyList(),
)

@Composable
fun HomeScreen(vm: AppVm, go: (String) -> Unit) {
    val first = vm.user.name.substringBefore(' ').ifBlank { "there" }
    val state = rememberLazyListState()
    ScrollTopEffect(vm, Routes.Home, state)
    val play: (List<Song>, Int, String) -> Unit = { l, i, s -> vm.player.play(l, i, s) }
    val quick = buildList {
        if (vm.live) {
            add(Quick("Liked Songs", { HueBox(340, Modifier.size(56.dp), RectangleShape, icon = "favorite") }) { go(Routes.playlist("liked")) })
            vm.playlists.take(5).forEach { pl -> add(Quick(pl.title, { PlaylistCover(pl, Modifier.size(56.dp), RectangleShape) }) { go(Routes.playlist(pl.id)) }) }
            if (size < 2) vm.quickPicks.forEachIndexed { i, s -> add(Quick(s.title, { Cover(s, Modifier.size(56.dp), RectangleShape) }) { play(vm.quickPicks, i, "Quick picks") }) }
        } else vm.quickPicks.forEachIndexed { i, s -> add(Quick(s.title, { Cover(s, Modifier.size(56.dp), RectangleShape) }) { play(vm.quickPicks, i, "Quick picks") }) }
    }
    val curSong = vm.player.ui.collectAsStateCompat().song
    val playing = vm.player.ui.collectAsStateCompat().playing
    Box(Modifier.fillMaxSize()) {
        if (vm.themeMode == com.zemx.soundly.ui.theme.ThemeMode.Dynamic && curSong != null) {
            DynamicArtBackground(curSong, vm.dynamicStyle, rememberTint(curSong, true), playing && !vm.dataSaver, Modifier.fillMaxWidth().height(260.dp), scrimAlpha = 0.65f)
        }
        HomeContent(
            HomeState(
                "${greeting()}, $first", first, vm.user.avatarUrl, vm.live, quick, vm.recent, vm.homePlaylists, vm.madeForYou, vm.recentlyAdded,
                vm.similarA, vm.similarB, vm.loading && vm.recent.isEmpty() && vm.recentlyAdded.isEmpty(), wrappedYear = if (vm.user.isAdmin) (com.zemx.soundly.util.WrappedWindow.openYear() ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)) else com.zemx.soundly.util.WrappedWindow.openYear(),
                moods = vm.moodMixes,
                friends = vm.friendsNow,
            ),
            state, onProfile = { go(Routes.Profile) }, onWrapped = { go(Routes.Wrapped) }, onPlay = play,
            onSong = { vm.optionsSong = it },
            onPlaylist = { go(Routes.playlist(it.id)) }, onSeeAllPlaylists = { go(Routes.Library) }, onSeeAllRecent = { go(Routes.History) },
        )
    }
}

@Composable
private fun HomeContent(
    s: HomeState, state: androidx.compose.foundation.lazy.LazyListState, onProfile: () -> Unit, onWrapped: () -> Unit,
    onPlay: (List<Song>, Int, String) -> Unit, onSong: (Song) -> Unit, onPlaylist: (Playlist) -> Unit, onSeeAllPlaylists: () -> Unit, onSeeAllRecent: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 180.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Txt(s.greeting.substringBefore(", "), ST.TitleLg, SC.OnSurfaceVariant)
                    Txt(s.greeting.substringAfter(", ", s.avatarName), ST.DisplayLgMobile, maxLines = 1)
                }
                Box(Modifier.padding(start = 16.dp).size(48.dp).tap(onProfile, 0.9f, desc = "Open profile"), contentAlignment = Alignment.Center) {
                    Avatar(s.avatarName, s.avatarUrl, Modifier.size(44.dp), hue = 150)
                }
            }
        }
        if (s.live && s.wrappedYear != null) item {
            Row(
                Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(SS.Lg).background(SC.Primary.copy(alpha = 0.16f)).tap(onWrapped, 0.98f).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.size(44.dp).clip(SS.Morph).background(SC.Primary), contentAlignment = Alignment.Center) { MIcon("auto_awesome", 24.dp, SC.OnPrimary, filled = true) }
                Column(Modifier.weight(1f)) {
                    Txt("Your ${s.wrappedYear} Wrapped", ST.TitleMd)
                    Txt("See what you listened to most, as a story.", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                }
                MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant)
            }
        }
        if (s.loading) item(key = "skeleton") { HomeSkeleton(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = androidx.compose.animation.core.tween(260))) }
        if (s.quick.isNotEmpty()) item(key = "quick") {
            val cols = if (isLandscape()) 3 else 2
            Column(Modifier.padding(horizontal = 24.dp).animateItem(fadeInSpec = androidx.compose.animation.core.tween(320)).animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.quick.chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { q ->
                            Row(Modifier.weight(1f).height(56.dp).clip(SS.Lg).background(SC.Surface).tap(q.onClick, 0.95f), verticalAlignment = Alignment.CenterVertically) {
                                q.cover()
                                Spacer(Modifier.width(8.dp))
                                Txt(q.title, ST.LabelLg, modifier = Modifier.weight(1f).padding(end = 8.dp))
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (s.live && s.quick.isEmpty() && !s.loading && s.recent.isEmpty() && s.added.isEmpty()) item {
            Box(Modifier.padding(horizontal = 24.dp)) { EmptyBlock("library_music", "Your library is empty", "Search for a song and request it from YouTube.") }
        }
        s.similarA?.let { (seed, list) -> item { SongShelf("Because you played ${seed.title}", list, "Because you played", onPlay, onSong) } }
        if (s.recent.isNotEmpty()) item { SongShelf("Recently played", s.recent, "Recently played", onPlay, onSong, "See all", onSeeAllRecent) }
        s.similarB?.let { (seed, list) -> item { SongShelf("Because you played ${seed.title}", list, "Because you played", onPlay, onSong) } }
        if (s.moods.isNotEmpty()) item(key = "moods") {
            CarouselShelf("Mixes for now", s.moods) { m, mod ->
                val covers = m.songs.filter { it.hasThumb }.map { it.id }.distinct().take(4)
                val fakePl = Playlist(m.id, m.title, m.songs.size, coverSongId = covers.firstOrNull(), hue = m.hue, covers = covers)
                Box(mod.fillMaxSize().tap({ onPlay(m.songs, 0, m.title) }, 0.98f, desc = "Play ${m.title}")) {
                    PlaylistCover(fakePl, Modifier.fillMaxSize(), SS.Xl)
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, SC.Scrim.copy(alpha = 0.8f)))).padding(16.dp)) {
                        Column { Txt(m.title, ST.HeadlineMd, Color.White, maxLines = 1); Txt("${m.songs.size} songs", ST.LabelMd, Color.White.copy(alpha = 0.85f), maxLines = 1) }
                    }
                }
            }
        }
        if (s.playlists.isNotEmpty()) item(key = "made") {
            CarouselShelf("Made for you", s.playlists, "See all", onSeeAllPlaylists) { pl, mod ->
                Box(mod.fillMaxSize().tap({ onPlaylist(pl) }, 0.98f, desc = pl.title)) {
                    PlaylistCover(pl, Modifier.fillMaxSize(), SS.Xl)
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, SC.Scrim.copy(alpha = 0.75f)))).padding(16.dp)) {
                        Column { Txt(pl.title, ST.TitleMd, Color.White, maxLines = 1); Txt(if (pl.description.isNotBlank()) pl.description else songCountText(pl.songCount), ST.LabelMd, Color.White.copy(alpha = 0.8f), maxLines = 1) }
                    }
                }
            }
        }
        if (s.made.isNotEmpty()) item { SongShelf("More to explore", s.made, "More to explore", onPlay, onSong) }
        if (com.zemx.soundly.data.Friends.ENABLED && s.friends.isNotEmpty()) item(key = "friends") {
            com.zemx.soundly.data.FriendsListeningPanel(s.friends, { onPlay(listOf(it), 0, "Friends") }, Modifier.padding(horizontal = 24.dp))
        }
        if (s.added.isNotEmpty()) item { SongShelf("Recently added", s.added, "Recently added", onPlay, onSong) }
    }
}

@Composable
private fun SongShelf(title: String, list: List<Song>, source: String, onPlay: (List<Song>, Int, String) -> Unit, onSong: (Song) -> Unit, action: String? = null, onAction: () -> Unit = {}) {
    Shelf(title, action, onAction, Modifier.fillMaxWidth()) {
        items(list, key = { it.id }, contentType = { "card" }) { s ->
            ShelfCard(s.title, s.artist, { onPlay(list, list.indexOf(s), source) }, onLongClick = { onSong(s) }) { Cover(s, Modifier.size(144.dp), SS.Lg) }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun HomePreview() = SoundlyTheme {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) {
            val quick = Demo.quickPicks.map { s -> Quick(s.title, { Cover(s, Modifier.size(56.dp), RectangleShape) }) {} }
            HomeContent(
                HomeState("Good evening, Akash", "Akash", null, false, quick, Demo.recent, Demo.homePlaylists, emptyList(), emptyList(), null, null, false),
                rememberLazyListState(), {}, {}, { _, _, _ -> }, {}, {}, {}, {},
            )
        }
        BottomChrome(com.zemx.soundly.player.PlayerUi(listOf(Demo.afterglow), 0, true, 126_000, 252_000), null, "home", true, {}, {}, {}, {})
    }
}
