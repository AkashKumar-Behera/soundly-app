package com.zemx.soundly.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.admin
import com.zemx.soundly.util.AdminUser
import androidx.lifecycle.viewModelScope
import com.zemx.soundly.util.AdminUserEditor
import androidx.compose.runtime.collectAsState
import com.zemx.soundly.data.b
import com.zemx.soundly.data.dbl
import com.zemx.soundly.data.lyricsAdmin
import com.zemx.soundly.data.l
import com.zemx.soundly.data.n
import com.zemx.soundly.data.o
import com.zemx.soundly.data.s
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val TABS = listOf("Overview", "Queue", "Songs", "Repair list", "Users", "Invites", "Artists", "Categories", "Lyrics", "Karaoke", "Settings", "Activity")

@Composable
fun AdminScreen(vm: AppVm, onBack: () -> Unit) {
    if (!vm.user.isAdmin) {
        Column(Modifier.fillMaxSize().background(SC.Graphite)) { PageHeader("Admin", onBack); Box(Modifier.padding(24.dp)) { EmptyBlock("lock", "Admins only", "Your account does not have access to the admin panel.") } }
        return
    }
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(SC.Graphite)) {
        PageHeader("Admin", onBack)
        LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TABS.size) { i -> Pill(TABS[i], { tab = i }, kind = if (tab == i) 0 else 2, height = 40.dp, hPad = 16.dp, textStyle = ST.LabelMd) }
        }
        AnimatedContent(tab, Modifier.weight(1f), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "adminTab") { t ->
            when (t) {
                0 -> OverviewTab(vm); 1 -> QueueTab(vm); 2 -> SongsTab(vm); 3 -> RepairListTab(vm); 4 -> UsersTab(vm); 5 -> InvitesTab(vm); 6 -> ArtistsTab(vm)
                7 -> CategoriesTab(vm); 8 -> LyricsTab(vm); 9 -> KaraokeTab(vm); 10 -> SettingsTab(vm); else -> ActivityTab(vm)
            }
        }
    }
}

@Composable
private fun RepairListTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    Loaded(vm, { vm.api.admin("GET", "/repairs") }) { data, reload ->
        val items = data.l("items")
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp)) {
                EmptyBlock("build", "No repair reports", "Broken song reports from listeners will appear here.")
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 140.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items.size) { i ->
                    val r = items[i]
                    val id = r.s("id")
                    val title = r.s("title").ifBlank { r.s("songId") }
                    val artist = r.s("artist")
                    val by = r.s("reportedBy").ifBlank { "Listener" }
                    val status = r.s("status").ifBlank { "checking" }
                    val createdMs = r.dbl("createdAt").toLong()
                    val dateStr = if (createdMs > 0L) java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(createdMs)) else ""
                    Column(
                        Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Txt(title, ST.TitleMd, maxLines = 1)
                                Txt(listOf(artist, "by $by", dateStr).filter { it.isNotBlank() }.joinToString(" · "), ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                            }
                            Box(
                                Modifier.clip(SS.Full).background(
                                    when (status) {
                                        "fixed", "re-downloading" -> SC.Primary.copy(alpha = 0.2f)
                                        "failed" -> SC.Error.copy(alpha = 0.2f)
                                        else -> SC.SurfaceHigh
                                    },
                                ).padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Txt(status, ST.LabelSm, if (status == "failed") SC.Error else SC.Primary)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Pill("Re-download", {
                                scope.launch {
                                    runCatching { vm.api.admin("POST", "/repairs/$id/redownload") }
                                        .onSuccess { vm.say("Queued for re-download"); reload() }
                                        .onFailure { vm.say("Could not queue re-download") }
                                }
                            }, kind = 1, height = 34.dp, hPad = 14.dp, textStyle = ST.LabelSm)
                        }
                    }
                }
            }
        }
    }
}

/** Loads a JSON object from the admin API and exposes it with a reload. */
@Composable
private fun <T> Loaded(vm: AppVm, load: suspend () -> T, content: @Composable (T, reload: () -> Unit) -> Unit) {
    var nonce by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(nonce) { state = runCatching { load() } }
    val r = state
    when {
        r == null -> Box(Modifier.fillMaxSize().padding(24.dp)) { LoadingCard("Loading", "Asking the server") }
        r.isFailure -> Box(Modifier.fillMaxSize().padding(24.dp)) { EmptyBlock("error", "Could not load", "Check your connection and admin rights.", "Retry", { state = null; nonce++ }) }
        else -> content(r.getOrNull()!!) { nonce++ }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun ListTab(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun BarRow(label: String, sub: String?, value: Int, max: Int, barColor: androidx.compose.ui.graphics.Color = SC.Primary) {
    val frac = (value.toFloat() / max.coerceAtLeast(1)).coerceIn(0.04f, 1f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Txt(label, ST.BodyMd, SC.OnSurface, maxLines = 1)
                if (!sub.isNullOrBlank()) Txt(sub, ST.LabelSm, SC.OnSurfaceVariant, maxLines = 1)
            }
            Txt("$value", ST.MonoSm, barColor)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(SC.SurfaceHigh)) {
            Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(CircleShape).background(barColor))
        }
    }
}

@Composable
private fun AdminThumb(url: String?, fallbackHue: Int, modifier: Modifier = Modifier.size(52.dp)) {
    if (!url.isNullOrBlank()) {
        Box(modifier.clip(SS.Md).background(SC.SurfaceHigh)) {
            coil.compose.AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else HueBox(fallbackHue, modifier, SS.Md)
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.SurfaceHigh).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Txt(hint, ST.BodyLg, SC.OnSurfaceVariant)
        BasicTextField(value, onChange, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
    }
}

private fun fmtMb(bytes: Double) = formatBytes(bytes.toLong())

// ---------- Overview ----------
@Composable
private fun OverviewTab(vm: AppVm) = Loaded(vm, { vm.api.admin("GET", "/stats") to vm.api.admin("GET", "/analytics?days=14") }) { (stats, an), _ ->
    val users = stats.o("users"); val songs = stats.o("songs"); val jobs = stats.o("jobs"); val agent = stats.o("agent")
    ListTab {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric("Users", "${users?.n("count") ?: 0}/${users?.n("max") ?: 0}", Modifier.weight(1f))
                Metric("Songs", "${songs?.n("count") ?: 0}", Modifier.weight(1f))
                Metric("Plays 7d", "${stats.n("playsLast7Days")}", Modifier.weight(1f))
            }
        }
        item { Card { Txt("Storage", ST.TitleMd); Txt("${fmtMb(songs?.dbl("storageBytes") ?: 0.0)} of ${fmtMb(songs?.dbl("freeLimitBytes") ?: 0.0)} free tier", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 2) } }
        item {
            Card {
                Txt("Download agent", ST.TitleMd)
                Txt(if (agent == null) "Never connected" else if (agent.b("online")) "Online${if (agent.b("onHomeWifi")) " · on home Wi-Fi" else ""}" else "Offline · last seen ${agent.s("lastSeenAt")}", ST.BodyMd, if (agent?.b("online") == true) SC.Primary else SC.Error, maxLines = 2)
                jobs?.let { j -> Txt(j.entries.joinToString(" · ") { "${it.key} ${(it.value as? kotlinx.serialization.json.JsonPrimitive)?.content}" }.ifBlank { "No jobs" }, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 3) }
            }
        }
        val days = an.l("days")
        if (days.isNotEmpty()) item {
            Card {
                val totalDays = days.sumOf { it.n("plays") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Plays per day (14d)", ST.TitleMd)
                    Txt("$totalDays total", ST.LabelMd, SC.Primary)
                }
                val max = days.maxOf { it.n("plays") }.coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    days.forEach { d -> Box(Modifier.weight(1f).fillMaxWidth().height((96 * d.n("plays") / max.toFloat()).coerceAtLeast(3f).dp).clip(CircleShape).background(SC.Primary)) }
                }
            }
        }
        val reqEntries = jobs?.entries?.mapNotNull { (k, v) ->
            val count = (v as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: return@mapNotNull null
            k to count
        }.orEmpty()
        if (reqEntries.isNotEmpty()) item {
            val maxR = reqEntries.maxOf { it.second }.coerceAtLeast(1)
            Card {
                Txt("Requests by status", ST.TitleMd)
                reqEntries.forEach { (status, count) ->
                    val col = when (status.lowercase()) {
                        "done", "completed" -> SC.Primary
                        "failed", "rejected" -> SC.Error
                        else -> SC.OnSurfaceVariant
                    }
                    BarRow(status.replace('_', ' ').replaceFirstChar { it.uppercase() }, null, count, maxR, col)
                }
            }
        }
        val top = an.l("topSongs")
        if (top.isNotEmpty()) item {
            val maxT = top.maxOf { it.n("plays") }.coerceAtLeast(1)
            Card {
                Txt("Top songs", ST.TitleMd)
                top.take(6).forEach {
                    BarRow(it.s("title"), it.s("artist"), it.n("plays"), maxT, SC.Primary)
                }
            }
        }
        val ls = an.l("topListeners")
        if (ls.isNotEmpty()) item {
            val maxL = ls.maxOf { it.n("plays") }.coerceAtLeast(1)
            Card {
                Txt("Top listeners", ST.TitleMd)
                ls.take(6).forEach {
                    BarRow(it.s("name"), null, it.n("plays"), maxL, SC.Primary)
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(SS.Lg).background(SC.Surface).padding(16.dp)) { Txt(value, ST.HeadlineMd, SC.Primary); Txt(label, ST.LabelMd, SC.OnSurfaceVariant) }
}

// ---------- Queue ----------
@Composable
private fun QueueTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    Loaded(vm, { vm.api.admin("GET", "/requests").l("requests") }) { list, reload ->
        ListTab {
            if (list.isEmpty()) item { EmptyBlock("inbox", "Queue is empty", "No requests yet.") }
            items(list, key = { it.s("id") }) { r ->
                val st = r.s("status")
                val yid = r.s("youtubeId").ifBlank { r.s("youtube_id") }
                val thumbUrl = r.s("thumbnail").ifBlank { if (yid.isNotBlank()) "https://i.ytimg.com/vi/$yid/hqdefault.jpg" else r.s("songId").takeIf { it.isNotBlank() }?.let { vm.api.thumbUrl(it) } ?: "" }
                Card {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        AdminThumb(thumbUrl, (r.s("title").hashCode() and 0xffff) % 360)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Txt(r.s("title"), ST.TitleMd, maxLines = 2)
                            Txt("${r.s("channel")} · ${r.s("userName")}", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                            Txt(st.replace('_', ' ') + if (r.s("rejectReason").isNotBlank()) " · " + r.s("rejectReason") else "", ST.LabelSm, if (st == "failed" || st == "rejected") SC.Error else SC.Primary, maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (st == "pending_approval") {
                            Pill("Approve", { scope.launch { runCatching { vm.api.admin("POST", "/requests/${r.s("id")}/approve") }; reload() } }, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                            Pill("Reject", { scope.launch { runCatching { vm.api.admin("POST", "/requests/${r.s("id")}/reject", buildJsonObject { put("reason", "Rejected by admin") }) }; reload() } }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                        }
                        if (st == "failed" || st == "rejected") Pill("Retry", { scope.launch { runCatching { vm.api.admin("POST", "/requests/${r.s("id")}/retry") }; reload() } }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                        if (st == "failed" || st == "rejected" || st == "done") Pill("Remove", { scope.launch { runCatching { vm.api.admin("DELETE", "/requests/${r.s("id")}") }; reload() } }, kind = 2, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                    }
                }
            }
        }
    }
}

// ---------- Songs ----------
@Composable
private fun SongsTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var applied by remember { mutableStateOf("") }
    var edit by remember { mutableStateOf<JsonObject?>(null) }
    var del by remember { mutableStateOf<JsonObject?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(q, { q = it }, "Search songs", Modifier.weight(1f))
            Pill("Go", { applied = q }, height = 48.dp, hPad = 18.dp)
        }
        Box(Modifier.weight(1f)) {
            key(applied) {
                Loaded(vm, { vm.api.admin("GET", "/songs?limit=100&q=${com.zemx.soundly.data.enc(applied)}") }) { res, reload ->
                    ListTab {
                        item { Txt("${res.n("matching")} of ${res.n("total")} songs · ${res.n("aacCount")} AAC", ST.LabelMd, SC.OnSurfaceVariant) }
                        items(res.l("songs"), key = { it.s("id") }) { s ->
                            Card {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AdminThumb(vm.api.thumbUrl(s.s("id")), (s.s("title").hashCode() and 0xffff) % 360)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Txt(s.s("title"), ST.TitleMd, maxLines = 2)
                                        Txt("${s.s("artist")} · ${s.s("album")}", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                                        Txt("${s.n("plays")} plays · ${s.n("likes")} likes · ${fmtMb(s.dbl("sizeBytes"))} · ${if (s.b("aac")) "AAC" else "MP3"}", ST.LabelSm, SC.OnSurfaceVariant, maxLines = 1)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Pill("Edit", { edit = s }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                                    Pill("Delete", { del = s }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                                    Pill("Play", { vm.playSongId(s.s("id")) }, kind = 2, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                                }
                            }
                        }
                    }
                    edit?.let { s ->
                        var t by remember(s) { mutableStateOf(s.s("title")) }; var a by remember(s) { mutableStateOf(s.s("artist")) }; var al by remember(s) { mutableStateOf(s.s("album")) }
                        AlertDialog(
                            onDismissRequest = { edit = null }, containerColor = SC.SurfaceHigh, shape = SS.Xl, title = { Txt("Edit song", ST.HeadlineMd) },
                            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Field(t, { t = it }, "Title"); Field(a, { a = it }, "Artist"); Field(al, { al = it }, "Album") } },
                            confirmButton = { Txt("Save", ST.LabelLg, SC.Primary, Modifier.tap({ edit = null; scope.launch { runCatching { vm.api.admin("PATCH", "/songs/${s.s("id")}", buildJsonObject { put("title", t); put("artist", a); put("album", al) }) }; reload() } }, 0.95f).padding(12.dp)) },
                            dismissButton = { Txt("Cancel", ST.LabelLg, modifier = Modifier.tap({ edit = null }, 0.95f).padding(12.dp)) },
                        )
                    }
                    del?.let { s ->
                        AlertDialog(
                            onDismissRequest = { del = null }, containerColor = SC.SurfaceHigh, shape = SS.Xl, title = { Txt("Delete ${s.s("title")}?", ST.HeadlineMd, maxLines = 2) },
                            text = { Txt("The audio file is removed for everyone. This cannot be undone.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3) },
                            confirmButton = { Txt("Delete", ST.LabelLg, SC.Error, Modifier.tap({ del = null; scope.launch { runCatching { vm.api.admin("DELETE", "/songs/${s.s("id")}") }; reload() } }, 0.95f).padding(12.dp)) },
                            dismissButton = { Txt("Cancel", ST.LabelLg, modifier = Modifier.tap({ del = null }, 0.95f).padding(12.dp)) },
                        )
                    }
                }
            }
        }
    }
}

// ---------- Users ----------
private val ROLES = listOf("listener", "member", "trusted", "admin")

@Composable
private fun UsersTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<JsonObject?>(null) }
    Loaded(vm, { vm.api.admin("GET", "/users").l("users") }) { users, reload ->
        ListTab {
            items(users, key = { it.s("id") }) { u ->
                Card(Modifier.tap({ edit = u }, 0.98f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(u.s("name"), u.s("avatarUrl").ifBlank { null }, Modifier.size(44.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(u.s("name") + if (u.b("disabled")) " (disabled)" else "", ST.TitleMd)
                            Txt("${u.s("role")} · ${u.s("email")}", ST.LabelMd, SC.OnSurfaceVariant)
                        }
                        MIcon("edit", 20.dp, SC.OnSurfaceVariant)
                    }
                    Txt("${u.n("playCount")} plays · ${u.n("minutesListened")} min · ${u.n("requestCount")} requests · ${u.n("songsAdded")} songs added${if (u.s("proUntil").isNotBlank()) " · Pro" else ""}", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                }
            }
        }
        edit?.let { u ->
            UserEditDialog(vm, u) { edit = null; reload() }
        }
    }
}

/** Every switch applies at once (optimistic) and rolls back if the server refuses; see [AdminUserEditor]. */
@Composable
private fun UserEditDialog(vm: AppVm, raw: JsonObject, onClose: () -> Unit) {
    val editor = remember(raw) {
        AdminUserEditor(vm.viewModelScope, AdminUser.from(raw), send = { patch -> vm.api.admin("PATCH", "/users/${raw.s("id")}", patch) }, onError = { vm.say(it) })
    }
    val u by editor.state.collectAsState()
    var limit by remember(raw) { mutableStateOf(u.dailyLimit.toString()) }
    AlertDialog(
        onDismissRequest = onClose, containerColor = SC.SurfaceHigh, shape = SS.Xl, title = { Txt(u.name.ifBlank { "User" }, ST.HeadlineMd) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt("Role", ST.LabelMd, SC.OnSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(ROLES) { r -> Pill(r, { editor.change { it.copy(role = r) } }, kind = if (u.role == r) 0 else 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd) } }
                Field(limit, { v -> limit = v.filter(Char::isDigit).take(5); limit.toIntOrNull()?.let { n -> editor.change { it.copy(dailyLimit = n) } } }, "Daily request limit")
                SettingRow("bolt", "Request directly", "Skip approval", trailing = { SoundlySwitch(u.canRequestDirect, { v -> editor.change { it.copy(canRequestDirect = v) } }, "Request directly") })
                SettingRow("workspace_premium", "Pro", "One year from today", trailing = { SoundlySwitch(u.isPro, { v -> editor.change { it.copy(proUntil = if (v) "pending" else null) } }, "Pro") })
                SettingRow("block", "Disabled", "Block this account", trailing = { SoundlySwitch(u.disabled, { v -> editor.change { it.copy(disabled = v) } }, "Disabled") })
            }
        },
        confirmButton = { Txt("Done", ST.LabelLg, SC.Primary, Modifier.tap(onClose, 0.95f).padding(12.dp)) },
    )
}

// ---------- Invites ----------
@Composable
private fun InvitesTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Loaded(vm, { vm.api.admin("GET", "/invites").l("invites") to vm.api.admin("GET", "/access-requests").l("requests") }) { (invites, access), reload ->
        ListTab {
            item {
                Pill("New member invite", {
                    scope.launch {
                        val r = runCatching { vm.api.admin("POST", "/invites", buildJsonObject { put("role", "member"); put("expiresInDays", 7) }) }.getOrNull()
                        val code = r?.s("code").orEmpty()
                        if (code.isNotBlank()) {
                            val deepLink = "${vm.api.base}/s/invite/$code"
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "Join me on Soundly: $deepLink")
                            ctx.startActivity(android.content.Intent.createChooser(send, "Share invite").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        } else vm.say("Could not create the invite")
                        reload()
                    }
                }, Modifier.fillMaxWidth(), icon = "add")
            }
            if (access.isNotEmpty()) item { SectionTitle("Access requests") }
            items(access, key = { "a" + it.s("id") }) { a ->
                Card {
                    Txt(a.s("name").ifBlank { a.s("email") }, ST.TitleMd); Txt("${a.s("email")} · ${a.s("message")}", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Send invite", { scope.launch { runCatching { vm.api.admin("POST", "/access-requests/${a.s("id")}/invite") }; reload() } }, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                        Pill("Dismiss", { scope.launch { runCatching { vm.api.admin("DELETE", "/access-requests/${a.s("id")}") }; reload() } }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                    }
                }
            }
            item { SectionTitle("Invites") }
            if (invites.isEmpty()) item { Txt("No invites yet.", ST.BodyMd, SC.OnSurfaceVariant) }
            items(invites, key = { "i" + it.s("code") }) { i ->
                val code = i.s("code")
                val used = i.s("usedBy").isNotBlank()
                Card {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(code, ST.TitleMd)
                            Txt("${i.s("role")} · expires ${i.s("expiresAt").take(10)} · ${if (used) "used" else "unused"}", ST.LabelMd, SC.OnSurfaceVariant)
                        }
                        if (!used) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("Share", {
                                    val deepLink = "${vm.api.base}/s/invite/$code"
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "Join me on Soundly: $deepLink")
                                    ctx.startActivity(android.content.Intent.createChooser(send, "Share invite").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                }, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd, icon = "share")
                                Pill("Revoke", { scope.launch { runCatching { vm.api.admin("DELETE", "/invites/$code") }; reload() } }, kind = 1, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Artists (pending artist requests) ----------
@Composable
private fun ArtistsTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    Loaded(vm, { vm.api.admin("GET", "/artists/requests") }) { res, reload ->
        ListTab {
            val reqs = res.l("requests")
            if (reqs.isEmpty()) item { EmptyBlock("person", "No pending artist requests", "Requests to import a whole artist show up here.") }
            items(reqs, key = { it.s("id") }) { r ->
                Card {
                    Txt(r.s("name"), ST.TitleMd); Txt("Asked by ${r.s("userName")}", ST.LabelMd, SC.OnSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Approve", { scope.launch { runCatching { vm.api.admin("POST", "/artists/requests/${r.s("id")}/approve") }; reload() } }, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                        Pill("Reject", { scope.launch { runCatching { vm.api.admin("POST", "/artists/requests/${r.s("id")}/reject") }; reload() } }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                    }
                }
            }
        }
    }
}

// ---------- Categories ----------
@Composable
private fun CategoriesTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    Loaded(vm, { vm.api.admin("GET", "/categories") }) { res, reload ->
        ListTab {
            item { Txt("${res.n("unchecked")} songs without a genre", ST.LabelMd, SC.OnSurfaceVariant) }
            item { Pill("Re-check genres", { scope.launch { runCatching { vm.api.admin("POST", "/categories/recheck") }; vm.say("Re-check queued"); reload() } }, kind = 1, icon = "refresh", height = 44.dp) }
            items(res.l("genres"), key = { it.s("genre") }) { g ->
                Card {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Txt(g.s("label").ifBlank { g.s("genre") }, ST.TitleMd); Txt("${g.n("count")} songs${if (g.s("label").isNotBlank()) " · genre ${g.s("genre")}" else ""}", ST.LabelMd, SC.OnSurfaceVariant) }
                        SoundlySwitch(!g.b("hidden"), { vis -> scope.launch { runCatching { vm.api.admin("PUT", "/categories", buildJsonObject { put("genre", g.s("genre")); put("label", g.s("label")); put("hidden", !vis) }) }; reload() } }, "Show ${g.s("genre")}")
                    }
                }
            }
        }
    }
}

// ---------- Lyrics ----------
@Composable
private fun LyricsTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    Loaded(vm, { vm.api.lyricsAdmin("/submissions/pending") to vm.api.lyricsAdmin("/enhanced-jobs") }) { (subs, jobs), reload ->
        ListTab {
            item { SectionTitle("Submitted lyrics") }
            if (subs.l("submissions").isEmpty()) item { Txt("Nothing waiting for review.", ST.BodyMd, SC.OnSurfaceVariant) }
            items(subs.l("submissions"), key = { "s" + it.s("id") }) { r ->
                Card {
                    Txt("${r.s("title")} · ${r.s("userName")}", ST.TitleMd, maxLines = 2); Txt(r.s("text"), ST.BodyMd, SC.OnSurfaceVariant, maxLines = 4)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Approve", { scope.launch { runCatching { vm.api.lyricsAdmin("/submissions/${r.s("id")}/approve", true) }; reload() } }, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                        Pill("Reject", { scope.launch { runCatching { vm.api.lyricsAdmin("/submissions/${r.s("id")}/reject", true) }; reload() } }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                    }
                }
            }
            item { SectionTitle("Word-timed lyrics jobs") }
            if (jobs.l("items").isEmpty()) item { Txt("No jobs.", ST.BodyMd, SC.OnSurfaceVariant) }
            items(jobs.l("items"), key = { "j" + it.s("songId") }) { j -> Card { Txt("${j.s("title")} · ${j.s("artist")}", ST.TitleMd, maxLines = 2); Txt(j.s("status") + if (j.s("error").isNotBlank()) " · ${j.s("error")}" else "", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2) } }
        }
    }
}

// ---------- Karaoke ----------
@Composable
private fun KaraokeTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    Loaded(vm, { vm.api.admin("GET", "/karaoke").l("items") }) { items, reload ->
        ListTab {
            if (items.isEmpty()) item { EmptyBlock("mic", "No karaoke requests", "When someone asks for karaoke on a song it shows up here.") }
            items(items, key = { it.s("songId") }) { k ->
                val st = k.s("status")
                Card {
                    Txt("${k.s("title")} · ${k.s("artist")}", ST.TitleMd, maxLines = 2); Txt("$st · asked by ${k.s("requestedBy")}${if (k.s("error").isNotBlank()) " · ${k.s("error")}" else ""}", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (st == "pending" || st == "failed" || st == "rejected") Pill("Approve", { scope.launch { runCatching { vm.api.admin("POST", "/karaoke/${k.s("songId")}/approve") }; reload() } }, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                        if (st == "pending" || st == "approved") Pill("Reject", { scope.launch { runCatching { vm.api.admin("POST", "/karaoke/${k.s("songId")}/reject") }; reload() } }, kind = 1, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                        Pill("Delete", { scope.launch { runCatching { vm.api.admin("DELETE", "/karaoke/${k.s("songId")}") }; reload() } }, kind = 2, height = 36.dp, hPad = 16.dp, textStyle = ST.LabelMd)
                    }
                }
            }
        }
    }
}

// ---------- Settings ----------
@Composable
private fun SettingsTab(vm: AppVm) {
    val scope = rememberCoroutineScope()
    Loaded(vm, { vm.api.admin("GET", "/settings") }) { res, reload ->
        val vals = res.o("settings"); val rules = res.o("rules")
        val keys = vals?.keys?.toList().orEmpty()
        val edits = remember { mutableStateOf(mapOf<String, String>()) }
        ListTab {
            items(keys, key = { it }) { k ->
                val rule = rules?.o(k)
                Card {
                    Txt(k.replace('_', ' ').replaceFirstChar { it.uppercase() }, ST.TitleMd)
                    Txt("Allowed ${rule?.n("min")} to ${rule?.n("max")}", ST.LabelMd, SC.OnSurfaceVariant)
                    Field(edits.value[k] ?: vals?.n(k).toString(), { edits.value = edits.value + (k to it.filter(Char::isDigit)) }, k)
                }
            }
            item {
                Pill("Save changes", { scope.launch { runCatching { vm.api.admin("PATCH", "/settings", buildJsonObject { edits.value.forEach { (k, v) -> v.toIntOrNull()?.let { put(k, it) } } }) }.onSuccess { vm.say("Settings saved") }.onFailure { vm.say("A value is out of range") }; edits.value = emptyMap(); reload() } }, Modifier.fillMaxWidth())
            }
        }
    }
}

// ---------- Activity ----------
@Composable
private fun ActivityTab(vm: AppVm) = Loaded(vm, { vm.api.admin("GET", "/audit?limit=100").l("entries") }) { entries, _ ->
    ListTab {
        if (entries.isEmpty()) item { EmptyBlock("history", "No activity yet", "Admin actions are logged here.") }
        items(entries, key = { it.s("id") }) { e ->
            Card { Txt(e.s("action"), ST.TitleMd); Txt("${e.s("actor")} · ${e.s("target")} · ${e.s("createdAt")}", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2) }
        }
    }
}
