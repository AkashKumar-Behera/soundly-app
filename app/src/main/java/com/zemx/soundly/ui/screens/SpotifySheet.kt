package com.zemx.soundly.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.SpotifyFetch
import com.zemx.soundly.data.SpotifyPlaylist
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.util.SpotifyImport
import com.zemx.soundly.util.SpotifyTrack
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private class Matched(val track: SpotifyTrack, val song: Song?, val uncertain: Boolean = false)

private fun mmss(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)

/** Paste a public Spotify playlist link: tracks are read, matched against Soundly, then the matched ones become a playlist and chosen missing ones are requested. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyImportSheet(vm: AppVm, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    var link by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var read by remember { mutableStateOf<SpotifyPlaylist?>(null) }
    var results by remember { mutableStateOf<List<Matched>?>(null) }
    var request by remember { mutableStateOf(setOf<Int>()) }
    var skip by remember { mutableStateOf(setOf<Int>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt("Import a Spotify playlist", ST.HeadlineMd)
            @Composable fun input(value: String, hint: String, onChange: (String) -> Unit) = Box(Modifier.fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Txt(hint, ST.BodyLg, SC.OnSurfaceVariant)
                BasicTextField(value, onChange, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
            }
            err?.let { Txt(it, ST.LabelMd, SC.Error, maxLines = 3) }
            val res = results
            if (res == null) {
                Txt("Paste a public playlist link. No Spotify account is needed.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
                input(link, "https://open.spotify.com/playlist/…") { link = it; err = null }
                status?.let { Txt(it, ST.LabelMd, SC.Primary) }
                Pill(if (busy) "Working…" else "Find songs", {
                    if (busy) return@Pill
                    val id = SpotifyImport.playlistId(link)
                    if (id == null) { err = "That does not look like a Spotify playlist link"; return@Pill }
                    busy = true; err = null; status = "Reading the playlist…"
                    scope.launch {
                        try {
                            val pl = SpotifyFetch.load(id); read = pl; if (name.isBlank()) name = pl.name
                            status = "${pl.note} Matching with Soundly…"
                            val gate = Semaphore(4); var done = 0
                            val out = coroutineScope {
                                pl.tracks.map { t ->
                                    async {
                                        gate.withPermit {
                                            val c = runCatching { vm.api.search(SpotifyImport.query(t)) }.getOrDefault(emptyList())
                                            val p = SpotifyImport.pick(t, c, { it.title }, { it.artist }, { it.durationSec })
                                            done++; status = "${pl.note} Matched $done of ${pl.tracks.size}…"
                                            Matched(t, p?.item, p?.uncertain == true)
                                        }
                                    }
                                }.awaitAll()
                            }
                            results = out; request = emptySet(); skip = out.withIndex().filter { it.value.uncertain }.map { it.index }.toSet(); status = null
                        } catch (e: Exception) { err = e.message?.takeIf { it.length < 90 } ?: "Could not read that playlist"; status = null }
                        busy = false
                    }
                }, Modifier.fillMaxWidth())
            } else {
                val found = res.withIndex().filter { it.value.song != null && it.index !in skip }.map { it.value }
                val maybe = res.withIndex().filter { it.value.uncertain }
                val missing = res.withIndex().filter { it.value.song == null }
                Txt("${read?.note ?: ""} ${found.size} matched, ${maybe.size} to confirm, ${missing.size} not found.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
                input(name, "Playlist name") { name = it }
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    res.withIndex().filter { it.value.song != null }.forEach { (i, m) ->
                        val off = i in skip
                        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).then(if (m.uncertain) Modifier.tap({ skip = if (off) skip - i else skip + i }, 0.99f) else Modifier), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            MIcon(if (m.uncertain) (if (off) "check_box_outline_blank" else "check_box") else "check_circle", 20.dp, if (off) SC.OnSurfaceVariant else SC.Primary, filled = !off)
                            Column(Modifier.weight(1f)) {
                                Txt(m.song!!.title, ST.TitleMd)
                                Txt("${m.song.artist} · ${mmss(m.song.durationSec)} vs Spotify ${mmss(m.track.durationSec)}" + if (m.uncertain) " · check this one" else "", ST.LabelMd, if (m.uncertain) SC.Error else SC.OnSurfaceVariant, maxLines = 2)
                            }
                        }
                    }
                    if (missing.isNotEmpty()) Txt("Not found. Tick the ones to request.", ST.LabelLg, SC.OnSurfaceVariant, Modifier.padding(vertical = 8.dp))
                    missing.forEach { (i, m) ->
                        val on = i in request
                        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).tap({ request = if (on) request - i else request + i }, 0.99f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            MIcon(if (on) "check_box" else "check_box_outline_blank", 20.dp, if (on) SC.Primary else SC.OnSurfaceVariant, filled = on)
                            Column(Modifier.weight(1f)) { Txt(m.track.title, ST.TitleMd); Txt(m.track.artists.joinToString(", "), ST.LabelMd, SC.OnSurfaceVariant) }
                        }
                    }
                }
                status?.let { Txt(it, ST.LabelMd, SC.Primary) }
                Pill(if (busy) "Importing…" else "Create playlist with ${found.size} songs" + if (request.isNotEmpty()) " and request ${request.size}" else "", {
                    if (busy || found.isEmpty() && request.isEmpty()) return@Pill
                    busy = true; err = null
                    scope.launch {
                        try {
                            var openId: String? = null
                            if (found.isNotEmpty()) {
                                val id = vm.api.createPlaylist(name.ifBlank { "Spotify import" })
                                found.forEach { m -> runCatching { vm.api.addToPlaylist(id, m.song!!.id) } }
                                openId = id
                            }
                            var asked = 0
                            request.sorted().forEach { i ->
                                val t = res[i].track
                                runCatching { vm.api.ytSearch(t.title + " " + (t.artists.firstOrNull() ?: "")).firstOrNull()?.let { vm.api.request(it); asked++ } }
                            }
                            vm.refreshPlaylists(); vm.refreshRequests()
                            vm.say("Imported ${found.size} songs" + if (asked > 0) ", requested $asked" else "", if (openId != null) "Open" else null)
                            if (openId != null) onOpen(openId) else onDismiss()
                        } catch (e: Exception) { err = "Import failed. Check your connection and try again." }
                        busy = false
                    }
                }, Modifier.fillMaxWidth())
                Pill("Start over", { results = null; read = null }, Modifier.fillMaxWidth(), kind = 1)
            }
        }
    }
}
