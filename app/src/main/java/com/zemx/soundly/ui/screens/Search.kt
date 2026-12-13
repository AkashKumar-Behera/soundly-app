package com.zemx.soundly.ui.screens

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
fun SearchScreen(vm: AppVm, onGenre: (String) -> Unit, onSongMenu: (Song) -> Unit) {
    SearchContent(
        query = vm.query, onQuery = vm::onQuery, genres = vm.genres, songs = vm.searchSongs, yt = vm.ytResults,
        onGenre = onGenre,
        onPlay = { list, i -> vm.player.play(list, i, "Search") },
        onMenu = onSongMenu,
        onRequest = vm::requestSong,
        playingId = vm.player.ui.value.song?.id,
    )
}

@Composable
fun SearchContent(
    query: String, onQuery: (String) -> Unit, genres: List<String>, songs: List<Song>, yt: List<YtResult>,
    onGenre: (String) -> Unit, onPlay: (List<Song>, Int) -> Unit, onMenu: (Song) -> Unit, onRequest: (YtResult) -> Unit, playingId: String? = null,
) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Search", ST.DisplayLgMobile)
                    IconBtn("more_vert", "Search options", {}, Modifier.padding(end = 0.dp), tint = SC.OnSurfaceVariant)
                }
                SearchField(query, onQuery)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SectionTitle("Browse genres")
                genres.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { g ->
                            Row(
                                Modifier.weight(1f).heightIn(min = 56.dp).clip(SS.Lg).background(SC.Surface).tap({ onGenre(g) }, 0.95f).padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Txt(g, ST.TitleMd, modifier = Modifier.weight(1f))
                                MIcon("chevron_right", 18.dp, SC.OnSurfaceVariant)
                            }
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Soundly library")
                if (songs.isEmpty()) Txt("No songs match that yet.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(vertical = 16.dp))
            }
        }
        items(songs.size) { i ->
            val s = songs[i]
            Column(Modifier.padding(horizontal = 24.dp)) {
                if (i > 0) Divider()
                SongRow(s, { onPlay(songs, i) }, subtitle = "${s.artist} · Song", active = s.id == playingId) {
                    if (i == 0) Box(Modifier.size(48.dp).clip(SS.Morph).background(SC.Primary).tap({ onPlay(songs, i) }, 0.9f, desc = "Play ${s.title}"), contentAlignment = Alignment.Center) {
                        MIcon("play_arrow", 24.dp, SC.OnPrimary, filled = true)
                    } else MoreBtn("More options for ${s.title}") { onMenu(s) }
                }
            }
        }
        if (yt.isNotEmpty()) {
            item { Column(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp)) { SectionTitle("YouTube") } }
            items(yt) { r ->
                Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (r.thumbnail.isNotBlank()) coil.compose.AsyncImage(r.thumbnail, r.title, Modifier.size(48.dp).clip(SS.Md), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        else HueBox((r.title.hashCode() and 0xffff) % 360, Modifier.size(48.dp), SS.Md)
                        Column(Modifier.weight(1f)) {
                            Txt(r.title, ST.TitleMd)
                            Txt("${r.channel} · ${formatTime(r.durationSec)}", ST.LabelMd, SC.OnSurfaceVariant)
                        }
                    }
                    val label = when { r.songId != null -> "In library"; r.requestStatus != null -> "Requested"; else -> "Request song" }
                    Box(Modifier.padding(start = 16.dp)) {
                        Pill(label, { if (r.songId == null && r.requestStatus == null) onRequest(r) }, kind = 2, hPad = 16.dp, textStyle = ST.LabelMd)
                    }
                }
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit) {
    val src = remember { MutableInteractionSource() }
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
        Box(Modifier.size(40.dp).tap({ onChange("") }, 0.9f, desc = "Clear search"), contentAlignment = Alignment.Center) { MIcon("close", 20.dp, SC.OnSurfaceVariant) }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun SearchPreview() = SoundlyTheme {
    SearchContent("kiasmos", {}, Demo.genres, listOf(Demo.afterglow, Demo.looped), Demo.ytResults, {}, { _, _ -> }, {}, {})
}
