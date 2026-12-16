package com.zemx.soundly.ui.screens

import com.zemx.soundly.SoundlyApp
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.BuildConfig
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.Health
import com.zemx.soundly.data.HistoryItem
import com.zemx.soundly.data.RequestJob
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.UserInfo
import com.zemx.soundly.data.health
import com.zemx.soundly.nav.Routes
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.*

@Composable
internal fun Frame(content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize().background(SC.Graphite), contentPadding = PaddingValues(bottom = 180.dp), content = content)
}

// ---------- Profile ----------
@Composable
fun ProfileScreen(vm: AppVm, go: (String) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var avatarSheet by remember { mutableStateOf(false) }
    val pickAvatar = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) vm.uploadAvatar(ctx, uri) }
    ProfileContent(
        vm.user, vm.playlists.size, vm.likes.size, vm.history, onBack, onSettings = { go(Routes.Settings) },
        onPlay = { vm.player.play(listOf(it), 0, "Listening history") }, onMenu = { vm.optionsSong = it }, live = vm.live,
        onRequests = { go(Routes.Requests) }, onHistory = { go(Routes.History) }, onWrapped = { go(Routes.Wrapped) }, onAdmin = if (vm.user.isAdmin) ({ go(Routes.Admin) }) else null,
        showWrapped = vm.user.isAdmin || com.zemx.soundly.util.WrappedWindow.openYear() != null,
        onPlaylists = { go(Routes.Library) }, onLiked = { go(Routes.playlist("liked")) },
        onFriends = { vm.friendsOpen = true },
        friends = vm.friendsNow,
        onAvatarClick = if (vm.live && !vm.user.guest) ({ avatarSheet = true }) else null,
    )
    if (avatarSheet) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { avatarSheet = false },
            containerColor = SC.SurfaceHigh,
            shape = SS.Xl,
            title = { Txt("Profile picture", ST.HeadlineMd) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingRow("photo_library", "Choose from gallery", "Crop square and upload") {
                        avatarSheet = false
                        pickAvatar.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    SettingRow("refresh", "Reset to default", "Clear custom photo") {
                        avatarSheet = false
                        vm.resetAvatar()
                    }
                }
            },
            confirmButton = { Txt("Close", ST.LabelLg, SC.Primary, Modifier.tap({ avatarSheet = false }, 0.95f).padding(12.dp)) },
        )
    }
}

@Composable
fun ProfileContent(
    user: UserInfo, playlists: Int, likes: Int, history: List<HistoryItem>, onBack: () -> Unit, onSettings: () -> Unit, onPlay: (Song) -> Unit, onMenu: (Song) -> Unit, live: Boolean,
    onRequests: () -> Unit = {}, onHistory: () -> Unit = {}, onWrapped: () -> Unit = {}, onAdmin: (() -> Unit)? = null, showWrapped: Boolean = false,
    onPlaylists: () -> Unit = {}, onLiked: () -> Unit = {}, onFriends: () -> Unit = {}, friends: List<com.zemx.soundly.data.FriendNow> = emptyList(),
    onAvatarClick: (() -> Unit)? = null,
) {
    Frame {
        item { TopRow(Modifier.statusBarsPadding().padding(top = 16.dp), start = { BackBtn(onBack) }, end = { IconBtn("settings", "Settings", onSettings) }) }
        item {
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(80.dp).let { if (onAvatarClick != null) it.tap(onAvatarClick, 0.94f, desc = "Change profile picture") else it }) {
                        Avatar(user.name, user.avatarUrl, Modifier.size(80.dp), hue = 150)
                        if (onAvatarClick != null) {
                            Box(
                                Modifier.align(Alignment.BottomEnd).size(26.dp).clip(CircleShape).background(SC.Primary),
                                contentAlignment = Alignment.Center,
                            ) { MIcon("edit", 14.dp, SC.OnPrimary) }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(user.name, ST.HeadlineLg)
                            if (user.isPro || user.isAdmin) ProBadge()
                        }
                        Txt(if (live) (if (user.guest) "Guest" else "@${user.email.substringBefore('@')}") + " · ${user.role.replaceFirstChar { it.uppercase() }}${if (user.isPro) " · Pro" else ""}" else "@akash · Soundly Hi-Fi", ST.LabelMd, SC.OnSurfaceVariant)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(playlists.toString(), "Playlists", Modifier.weight(1f), onClick = onPlaylists)
                    Stat(likes.toString(), "Liked", Modifier.weight(1f), onClick = onLiked)
                    Stat(if (live && user.dailyLimit > 0) "${user.requestsToday}/${user.dailyLimit}" else history.size.toString(), "Requested", Modifier.weight(1f), highlight = true, onClick = onRequests)
                }
                Column {
                    SettingRow("download_for_offline", "Song requests", "Track what you asked for", onRequests)
                    Divider()
                    if (showWrapped) { SettingRow("auto_awesome", "Wrapped", "Your year, story style", onWrapped); Divider() }
                    SettingRow("history", "Listening history", "Everything you played", onHistory)
                    if (com.zemx.soundly.data.Friends.ENABLED && live) { Divider(); SettingRow("group", "Friends", "Follow people and see what they listen to", onFriends) }
                    if (onAdmin != null) { Divider(); SettingRow("admin_panel_settings", "Admin panel", "Queue, users, songs and settings", onAdmin) }
                }
                com.zemx.soundly.data.FriendsListeningPanel(friends, onPlay)
                SectionTitle("Recently played")
            }
        }
        if (history.isEmpty()) item { Txt("Nothing played yet.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) }
        itemsIndexed(history.take(15), contentType = { _, _ -> "song" }) { i, h ->
            Column(Modifier.padding(horizontal = 24.dp)) {
                if (i > 0) Divider()
                SongRow(h.song, { onPlay(h.song) }, subtitle = "${h.song.artist}${if (h.whenText.isNotBlank()) " · " + h.whenText else ""}") { MoreBtn("Song options") { onMenu(h.song) } }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier, highlight: Boolean = false, onClick: (() -> Unit)? = null) {
    Column(modifier.clip(SS.Lg).background(SC.Surface).tap(onClick, 0.96f, desc = label).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Txt(value, ST.HeadlineMd, if (highlight) SC.Primary else SC.OnSurface)
        Txt(label, ST.LabelMd, SC.OnSurfaceVariant)
    }
}

// ---------- Settings ----------
@Composable
fun SettingsScreen(vm: AppVm, go: (String) -> Unit, onBack: () -> Unit) {
    val saved by vm.offline.songs.collectAsState()
    val bytes by vm.offline.usedBytes.collectAsState()
    SettingsContent(
        mode = vm.themeMode, onMode = vm::updateTheme, dynamicStyle = vm.dynamicStyle, onDynamicStyle = vm::updateDynamicStyle, onBack = onBack,
        account = if (vm.live) "${vm.user.email.ifBlank { vm.user.name }} · ${vm.user.role}" else "Not signed in",
        storage = if (saved.isEmpty()) "Nothing saved · ${if (vm.wifiOnly) "Wi-Fi only" else "any network"}" else "${formatBytes(bytes)} used · ${saved.size} songs",
        signedIn = vm.live, autoplay = vm.autoplay, onAutoplay = vm::updateAutoplay, wifiOnly = vm.wifiOnly, onWifiOnly = vm::updateWifiOnly,
        offline = vm.offlineMode, onOffline = vm::updateOffline,
        shareActivity = vm.shareActivity, onShareActivity = vm::updateShareActivity,
        onAccount = { if (!vm.live) go(Routes.SignIn) else go(Routes.Profile) },
        onSignOut = { if (vm.live) vm.signOut() else go(Routes.SignIn) },
        onSpotify = { vm.spotifyOpen = true; go(Routes.Library) }, onPlayback = { vm.playbackOpen = true }, onAlarm = { vm.alarmOpen = true },
        onStorage = { go(Routes.Storage) }, onNotifications = { go(Routes.Notifications) }, onAbout = { go(Routes.About) },
        checkingUpdate = vm.checkingUpdate, onCheckUpdate = vm::checkForUpdateManual,
        onRequests = { go(Routes.Requests) }, onWrapped = { go(Routes.Wrapped) }, onHistory = { go(Routes.History) },
        showWrapped = vm.user.isAdmin || com.zemx.soundly.util.WrappedWindow.openYear() != null,
        onAdmin = if (vm.user.isAdmin) ({ go(Routes.Admin) }) else null,
        onPro = { go("pro") },
        isPro = vm.user.isPro || vm.user.isAdmin,
        version = "Soundly ${BuildConfig.VERSION_NAME} · Android ${android.os.Build.VERSION.RELEASE}",
    )
}

@Composable
fun SettingsContent(
    mode: ThemeMode, onMode: (ThemeMode) -> Unit, onBack: () -> Unit, account: String, storage: String, signedIn: Boolean,
    dynamicStyle: DynamicStyle = DynamicStyle.Classic, onDynamicStyle: (DynamicStyle) -> Unit = {},
    autoplay: Boolean = true, onAutoplay: (Boolean) -> Unit = {}, wifiOnly: Boolean = false, onWifiOnly: (Boolean) -> Unit = {}, offline: Boolean = false, onOffline: (Boolean) -> Unit = {},
    shareActivity: Boolean = false, onShareActivity: (Boolean) -> Unit = {},
    onAccount: () -> Unit, onSignOut: () -> Unit, onStorage: () -> Unit, onNotifications: () -> Unit, onAbout: () -> Unit, onSpotify: () -> Unit = {}, onPlayback: () -> Unit = {}, onAlarm: () -> Unit = {},
    checkingUpdate: Boolean = false, onCheckUpdate: () -> Unit = {},
    onRequests: () -> Unit = {}, onWrapped: () -> Unit = {}, onHistory: () -> Unit = {}, onAdmin: (() -> Unit)? = null, showWrapped: Boolean = false, onPro: () -> Unit = {}, isPro: Boolean = false, version: String,
) {
    Frame {
        item { PageHeader("Settings", onBack) }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                SettingRow("workspace_premium", "Soundly Pro", if (isPro) "Active · All perks unlocked" else "Icons, custom themes, bigger Jams & more", onPro, trailing = { ProBadge() })
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Txt("Theme", ST.TitleLg)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 24.dp)) {
                        items(ThemeMode.entries.size) { i -> val m = ThemeMode.entries[i]; ThemeCard(m, m == mode) { onMode(m) } }
                    }
                    Txt(mode.blurb, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                    if (mode == ThemeMode.Dynamic) {
                        Txt("Dynamic colour style", ST.TitleMd, modifier = Modifier.padding(top = 4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DynamicStyle.entries.forEach { ds ->
                                DynamicStyleCard(ds, ds == dynamicStyle, Modifier.weight(1f)) { onDynamicStyle(ds) }
                            }
                        }
                        Txt(dynamicStyle.blurb, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val seedPrefs = remember { ctx.getSharedPreferences("soundly_theme_seed", android.content.Context.MODE_PRIVATE) }
                        var seedHex by remember { mutableStateOf(seedPrefs.getString("custom_seed_hex", "#1DB954") ?: "#1DB954") }
                        val parsedSeed = com.zemx.soundly.ui.theme.parseHexColorOrNull(seedHex) ?: SC.Primary
                        Txt("Custom accent colour", ST.TitleMd, modifier = Modifier.padding(top = 6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            com.zemx.soundly.ui.theme.DynamicSeedPresets.forEach { (name, hex) ->
                                val c = com.zemx.soundly.ui.theme.parseHexColorOrNull(hex) ?: SC.Primary
                                val active = seedHex.equals(hex, ignoreCase = true)
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(c)
                                        .border(if (active) 2.5.dp else 1.dp, if (active) SC.OnSurface else SC.OutlineVariant, androidx.compose.foundation.shape.CircleShape)
                                        .tap({
                                            seedHex = hex
                                            seedPrefs.edit().putString("custom_seed_hex", hex).apply()
                                        }, desc = name),
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(SS.Md).background(parsedSeed).border(1.dp, SC.OutlineVariant, SS.Md))
                            Box(
                                Modifier.weight(1f).height(42.dp).clip(SS.Full).background(SC.SurfaceHigh)
                                    .border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                androidx.compose.foundation.text.BasicTextField(
                                    value = seedHex,
                                    onValueChange = { next ->
                                        if (next.length <= 7) {
                                            seedHex = next
                                            if (com.zemx.soundly.ui.theme.parseHexColorOrNull(next) != null) {
                                                seedPrefs.edit().putString("custom_seed_hex", next).apply()
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    textStyle = ST.BodyMd.copy(color = SC.OnSurface),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(SC.Primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                Column {
                    SettingRow("autoplay", "Autoplay", "Keep playing similar songs when the queue ends", trailing = { SoundlySwitch(autoplay, onAutoplay, "Autoplay") })
                    Divider()
                    SettingRow("wifi", "Download on Wi-Fi only", "Offline saves wait for Wi-Fi", trailing = { SoundlySwitch(wifiOnly, onWifiOnly, "Wi-Fi only downloads") })
                    Divider()
                    SettingRow("cloud_off", "Offline mode", "Only show songs saved on this device", trailing = { SoundlySwitch(offline, onOffline, "Offline mode") })
                    Divider()
                    SettingRow("group", "Share my listening activity", "Let followers see what you are listening to", trailing = {
                        SoundlySwitch(shareActivity, onShareActivity, "Share my listening activity")
                    })
                    Divider()
                    SettingRow("alarm", "Alarm", "Wake up to a song", onAlarm)
                    Divider()
                    SettingRow("equalizer", "Playback and sound", "Equalizer, fade between songs, streaming quality", onPlayback)
                    Divider()
                    SettingRow("download_for_offline", "Downloads and storage", storage, onStorage)
                    Divider()
                    SettingRow("download", "Import Spotify playlist", "Bring a public playlist into Soundly", onSpotify)
                    Divider()
                    SettingRow("notifications", "Notifications", "Requests, Jam invites, new songs", onNotifications)
                }
                Column {
                    SettingRow("download", "Song requests", "Status of what you asked for", onRequests)
                    Divider()
                    if (showWrapped) { SettingRow("auto_awesome", "Wrapped", "Your year in music", onWrapped); Divider() }
                    SettingRow("history", "Listening history", "Everything you played", onHistory)
                    if (onAdmin != null) { Divider(); SettingRow("admin_panel_settings", "Admin panel", "Manage Soundly", onAdmin) }
                }
                Column {
                    SettingRow("person", "Account", account, onAccount)
                    Divider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(if (checkingUpdate) null else onCheckUpdate, 0.98f).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MIcon("system_update", 24.dp, SC.Primary)
                        Column(Modifier.weight(1f)) {
                            Txt("Check for updates", ST.TitleMd)
                            Txt(if (checkingUpdate) "Checking…" else "Current: $version", ST.LabelMd, SC.OnSurfaceVariant)
                        }
                        if (checkingUpdate) LoadingBlob(size = 20.dp) else MIcon("chevron_right", 20.dp, SC.OnSurfaceVariant)
                    }
                    Divider()
                    SettingRow("info", "About", version, onAbout)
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

private fun palFor(m: ThemeMode): Pal = when (m) {
    ThemeMode.Dark -> DarkPal; ThemeMode.Amoled -> AmoledPal; ThemeMode.Halloween -> HalloweenPal; ThemeMode.Batman -> BatmanPal; ThemeMode.Christmas -> ChristmasPal
    ThemeMode.Dynamic -> dynamicPal(androidx.compose.ui.graphics.Color(0xFFE05A8A))
}

/** A miniature of the theme: its own background, panel, accent and a hint of its decor. */
@Composable
private fun ThemeCard(m: ThemeMode, selected: Boolean, onClick: () -> Unit) {
    val p = palFor(m)
    val border by animateColorAsState(if (selected) SC.Primary else SC.OutlineVariant, label = "themeBorder")
    Column(
        Modifier.width(132.dp).clip(SS.Lg).background(SC.Surface).border(if (selected) 2.dp else 1.dp, border, SS.Lg).tap(onClick, 0.95f, desc = "${m.label} theme").padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(84.dp).clip(SS.Md).background(p.graphite)) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth(0.6f).height(8.dp).clip(CircleShape).background(p.onSurface.copy(alpha = 0.85f)))
                Box(Modifier.fillMaxWidth(0.4f).height(6.dp).clip(CircleShape).background(p.onVariant.copy(alpha = 0.7f)))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(26.dp).clip(SS.Md).background(p.high))
                    Box(Modifier.size(26.dp).clip(SS.Md).background(p.surface))
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(20.dp).clip(CircleShape).background(p.primary), contentAlignment = Alignment.Center) { MIcon("play_arrow", 12.dp, p.onPrimary, filled = true) }
            val glyph = when (m) { ThemeMode.Halloween -> "🎃"; ThemeMode.Batman -> "🦇"; ThemeMode.Christmas -> "❄"; ThemeMode.Dynamic -> "✦"; else -> null }
            if (glyph != null) Txt(glyph, ST.TitleMd, p.primary, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt(m.label, ST.LabelLg, if (selected) SC.Primary else SC.OnSurface)
            if (selected) MIcon("check_circle", 16.dp, SC.Primary, filled = true)
        }
    }
}

/** Miniature live preview of each Dynamic colour sub-style (Single colour, Gradient mesh, Blurred art). */
@Composable
private fun DynamicStyleCard(ds: DynamicStyle, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val border by animateColorAsState(if (selected) SC.Primary else SC.OutlineVariant, label = "dsBorder")
    Column(
        modifier.clip(SS.Lg).background(SC.Surface).border(if (selected) 2.dp else 1.dp, border, SS.Lg).tap(onClick, 0.95f, desc = ds.label).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(54.dp).clip(SS.Md).background(SC.Graphite)) {
            when (ds) {
                DynamicStyle.Classic -> Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(SC.Primary.copy(alpha = 0.42f), SC.Graphite))))
                DynamicStyle.Gradient -> androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(SC.Primary.copy(alpha = 0.7f), androidx.compose.ui.graphics.Color.Transparent), androidx.compose.ui.geometry.Offset(size.width * 0.25f, size.height * 0.3f), size.width * 0.7f))
                    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(androidx.compose.ui.graphics.Color(0xFF7B61FF).copy(alpha = 0.6f), androidx.compose.ui.graphics.Color.Transparent), androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.7f), size.width * 0.7f))
                }
                DynamicStyle.Blurred -> Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(SC.Primary.copy(alpha = 0.45f), androidx.compose.ui.graphics.Color(0xFF2B2233), SC.Graphite))))
            }
            if (selected) MIcon("check_circle", 16.dp, SC.Primary, filled = true, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
        }
        Txt(ds.label, ST.LabelMd, if (selected) SC.Primary else SC.OnSurface, maxLines = 1)
    }
}

// ---------- Downloads and storage ----------
@Composable
fun DownloadsScreen(vm: AppVm, go: (String) -> Unit, onBack: () -> Unit) {
    val saved by vm.offline.songs.collectAsState()
    val bytes by vm.offline.usedBytes.collectAsState()
    val busy by vm.offline.busy.collectAsState()
    val ctx = LocalContext.current
    val free = remember(bytes) { ctx.filesDir.usableSpace }
    var confirm by remember { mutableStateOf(false) }
    DownloadsContent(
        saved, bytes, free, busy, vm.offlineMode, vm::updateOffline, vm.wifiOnly, vm::updateWifiOnly, onBack, extra = { CacheSettings(vm, go) },
        onBrowse = { go(Routes.Library) }, onPlay = { i -> vm.player.play(saved, i, "Saved offline") },
        onRemove = { vm.offline.remove(it.id) }, onMenu = { vm.optionsSong = it }, onClear = { confirm = true }, sizeOf = vm.offline::sizeOf,
    )
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false }, containerColor = SC.SurfaceHigh, shape = SS.Xl,
        title = { Txt("Delete all downloads?", ST.HeadlineMd, maxLines = 2) }, text = { Txt("Frees ${formatBytes(bytes)} on this phone. You can save songs again any time.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3) },
        confirmButton = { Txt("Delete all", ST.LabelLg, SC.Error, Modifier.tap({ confirm = false; vm.offline.clear(); vm.say("Downloads deleted") }, 0.95f).padding(12.dp)) },
        dismissButton = { Txt("Cancel", ST.LabelLg, SC.OnSurface, Modifier.tap({ confirm = false }, 0.95f).padding(12.dp)) },
    )
}

@Composable
fun DownloadsContent(
    saved: List<Song>, bytes: Long, free: Long, busy: Map<String, Float>, offline: Boolean, onOffline: (Boolean) -> Unit, wifiOnly: Boolean, onWifiOnly: (Boolean) -> Unit, onBack: () -> Unit,
    onBrowse: () -> Unit, onPlay: (Int) -> Unit, onRemove: (Song) -> Unit, onMenu: (Song) -> Unit, onClear: () -> Unit, sizeOf: (String) -> Long,
    extra: @Composable () -> Unit = {},
) {
    Frame {
        item { PageHeader("Downloads", onBack) }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Column { Txt(formatBytes(bytes), ST.DisplayLgMobile); Txt("${saved.size} songs on this phone", ST.LabelMd, SC.OnSurfaceVariant) }
                        Txt("${formatBytes(free)} free", ST.LabelMd, SC.OnSurfaceVariant)
                    }
                    val total = (bytes + free).coerceAtLeast(1)
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(SC.SurfaceHigh)) { Box(Modifier.fillMaxWidth((bytes.toFloat() / total).coerceIn(0.01f, 1f)).height(8.dp).clip(CircleShape).background(SC.Primary)) }
                }
                Column {
                    SettingRow("cloud_off", "Offline mode", "Only show songs saved on this device", trailing = { SoundlySwitch(offline, onOffline, "Offline mode") })
                    Divider()
                    SettingRow("wifi", "Download on Wi-Fi only", "Waits for Wi-Fi before saving", trailing = { SoundlySwitch(wifiOnly, onWifiOnly, "Wi-Fi only") })
                }
                if (saved.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Saved songs")
                    Pill("Delete all", onClear, kind = 1, height = 40.dp, hPad = 16.dp, icon = "delete", textStyle = ST.LabelMd)
                }
            }
        }
        item(key = "cachesettings") { extra() }
        busy.forEach { (id, p) -> item(key = "busy$id") { Txt("Saving… ${(p * 100).toInt()}%", ST.LabelMd, SC.Primary, Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) } }
        if (saved.isEmpty()) item { Box(Modifier.padding(24.dp)) { EmptyBlock("download_for_offline", "Nothing saved yet", "Open a song's menu and choose Save for offline, or save a whole playlist from its menu.", "Browse library", onBrowse, primary = false) } }
        itemsIndexed(saved, key = { _, s -> s.id }) { i, s ->
            Column(Modifier.padding(horizontal = 24.dp).animateItem()) {
                if (i > 0) Divider()
                SongRow(s, { onPlay(i) }, subtitle = "${s.artist} · ${formatBytes(sizeOf(s.id))}") {
                    Row { IconBtn("delete", "Delete download", { onRemove(s) }, box = 40.dp, tint = SC.OnSurfaceVariant, iconSize = 20.dp); MoreBtn("Song options") { onMenu(s) } }
                }
            }
        }
    }
}

/** Image and song caches: limits, used space and Clear. Limits take effect when the app next starts; Clear is immediate. */
@Composable
private fun CacheSettings(vm: AppVm, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val cache = SoundlyApp.instance.songCache
    val songs by cache.songs.collectAsState()
    val songBytes by cache.usedBytes.collectAsState()
    var imageMb by remember { mutableIntStateOf(vm.session.imageCacheMb) }
    var songMb by remember { mutableIntStateOf(vm.session.songCacheMb) }
    var imageUsed by remember { mutableStateOf(coil.Coil.imageLoader(ctx).diskCache?.size ?: 0L) }
    fun label(mb: Int) = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Image cache")
        Txt("${formatBytes(imageUsed)} used of ${label(imageMb)}", ST.BodyMd, SC.OnSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(com.zemx.soundly.data.CacheLimits.image) { mb -> Pill(label(mb), { imageMb = mb; vm.session.imageCacheMb = mb }, kind = if (imageMb == mb) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) } }
        Pill("Clear image cache", { coil.Coil.imageLoader(ctx).diskCache?.clear(); coil.Coil.imageLoader(ctx).memoryCache?.clear(); imageUsed = 0; vm.say("Image cache cleared") }, kind = 1, height = 40.dp, hPad = 16.dp, icon = "delete", textStyle = ST.LabelMd)
        SectionTitle("Song cache")
        Txt("Songs you finish are kept here to play offline. ${songs.size} songs · ${formatBytes(songBytes)} used of ${label(songMb)}", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(com.zemx.soundly.data.CacheLimits.song) { mb -> Pill(label(mb), { songMb = mb; vm.session.songCacheMb = mb }, kind = if (songMb == mb) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) } }
        Txt("Size limits apply the next time the app starts.", ST.LabelMd, SC.OnSurfaceVariant)
        Pill("Clear song cache", { cache.clear(); vm.say("Song cache cleared") }, kind = 1, height = 40.dp, hPad = 16.dp, icon = "delete", textStyle = ST.LabelMd)
        if (songs.isNotEmpty()) {
            SectionTitle("Recently cached")
            songs.take(30).forEachIndexed { i, s -> SongRow(s, { vm.player.play(songs, i, "Recently cached") }, subtitle = s.artist) }
        }
    }
}

// ---------- Song requests ----------
@Composable
fun RequestsScreen(vm: AppVm, go: (String) -> Unit, onBack: () -> Unit) {
    androidx.compose.runtime.DisposableEffect(Unit) { vm.requestsScreenOpen = true; vm.refreshRequests(); onDispose { vm.requestsScreenOpen = false } }
    val admin = vm.user.isAdmin
    RequestsContent(vm.requests, vm.user, onBack, onNew = { go(Routes.Search) }, onPlay = { r ->
        val id = r.songId
        if (id != null) vm.playSongId(id) else if (!r.youtubeId.isNullOrBlank()) vm.player.play(listOf(com.zemx.soundly.player.YtEngine.song(com.zemx.soundly.data.YtResult(r.youtubeId, r.title, r.channel, 0, "", null, null))), 0, "YouTube") else vm.say("Find it in Search")
    }, onApprove = if (admin) ({ vm.adminDecide(it, true) }) else null, onReject = if (admin) ({ vm.adminDecide(it, false) }) else null)
}

@Composable
fun RequestsContent(
    requests: List<RequestJob>, user: UserInfo?, onBack: () -> Unit, onNew: () -> Unit, onPlay: (RequestJob) -> Unit,
    onApprove: ((RequestJob) -> Unit)? = null, onReject: ((RequestJob) -> Unit)? = null,
) {
    val activeCount = requests.count { it.status in setOf("queued", "downloading", "uploading", "pending_approval") }
    Frame {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { BackBtn(onBack); IconBtn("add", "New song request", onNew, tint = SC.Primary) }
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt("Song requests", ST.DisplayLgMobile)
                    Txt(
                        buildString {
                            append(if (activeCount > 0) "$activeCount in progress" else "YouTube imports added to your Soundly library")
                            if (user != null && user.dailyLimit > 0) append(" · ${user.requestsToday}/${user.dailyLimit} used today")
                        }, ST.BodyMd, SC.OnSurfaceVariant, maxLines = 2,
                    )
                }
            }
        }
        if (requests.isEmpty()) item { Box(Modifier.padding(24.dp)) { EmptyBlock("download_for_offline", "No requests yet", "Search YouTube and request a song to add it to your library.", "Search songs", onNew) } }
        itemsIndexed(requests, key = { _, r -> r.id }) { i, r ->
            Box(Modifier.padding(horizontal = 24.dp).padding(top = if (i == 0) 16.dp else 12.dp).animateItem()) { RequestCard(r, onPlay, onApprove, onReject) }
        }
    }
}

/** Added songs use the app's own cover (token-authenticated /api/thumb); requests still waiting use YouTube's thumbnail. */
@Composable
private fun RequestArt(r: RequestJob) {
    val hue = (r.title.hashCode() and 0xffff) % 360
    when {
        r.songId != null -> Cover(Song(r.songId, r.title, r.channel, hasThumb = true, hue = hue, demo = r.songId.startsWith("demo")), Modifier.size(56.dp), SS.Md)
        !r.youtubeId.isNullOrBlank() -> coil.compose.AsyncImage(
            model = "https://i.ytimg.com/vi/${r.youtubeId}/hqdefault.jpg", contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(SS.Md).background(SC.SurfaceHigh),
        )
        else -> HueBox(hue, Modifier.size(56.dp), SS.Md)
    }
}

@Composable
private fun RequestCard(r: RequestJob, onPlay: (RequestJob) -> Unit, onApprove: ((RequestJob) -> Unit)?, onReject: ((RequestJob) -> Unit)?) {
    val active = r.status == "downloading" || r.status == "uploading"
    Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                RequestArt(r)
                Column(Modifier.weight(1f)) {
                    Txt(r.title, ST.TitleMd)
                    Txt("${r.channel} · YouTube${if (r.userName.isNotBlank()) " · ${r.userName}" else ""}", ST.LabelMd, SC.OnSurfaceVariant)
                }
            }
            when {
                r.status == "done" && r.songId != null -> Box(Modifier.size(48.dp).clip(SS.Morph).background(SC.Primary).tap({ onPlay(r) }, 0.9f, desc = "Play ${r.title}"), contentAlignment = Alignment.Center) { MIcon("play_arrow", 24.dp, SC.OnPrimary, filled = true) }
                active -> Txt("${r.progress ?: 0}%", ST.MonoSm, SC.Primary)
            }
        }
        if (active) SquiggleProgress((r.progress ?: 0) / 100f, SC.Primary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            when (r.status) {
                "done" -> StatusChip("Ready in library", "check_circle", SC.Primary.copy(alpha = 0.2f), SC.Primary)
                "downloading" -> StatusChip(if (r.stage.isNotBlank()) r.stage.replaceFirstChar { it.uppercase() } else "Downloading audio", "downloading", SC.SurfaceHigh, SC.OnSurface, SC.Primary)
                "uploading" -> StatusChip("Adding to library", "cloud_upload", SC.SurfaceHigh, SC.OnSurface, SC.Primary)
                "queued" -> StatusChip("Queued", "schedule", SC.SurfaceHigh, SC.OnSurfaceVariant)
                "pending_approval" -> StatusChip("Waiting for approval", "hourglass_top", SC.SurfaceHigh, SC.OnSurfaceVariant)
                else -> StatusChip(if (r.status == "rejected") "Rejected" else "Failed", "error", SC.ErrorContainer, SC.OnErrorContainer)
            }
            Txt(
                when {
                    active -> listOfNotNull(r.etaSec?.let { "${it}s left" }, r.speedBps?.takeIf { it > 0 }?.let { formatBytes(it.toLong()) + "/s" }).joinToString(" · ").ifBlank { "Working…" }
                    r.status == "queued" -> "Position #${(r.ahead ?: 0) + 1}"
                    else -> ""
                },
                ST.LabelMd, SC.OnSurfaceVariant,
            )
        }
        if (r.status == "rejected" && r.rejectReason.isNotBlank()) Txt(r.rejectReason, ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
        if (r.status == "pending_approval" && onApprove != null && onReject != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Approve", { onApprove(r) }, kind = 0, height = 40.dp, hPad = 20.dp, textStyle = ST.LabelMd)
            Pill("Reject", { onReject(r) }, kind = 1, height = 40.dp, hPad = 20.dp, textStyle = ST.LabelMd)
        }
    }
}

// ---------- Notifications ----------
@Composable
fun NotificationsScreen(vm: AppVm, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s = vm.session
    var tick by remember { mutableStateOf(0) }
    fun flag(k: String) = tick.let { s.flag(k) }
    fun toggle(k: String): (Boolean) -> Unit = { s.setFlag(k, it); tick++ }
    val systemOn = androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    Frame {
        item { PageHeader("Notifications", onBack) }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (!systemOn) Row(Modifier.fillMaxWidth().clip(SS.Lg).background(SC.ErrorContainer).tap({ openSystemNotifications(ctx) }, 0.98f).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    MIcon("notifications_off", 24.dp, SC.OnErrorContainer)
                    Column(Modifier.weight(1f)) { Txt("Notifications are off for Soundly", ST.TitleMd, SC.OnErrorContainer, maxLines = 2); Txt("Tap to turn them on in Android settings", ST.LabelMd, SC.OnErrorContainer) }
                }
                Txt("Song requests", ST.TitleLg)
                Column {
                    SettingRow("check_circle", "Request approved", "When an admin approves your request", trailing = { SoundlySwitch(flag("req_approved"), toggle("req_approved"), "Request approved") })
                    Divider()
                    SettingRow("library_music", "Song ready", "When a requested song is in your library", trailing = { SoundlySwitch(flag("req_ready"), toggle("req_ready"), "Song ready") })
                    Divider()
                    SettingRow("error", "Request failed or rejected", "So you can try again", trailing = { SoundlySwitch(flag("req_failed"), toggle("req_failed"), "Request failed") })
                }
                Txt("Listening", ST.TitleLg)
                Column {
                    SettingRow("group", "Jam activity", "When someone joins your Jam", trailing = { SoundlySwitch(flag("jam_join"), toggle("jam_join"), "Jam activity") })
                    Divider()
                    SettingRow("download_done", "Downloads finished", "When offline saves complete", trailing = { SoundlySwitch(flag("downloads_done"), toggle("downloads_done"), "Downloads finished") })
                }
                Pill("Open Android notification settings", { openSystemNotifications(ctx) }, Modifier.fillMaxWidth(), kind = 1, icon = "settings")
            }
        }
    }
}

private fun openSystemNotifications(ctx: android.content.Context) {
    ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// ---------- About ----------
@Composable
fun AboutScreen(vm: AppVm, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var nonce by remember { mutableStateOf(0) }
    val health by produceState<Result<Health>?>(null, nonce) { value = null; value = runCatching { vm.api.health() } }
    fun open(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    Frame {
        item { PageHeader("About", onBack) }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(88.dp).clip(SS.Expressive).background(SC.Primary), contentAlignment = Alignment.Center) { MIcon("graphic_eq", 44.dp, SC.OnPrimary) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Txt("Soundly", ST.DisplayLgMobile); Txt("Your music, your server", ST.BodyMd, SC.OnSurfaceVariant) }
                Column(Modifier.fillMaxWidth()) {
                    SettingRow("info", "Version", "${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
                    Divider()
                    SettingRow("phone_android", "Device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}")
                    Divider()
                    SettingRow("dns", "Server", vm.api.base.removePrefix("https://"))
                    Divider()
                    var crashesOpen by remember { mutableStateOf(false) }
                    val pendingCount = com.zemx.soundly.util.CrashReporter.files().size
                    SettingRow("bug_report", "Crash reports", if (pendingCount == 0) "Sent automatically · none pending" else "$pendingCount pending upload", { crashesOpen = true })
                    if (crashesOpen) CrashReportsDialog(vm) { crashesOpen = false }
                    Divider()
                    val h = health
                    SettingRow(
                        if (h == null) "sync" else if (h.getOrNull()?.ok == true) "check_circle" else "error", "Server status",
                        when {
                            h == null -> "Checking…"
                            h.isFailure -> "Cannot reach the server"
                            else -> h.getOrNull()!!.let { "${if (it.ok) "Online" else "Problem"} · ${it.ms} ms${if (it.build.isNotBlank()) " · build ${it.build.take(8)}" else ""}" }
                        }, { nonce++ },
                        trailing = { MIcon("refresh", 20.dp, SC.OnSurfaceVariant) },
                    )
                    Divider()
                    SettingRow("language", "Open Soundly on the web", vm.api.base.removePrefix("https://"), { open(vm.api.base) })
                    Divider()
                    SettingRow("settings_applications", "App settings in Android", "Permissions, battery, storage", {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun ProfilePreview() = SoundlyTheme { ProfileContent(Demo.user, 14, 0, Demo.history, {}, {}, {}, {}, false) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun SettingsPreview() = SoundlyTheme { SettingsContent(ThemeMode.Dark, {}, {}, "akash@soundly.fm", "0 B used", true, onAccount = {}, onSignOut = {}, onStorage = {}, onNotifications = {}, onAbout = {}, version = "Soundly 1.0") }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun DownloadsPreview() = SoundlyTheme { DownloadsContent(listOf(Demo.velvet, Demo.afterglow), 48_000_000, 30_000_000_000, emptyMap(), false, {}, true, {}, {}, {}, {}, {}, {}, {}, { 24_000_000 }) }

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun RequestsPreview() = SoundlyTheme { RequestsContent(Demo.requests, null, {}, {}, {}) }

// ---------- Crash reports ----------
@Composable
fun CrashReportsDialog(vm: AppVm, onDismiss: () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var files by remember { mutableStateOf(com.zemx.soundly.util.CrashReporter.files()) }
    var sending by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, containerColor = SC.SurfaceHigh, shape = SS.Xl,
        title = { Txt("Crash reports", ST.HeadlineMd) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Crash reports are sent automatically to your Soundly server on launch and deleted once uploaded.", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 3)
                if (files.isEmpty()) Txt("No pending reports.", ST.BodyMd, SC.OnSurfaceVariant)
                files.take(10).forEach { f ->
                    val ts = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(f.lastModified()))
                    Txt(ts, ST.BodyMd, maxLines = 1)
                }
                if (files.isNotEmpty()) {
                    Pill(if (sending) "Sending…" else "Send now", {
                        if (sending) return@Pill
                        sending = true
                        scope.launch {
                            val sent = com.zemx.soundly.util.CrashReporter.uploadPending(vm.api)
                            files = com.zemx.soundly.util.CrashReporter.files()
                            sending = false
                            vm.say(if (sent > 0) "Sent $sent crash report(s)" else "Could not send right now; will retry on next launch")
                        }
                    }, Modifier.fillMaxWidth(), kind = 0, height = 40.dp, textStyle = ST.LabelMd)
                }
            }
        },
        confirmButton = { Txt("Close", ST.LabelLg, SC.Primary, Modifier.tap(onDismiss, 0.95f).padding(12.dp)) },
        dismissButton = if (files.isNotEmpty()) ({ Txt("Clear all", ST.LabelLg, SC.Error, Modifier.tap({ com.zemx.soundly.util.CrashReporter.clear(); files = emptyList() }, 0.95f).padding(12.dp)) }) else null,
    )
}
