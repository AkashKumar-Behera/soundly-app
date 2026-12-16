package com.zemx.soundly.ui.screens

import com.zemx.soundly.data.Category
import com.zemx.soundly.nav.Routes
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.YtResult
import com.zemx.soundly.data.formatTime
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme

@Composable
fun SearchScreen(vm: AppVm, go: (String) -> Unit) {
    val state = rememberLazyListState()
    ScrollTopEffect(vm, Routes.Search, state)
    val playing = vm.player.ui.collectAsStateCompat().song?.id
    SearchContent(
        query = vm.query, onQuery = vm::onQuery, categories = vm.categories, songs = vm.searchSongs, yt = vm.ytResults,
        ytLoading = vm.ytLoading, ytError = vm.ytError, history = vm.searchHistory, state = state,
        onCategory = { go(Routes.category(it)) },
        onPlay = { list, i -> vm.player.play(list, i, "Search"); vm.rememberSearch(vm.query.trim()) },
        onMenu = { vm.optionsSong = it },
        suggestions = vm.suggestions, onRequest = vm::requestSong,
        onPlayYt = { vm.player.play(listOf(com.zemx.soundly.player.YtEngine.song(it)), 0, "YouTube") },
        onYtMenu = { r -> vm.optionsSong = com.zemx.soundly.player.YtEngine.song(r) },
        onPlayLibrary = { id -> vm.playSongId(id) },
        onHistory = vm::onQuery, onForget = vm::forgetSearch, onClearHistory = vm::clearSearchHistory,
        onRequests = { go(Routes.Requests) },
        playingId = playing,
        inJam = vm.jam != null,
        onJamYtBlocked = { vm.say("YouTube songs can't play in Jam — tap Request to save to library") },
    )
}

@Composable
fun SearchContent(
    query: String, onQuery: (String) -> Unit, categories: List<Category>, songs: List<Song>, yt: List<YtResult>,
    onCategory: (String) -> Unit, onPlay: (List<Song>, Int) -> Unit, onMenu: (Song) -> Unit, onRequest: (YtResult) -> Unit, onPlayYt: (YtResult) -> Unit = {}, onYtMenu: (YtResult) -> Unit = {}, playingId: String? = null,
    ytLoading: Boolean = false, ytError: String? = null, history: List<String> = emptyList(), state: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    suggestions: List<String> = emptyList(), onPlayLibrary: (String) -> Unit = {}, onHistory: (String) -> Unit = {}, onForget: (String) -> Unit = {}, onClearHistory: () -> Unit = {}, onRequests: () -> Unit = {},
    inJam: Boolean = false, onJamYtBlocked: () -> Unit = {},
) {
    val typing = query.isNotBlank()
    LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 180.dp)) {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Search", ST.DisplayLgMobile)
                    Row {
                        IconBtn("playlist_add_check", "Requests", onRequests, tint = SC.OnSurfaceVariant)
                        MoreMenu("Search options", listOf(
                            MenuEntry("Clear recent searches", "history", onClearHistory),
                            MenuEntry("My requests", "playlist_add_check", onRequests),
                        ))
                    }
                }
                SearchField(query, onQuery)
            }
        }
        if (!typing) {
            if (history.isNotEmpty()) item {
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Recent searches")
                        Txt("Clear all", ST.LabelMd, SC.Primary, Modifier.tap(onClearHistory, 0.95f).padding(vertical = 8.dp))
                    }
                    history.forEach { h ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap({ onHistory(h) }, 0.99f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                MIcon("history", 20.dp, SC.OnSurfaceVariant); Txt(h, ST.BodyLg)
                            }
                            IconBtn("close", "Remove $h", { onForget(h) }, tint = SC.OnSurfaceVariant, box = 40.dp, iconSize = 18.dp)
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SectionTitle("Browse genres")
                    val gCols = if (isLandscape()) 4 else 2
                    categories.chunked(gCols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { g ->
                                Row(
                                    Modifier.weight(1f).heightIn(min = 56.dp).clip(SS.Lg).background(SC.Surface).tap({ onCategory(g.label) }, 0.95f).padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(10.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.hsv(g.hue.toFloat() % 360f, 0.6f, 0.8f)))
                                        Column { Txt(g.label, ST.TitleMd); if (g.count > 0) Txt(songCountText(g.count), ST.LabelSm, SC.OnSurfaceVariant) }
                                    }
                                    MIcon("chevron_right", 18.dp, SC.OnSurfaceVariant)
                                }
                            }
                            repeat(gCols - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        } else {
            if (suggestions.isNotEmpty()) item {
                Column(Modifier.padding(horizontal = 24.dp)) {
                    suggestions.forEach { sg -> Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).tap({ onQuery(sg) }, 0.99f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { MIcon("search", 18.dp, SC.OnSurfaceVariant); Txt(sg, ST.BodyLg, maxLines = 1) } }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("In your library")
                    if (songs.isEmpty()) Txt("No songs match that yet.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(vertical = 12.dp))
                }
            }
            items(songs.size, key = { songs[it].id }) { i ->
                val s = songs[i]
                Column(Modifier.padding(horizontal = 24.dp).animateItem()) {
                    if (i > 0) Divider()
                    SongRow(s, { onPlay(songs, i) }, subtitle = "${s.artist} · Song", active = s.id == playingId) {
                        if (i == 0) Box(Modifier.size(48.dp).clip(SS.Morph).background(SC.Primary).tap({ onPlay(songs, i) }, 0.9f, desc = "Play ${s.title}"), contentAlignment = Alignment.Center) {
                            MIcon("play_arrow", 24.dp, SC.OnPrimary, filled = true)
                        } else MoreBtn("More options for ${s.title}") { onMenu(s) }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("More from YouTube")
                    if (ytLoading) LoadingBlob(size = 20.dp)
                }
            }
            if (ytError != null) item { Txt(ytError, ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), maxLines = 3) }
            else if (!ytLoading && yt.isEmpty()) item { Txt("YouTube found nothing for “$query”.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), maxLines = 2) }
            items(yt, key = { it.youtubeId }) { r ->
                val notInLibrary = r.songId == null
                val requested = !r.requestStatus.isNullOrBlank()
                Row(
                    Modifier.padding(horizontal = 24.dp).fillMaxWidth().heightIn(min = 64.dp).tap({
                        if (r.songId != null) onPlayLibrary(r.songId)
                        else if (inJam) onJamYtBlocked()
                        else onPlayYt(r)
                    }, 0.99f, desc = "Play ${r.title}").padding(vertical = 8.dp).animateItem(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (r.thumbnail.isNotBlank()) coil.compose.AsyncImage(r.thumbnail, r.title, Modifier.size(48.dp).clip(SS.Md), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        else HueBox((r.title.hashCode() and 0xffff) % 360, Modifier.size(48.dp), SS.Md)
                        Column(Modifier.weight(1f)) {
                            Txt(r.title, ST.TitleMd)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Txt("${r.channel} · ${formatTime(r.durationSec)}", ST.LabelMd, SC.OnSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
                                if (inJam && notInLibrary) {
                                    Box(Modifier.clip(SS.Full).background(SC.SurfaceHigh).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                        Txt("Not in Jam", ST.LabelSm, SC.OnSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (inJam && notInLibrary) {
                            Pill(
                                text = if (requested) "Requested" else "Request",
                                onClick = { if (!requested) onRequest(r) },
                                kind = if (requested) 1 else 0,
                                height = 32.dp,
                                hPad = 12.dp,
                                textStyle = ST.LabelSm,
                            )
                        }
                        MoreBtn("More options for ${r.title}") { onYtMenu(r) }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onChange)
    }
    val focused by src.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.Surface)
            .then(if (focused) Modifier.border(2.dp, SC.Primary, SS.Full) else Modifier)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MIcon("search", 20.dp, SC.OnSurfaceVariant)
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Txt("Songs, artists, or YouTube...", ST.BodyLg, SC.OnSurfaceVariant)
            BasicTextField(
                value, onChange, singleLine = true, interactionSource = src,
                textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onChange(value) }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) Box(Modifier.size(40.dp).tap({ onChange("") }, 0.9f, desc = "Clear search"), contentAlignment = Alignment.Center) { MIcon("close", 20.dp, SC.OnSurfaceVariant) }
        Box(Modifier.size(40.dp).tap({
            val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Search Soundly")
            runCatching { voice.launch(i) }
        }, 0.9f, desc = "Voice search"), contentAlignment = Alignment.Center) { MIcon("mic", 20.dp, SC.OnSurfaceVariant) }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun SearchPreview() = SoundlyTheme {
    SearchContent("kiasmos", {}, Demo.genres.map { com.zemx.soundly.data.Category(it, 0, 200) }, listOf(Demo.afterglow, Demo.looped), Demo.ytResults, {}, { _, _ -> }, {}, {})
}
