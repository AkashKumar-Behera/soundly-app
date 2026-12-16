package com.zemx.soundly.ui.screens

import com.zemx.soundly.SoundlyApp
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.lazy.items
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.zemx.soundly.data.createBlendPlaylist
import com.zemx.soundly.data.friends
import com.zemx.soundly.nav.Routes
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme
import kotlinx.coroutines.launch

private fun sorted(list: List<Playlist>, how: String) = when (how) {
    "alpha" -> list.sortedBy { it.title.lowercase() }
    "count" -> list.sortedByDescending { it.songCount }
    else -> list
}

@Composable
fun LibraryScreen(vm: AppVm, go: (String) -> Unit) {
    val state = rememberLazyGridState()
    ScrollTopEffect(vm, Routes.Library, state)
    val saved by vm.offline.songs.collectAsState()
    val bytes by vm.offline.usedBytes.collectAsState()
    var importOpen by remember { mutableStateOf(false) }
    var blendOpen by remember { mutableStateOf(false) }
    val lists = sorted(vm.playlists, vm.libSort)
    LibraryContent(
        playlists = lists, live = vm.live, likedCount = vm.likes.size, grid = vm.libGrid, sort = vm.libSort, state = state,
        downloadsText = "${saved.size} offline songs · ${formatBytes(bytes)}" + SoundlyApp.instance.songCache.songs.collectAsState().value.size.let { if (it > 0) " · $it cached" else "" },
        onDownloads = { go(Routes.Storage) }, onPlaylist = { go(Routes.playlist(it.id)) }, onLiked = { go(Routes.playlist("liked")) },
        onSearch = { go(Routes.Search) }, onNew = { vm.createPlaylistOpen = true }, onImport = { importOpen = true }, onSpotify = { vm.spotifyOpen = true },
        onGrid = vm::updateLibGrid, onSort = vm::updateLibSort, onGo = go, initiallyOpen = false, showWrapped = vm.user.isAdmin || com.zemx.soundly.util.WrappedWindow.openYear() != null,
        onBlend = { blendOpen = true },
    )
    if (vm.spotifyOpen) SpotifyImportSheet(vm, onDismiss = { vm.spotifyOpen = false }, onOpen = { vm.spotifyOpen = false; go(Routes.playlist(it)) })
    if (importOpen) ImportSheet(vm, onDismiss = { importOpen = false }, onOpen = { importOpen = false; go(Routes.playlist(it)) })
    if (blendOpen) BlendFriendPickerSheet(vm, onDismiss = { blendOpen = false }, onOpen = { blendOpen = false; go(Routes.playlist(it)) })
}

@Composable
fun LibraryContent(
    playlists: List<Playlist>, live: Boolean, likedCount: Int, grid: Boolean, sort: String, state: LazyGridState, downloadsText: String,
    onDownloads: () -> Unit, onPlaylist: (Playlist) -> Unit, onLiked: () -> Unit, onSearch: () -> Unit, onNew: () -> Unit, onImport: () -> Unit, onSpotify: () -> Unit = {},
    onGrid: (Boolean) -> Unit, onSort: (String) -> Unit, onGo: (String) -> Unit, initiallyOpen: Boolean = false, showWrapped: Boolean = false,
    onBlend: () -> Unit = {},
) {
    var menuOpen by rememberSaveable { mutableStateOf(initiallyOpen) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("soundly_lib_sections", android.content.Context.MODE_PRIVATE) }
    var myOpen by remember { mutableStateOf(prefs.getBoolean("my_open", true)) }
    var pubOpen by remember { mutableStateOf(prefs.getBoolean("pub_open", true)) }
    val myPlaylists = remember(playlists) { playlists.filter { it.isOwner || !it.isPublic } }
    val publicPlaylists = remember(playlists) { playlists.filter { !it.isOwner && it.isPublic } }
    val menu = listOf(
        MenuEntry("Sort: recently added", "schedule", { onSort("recent") }, sort == "recent"),
        MenuEntry("Sort: A to Z", "sort_by_alpha", { onSort("alpha") }, sort == "alpha"),
        MenuEntry("Sort: most songs", "format_list_numbered", { onSort("count") }, sort == "count"),
        MenuEntry(if (grid) "Show as list" else "Show as grid", if (grid) "view_list" else "grid_view", { onGrid(!grid) }),
        MenuEntry("Create playlist", "playlist_add", onNew),
        MenuEntry("Import YouTube playlist", "download", onImport),
        MenuEntry("Import Spotify playlist", "download", onSpotify),
    )
    val chips = buildList { add("Artists" to Routes.Artists); add("History" to Routes.History); add("Requests" to Routes.Requests); if (showWrapped) add("Wrapped" to Routes.Wrapped) }
    Box(Modifier.fillMaxSize()) {
        val cols = if (grid) (if (isLandscape()) 4 else 2) else 1
        LazyVerticalGrid(
            GridCells.Fixed(cols), Modifier.fillMaxSize(), state,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 180.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(if (grid) 20.dp else 0.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.layoutBleedX(24.dp)) { LargeHeader("Library", end = { Row { IconBtn("search", "Search library", onSearch); MoreMenu("Library options", menu, tint = SC.OnSurface) } }) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(chips.size) { i ->
                            val (t, r) = chips[i]
                            Pill(t, { onGo(r) }, kind = 2, height = 40.dp, hPad = 18.dp, textStyle = ST.LabelLg)
                        }
                        item {
                            Pill("Blend", onBlend, kind = 1, height = 40.dp, hPad = 18.dp, textStyle = ST.LabelLg)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(SS.Lg).background(SC.Surface).tap(onDownloads, 0.98f).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(SS.Md).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) { MIcon("download_done", 20.dp, SC.Primary) }
                            Column {
                                Txt("Downloads", ST.TitleMd)
                                Txt(downloadsText, ST.LabelMd, SC.OnSurfaceVariant)
                            }
                        }
                        MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(SS.Lg).background(SC.Surface).tap(onLiked, 0.98f).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            HueBox(340, Modifier.size(40.dp), SS.Md, icon = "favorite")
                            Column { Txt("Liked Songs", ST.TitleMd); Txt(if (live) songCountText(likedCount) else "Playlist", ST.LabelMd, SC.OnSurfaceVariant) }
                        }
                        MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(SS.Md).tap({
                            myOpen = !myOpen
                            prefs.edit().putBoolean("my_open", myOpen).apply()
                        }).padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle("My playlists (${myPlaylists.size})")
                        MIcon(if (myOpen) "expand_less" else "expand_more", 20.dp, SC.OnSurfaceVariant)
                    }
                    if (playlists.isEmpty()) EmptyBlock("queue_music", "No playlists yet", "Create one to start collecting songs.", "New playlist", onNew)
                }
            }
            if (myOpen) {
                if (grid) items(myPlaylists, key = { "my_${it.id}" }) { pl ->
                    Column(Modifier.animateItem().tap({ onPlaylist(pl) }, 0.96f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaylistCover(pl, Modifier.fillMaxWidth().aspectRatio(1f), SS.Lg)
                        Column { Txt(pl.title, ST.TitleMd); Txt("Playlist · ${songCountText(pl.songCount)}", ST.LabelMd, SC.OnSurfaceVariant) }
                    }
                } else items(myPlaylists, key = { "my_${it.id}" }) { pl ->
                    Column(Modifier.animateItem()) {
                        Divider()
                        PlaylistRow(pl, "Playlist · ${songCountText(pl.songCount)}", { onPlaylist(pl) })
                    }
                }
            }
            if (publicPlaylists.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp).clip(SS.Md).tap({
                            pubOpen = !pubOpen
                            prefs.edit().putBoolean("pub_open", pubOpen).apply()
                        }).padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle("Public playlists (${publicPlaylists.size})")
                        MIcon(if (pubOpen) "expand_less" else "expand_more", 20.dp, SC.OnSurfaceVariant)
                    }
                }
                if (pubOpen) {
                    if (grid) items(publicPlaylists, key = { "pub_${it.id}" }) { pl ->
                        Column(Modifier.animateItem().tap({ onPlaylist(pl) }, 0.96f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlaylistCover(pl, Modifier.fillMaxWidth().aspectRatio(1f), SS.Lg)
                            Column { Txt(pl.title, ST.TitleMd); Txt("Public · ${songCountText(pl.songCount)}", ST.LabelMd, SC.OnSurfaceVariant) }
                        }
                    } else items(publicPlaylists, key = { "pub_${it.id}" }) { pl ->
                        Column(Modifier.animateItem()) {
                            Divider()
                            PlaylistRow(pl, "Public · ${songCountText(pl.songCount)}", { onPlaylist(pl) })
                        }
                    }
                }
            }
        }
        // FAB menu
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 24.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimatedVisibility(menuOpen, enter = fadeIn(tween(160)) + scaleIn(tween(200), 0.8f), exit = fadeOut(tween(120)) + scaleOut(tween(140), 0.8f)) {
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

/** Lets a header drawn for full width sit inside a padded grid. */
private fun Modifier.layoutBleedX(pad: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.layout { m, c ->
        val w = c.maxWidth + (pad * 2).roundToPx()
        val p = m.measure(c.copy(minWidth = w, maxWidth = w))
        layout(c.maxWidth, p.height) { p.place(-pad.roundToPx(), 0) }
    },
)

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

fun formatBytes(b: Long): String = when {
    b >= 1L shl 30 -> String.format("%.1f GB", b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> String.format("%.0f MB", b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> String.format("%.0f KB", b / 1024.0)
    else -> "$b B"
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BlendFriendPickerSheet(vm: AppVm, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var friends by remember { mutableStateOf<List<com.zemx.soundly.data.FriendUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        loading = true
        friends = runCatching { vm.api.friends() }.getOrDefault(emptyList())
        loading = false
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SC.Surface,
        shape = SS.SheetTop,
        scrimColor = SC.Scrim.copy(alpha = 0.6f),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Txt("Create a Blend", ST.HeadlineMd)
            Txt("Pick a friend to mix both of your top and liked songs into a shared 50-song playlist.", ST.BodyMd, SC.OnSurfaceVariant)
            if (loading) {
                Txt("Loading friends...", ST.BodyMd, SC.OnSurfaceVariant)
            } else if (friends.isEmpty()) {
                Txt("Follow a friend first to create a Blend.", ST.BodyMd, SC.OnSurfaceVariant)
            } else {
                friends.forEach { f ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(SS.Lg)
                            .background(SC.SurfaceHigh)
                            .tap({
                                if (creating) return@tap
                                creating = true
                                scope.launch {
                                    val pid = runCatching { vm.api.createBlendPlaylist(f.id) }.getOrNull()
                                    if (pid != null) {
                                        vm.say("Blend playlist ready")
                                        onOpen(pid)
                                    } else {
                                        vm.say("Could not create Blend")
                                        creating = false
                                    }
                                }
                            })
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(f.name, f.avatarUrl, Modifier.size(40.dp), hue = (f.name.hashCode() and 0xffff) % 360)
                        Column(Modifier.weight(1f)) {
                            Txt(f.name, ST.TitleMd, maxLines = 1)
                            Txt(if (f.mutual) "Mutual friend" else "Following", ST.LabelSm, SC.OnSurfaceVariant)
                        }
                        MIcon("auto_awesome", 20.dp, SC.Primary)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun LibraryPreview() = SoundlyTheme {
    LibraryContent(Demo.playlists, false, 0, false, "recent", rememberLazyGridState(), "0 offline songs · 0 B", {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, initiallyOpen = true)
}
