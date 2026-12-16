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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

/** One tile of the quick grid: a cover, a title, subtitle (song count), an action. */
class Quick(val title: String, val subtitle: String, val cover: @Composable () -> Unit, val onClick: () -> Unit)

class HomeState(
    val greeting: String, val avatarName: String, val avatarUrl: String?, val live: Boolean,
    val quick: List<Quick>, val recent: List<Song>, val playlists: List<Playlist>, val made: List<Song>, val added: List<Song>,
    val similarA: Pair<Song, List<Song>>?, val similarB: Pair<Song, List<Song>>?, val loading: Boolean, val wrappedYear: Int? = null, val moods: List<com.zemx.soundly.data.MoodMix> = emptyList(),
    val friends: List<com.zemx.soundly.data.FriendNow> = emptyList(),
    val hero: Song? = null,
    val heroIsCurrent: Boolean = false,
    val heroPlaying: Boolean = false,
)

@Composable
fun HomeScreen(vm: AppVm, go: (String) -> Unit) {
    val first = vm.user.name.substringBefore(' ').ifBlank { "" }
    val state = rememberLazyListState()
    ScrollTopEffect(vm, Routes.Home, state)
    val playerUi = vm.player.ui.collectAsStateCompat()
    val currentSong = playerUi.song
    val hero = currentSong ?: vm.recent.firstOrNull() ?: vm.recentlyAdded.firstOrNull()
    val heroIsCurrent = currentSong != null && hero?.id == currentSong.id
    val play: (List<Song>, Int, String) -> Unit = { l, i, s -> vm.player.play(l, i, s) }
    val quick = buildList {
        if (vm.live) {
            add(Quick("Liked Songs", songCountText(vm.likes.size), { HueBox(340, Modifier.size(56.dp), RoundedCornerShape(10.dp), icon = "favorite") }) { go(Routes.playlist("liked")) })
            vm.playlists.take(5).forEach { pl ->
                add(Quick(pl.title, songCountText(pl.songCount), { PlaylistCover(pl, Modifier.size(56.dp), RoundedCornerShape(10.dp)) }) { go(Routes.playlist(pl.id)) })
            }
            if (size < 2) vm.quickPicks.forEachIndexed { i, s -> add(Quick(s.title, s.artist, { Cover(s, Modifier.size(56.dp), RoundedCornerShape(10.dp)) }) { play(vm.quickPicks, i, "Quick picks") }) }
        } else vm.quickPicks.forEachIndexed { i, s -> add(Quick(s.title, s.artist, { Cover(s, Modifier.size(56.dp), RoundedCornerShape(10.dp)) }) { play(vm.quickPicks, i, "Quick picks") }) }
    }
    HomeContent(
        HomeState(
            greeting(), first.ifBlank { "there" }, vm.user.avatarUrl, vm.live, quick, vm.recent, vm.homePlaylists, vm.madeForYou, vm.recentlyAdded,
            vm.similarA, vm.similarB, vm.loading && vm.recent.isEmpty() && vm.recentlyAdded.isEmpty(),
            wrappedYear = if (vm.user.isAdmin) (com.zemx.soundly.util.WrappedWindow.openYear() ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)) else com.zemx.soundly.util.WrappedWindow.openYear(),
            moods = vm.moodMixes,
            friends = vm.friendsNow,
            hero = hero,
            heroIsCurrent = heroIsCurrent,
            heroPlaying = heroIsCurrent && playerUi.playing,
        ),
        state,
        onProfile = { go(Routes.Profile) },
        onWrapped = { go(Routes.Wrapped) },
        onPlay = play,
        onHeroPlay = {
            if (hero != null) {
                if (heroIsCurrent) vm.player.toggle()
                else {
                    val list = vm.recent.ifEmpty { vm.recentlyAdded.ifEmpty { listOf(hero) } }
                    val idx = list.indexOfFirst { it.id == hero.id }.coerceAtLeast(0)
                    play(list, idx, "Home")
                }
            }
        },
        onHeroOpen = { if (heroIsCurrent) vm.playerOpen = true },
        onSong = { vm.optionsSong = it },
        onPlaylist = { go(Routes.playlist(it.id)) },
        onSeeAllPlaylists = { go(Routes.Library) },
        onSeeAllRecent = { go(Routes.History) },
    )
}

@Composable
private fun HomeContent(
    s: HomeState,
    state: androidx.compose.foundation.lazy.LazyListState,
    onProfile: () -> Unit,
    onWrapped: () -> Unit,
    onPlay: (List<Song>, Int, String) -> Unit,
    onHeroPlay: () -> Unit = {},
    onHeroOpen: () -> Unit = {},
    onSong: (Song) -> Unit,
    onPlaylist: (Playlist) -> Unit,
    onSeeAllPlaylists: () -> Unit,
    onSeeAllRecent: () -> Unit,
) {
    val glassBg = Color.White.copy(alpha = 0.08f)
    val glassBorder = Color.White.copy(alpha = 0.14f)
    LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 180.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        // Header: small-caps accent greeting + big bold 2-line title + round avatar
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(
                        s.greeting.uppercase(),
                        ST.LabelMd.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
                        SC.Primary,
                        maxLines = 1,
                    )
                    val headline = if (s.avatarName.isNotBlank() && s.avatarName != "there") "${s.avatarName}, ready to listen?" else "Ready to listen?"
                    Txt(headline, ST.DisplayLgMobile.copy(lineHeight = 36.sp), Color.White, maxLines = 2)
                }
                Box(
                    Modifier
                        .padding(start = 16.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.22f)), CircleShape)
                        .tap(onProfile, 0.9f, desc = "Open profile"),
                    contentAlignment = Alignment.Center,
                ) {
                    Avatar(s.avatarName, s.avatarUrl, Modifier.size(44.dp), hue = 150)
                }
            }
        }

        // Big NOW PLAYING glass card
        if (s.hero != null) item(key = "hero") {
            val heroShape = RoundedCornerShape(24.dp)
            Row(
                Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .clip(heroShape)
                    .background(
                        Brush.linearGradient(
                            listOf(SC.Primary.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)),
                        ),
                    )
                    .border(BorderStroke(1.dp, glassBorder), heroShape)
                    .tap({ if (s.heroIsCurrent) onHeroOpen() else onHeroPlay() }, 0.98f)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(s.hero, Modifier.size(104.dp), RoundedCornerShape(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Txt(
                        if (s.heroIsCurrent) "NOW PLAYING" else "PICK UP WHERE YOU LEFT OFF",
                        ST.LabelSm.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                        SC.Primary,
                        maxLines = 1,
                    )
                    Txt(s.hero.title, ST.TitleLg.copy(fontWeight = FontWeight.Bold), Color.White, maxLines = 2)
                    Txt(s.hero.artist, ST.LabelMd, Color.White.copy(alpha = 0.72f), maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Row(
                        Modifier
                            .shadow(10.dp, CircleShape, ambientColor = SC.Primary, spotColor = SC.Primary)
                            .clip(CircleShape)
                            .background(SC.Primary)
                            .tap(onHeroPlay, 0.94f, desc = if (s.heroPlaying) "Pause" else "Play")
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MIcon(if (s.heroPlaying) "pause" else "play_arrow", 18.dp, SC.OnPrimary, filled = true)
                        Txt(if (s.heroPlaying) "Pause" else "Play", ST.LabelLg.copy(fontWeight = FontWeight.Bold), SC.OnPrimary, maxLines = 1)
                    }
                }
            }
        }

        if (s.loading) item(key = "skeleton") { HomeSkeleton(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = androidx.compose.animation.core.tween(260))) }

        // 2-column glass playlist grid with 2x2 cover collage, name AND "N songs"
        if (s.quick.isNotEmpty()) item(key = "quick") {
            val cols = if (isLandscape()) 3 else 2
            val tileShape = RoundedCornerShape(16.dp)
            Column(Modifier.padding(horizontal = 24.dp).animateItem(fadeInSpec = androidx.compose.animation.core.tween(320)).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                s.quick.chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { q ->
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clip(tileShape)
                                    .background(glassBg)
                                    .border(BorderStroke(1.dp, glassBorder), tileShape)
                                    .tap(q.onClick, 0.96f)
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                q.cover()
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Txt(q.title, ST.LabelLg.copy(fontWeight = FontWeight.SemiBold), Color.White, maxLines = 1)
                                    if (q.subtitle.isNotBlank()) {
                                        Txt(q.subtitle, ST.LabelSm, Color.White.copy(alpha = 0.68f), maxLines = 1)
                                    }
                                }
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // Full-width "Your Soundly Wrapped" glass card with sparkle icon
        if (s.live && s.wrappedYear != null) item(key = "wrapped") {
            val wrappedShape = RoundedCornerShape(20.dp)
            Row(
                Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .clip(wrappedShape)
                    .background(Brush.horizontalGradient(listOf(SC.Primary.copy(alpha = 0.22f), glassBg)))
                    .border(BorderStroke(1.dp, glassBorder), wrappedShape)
                    .tap(onWrapped, 0.98f)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(SC.Primary.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                    MIcon("auto_awesome", 24.dp, SC.Primary, filled = true)
                }
                Column(Modifier.weight(1f)) {
                    Txt("Your Soundly Wrapped", ST.TitleMd.copy(fontWeight = FontWeight.Bold), Color.White)
                    Txt("See what you listened to most, as a story.", ST.LabelMd, Color.White.copy(alpha = 0.72f), maxLines = 2)
                }
                MIcon("chevron_right", 20.dp, Color.White.copy(alpha = 0.72f))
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
            val quick = Demo.quickPicks.map { s -> Quick(s.title, s.artist, { Cover(s, Modifier.size(56.dp), RoundedCornerShape(10.dp)) }) {} }
            HomeContent(
                HomeState("Good evening", "Akash", null, false, quick, Demo.recent, Demo.homePlaylists, emptyList(), emptyList(), null, null, false, hero = Demo.afterglow, heroIsCurrent = true, heroPlaying = true),
                rememberLazyListState(), {}, {}, { _, _, _ -> }, {}, {}, {}, {}, {}, {},
            )
        }
        BottomChrome(com.zemx.soundly.player.PlayerUi(listOf(Demo.afterglow), 0, true, 126_000, 252_000), null, "home", true, {}, {}, {}, {})
    }
}
