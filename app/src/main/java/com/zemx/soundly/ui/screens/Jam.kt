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
import com.zemx.soundly.data.friends
import com.zemx.soundly.data.inviteToJam
import kotlinx.coroutines.launch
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
    var activeTab by remember { mutableStateOf(0) } // 0 = Queue, 1 = Chat, 2 = Members
    var kickTarget by remember { mutableStateOf<JamMember?>(null) }
    var chatDraft by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    ScrollTopEffect(vm, Routes.Jam, state)
    val jam = vm.jam
    val isHost = jam != null && jam.hostId != null && jam.hostId == vm.user.id
    val link = "${vm.api.base}/room/${jam?.code.orEmpty()}"

    androidx.compose.runtime.LaunchedEffect(activeTab, jam != null) {
        vm.chatOpen = (jam != null && activeTab == 1)
        if (activeTab == 1) vm.chatUnread = 0
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { vm.chatOpen = false }
    }

    fun copy(label: String, text: String) {
        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text)); vm.say("$label copied")
    }
    val hostItems = if (jam != null && isHost) listOf(
        MenuEntry(if (jam.locked) "Unlock room" else "Lock room", "lock", { vm.jamHostLock(!jam.locked) }),
        MenuEntry(if (jam.hostOnlySkip) "Allow everyone to skip" else "Host-only skip", "skip_next", { vm.jamHostOnlySkip(!jam.hostOnlySkip) }),
    ) else emptyList()
    val menu = if (jam == null) listOf(
        MenuEntry("Start a Jam", "play_circle", vm::createJam),
        MenuEntry("Jam notifications", "notifications", { go(Routes.Notifications) }),
    ) else hostItems + listOf(
        MenuEntry("Copy code", "tag", { copy("Code", jam.code) }),
        MenuEntry("Copy invite", "link", { copy("Invite", "Join my Soundly room, let's listen together \uD83C\uDFA7\n$link") }),
        MenuEntry("Share invite", "share", { inviteOpen = true }),
        MenuEntry("Jam notifications", "notifications", { go(Routes.Notifications) }),
        MenuEntry("Leave Jam", "logout", vm::leaveJam),
    )

    LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 220.dp)) {
        item { LargeHeader("Jam", end = { MoreMenu("Jam options", menu) }) }
        item {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                if (jam == null) {
                    EmptyBlock(
                        "group", "Listen together", "Start a Jam and everyone in it hears the same song at the same time. Share the code to invite friends.",
                        "Start a Jam", vm::createJam,
                    )
                    if (vm.jamError != null) Txt(vm.jamError!!, ST.LabelMd, SC.Error)
                    JoinField(onJoin = vm::joinJam)

                    // Friends section inside Jam tab
                    JamFriendsSection(vm = vm, go = go)
                } else {
                    SessionCard(jam, vm.user.name, { inviteOpen = true }, vm::leaveJam)
                    // Segmented Tabs: Queue | Chat | Members
                    Row(
                        Modifier.fillMaxWidth().clip(SS.Full).background(SC.Surface).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val tabs = listOf(
                            "Queue",
                            if (vm.chatUnread > 0 && activeTab != 1) "Chat (${vm.chatUnread})" else "Chat",
                            "Members (${jam.members.size.coerceAtLeast(1)})",
                        )
                        tabs.forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            Box(
                                Modifier.weight(1f).heightIn(min = 40.dp).clip(SS.Full)
                                    .background(if (selected) SC.Primary else androidx.compose.ui.graphics.Color.Transparent)
                                    .tap({ activeTab = idx }, 0.96f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Txt(label, ST.LabelMd, if (selected) SC.OnPrimary else SC.OnSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        if (jam != null) {
            when (activeTab) {
                0 -> {
                    item {
                        Row(Modifier.padding(horizontal = 24.dp).padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Shared queue")
                            Box(Modifier.heightIn(min = 48.dp).tap({ addOpen = true }, 0.95f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { Txt("+ Add track", ST.LabelLg, SC.Primary) }
                        }
                    }
                    items(jam.queue.size, contentType = { "song" }) { i ->
                        val s = jam.queue[i]
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            if (i > 0) Divider()
                            SongRow(s, { vm.jamPlayQueue(i) }, subtitle = "${s.artist}${if (s.demo) " · Added by ${if (i % 2 == 0) "Maya" else "Akash"}" else ""}", active = i == jam.index) {
                                Txt(formatTime(s.durationSec), ST.MonoSm, SC.OnSurfaceVariant)
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!vm.user.isPro && !vm.user.isAdmin) {
                                Box(Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).padding(16.dp)) {
                                    Txt("Jam chat is a Soundly Pro perk. Upgrade to send messages in Jam rooms.", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
                                }
                            }
                            if (vm.chat.isEmpty()) {
                                Txt("No messages yet. Say hi!", ST.BodyMd, SC.OnSurfaceVariant)
                            } else {
                                vm.chat.forEach { msg ->
                                    if (msg.fromId == "system") {
                                        Box(Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
                                            Txt(msg.text, ST.LabelSm, SC.OnSurfaceVariant)
                                        }
                                    } else {
                                        val isMine = msg.fromId == vm.user.id || msg.fromName == vm.user.name
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                            verticalAlignment = Alignment.Bottom,
                                        ) {
                                            if (!isMine) {
                                                Avatar(msg.fromName, msg.avatarUrl, Modifier.size(28.dp), hue = (msg.fromName.hashCode() and 0xffff) % 360)
                                                Spacer(Modifier.width(8.dp))
                                            }
                                            Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
                                                if (!isMine) Txt(msg.fromName, ST.LabelSm, SC.Primary)
                                                Box(
                                                    Modifier.clip(SS.Lg)
                                                        .background(if (isMine) SC.Primary else SC.SurfaceHigh)
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                ) {
                                                    Txt(msg.text, ST.BodyMd, if (isMine) SC.OnPrimary else SC.OnSurface, maxLines = 10)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            // Quick emoji reactions
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("🔥", "❤️", "🎵", "👏", "😂").forEach { emo ->
                                    Box(
                                        Modifier.clip(SS.Full).background(SC.Surface).tap({ vm.sendChat(emo, null) }).padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) { Txt(emo, ST.BodyMd) }
                                }
                            }
                            // Input row
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.weight(1f).heightIn(min = 46.dp).clip(SS.Full).background(SC.SurfaceHigh)
                                        .border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (chatDraft.isEmpty()) Txt("Say something...", ST.BodyMd, SC.OnSurfaceVariant)
                                    BasicTextField(chatDraft, { chatDraft = it }, singleLine = true, textStyle = ST.BodyMd.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
                                }
                                Box(
                                    Modifier.size(46.dp).clip(CircleShape).background(if (chatDraft.isNotBlank()) SC.Primary else SC.SurfaceHigh).tap({
                                        val t = chatDraft.trim()
                                        if (t.isNotEmpty()) { chatDraft = ""; vm.sendChat(t, null) }
                                    }),
                                    contentAlignment = Alignment.Center,
                                ) { MIcon("send", 20.dp, if (chatDraft.isNotBlank()) SC.OnPrimary else SC.OnSurfaceVariant) }
                            }
                        }
                    }
                }
                2 -> {
                    val members = jam.members.ifEmpty { listOf(JamMember(vm.user.id, vm.user.name, vm.user.avatarUrl, vm.user.isPro)) }
                    items(members.size, contentType = { "member" }) { i ->
                        val m = members[i]
                        val isMe = m.id == vm.user.id
                        val isMemberHost = jam.hostId != null && jam.hostId == m.id
                        Row(
                            Modifier.padding(horizontal = 24.dp, vertical = 5.dp).fillMaxWidth().clip(SS.Lg).background(SC.Surface)
                                .tap(if (!isMe && m.id.isNotBlank()) ({ go(Routes.friendProfile(m.id)) }) else null)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(m.name, m.avatarUrl, Modifier.size(42.dp), hue = (m.name.hashCode() and 0xffff) % 360)
                            Column(Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Txt(m.name, ST.TitleMd, maxLines = 1)
                                    if (isMe) Txt("(you)", ST.LabelSm, SC.OnSurfaceVariant)
                                    if (isMemberHost) Txt("👑 Host", ST.LabelSm, SC.Primary)
                                    if (m.isPro) Txt("PRO", ST.LabelSm, SC.Primary)
                                }
                            }
                            if (isHost && !isMe) {
                                Pill("Kick", { kickTarget = m }, kind = 2, height = 34.dp, hPad = 12.dp, textStyle = ST.LabelSm)
                            }
                        }
                    }
                }
            }
        }
    }

    if (inviteOpen) InviteSheet(vm, jam?.code ?: "", onDismiss = { inviteOpen = false })
    if (addOpen) AddTrackSheet(vm, onDismiss = { addOpen = false })
    kickTarget?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { kickTarget = null }, containerColor = SC.SurfaceHigh, shape = SS.Xl,
            title = { Txt("Remove ${target.name}?", ST.HeadlineMd) },
            text = { Txt("They will be disconnected from this Jam room.", ST.BodyMd, SC.OnSurfaceVariant) },
            confirmButton = {
                Txt("Kick", ST.LabelLg, SC.Error, Modifier.tap({
                    vm.jamKickMember(target.id)
                    kickTarget = null
                }, 0.95f).padding(12.dp))
            },
            dismissButton = {
                Txt("Cancel", ST.LabelLg, SC.OnSurfaceVariant, Modifier.tap({ kickTarget = null }, 0.95f).padding(12.dp))
            },
        )
    }
}

@Composable
fun JamContent(jam: JamState?, me: String, error: String?, menu: List<MenuEntry>, state: androidx.compose.foundation.lazy.LazyListState, onStart: () -> Unit, onInvite: () -> Unit, onLeave: () -> Unit, onAdd: () -> Unit, onPlay: (Int) -> Unit, onJoin: (String) -> Unit = {}) {
    LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 220.dp)) {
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

@Composable
private fun JamFriendsSection(vm: AppVm, go: (String) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var friendsList by remember { mutableStateOf<List<com.zemx.soundly.data.FriendUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        loading = true
        friendsList = runCatching { vm.api.friends() }.getOrDefault(emptyList())
        loading = false
    }
    val nowByUser = vm.friendsNow.associateBy { it.userId }
    val threadsByPeer = vm.chatRepo.threads.associateBy { it.userId }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Friends")
            Pill("Find", { vm.friendsOpen = true }, kind = 1, height = 32.dp, hPad = 12.dp, textStyle = ST.LabelSm)
        }
        if (!loading && friendsList.isEmpty()) {
            Txt("Follow friends to chat or start a Jam together.", ST.BodyMd, SC.OnSurfaceVariant)
        }
        friendsList.forEach { f ->
            val now = nowByUser[f.id]
            val thread = threadsByPeer[f.id]
            val unread = thread?.unread ?: 0
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(SS.Lg)
                    .background(SC.Surface)
                    .tap({ go(Routes.directChat(f.id, f.name, f.avatarUrl)) })
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Avatar(f.name, f.avatarUrl, Modifier.size(44.dp), hue = (f.name.hashCode() and 0xffff) % 360)
                    if (now != null) {
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(SC.Graphite)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(SC.Primary)
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Txt(f.name, ST.TitleMd, maxLines = 1)
                        if (unread > 0) {
                            Box(Modifier.clip(CircleShape).background(SC.Primary).padding(horizontal = 6.dp, vertical = 1.dp)) {
                                Txt("$unread", ST.LabelSm, SC.OnPrimary)
                            }
                        }
                    }
                    val sub = now?.song?.let { "${it.title} · ${it.artist}" }
                        ?: thread?.lastText?.takeIf { it.isNotBlank() }
                        ?: if (f.mutual) "Mutual friend" else "Following"
                    Txt(sub, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(
                        text = "Chat",
                        onClick = { go(Routes.directChat(f.id, f.name, f.avatarUrl)) },
                        kind = 1,
                        height = 34.dp,
                        hPad = 12.dp,
                        textStyle = ST.LabelSm,
                    )
                    Pill(
                        text = "Jam",
                        onClick = {
                            scope.launch {
                                val code = runCatching { vm.api.inviteToJam(vm.jam?.code.orEmpty(), f.id) }.getOrNull()
                                if (code != null) {
                                    if (vm.jam == null) vm.joinJam(code)
                                    vm.say("Invited ${f.name} to Jam")
                                } else {
                                    vm.say("Could not send Jam invite")
                                }
                            }
                        },
                        kind = 0,
                        height = 34.dp,
                        hPad = 12.dp,
                        textStyle = ST.LabelSm,
                    )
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
