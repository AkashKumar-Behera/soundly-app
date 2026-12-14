package com.zemx.soundly.ui.screens

import com.zemx.soundly.nav.Routes
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.fillMaxSize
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
    if (vm.chatOpen) JamChatSheet(vm) { vm.chatOpen = false }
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
        MenuEntry("Copy code", "tag", { copy("Code", jam.code) }),
        MenuEntry("Copy invite", "link", { copy("Invite", "Join my Soundly room, let's listen together \uD83C\uDFA7\n$link") }),
        MenuEntry("Share invite", "share", { inviteOpen = true }),
    ) + (if (JamChat.ENABLED) listOf(MenuEntry("Room chat" + (if (vm.chatUnread > 0) " (${vm.chatUnread} new)" else ""), "chat", { vm.chatOpen = true; vm.chatUnread = 0 })) else emptyList()) + listOf(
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
    LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 180.dp)) {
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
            items(jam.queue.size, contentType = { "song" }) { i ->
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
    val current = jam.queue.getOrNull(jam.index)
    Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        JamStarTopology(members = members, connected = jam.connected)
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

/** Star topology: host avatar in the center, every connected member around a circle with animated lines and live dots. */
@Composable
private fun JamStarTopology(members: List<JamMember>, connected: Boolean) {
    val host = members.first()
    val satellites = members.drop(1)
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "jamPulse")
        .animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(1600),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "p",
        )
    val lineColor = SC.Primary
    val heightDp = if (satellites.isEmpty()) 130.dp else 240.dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(heightDp), contentAlignment = Alignment.Center) {
            if (satellites.isNotEmpty()) {
                val radiusDp = if (satellites.size > 6) 86.dp else 78.dp
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = radiusDp.toPx()
                    satellites.forEachIndexed { i, _ ->
                        val angle = (2.0 * Math.PI * i / satellites.size) - Math.PI / 2.0
                        val sx = cx + (r * kotlin.math.cos(angle)).toFloat()
                        val sy = cy + (r * kotlin.math.sin(angle)).toFloat()
                        drawLine(
                            color = lineColor.copy(alpha = 0.25f + 0.55f * pulse),
                            start = androidx.compose.ui.geometry.Offset(cx, cy),
                            end = androidx.compose.ui.geometry.Offset(sx, sy),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                    }
                }
                satellites.forEachIndexed { i, m ->
                    val angle = (2.0 * Math.PI * i / satellites.size) - Math.PI / 2.0
                    val ox = (radiusDp.value * kotlin.math.cos(angle)).dp
                    val oy = (radiusDp.value * kotlin.math.sin(angle)).dp
                    Column(
                        Modifier.offset(x = ox, y = oy),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(Modifier.size(44.dp)) {
                            Avatar(m.name, m.avatarUrl, Modifier.size(44.dp).border(2.dp, SC.Primary.copy(alpha = 0.7f), CircleShape), hue = (m.id.hashCode() and 0xffff) % 360)
                            Box(Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape).background(SC.Surface).padding(2.dp)) {
                                Box(Modifier.fillMaxSize().clip(CircleShape).background(SC.Primary))
                            }
                        }
                        Txt(m.name.substringBefore(' '), ST.LabelSm, SC.OnSurface, maxLines = 1)
                    }
                }
            }
            // Host in the center
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.size(62.dp)) {
                    Avatar(host.name, host.avatarUrl, Modifier.size(62.dp).border(2.5.dp, SC.Primary, CircleShape), hue = 150)
                    Box(Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(SC.Surface).padding(2.dp)) {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(SC.Primary))
                    }
                }
                Txt(host.name.substringBefore(' '), ST.LabelMd, SC.OnSurface, maxLines = 1)
            }
        }
        Txt(
            if (connected) "Listening live · ${members.size} ${if (members.size == 1) "person" else "people"}" else "Connecting…",
            ST.LabelMd,
            SC.Primary,
        )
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
        if (value.isEmpty()) Txt("Enter code (e.g. ABC234)", ST.BodyMd.copy(fontFamily = JetBrainsMono), SC.OnSurfaceVariant)
        BasicTextField(value, { onChange(it.uppercase().take(6)) }, singleLine = true, textStyle = ST.BodyMd.copy(fontFamily = JetBrainsMono, color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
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
                .putExtra(android.content.Intent.EXTRA_TEXT, "Join my Soundly room, let's listen together \uD83C\uDFA7\n${vm.api.base}/room/${code}")
            ctx.startActivity(android.content.Intent.createChooser(send, "Share Jam"))
        }, onCopy = {
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Jam invite", "Join my Soundly room, let's listen together \uD83C\uDFA7\n${vm.api.base}/room/${code}"))
            vm.say("Invite copied")
        })
    }
}

@Composable
fun InviteContent(code: String, members: List<JamMember>, me: String, onClose: () -> Unit, onJoin: (String) -> Unit, onShare: () -> Unit, onCopy: () -> Unit) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 180.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), contentAlignment = Alignment.Center) { SheetHandle(36.dp) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Txt("Invite to Jam", ST.HeadlineLg)
            IconBtn("close", "Close", onClose, Modifier.offset(x = 12.dp), tint = SC.OnSurfaceVariant)
        }
        Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.fillMaxWidth().clip(SS.Expressive).background(SC.Surface).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
                    (members.ifEmpty { listOf(JamMember("me", me)) }).take(3).forEachIndexed { i, m ->
                        Avatar(m.name, m.avatarUrl, Modifier.size(56.dp).border(2.dp, SC.Surface, CircleShape), hue = 150 + i * 150)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt("Session code", ST.LabelMd, SC.OnSurfaceVariant)
                    Txt(code, ST.DisplayLgMobile.copy(fontFamily = JetBrainsMono, letterSpacing = androidx.compose.ui.unit.TextUnit(0.1f, androidx.compose.ui.unit.TextUnitType.Em)), SC.Primary)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Copy link", onCopy, Modifier.weight(1f), kind = 1, icon = "content_copy", hPad = 8.dp)
                    Pill("Share", onShare, Modifier.weight(1f), kind = 0, icon = "share", hPad = 8.dp)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(if (members.size > 1) "In this Jam (${members.size})" else "In this Jam", ST.TitleLg)
                if (members.size <= 1) Txt("Just you for now. Share the code or link and people appear here as they join.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
                members.ifEmpty { listOf(JamMember("me", me)) }.forEachIndexed { i, m ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(m.name, m.avatarUrl, Modifier.size(44.dp), hue = 150 + i * 90)
                        Column(Modifier.weight(1f)) {
                            Txt(if (m.name == me) "${m.name} (you)" else m.name, ST.TitleMd)
                            Txt("Listening now", ST.LabelMd, SC.Primary)
                        }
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
                items(songs.size, contentType = { "song" }) { i ->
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
internal fun InvitePreview() = SoundlyTheme { InviteContent("K7M2QX", listOf(JamMember("1", "Akash")), "Akash", {}, {}, {}, {}) }
