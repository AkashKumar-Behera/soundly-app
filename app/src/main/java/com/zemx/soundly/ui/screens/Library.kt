package com.zemx.soundly.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.Playlist
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme

@Composable
fun LibraryScreen(vm: AppVm, onDownloads: () -> Unit, onPlaylist: (String) -> Unit, onSearch: () -> Unit, onRequests: () -> Unit) {
    LibraryContent(
        playlists = vm.playlists, demo = !vm.live, likedCount = vm.likes.size,
        onDownloads = onDownloads, onPlaylist = { onPlaylist(it.id) }, onSearch = onSearch,
        onNew = { vm.createPlaylistOpen = true }, onImport = onRequests,
    )
}

@Composable
fun LibraryContent(
    playlists: List<Playlist>, demo: Boolean, likedCount: Int,
    onDownloads: () -> Unit, onPlaylist: (Playlist) -> Unit, onSearch: () -> Unit, onNew: () -> Unit, onImport: () -> Unit,
    initiallyOpen: Boolean = true,
) {
    var menuOpen by rememberSaveable { mutableStateOf(initiallyOpen) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item { LargeHeader("Library", end = { IconBtn("search", "Search library", onSearch) }) }
            item {
                Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(SS.Lg).background(SC.Surface).tap(onDownloads, 0.98f).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(SS.Md).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) { MIcon("download_done", 20.dp, SC.Primary) }
                            Column {
                                Txt("Downloads", ST.TitleMd)
                                Txt(if (demo) "42 offline songs · 1.4 GB" else "$likedCount liked songs · offline soon", ST.LabelMd, SC.OnSurfaceVariant)
                            }
                        }
                        MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Playlists")
                        if (playlists.isEmpty()) EmptyBlock("queue_music", "No playlists yet", "Create one to start collecting songs.", "New playlist", onNew)
                    }
                }
            }
            items(playlists.size) { i ->
                val pl = playlists[i]
                Column(Modifier.padding(horizontal = 24.dp)) {
                    if (i > 0) Divider()
                    PlaylistRow(pl, "Playlist · ${songCountText(pl.songCount)}", { onPlaylist(pl) })
                }
            }
        }
        // FAB menu (expanded in the design)
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 36.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimatedVisibility(menuOpen, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FabItem("playlist_add", "New playlist") { menuOpen = false; onNew() }
                    FabItem("download", "Import") { menuOpen = false; onImport() }
                }
            }
            Box(Modifier.size(56.dp).clip(SS.Morph).background(SC.Primary).tap({ menuOpen = !menuOpen }, 0.9f, desc = if (menuOpen) "Close menu" else "Open menu"), contentAlignment = Alignment.Center) {
                MIcon(if (menuOpen) "close" else "add", 24.dp, SC.OnPrimary)
            }
        }
    }
}

@Composable
private fun FabItem(icon: String, label: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(SS.Full).background(SC.SurfaceHigh).tap(onClick, 0.95f).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MIcon(icon, 18.dp, SC.Primary)
        Txt(label, ST.LabelLg)
    }
}


@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun LibraryPreview() = SoundlyTheme {
    LibraryContent(Demo.playlists, true, 0, {}, {}, {}, {}, {})
}
