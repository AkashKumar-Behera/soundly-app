package com.zemx.soundly.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.HistoryItem
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.WrappedData
import com.zemx.soundly.data.historyPage
import com.zemx.soundly.data.wrapped
import com.zemx.soundly.nav.Routes
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.launch

// ---------- Category ----------
@Composable
fun CategoryScreen(vm: AppVm, label: String, go: (String) -> Unit, onBack: () -> Unit) {
    val songs by produceState<List<Song>?>(null, label) { value = vm.categorySongs(label) }
    val hue = vm.categories.firstOrNull { it.label == label }?.hue ?: ((label.hashCode() and 0xffff) % 360)
    val list = songs.orEmpty()
    Frame {
        item { PageHeader(label, onBack) }
        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.fillMaxWidth().height(140.dp).clip(SS.Expressive)) { HueBox(hue, Modifier.fillMaxSize(), SS.Expressive, icon = "library_music"); Txt(label, ST.DisplayLgMobile, Color.White, Modifier.align(Alignment.BottomStart).padding(20.dp)) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Pill("Shuffle", { if (list.isNotEmpty()) { vm.player.setShuffle(true); vm.player.play(list.shuffled(), 0, label) } }, kind = 2, icon = "shuffle", hPad = 16.dp)
                    SplitPlay({ if (list.isNotEmpty()) vm.player.play(list, 0, label) })
                }
            }
        }
        if (songs == null) item { Box(Modifier.padding(24.dp)) { LoadingCard("Loading songs", label) } }
        else if (list.isEmpty()) item { Box(Modifier.padding(24.dp)) { EmptyBlock("library_music", "Nothing here yet", "No songs are tagged $label.", "Search songs", { go(Routes.Search) }, primary = false) } }
        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
            Column(Modifier.padding(horizontal = 24.dp).padding(top = if (i == 0) 16.dp else 0.dp)) {
                if (i > 0) Divider()
                SongRow(s, { vm.player.play(list, i, label) }) { MoreBtn("Song options") { vm.optionsSong = s } }
            }
        }
    }
}

// ---------- Artists ----------
@Composable
fun ArtistsScreen(vm: AppVm, go: (String) -> Unit, onBack: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = vm.artists.filter { q.isBlank() || it.name.contains(q, true) }
    Frame {
        item { PageHeader("Artists", onBack) }
        item {
            Box(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.Surface).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (q.isEmpty()) Txt("Find an artist", ST.BodyLg, SC.OnSurfaceVariant)
                androidx.compose.foundation.text.BasicTextField(q, { q = it }, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = androidx.compose.ui.graphics.SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
            }
        }
        if (list.isEmpty()) item { Box(Modifier.padding(24.dp)) { EmptyBlock("person", if (q.isBlank()) "No artists yet" else "No match", if (q.isBlank()) "Artists appear as songs are added to Soundly." else "Try another name.") } }
        val rows = list.chunked(3)
        itemsIndexed(rows, key = { _, r -> r.first().name }, contentType = { _, _ -> "artists" }) { _, row ->
            Row(Modifier.padding(horizontal = 24.dp).padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { a ->
                    Column(Modifier.weight(1f).tap({ go(Routes.artist(a.name)) }, 0.95f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Avatar(a.name, a.imageUrl, Modifier.fillMaxWidth().aspectRatio(1f), hue = (a.name.hashCode() and 0xffff) % 360)
                        Txt(a.name, ST.LabelLg, align = TextAlign.Center)
                        Txt(songCountText(a.songCount), ST.LabelMd, SC.OnSurfaceVariant)
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- History ----------
@Composable
fun HistoryScreen(vm: AppVm, go: (String) -> Unit, onBack: () -> Unit) {
    val items = remember { mutableStateListOf<HistoryItem>() }
    var done by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun more() {
        if (loading || done || !vm.live) { if (!vm.live) { items.clear(); items.addAll(vm.history); done = true }; return }
        loading = true
        scope.launch {
            val page = runCatching { vm.api.historyPage(50, items.size) }.getOrNull()
            if (page == null || page.size < 50) done = true
            if (page != null) items.addAll(page)
            loading = false
        }
    }
    LaunchedEffect(Unit) { more() }
    Frame {
        item { PageHeader("Listening history", onBack) }
        if (items.isEmpty() && done) item { Box(Modifier.padding(24.dp)) { EmptyBlock("history", "Nothing played yet", "Songs you listen to show up here.") } }
        if (items.isEmpty() && !done) item { Box(Modifier.padding(24.dp)) { LoadingCard("Loading history", "Your recent plays") } }
        itemsIndexed(items, contentType = { _, _ -> "song" }) { i, h ->
            Column(Modifier.padding(horizontal = 24.dp)) {
                if (i > 0) Divider()
                SongRow(h.song, { vm.player.play(items.map { it.song }.distinctBy { it.id }, items.map { it.song }.distinctBy { it.id }.indexOfFirst { it.id == h.song.id }.coerceAtLeast(0), "History") }, subtitle = "${h.song.artist} · ${whenText(h.whenText)}") { MoreBtn("Song options") { vm.optionsSong = h.song } }
            }
            if (i == items.lastIndex) LaunchedEffect(items.size) { more() }
        }
        if (loading && items.isNotEmpty()) item { Txt("Loading more…", ST.LabelMd, SC.OnSurfaceVariant, Modifier.padding(24.dp)) }
    }
}

private fun whenText(raw: String): String {
    if (raw.length < 16) return raw
    return runCatching {
        val t = java.time.LocalDateTime.parse(raw.replace(' ', 'T').removeSuffix("Z").take(19)).atZone(java.time.ZoneOffset.UTC).toInstant()
        val d = java.time.Duration.between(t, java.time.Instant.now())
        when {
            d.toMinutes() < 1 -> "Just now"; d.toMinutes() < 60 -> "${d.toMinutes()} min ago"; d.toHours() < 24 -> "${d.toHours()} h ago"; d.toDays() < 7 -> "${d.toDays()} d ago"
            else -> raw.take(10)
        }
    }.getOrDefault(raw.take(10))
}

// ---------- Wrapped ----------
private val WrappedRanges = listOf("year" to "This year", "30d" to "30 days", "all" to "All time")

@Composable
fun WrappedScreen(vm: AppVm, onBack: () -> Unit) {
    val admin = vm.user.isAdmin
    val openYear = com.zemx.soundly.util.WrappedWindow.openYear()
    var range by remember { mutableStateOf(com.zemx.soundly.util.WrappedWindow.range()) }
    var retry by remember { mutableStateOf(0) }
    val data by produceState<Result<WrappedData>?>(null, range, retry) {
        value = null
        value = runCatching {
            if (!vm.live) throw IllegalStateException("Sign in to see your Wrapped")
            val tz = -java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
            vm.api.wrapped(range, tz)
        }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(SC.Primary.copy(alpha = 0.35f), SC.Graphite, SC.Graphite)))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackBtn(onBack)
                if (!admin) Txt("Your ${openYear ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)} Wrapped", ST.TitleLg, modifier = Modifier.weight(1f), align = TextAlign.Center)
                else Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    WrappedRanges.forEach { (k, l) -> Pill(l, { range = k }, kind = if (range == k) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) }
                }
                Box(Modifier.size(48.dp))
            }
            AnimatedContent(data, Modifier.weight(1f), transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "wrapped") { r ->
                when {
                    !admin && openYear == null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { EmptyBlock("auto_awesome", "Wrapped opens on 25 December", "Your year in music arrives at the end of the year.") }
                    r == null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { LoadingCard("Building your Wrapped", "Counting your plays") }
                    r.isFailure -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { EmptyBlock("error", "Wrapped is not available", r.exceptionOrNull()?.message?.takeIf { it.length < 60 } ?: "Check your connection and try again.", "Try again", { retry++ }) }
                    r.getOrNull()!!.empty -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { EmptyBlock("auto_awesome", "Not enough listening yet", "Play a few songs, then come back for your story.") }
                    else -> WrappedStory(r.getOrNull()!!, vm)
                }
            }
        }
    }
}

@Composable
private fun WrappedStory(d: WrappedData, vm: AppVm) {
    val pages = 6
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(pages) { i -> Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= pager.currentPage) SC.Primary else SC.OnSurface.copy(alpha = 0.2f))) }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { p ->
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                when (p) {
                    0 -> {
                        Txt("You listened for", ST.TitleLg, SC.OnSurfaceVariant)
                        Txt(if (d.minutes >= 120) "${d.minutes / 60} h" else "${d.minutes} min", ST.DisplayLgMobile.copy(fontSize = androidx.compose.ui.unit.TextUnit(72f, androidx.compose.ui.unit.TextUnitType.Sp)), SC.Primary)
                        Txt("${d.plays} plays · ${d.uniqueSongs} different songs · ${d.activeDays} days", ST.BodyLg, SC.OnSurface, align = TextAlign.Center, maxLines = 3)
                    }
                    1 -> {
                        Txt("Your top song", ST.TitleLg, SC.OnSurfaceVariant)
                        val t = d.topSongs.firstOrNull()
                        if (t != null) {
                            Box(Modifier.padding(vertical = 20.dp)) { Cover(t.song, Modifier.size(220.dp), SS.Expressive) }
                            Txt(t.song.title, ST.HeadlineLg, align = TextAlign.Center, maxLines = 2)
                            Txt("${t.song.artist} · ${t.plays} plays", ST.BodyLg, SC.OnSurfaceVariant)
                            Pill("Play it", { vm.player.play(listOf(t.song), 0, "Wrapped") }, Modifier.padding(top = 20.dp), icon = "play_arrow", filledIcon = true)
                        } else Txt("Nothing yet", ST.BodyLg)
                    }
                    2 -> {
                        Txt("Top songs", ST.TitleLg, SC.OnSurfaceVariant)
                        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            d.topSongs.take(5).forEachIndexed { i, s ->
                                Row(Modifier.fillMaxWidth().tap({ vm.player.play(d.topSongs.map { it.song }, i, "Wrapped") }, 0.98f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Txt("${i + 1}", ST.HeadlineMd, SC.Primary, Modifier.size(28.dp))
                                    Cover(s.song, Modifier.size(48.dp), SS.Md)
                                    Column(Modifier.weight(1f)) { Txt(s.song.title, ST.TitleMd); Txt("${s.song.artist} · ${s.plays} plays", ST.LabelMd, SC.OnSurfaceVariant) }
                                }
                            }
                        }
                    }
                    3 -> {
                        Txt("Top artists", ST.TitleLg, SC.OnSurfaceVariant)
                        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            d.topArtists.take(5).forEachIndexed { i, (name, plays, min) ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Txt("${i + 1}", ST.HeadlineMd, SC.Primary, Modifier.size(28.dp))
                                    Avatar(name, vm.artists.firstOrNull { it.name.equals(name, true) }?.imageUrl, Modifier.size(48.dp), hue = (name.hashCode() and 0xffff) % 360)
                                    Column { Txt(name, ST.TitleMd); Txt("$plays plays · $min min", ST.LabelMd, SC.OnSurfaceVariant) }
                                }
                            }
                        }
                    }
                    4 -> {
                        Txt("When you listen", ST.TitleLg, SC.OnSurfaceVariant)
                        val max = (d.byHour.maxOrNull() ?: 1).coerceAtLeast(1)
                        Row(Modifier.fillMaxWidth().height(140.dp).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                            d.byHour.forEachIndexed { h, v ->
                                val a = remember { Animatable(0f) }
                                LaunchedEffect(v) { a.animateTo(v / max.toFloat(), tween(600)) }
                                Box(Modifier.weight(1f).fillMaxHeight(a.value.coerceAtLeast(0.03f)).clip(CircleShape).background(if (h == d.peakHour) SC.Primary else SC.Primary.copy(alpha = 0.35f)))
                            }
                        }
                        Txt("Peak at ${d.peakHour}:00", ST.HeadlineMd, SC.Primary, Modifier.padding(top = 20.dp))
                        d.bestDay?.let { Txt("Best day: ${it.take(10)} · ${d.bestDayMinutes} min", ST.BodyMd, SC.OnSurfaceVariant) }
                    }
                    else -> {
                        Txt("Your listening persona", ST.TitleLg, SC.OnSurfaceVariant)
                        Txt(d.personaTitle.ifBlank { "Music lover" }, ST.DisplayLgMobile, SC.Primary, Modifier.padding(vertical = 12.dp), align = TextAlign.Center, maxLines = 3)
                        Txt(d.personaBlurb, ST.BodyLg, align = TextAlign.Center, maxLines = 5)
                        Txt("Longest streak ${d.streakLongest} days · now ${d.streakCurrent}", ST.LabelLg, SC.OnSurfaceVariant, Modifier.padding(top = 20.dp))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Pill("Back", { scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) } }, kind = 1, height = 44.dp, hPad = 20.dp)
            Pill(if (pager.currentPage == pages - 1) "Start over" else "Next", { scope.launch { pager.animateScrollToPage(if (pager.currentPage == pages - 1) 0 else pager.currentPage + 1) } }, height = 44.dp, hPad = 24.dp)
        }
    }
}
