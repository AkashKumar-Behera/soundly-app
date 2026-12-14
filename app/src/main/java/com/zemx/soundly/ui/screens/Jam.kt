package com.zemx.soundly.ui.screens

import com.zemx.soundly.nav.Routes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.Demo
import com.zemx.soundly.data.JamMember
import com.zemx.soundly.data.JamState
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.formatTime
import com.zemx.soundly.ui.components.*
import com.zemx.soundly.ui.theme.JetBrainsMono
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import com.zemx.soundly.ui.theme.SoundlyTheme

@Composable
fun JamScreen(vm: AppVm, go: (String) -> Unit) {
    var inviteOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var membersOpen by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    ScrollTopEffect(vm, Routes.Jam, state)
    val jam = vm.jam
    val link = "${vm.api.base}/room/${jam?.code.orEmpty()}"
    fun copy(label: String, text: String) {
        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text)); vm.say("$label copied")
    }
    val menu = if (jam == null) listOf(
        MenuEntry("Start a Jam", "play_circle", vm::createJam),
        MenuEntry("Jam notifications", "notifications", { go(Routes.Notifications) }),
    ) else listOf(
        MenuEntry("Copy code", "tag", { copy("Code", "SND-${jam.code}") }),
        MenuEntry("Copy link", "link", { copy("Link", link) }),
        MenuEntry("Share invite", "share", { inviteOpen = true }),
        MenuEntry("Members (${jam.members.size.coerceAtLeast(1)})", "group", { membersOpen = true }),
        MenuEntry("Jam notifications", "notifications", { go(Routes.Notifications) }),
        MenuEntry("Leave Jam", "logout", vm::leaveJam),
    )
    JamContent(
        jam = jam, me = vm.user.name, error = vm.jamError, menu = menu, state = state,
        onStart = vm::createJam, onInvite = { inviteOpen = true }, onLeave = vm::leaveJam, onAdd = { addOpen = true },
        onPlay = vm::jamPlayQueue, onJoin = vm::joinJam,
    )
    if (inviteOpen) InviteSheet(vm, jam?.code ?: "", onDismiss = { inviteOpen = false })
    if (addOpen) AddTrackSheet(vm, onDismiss = { addOpen = false })
    if (membersOpen && jam != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = { membersOpen = false }, containerColor = SC.SurfaceHigh, shape = SS.Xl,
        title = { Txt("In this Jam", ST.HeadlineMd) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { jam.members.ifEmpty { listOf(JamMember("me", vm.user.name)) }.forEachIndexed { i, m -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Avatar(m.name, null, Modifier.size(40.dp), hue = 150 + i * 90); Txt(if (m.name == vm.user.name) "${m.name} (you)" else m.name, ST.TitleMd) } } } },
        confirmButton = { Txt("Close", ST.LabelLg, SC.Primary, Modifier.tap({ membersOpen = false }, 0.95f).padding(12.dp)) },
    )
}

@Composable
fun JamContent(jam: JamState?, me: String, error: String?, menu: List<MenuEntry>, state: androidx.compose.foundation.lazy.LazyListState, onStart: () -> Unit, onInvite: () -> Unit, onLeave: () -> Unit, onAdd: () -> Unit, onPlay: (Int) -> Unit, onJoin: (String) -> Unit = {}) {
    LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 32.dp)) {
        item { LargeHeader("Jam", end = { MoreMenu("Jam options", menu) }) }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                if (jam == null) {
                    EmptyBlock(
                        "group", "Listen together", "Start a Jam and everyone in it hears the same song at the same time. Share the code to invite friends.",
                        "Start a Jam", onStart,
                    )
                    if (error != null) Txt(error, ST.LabelMd, SC.Error)
                    JoinField(onJoin = onJoin)
                } else {
                    SessionCard(jam, me, onInvite, onLeave)
                }
            }
        }
        if (jam != null) {
            item {
                Row(Modifier.padding(horizontal = 24.dp).padding(top = 32.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Shared queue")
                    Box(Modifier.heightIn(min = 48.dp).tap(onAdd, 0.95f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { Txt("+ Add track", ST.LabelLg, SC.Primary) }
                }
            }
            items(jam.queue.size) { i ->
                val s = jam.queue[i]
                Column(Modifier.padding(horizontal = 24.dp)) {
                    if (i > 0) Divider()
                    SongRow(s, { onPlay(i) }, subtitle = "${s.artist}${if (s.demo) " · Added by ${if (i % 2 == 0) "Maya" else "Akash"}" else ""}", active = i == jam.index) {
                        Txt(formatTime(s.durationSec), ST.MonoSm, SC.OnSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCard(jam: JamState, me: String, onInvite: () -> Unit, onLeave: () -> Unit) {
    val members = jam.members.ifEmpty { listOf(JamMember("me", me)) }
    val first = members.first()
    val second = members.getOrNull(1)
    val current = jam.queue.getOrNull(jam.index)
    Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Avatar(first.name, null, Modifier.size(56.dp), hue = 150)
                Txt(first.name, ST.LabelMd)
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(SC.Primary))
                Txt(if (jam.connected) "Listening live" else "Connecting…", ST.LabelMd, SC.Primary)
            }
            if (second != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Avatar(second.name, null, Modifier.size(56.dp), hue = 300)
                Txt(if (members.size > 2) "${second.name} +${members.size - 2}" else second.name, ST.LabelMd)
            } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) { MIcon("person_add", 24.dp, SC.OnSurfaceVariant) }
                Txt("Invite", ST.LabelMd, SC.OnSurfaceVariant)
            }
        }
        if (current != null) {
            Divider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(current, Modifier.size(48.dp), SS.Md)
                Column(Modifier.weight(1f)) {
                    Txt(current.title, ST.TitleMd)
                    Txt("${current.artist} · Synced", ST.LabelMd, SC.OnSurfaceVariant)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(SS.GroupStart).background(SC.Primary).tap(onInvite, 0.95f),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) { MIcon("person_add", 18.dp, SC.OnPrimary); Txt("Invite", ST.LabelLg, SC.OnPrimary) }
            Box(Modifier.heightIn(min = 48.dp).clip(SS.GroupEnd).background(SC.SurfaceHigh).tap(onLeave, 0.95f).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Txt("Leave", ST.LabelLg) }
        }
    }
}

@Composable
private fun JoinField(onJoin: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt("Join a friend's Jam", ST.TitleLg)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CodeInput(code, { code = it }, Modifier.weight(1f))
            Box(Modifier.height(48.dp).clip(SS.Full).background(SC.Primary).tap({ onJoin(code) }, 0.95f).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Txt("Join", ST.LabelLg, SC.OnPrimary) }
        }
    }
}

@Composable
private fun CodeInput(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.height(48.dp).clip(SS.Full).background(SC.Surface).border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Txt("Enter code (e.g. SND-4829)", ST.BodyMd.copy(fontFamily = JetBrainsMono), SC.OnSurfaceVariant)
        BasicTextField(value, onChange, singleLine = true, textStyle = ST.BodyMd.copy(fontFamily = JetBrainsMono, color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InviteSheet(vm: AppVm, code: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.SurfaceLow, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = null, contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0) },
    ) {
        InviteContent(code, vm.jam?.members.orEmpty(), vm.user.name, onClose = onDismiss, onJoin = { vm.joinJam(it); onDismiss() }, onShare = {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, "Join my Soundly Jam: ${vm.api.base}/room/${code}")
            ctx.startActivity(android.content.Intent.createChooser(send, "Share Jam"))
        }, onCopy = {
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Jam link", "${vm.api.base}/room/${code}"))
            vm.toast = "Link copied"
        })
    }
}

@Composable
fun InviteContent(code: String, members: List<JamMember>, me: String, onClose: () -> Unit, onJoin: (String) -> Unit, onShare: () -> Unit, onCopy: () -> Unit) {
    var join by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), contentAlignment = Alignment.Center) { SheetHandle(36.dp) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt("Invite to Jam", ST.HeadlineLg)
            IconBtn("close", "Close", onClose, Modifier.offset(x = 12.dp), tint = SC.OnSurfaceVariant)
        }
        Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
                    (members.ifEmpty { listOf(JamMember("me", me)) }).take(3).forEachIndexed { i, m ->
                        Avatar(m.name, null, Modifier.size(56.dp).border(2.dp, SC.Surface, CircleShape), hue = 150 + i * 150)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt("Session code", ST.LabelMd, SC.OnSurfaceVariant)
                    Txt(if (code.length == 6) "SND-$code" else code.ifEmpty { "SND-4829" }, ST.DisplayLgMobile.copy(fontFamily = JetBrainsMono, letterSpacing = androidx.compose.ui.unit.TextUnit(0.1f, androidx.compose.ui.unit.TextUnitType.Em)), SC.Primary)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Copy link", onCopy, Modifier.weight(1f), kind = 1, icon = "content_copy", hPad = 8.dp)
                    Pill("Share", onShare, Modifier.weight(1f), kind = 0, icon = "share", hPad = 8.dp)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Join a friend's Jam", ST.TitleLg)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CodeInput(join, { join = it }, Modifier.weight(1f))
                    Box(Modifier.height(48.dp).clip(SS.Full).background(SC.Primary).tap({ onJoin(join) }, 0.95f).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Txt("Join", ST.LabelLg, SC.OnPrimary) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Friends", ST.TitleLg)
                val people = if (members.size > 1) members.drop(1).map { Triple(it.name, "In this Jam", true) } else Demo.friends
                people.forEachIndexed { i, (name, sub, connected) ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (connected) Avatar(name, null, Modifier.size(44.dp), hue = 300)
                            else Box(Modifier.size(44.dp).clip(CircleShape).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) { Txt(name.take(1), ST.TitleMd) }
                            Column {
                                Txt(name, ST.TitleMd)
                                Txt(sub, ST.LabelMd, if (connected) SC.Primary else SC.OnSurfaceVariant)
                            }
                        }
                        if (connected) Box(Modifier.clip(CircleShape).background(SC.Primary.copy(alpha = 0.2f)).padding(horizontal = 12.dp, vertical = 6.dp)) { Txt("Connected", ST.LabelMd, SC.Primary) }
                        else Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).background(SC.SurfaceHigh).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Txt("Invite", ST.LabelMd) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTrackSheet(vm: AppVm, onDismiss: () -> Unit) {
    val songs = (vm.searchSongs + vm.recent + vm.madeForYou + Demo.songs.takeIf { !vm.live }.orEmpty()).distinctBy { it.id }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SC.Surface, shape = SS.SheetTop, scrimColor = SC.Scrim.copy(alpha = 0.6f), dragHandle = { Box(Modifier.padding(vertical = 8.dp)) { SheetHandle() } }) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            SectionTitle("Add a track")
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(songs.size) { i ->
                    if (i > 0) Divider()
                    SongRow(songs[i], { vm.jamEnqueue(songs[i]); vm.toast = "Added ${songs[i].title}"; onDismiss() }) { MIcon("add", 20.dp, SC.Primary) }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121214, widthDp = 412, heightDp = 884)
@Composable
internal fun JamPreview() = SoundlyTheme {
    JamContent(JamState("SND482", listOf(JamMember("1", "Akash"), JamMember("2", "Maya")), listOf(Demo.nocturne, Demo.velvet, Demo.midnight), 0, true, true), "Akash", null, emptyList(), androidx.compose.foundation.lazy.rememberLazyListState(), {}, {}, {}, {}, {})
}

@Preview(showBackground = true, backgroundColor = 0xFF161619, widthDp = 412, heightDp = 884)
@Composable
internal fun InvitePreview() = SoundlyTheme { InviteContent("SND-4829", emptyList(), "Akash", {}, {}, {}, {}) }
