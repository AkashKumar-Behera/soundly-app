package com.zemx.soundly.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.HistoryItem
import com.zemx.soundly.data.RequestJob
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.UserInfo
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme

@Composable
private fun Frame(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize().background(SC.Graphite), contentPadding = PaddingValues(bottom = 32.dp), content = content)
}

/** `-mx-3` inside a 24dp padded column: the 48dp buttons start 12dp from the screen edge. */
private fun Modifier.bleed(): Modifier = this.layout { m, c ->
    val w = c.maxWidth + 24.dp.roundToPx()
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-12.dp.roundToPx(), 0) }
}

// ---------- Profile ----------
@Composable
fun ProfileScreen(vm: AppVm, onBack: () -> Unit, onSettings: () -> Unit, onMenu: (Song) -> Unit) {
    ProfileContent(vm.user, vm.playlists.size, vm.likes.size, vm.history, onBack, onSettings, onPlay = { vm.player.play(listOf(it), 0, "Listening history") }, onMenu = onMenu, live = vm.live)
}

@Composable
fun ProfileContent(user: UserInfo, playlists: Int, likes: Int, history: List<HistoryItem>, onBack: () -> Unit, onSettings: () -> Unit, onPlay: (Song) -> Unit, onMenu: (Song) -> Unit, live: Boolean) {
    Frame {
        item { TopRow(Modifier.statusBarsPadding().padding(top = 16.dp), start = { BackBtn(onBack) }, end = { IconBtn("settings", "Settings", onSettings) }) }
        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(user.name, user.avatarUrl, Modifier.size(80.dp), hue = 150)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(user.name, ST.HeadlineLg)
                        Txt(if (live) "@${user.email.substringBefore('@')} · ${user.role.replaceFirstChar { it.uppercase() }}" else "@akash · Soundly Hi-Fi", ST.LabelMd, SC.OnSurfaceVariant)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(playlists.toString(), "Playlists", Modifier.weight(1f))
                    Stat(if (live) likes.toString() else "48", if (live) "Liked" else "Followers", Modifier.weight(1f))
                    Stat(if (live) history.size.toString() else "38h", if (live) "Recent plays" else "This month", Modifier.weight(1f), highlight = true)
                }
                SectionTitle("Listening history")
            }
        }
        if (history.isEmpty()) item { Txt("Nothing played yet.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) }
        itemsIndexed(history) { i, h ->
            Column(Modifier.padding(horizontal = 24.dp)) {
                if (i > 0) Divider()
                SongRow(h.song, { onPlay(h.song) }, subtitle = "${h.song.artist} · ${h.whenText}") { MoreBtn("Song options") { onMenu(h.song) } }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier, highlight: Boolean = false) {
    Column(modifier.clip(SS.Lg).background(SC.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Txt(value, ST.HeadlineMd, if (highlight) SC.Primary else SC.OnSurface)
        Txt(label, ST.LabelMd, SC.OnSurfaceVariant)
    }
}

// ---------- Settings ----------
@Composable
fun SettingsScreen(vm: AppVm, onBack: () -> Unit, onSignIn: () -> Unit, onGallery: () -> Unit) {
    SettingsContent(
        dynamic = vm.dynamicColor, onDynamic = vm::updateDynamic, onBack = onBack,
        account = if (vm.live) "${vm.user.email.ifBlank { vm.user.name }} · ${vm.user.role}" else "Not signed in · demo data",
        storage = if (vm.wifiOnly) "Wi-Fi only" else "Any network", signedIn = vm.live,
        onTheme = { vm.toast = "Soundly is dark only" }, onAccount = { if (!vm.live) onSignIn() },
        onSignOut = { if (vm.live) vm.signOut() else onSignIn() }, onStorage = { vm.updateWifiOnly(!vm.wifiOnly) },
        onAudio = { vm.toast = "Streams play in the original quality of your library" },
        onNotifications = { vm.toast = "Notifications are managed in Android settings" },
        onAbout = onGallery, version = "Soundly 1.0 · Android ${android.os.Build.VERSION.RELEASE}",
    )
}

@Composable
fun SettingsContent(
    dynamic: Boolean, onDynamic: (Boolean) -> Unit, onBack: () -> Unit, account: String, storage: String, signedIn: Boolean,
    onTheme: () -> Unit, onAccount: () -> Unit, onSignOut: () -> Unit, onStorage: () -> Unit, onAudio: () -> Unit, onNotifications: () -> Unit,
    onAbout: () -> Unit, version: String,
) {
    Frame {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().bleed()) { BackBtn(onBack) }
                Txt("Settings", ST.DisplayLgMobile)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Txt("Theme", ST.LabelMd, SC.OnSurfaceVariant)
                    Row(Modifier.fillMaxWidth().clip(SS.Full), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ThemeSeg("dark_mode", "Dark", true, Modifier.weight(1f), RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50), onTheme)
                        ThemeSeg("light_mode", "Light", false, Modifier.weight(1f), RectangleShape, onTheme)
                        ThemeSeg("contrast", "System", false, Modifier.weight(1f), RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50), onTheme)
                    }
                }
                Row(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt("Dynamic colour", ST.TitleMd)
                        Txt("Tint player and controls from album art", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                    }
                    SoundlySwitch(dynamic, onDynamic, "Dynamic colour")
                }
                Column {
                    PrefRow("graphic_eq", "Audio quality", "Original files from the library", onAudio)
                    Divider()
                    PrefRow("download_for_offline", "Downloads and storage", "1.4 GB used · $storage", onStorage)
                    Divider()
                    PrefRow("notifications", "Notifications", "New releases & Jam invites", onNotifications)
                    Divider()
                    PrefRow("person", "Account", account, onAccount)
                    Divider()
                    PrefRow("info", "About", version, onAbout)
                    Divider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(onSignOut, 0.98f).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        MIcon(if (signedIn) "logout" else "login", 24.dp, if (signedIn) SC.Error else SC.Primary)
                        Txt(if (signedIn) "Log out" else "Sign in", ST.TitleMd, if (signedIn) SC.Error else SC.Primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSeg(icon: String, label: String, selected: Boolean, modifier: Modifier, shape: Shape, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(shape).background(if (selected) SC.Primary else SC.SurfaceHigh).tap(onClick, 0.98f),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (selected) SC.OnPrimary else SC.OnSurfaceVariant
        MIcon(icon, 18.dp, c, filled = selected)
        Txt(label, ST.LabelLg, c)
    }
}

@Composable
private fun PrefRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(onClick, 0.99f).padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            MIcon(icon, 24.dp, SC.OnSurfaceVariant)
            Column {
                Txt(title, ST.TitleMd)
                Txt(subtitle, ST.LabelMd, SC.OnSurfaceVariant)
            }
        }
        MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant)
    }
}

// ---------- Downloads ----------
@Composable
fun DownloadsScreen(vm: AppVm, onBack: () -> Unit, onBrowse: () -> Unit) {
    DownloadsContent(!vm.live, vm.offlineMode, vm::updateOffline, onBack, onBrowse, onPlay = { vm.player.play(Demo.songs, 0, "Downloads") })
}

@Composable
fun DownloadsContent(hasDemo: Boolean, offline: Boolean, onOffline: (Boolean) -> Unit, onBack: () -> Unit, onBrowse: () -> Unit, onPlay: () -> Unit) {
    Frame {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().bleed(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BackBtn(onBack); IconBtn("more_vert", "More options", {})
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Column {
                        Txt("Downloads", ST.DisplayLgMobile)
                        Txt(if (hasDemo) "42 songs · 1.4 GB offline" else "0 songs · 0 MB offline", ST.LabelMd, SC.OnSurfaceVariant, Modifier.padding(top = 4.dp))
                    }
                    SplitPlay(onPlay)
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Txt("Offline mode", ST.TitleMd)
                            Txt("Play only downloaded music", ST.LabelMd, SC.OnSurfaceVariant)
                        }
                        SoundlySwitch(offline, onOffline, "Offline mode")
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Txt("Cache storage", ST.LabelMd, SC.OnSurfaceVariant)
                            Txt(if (hasDemo) "1.4 GB / 8.0 GB" else "0 MB / 8.0 GB", ST.MonoSm)
                        }
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(SC.SurfaceHighest)) {
                            Box(Modifier.fillMaxWidth(if (hasDemo) 0.18f else 0.001f).fillMaxHeight().clip(CircleShape).background(SC.Primary))
                        }
                    }
                }
                if (hasDemo) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Saved for offline")
                    Demo.downloads.forEachIndexed { i, (title, sub, hue) ->
                        if (i > 0) Divider()
                        MediaRow(title, sub, cover = { HueBox(hue, Modifier.size(48.dp), SS.Md) }) { MIcon("download_done", 20.dp, SC.Primary) }
                    }
                } else EmptyBlock("download_for_offline", "No downloads yet", "Save albums and playlists to listen on flights or offline.", "Browse playlists", onBrowse)
            }
        }
    }
}

// ---------- Song requests ----------
@Composable
fun RequestsScreen(vm: AppVm, onBack: () -> Unit, onNew: () -> Unit) {
    LaunchedEffect(Unit) {
        while (true) { vm.refreshRequests(); kotlinx.coroutines.delay(5000) }
    }
    RequestsContent(vm.requests, onBack, onNew, onPlay = { r ->
        val song = r.songId?.let { vm.songById(it) }
        if (song != null) vm.player.play(listOf(song), 0, "Requests") else vm.toast = "Find it in Search"
    })
}

@Composable
fun RequestsContent(requests: List<RequestJob>, onBack: () -> Unit, onNew: () -> Unit, onPlay: (RequestJob) -> Unit) {
    Frame {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().bleed(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BackBtn(onBack); IconBtn("add", "New song request", onNew, tint = SC.Primary)
                }
                Txt("Song requests", ST.DisplayLgMobile)
                Txt("YouTube imports added to your Soundly library", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 2)
            }
        }
        if (requests.isEmpty()) item { Box(Modifier.padding(horizontal = 24.dp)) { EmptyBlock("download_for_offline", "No requests yet", "Search YouTube and request a song to add it to your library.", "Search songs", onNew) } }
        itemsIndexed(requests) { i, r ->
            Box(Modifier.padding(horizontal = 24.dp).padding(top = if (i == 0) 8.dp else 16.dp)) { RequestCard(r, onPlay) }
        }
    }
}

@Composable
private fun RequestCard(r: RequestJob, onPlay: (RequestJob) -> Unit) {
    val active = r.status == "downloading" || r.status == "uploading"
    Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                HueBox((r.title.hashCode() and 0xffff) % 360, Modifier.size(56.dp), SS.Md)
                Column {
                    Txt(r.title, ST.TitleMd)
                    Txt("${r.channel} · YouTube", ST.LabelMd, SC.OnSurfaceVariant)
                }
            }
            when {
                r.status == "done" -> Box(Modifier.size(48.dp).clip(SS.Morph).background(SC.Primary).tap({ onPlay(r) }, 0.9f, desc = "Play ${r.title}"), contentAlignment = Alignment.Center) { MIcon("play_arrow", 24.dp, SC.OnPrimary, filled = true) }
                active -> Txt("${r.progress ?: 0}%", ST.MonoSm, SC.Primary)
                else -> IconBtn("close", "Cancel request", {}, tint = SC.OnSurfaceVariant, iconSize = 20.dp)
            }
        }
        if (active) SquiggleProgress((r.progress ?: 0) / 100f, SC.Primary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            when (r.status) {
                "done" -> StatusChip("Ready in library", "check_circle", SC.Primary.copy(alpha = 0.2f), SC.Primary)
                "downloading", "uploading" -> StatusChip("Importing audio", "downloading", SC.SurfaceHigh, SC.OnSurface, SC.Primary)
                "queued" -> StatusChip("Queued", "schedule", SC.SurfaceHigh, SC.OnSurfaceVariant)
                "pending_approval" -> StatusChip("Waiting for approval", "hourglass_top", SC.SurfaceHigh, SC.OnSurfaceVariant)
                else -> StatusChip(if (r.status == "rejected") "Rejected" else "Failed", "error", SC.ErrorContainer, SC.OnErrorContainer)
            }
            Txt(
                when {
                    active -> r.etaSec?.let { "Est. ${it}s left" } ?: "Working…"
                    r.status == "queued" -> "Position #${(r.ahead ?: 0) + 1}"
                    else -> r.createdAt.takeIf { it.length < 12 } ?: ""
                },
                ST.LabelMd, SC.OnSurfaceVariant,
            )
        }
    }
}

// ---------- Empty & loading gallery ----------
@Composable
fun StatesScreen(onBack: () -> Unit) {
    Frame {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().bleed()) { BackBtn(onBack) }
                Txt("Empty & loading", ST.DisplayLgMobile, maxLines = 2)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                LoadingCard("Syncing your library", "Fetching playlists and offline tracks")
                EmptyBlock("download_for_offline", "No downloads yet", "Save albums and playlists to listen on flights or offline.", "Browse playlists", {})
                EmptyBlock("queue_music", "This playlist is empty", "Search for tracks or import from YouTube to get started.", "Add songs", {}, primary = false)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun ProfilePreview() = SoundlyTheme { ProfileContent(Demo.user, 14, 0, Demo.history, {}, {}, {}, {}, false) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun SettingsPreview() = SoundlyTheme { SettingsContent(true, {}, {}, "akash@soundly.fm · Hi-Fi Plan", "Wi-Fi only", true, {}, {}, {}, {}, {}, {}, {}, "Soundly 1.0 · Android 16") }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun DownloadsPreview() = SoundlyTheme { DownloadsContent(true, false, {}, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun RequestsPreview() = SoundlyTheme { RequestsContent(Demo.requests, {}, {}, {}) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun StatesPreview() = SoundlyTheme { StatesScreen {} }
