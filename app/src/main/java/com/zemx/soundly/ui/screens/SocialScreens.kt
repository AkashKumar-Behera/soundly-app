package com.zemx.soundly.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.data.ChatThread
import com.zemx.soundly.data.DirectMessage
import com.zemx.soundly.data.FriendProfile
import com.zemx.soundly.data.FriendUser
import com.zemx.soundly.data.SocialBanner
import com.zemx.soundly.data.createBlendPlaylist
import com.zemx.soundly.data.followUser
import com.zemx.soundly.data.friendFollowList
import com.zemx.soundly.data.friendProfile
import com.zemx.soundly.data.unfollowUser
import com.zemx.soundly.data.friends
import com.zemx.soundly.ui.components.Divider
import com.zemx.soundly.ui.components.SettingRow
import com.zemx.soundly.ui.components.Avatar
import com.zemx.soundly.ui.components.PageHeader
import com.zemx.soundly.ui.components.EmptyBlock
import com.zemx.soundly.ui.components.MIcon
import com.zemx.soundly.ui.components.Pill
import com.zemx.soundly.ui.components.SectionTitle
import com.zemx.soundly.ui.components.SheetHandle
import com.zemx.soundly.ui.components.SongRow
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.tap
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendProfileScreen(
    vm: AppVm,
    userId: String,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenChat: (userId: String, name: String, avatarUrl: String?) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var profile by remember(userId) { mutableStateOf<FriendProfile?>(null) }
    var loading by remember(userId) { mutableStateOf(true) }
    var followListKind by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userId) {
        loading = true
        profile = runCatching { vm.api.friendProfile(userId) }.getOrNull()
        loading = false
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageHeader(profile?.name ?: "Profile", onBack)
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Txt("Loading profile...", ST.BodyMd, SC.OnSurfaceVariant)
            }
        } else if (profile == null) {
            EmptyBlock("person_off", "User not found", "This profile could not be loaded.")
        } else {
            val p = profile!!
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Header card
                Column(
                    Modifier.fillMaxWidth().clip(SS.Xl).background(SC.Surface).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Avatar(p.name, p.avatarUrl, Modifier.size(84.dp), hue = (p.name.hashCode() and 0xffff) % 360)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt(p.name, ST.HeadlineMd)
                        if (p.isPro) {
                            Box(Modifier.clip(SS.Full).background(SC.Primary.copy(alpha = 0.2f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                Txt("PRO", ST.LabelSm.copy(fontWeight = FontWeight.Bold), SC.Primary)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(
                            Modifier.clip(SS.Md).tap({ followListKind = "followers" }).padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Txt("${p.followers}", ST.TitleMd)
                            Txt("Followers", ST.LabelSm, SC.OnSurfaceVariant)
                        }
                        Column(
                            Modifier.clip(SS.Md).tap({ followListKind = "following" }).padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Txt("${p.following}", ST.TitleMd)
                            Txt("Following", ST.LabelSm, SC.OnSurfaceVariant)
                        }
                    }
                    if (p.id != vm.user.id) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Pill(
                                text = if (p.isFollowing) "Following" else "Follow",
                                onClick = {
                                    val next = !p.isFollowing
                                    profile = p.copy(
                                        isFollowing = next,
                                        followers = (p.followers + if (next) 1 else -1).coerceAtLeast(0),
                                        canChat = next || p.followsYou,
                                    )
                                    scope.launch {
                                        val ok = runCatching {
                                            if (next) vm.api.followUser(p.id) else vm.api.unfollowUser(p.id)
                                            true
                                        }.getOrDefault(false)
                                        if (!ok) profile = p
                                        else vm.refreshFriendsNow()
                                    }
                                },
                                kind = if (p.isFollowing) 1 else 0,
                                height = 40.dp,
                                hPad = 20.dp,
                            )
                            Pill(
                                text = if (p.canChat) "Message" else "Follow to chat",
                                onClick = {
                                    if (p.canChat) onOpenChat(p.id, p.name, p.avatarUrl)
                                    else vm.say("Follow them to chat")
                                },
                                kind = if (p.canChat) 1 else 2,
                                height = 40.dp,
                                hPad = 18.dp,
                            )
                            Pill(
                                text = "Blend",
                                onClick = {
                                    scope.launch {
                                        val pid = runCatching { vm.api.createBlendPlaylist(p.id) }.getOrNull()
                                        if (pid != null) {
                                            vm.say("Blend playlist ready")
                                            onOpenPlaylist(pid)
                                        } else {
                                            vm.say("Could not create Blend")
                                        }
                                    }
                                },
                                kind = 1,
                                height = 40.dp,
                                hPad = 16.dp,
                            )
                        }
                    }
                }

                // Now Playing
                p.nowPlaying?.song?.let { npSong ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Listening now")
                        Row(
                            Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).tap({ vm.player.play(listOf(npSong), 0, p.name) }).padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MIcon(if (p.nowPlaying.playing) "graphic_eq" else "music_note", 22.dp, SC.Primary)
                            Column(Modifier.weight(1f)) {
                                Txt(npSong.title, ST.TitleMd, maxLines = 1)
                                Txt(npSong.artist, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                            }
                            MIcon("play_arrow", 22.dp, SC.OnSurface)
                        }
                    }
                }

                // Public Playlists
                if (p.playlists.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle("Public playlists")
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            p.playlists.forEach { pl ->
                                Column(
                                    Modifier.width(140.dp).clip(SS.Lg).background(SC.Surface).tap({ onOpenPlaylist(pl.id) }).padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(Modifier.size(116.dp).clip(SS.Md).background(SC.SurfaceHigh), contentAlignment = Alignment.Center) {
                                        MIcon("queue_music", 32.dp, SC.Primary)
                                    }
                                    Txt(pl.name, ST.TitleMd, maxLines = 1)
                                    Txt("${pl.songCount} songs", ST.LabelSm, SC.OnSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Top Songs
                if (p.topSongs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("Top songs (30 days)")
                        p.topSongs.forEachIndexed { idx, song ->
                            SongRow(
                                song = song,
                                active = vm.player.ui.value.song?.id == song.id,
                                onClick = { vm.player.play(p.topSongs, idx, "${p.name}'s top songs") },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(120.dp))
            }
        }
    }

    followListKind?.let { kind ->
        FollowListSheet(
            vm = vm,
            userId = userId,
            kind = kind,
            onDismiss = { followListKind = null },
            onOpenProfile = { uid ->
                followListKind = null
                onOpenProfile(uid)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FollowListSheet(
    vm: AppVm,
    userId: String,
    kind: String,
    onDismiss: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var list by remember(userId, kind) { mutableStateOf<List<FriendUser>>(emptyList()) }
    var loading by remember(userId, kind) { mutableStateOf(true) }

    LaunchedEffect(userId, kind) {
        loading = true
        list = runCatching { vm.api.friendFollowList(userId, kind) }.getOrDefault(emptyList())
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SC.Surface,
        shape = SS.SheetTop,
        scrimColor = SC.Scrim.copy(alpha = 0.6f),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
            Txt(if (kind == "followers") "Followers" else "Following", ST.HeadlineMd)
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!loading && list.isEmpty()) {
                    Txt("No users yet.", ST.BodyMd, SC.OnSurfaceVariant)
                }
                list.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth().clip(SS.Lg).background(SC.SurfaceHigh).tap({ onOpenProfile(u.id) }).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(u.name, u.avatarUrl, Modifier.size(40.dp), hue = (u.name.hashCode() and 0xffff) % 360)
                        Txt(u.name, ST.TitleMd, modifier = Modifier.weight(1f), maxLines = 1)
                        if (u.id != vm.user.id) {
                            Pill(
                                text = if (u.following) "Following" else "Follow",
                                onClick = {
                                    val next = !u.following
                                    list = list.map { if (it.id == u.id) it.copy(following = next) else it }
                                    scope.launch {
                                        val ok = runCatching {
                                            if (next) vm.api.followUser(u.id) else vm.api.unfollowUser(u.id)
                                            true
                                        }.getOrDefault(false)
                                        if (!ok) list = list.map { if (it.id == u.id) it.copy(following = !next) else it }
                                    }
                                },
                                kind = if (u.following) 1 else 0,
                                height = 34.dp,
                                hPad = 14.dp,
                                textStyle = ST.LabelMd,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatsListScreen(
    vm: AppVm,
    onBack: () -> Unit,
    onOpenChat: (userId: String, name: String, avatarUrl: String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        refreshing = true
        vm.chatRepo.refreshThreads()
        refreshing = false
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { PageHeader("Chats", onBack) }
            Pill(
                text = if (refreshing) "..." else "Refresh",
                onClick = {
                    scope.launch {
                        refreshing = true
                        vm.chatRepo.refreshThreads()
                        refreshing = false
                    }
                },
                kind = 1,
                height = 34.dp,
                hPad = 14.dp,
                textStyle = ST.LabelMd,
            )
        }

        val threads = vm.chatRepo.threads
        if (!refreshing && threads.isEmpty()) {
            EmptyBlock("chat_bubble_outline", "No messages yet", "Follow a friend and tap Message on their profile to start chatting.")
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(threads, key = { _, t -> t.userId }) { _, t ->
                    ChatThreadRow(t) { onOpenChat(t.userId, t.userName, t.avatarUrl) }
                }
                item { Spacer(Modifier.height(100.dp)) }
            }
        }
    }
}

@Composable
private fun ChatThreadRow(t: ChatThread, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).tap(onClick).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(t.userName, t.avatarUrl, Modifier.size(46.dp), hue = (t.userName.hashCode() and 0xffff) % 360)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Txt(t.userName, ST.TitleMd, maxLines = 1, modifier = Modifier.weight(1f))
                if (t.lastAt > 0L) Txt(formatShortTime(t.lastAt), ST.LabelSm, SC.OnSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val prefix = if (t.lastFromMe) "You: " else ""
                Txt("$prefix${t.lastText}", ST.BodyMd, if (t.unread > 0) SC.OnSurface else SC.OnSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                if (t.unread > 0) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(SC.Primary))
                }
            }
        }
    }
}

private val SONG_LINK_RE = Regex("""https?://[^\s]+/s/song/([A-Za-z0-9_-]+)""")
private val ANY_URL_RE = Regex("""https?://[^\s<>()]+""")
private val QUICK_EMOJIS = listOf("❤️", "😂", "😮", "😢", "🔥", "👍")

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DirectChatScreen(
    vm: AppVm,
    peerId: String,
    peerName: String,
    peerAvatar: String?,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    var loadingOlder by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val messages = vm.chatRepo.messagesByPeer[peerId].orEmpty()

    DisposableEffect(peerId) {
        vm.chatRepo.activePeerId = peerId
        onDispose {
            if (vm.chatRepo.activePeerId == peerId) vm.chatRepo.activePeerId = null
        }
    }

    LaunchedEffect(peerId) {
        runCatching { vm.chatRepo.loadMessages(peerId) }
        vm.chatRepo.markRead(peerId)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
            if (messages.last().from == peerId) {
                vm.chatRepo.markRead(peerId)
            }
        }
    }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var menuMsg by remember { mutableStateOf<com.zemx.soundly.data.DirectMessage?>(null) }
    var replyingTo by remember { mutableStateOf<com.zemx.soundly.data.DirectMessage?>(null) }
    var editingMsg by remember { mutableStateOf<com.zemx.soundly.data.DirectMessage?>(null) }
    var forwardingMsg by remember { mutableStateOf<com.zemx.soundly.data.DirectMessage?>(null) }
    var forwardFriends by remember { mutableStateOf<List<com.zemx.soundly.data.FriendUser>>(emptyList()) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(SC.Surface).tap(onBack), contentAlignment = Alignment.Center) {
                MIcon("arrow_back", 20.dp, SC.OnSurface)
            }
            Row(
                Modifier.weight(1f).clip(SS.Md).tap({ onOpenProfile(peerId) }).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(peerName, peerAvatar, Modifier.size(36.dp), hue = (peerName.hashCode() and 0xffff) % 360)
                Txt(peerName, ST.TitleMd, maxLines = 1)
            }
        }

        // Thin top mini-player strip (live real-time progress)
        val pUi = vm.shownPlayer(vm.player.ui.collectAsState().value)
        val livePosMs by vm.player.pos.collectAsState()
        pUi.song?.let { curSong ->
            val prog = if (pUi.durationMs > 0L) (livePosMs.toFloat() / pUi.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clip(SS.Md)
                    .background(SC.SurfaceHigh)
                    .tap({ vm.playerOpen = true }),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MIcon("music_note", 15.dp, SC.Primary)
                    Txt(curSong.title, ST.LabelMd, SC.OnSurface, maxLines = 1, modifier = Modifier.weight(1f))
                    Box(Modifier.size(32.dp).clip(CircleShape).tap({ vm.player.toggle() }), contentAlignment = Alignment.Center) {
                        MIcon(if (pUi.playing) "pause" else "play_arrow", 18.dp, SC.OnSurface)
                    }
                    Box(Modifier.size(32.dp).clip(CircleShape).tap({ vm.player.next() }), contentAlignment = Alignment.Center) {
                        MIcon("skip_next", 18.dp, SC.OnSurface)
                    }
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(SC.OutlineVariant.copy(alpha = 0.4f))) {
                    Box(Modifier.fillMaxWidth(prog).height(2.dp).background(SC.Primary))
                }
            }
        }

        errorMsg?.let { err ->
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(SS.Md).background(SC.Error.copy(alpha = 0.16f)).padding(10.dp)) {
                Txt(err, ST.LabelMd, SC.Error)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hasMore && messages.size >= 30) {
                item(key = "load_older") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Pill(
                            text = if (loadingOlder) "Loading..." else "Load older",
                            onClick = {
                                if (loadingOlder) return@Pill
                                val oldest = messages.firstOrNull()?.at ?: return@Pill
                                scope.launch {
                                    loadingOlder = true
                                    val older = runCatching { vm.chatRepo.loadMessages(peerId, before = oldest) }.getOrDefault(emptyList())
                                    if (older.isEmpty()) hasMore = false
                                    loadingOlder = false
                                }
                            },
                            kind = 1,
                            height = 32.dp,
                            hPad = 14.dp,
                            textStyle = ST.LabelSm,
                        )
                    }
                }
            }
            val lastMineIdx = messages.indexOfLast { it.from == vm.user.id }
            itemsIndexed(messages, key = { _, m -> m.id }) { idx, m ->
                val showDay = idx == 0 || !sameDay(messages[idx - 1].at, m.at)
                if (showDay) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Txt(formatDayHeader(m.at), ST.LabelSm, SC.OnSurfaceVariant)
                    }
                }
                val isMine = m.from == vm.user.id
                Column(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = {}, onLongClick = { menuMsg = m }),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                ) {
                    // Quoted reply preview if present
                    m.replyPreview?.let { rp ->
                        Row(
                            Modifier
                                .padding(bottom = 3.dp)
                                .widthIn(max = 260.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SC.Surface.copy(alpha = 0.85f))
                                .border(1.dp, SC.OutlineVariant, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(3.dp).height(26.dp).clip(CircleShape).background(SC.Primary))
                            Column(Modifier.weight(1f, fill = false)) {
                                Txt(if (rp.from == vm.user.id) "You" else peerName, ST.LabelSm, SC.Primary, maxLines = 1)
                                Txt(rp.text, ST.LabelSm, SC.OnSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                    when (m.kind) {
                        "sticker" -> {
                            val sha = m.payload?.get("id")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } ?: ""
                            if (sha.isNotBlank()) {
                                coil.compose.AsyncImage(
                                    model = "${vm.api.base}/api/chat-media/stickers/$sha",
                                    contentDescription = "Sticker",
                                    modifier = Modifier.size(140.dp),
                                )
                            } else {
                                Txt(m.text, ST.BodyMd, SC.OnSurface)
                            }
                        }
                        "gif" -> {
                            val gifUrl = m.payload?.get("url")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } ?: ""
                            if (gifUrl.isNotBlank()) {
                                coil.compose.AsyncImage(
                                    model = gifUrl,
                                    contentDescription = "GIF",
                                    modifier = Modifier.widthIn(max = 240.dp).heightIn(max = 200.dp).clip(SS.Lg),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                )
                            } else {
                                Txt(m.text, ST.BodyMd, SC.OnSurface)
                            }
                        }
                        "song" -> {
                            val p = m.payload
                            val sid = (p?.get("id") as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                            val sTitle = (p?.get("title") as? kotlinx.serialization.json.JsonPrimitive)?.content ?: m.text
                            val sArtist = (p?.get("artist") as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
                            ChatSongCard(vm.api.base, sid, sTitle, sArtist) { vm.playSongId(sid) }
                        }
                        "voice" -> {
                            val durSec = (m.payload?.get("durationSec") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
                            Row(
                                Modifier
                                    .widthIn(min = 160.dp, max = 260.dp)
                                    .clip(RoundedCornerShape(18.dp, 18.dp, if (isMine) 4.dp else 18.dp, if (isMine) 18.dp else 4.dp))
                                    .background(if (isMine) SC.Primary else SC.SurfaceHigh)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MIcon("mic", 18.dp, if (isMine) SC.OnPrimary else SC.Primary)
                                Txt("Voice note · ${durSec}s", ST.BodyMd, if (isMine) SC.OnPrimary else SC.OnSurface)
                            }
                        }
                        else -> {
                            val songMatch = SONG_LINK_RE.find(m.text)
                            val linkedSongId = songMatch?.groupValues?.getOrNull(1)
                            if (!linkedSongId.isNullOrBlank()) {
                                val known = (vm.recent + vm.recentlyAdded + vm.likes).firstOrNull { it.id == linkedSongId }
                                val label = m.text.replace(SONG_LINK_RE, "").trim().ifBlank { known?.title ?: "Shared song" }
                                ChatSongCard(vm.api.base, linkedSongId, known?.title ?: label, known?.artist ?: "Soundly") { vm.playSongId(linkedSongId) }
                            } else {
                                val firstUrl = ANY_URL_RE.find(m.text)?.value
                                Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        Modifier
                                            .widthIn(max = 280.dp)
                                            .clip(RoundedCornerShape(18.dp, 18.dp, if (isMine) 4.dp else 18.dp, if (isMine) 18.dp else 4.dp))
                                            .background(if (isMine) SC.Primary else SC.SurfaceHigh)
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Txt(m.text, ST.BodyMd, if (isMine) SC.OnPrimary else SC.OnSurface, maxLines = 20)
                                    }
                                    if (!firstUrl.isNullOrBlank()) {
                                        val preview = vm.chatRepo.linkPreviews[firstUrl]
                                        LaunchedEffect(firstUrl) { vm.chatRepo.fetchLinkPreview(firstUrl) }
                                        if (preview != null) {
                                            Column(
                                                Modifier
                                                    .widthIn(max = 280.dp)
                                                    .clip(SS.Lg)
                                                    .background(SC.SurfaceHigh)
                                                    .border(1.dp, SC.OutlineVariant, SS.Lg)
                                                    .tap({
                                                        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(preview.url))) }
                                                    }, 0.98f),
                                            ) {
                                                if (!preview.image.isNullOrBlank()) {
                                                    coil.compose.AsyncImage(
                                                        model = preview.image,
                                                        contentDescription = preview.title,
                                                        modifier = Modifier.fillMaxWidth().height(128.dp),
                                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                    )
                                                }
                                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    if (!preview.siteName.isNullOrBlank()) Txt(preview.siteName.uppercase(), ST.LabelSm, SC.Primary, maxLines = 1)
                                                    if (!preview.title.isNullOrBlank()) Txt(preview.title, ST.TitleMd, SC.OnSurface, maxLines = 2)
                                                    if (!preview.description.isNullOrBlank()) Txt(preview.description, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 2)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Reactions row
                    if (m.reactions.isNotEmpty()) {
                        val grouped = m.reactions.groupBy { it.emoji }
                        Row(
                            Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            grouped.forEach { (emoji, list) ->
                                val iReacted = list.any { it.userId == vm.user.id }
                                Row(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (iReacted) SC.Primary.copy(alpha = 0.22f) else SC.SurfaceHigh)
                                        .border(1.dp, if (iReacted) SC.Primary else SC.OutlineVariant, CircleShape)
                                        .tap({ scope.launch { vm.chatRepo.react(m.id, emoji) } }, 0.94f)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Txt(emoji, ST.LabelSm)
                                    if (list.size > 1) Txt("${list.size}", ST.LabelSm, SC.OnSurfaceVariant)
                                }
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp),
                    ) {
                        if (m.editedAt != null) Txt("edited", ST.LabelSm, SC.OnSurfaceVariant)
                        Txt(formatShortTime(m.at), ST.LabelSm, SC.OnSurfaceVariant)
                        if (isMine) {
                            when {
                                m.pending -> MIcon("schedule", 13.dp, SC.OnSurfaceVariant)
                                m.readAt != null -> MIcon("done_all", 14.dp, SC.Primary)
                                else -> MIcon("done_all", 14.dp, SC.OnSurfaceVariant)
                            }
                            if (idx == lastMineIdx && m.readAt != null) {
                                Txt("Seen", ST.LabelSm, SC.Primary)
                            }
                        }
                    }
                }
            }
        }

        // Reply or Edit banner above composer
        val activeReply = replyingTo
        val activeEdit = editingMsg
        if (activeEdit != null || activeReply != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(SS.Md)
                    .background(SC.SurfaceHigh)
                    .border(1.dp, SC.OutlineVariant, SS.Md)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.width(3.dp).height(28.dp).clip(CircleShape).background(SC.Primary))
                Column(Modifier.weight(1f)) {
                    Txt(
                        if (activeEdit != null) "Editing message" else "Replying to ${if (activeReply?.from == vm.user.id) "yourself" else peerName}",
                        ST.LabelSm,
                        SC.Primary,
                    )
                    Txt(activeEdit?.text ?: activeReply?.text ?: "", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                }
                Box(Modifier.size(28.dp).clip(CircleShape).tap({
                    editingMsg = null
                    replyingTo = null
                    if (activeEdit != null) draft = ""
                }), contentAlignment = Alignment.Center) {
                    MIcon("close", 16.dp, SC.OnSurfaceVariant)
                }
            }
        }

        // Input bar (Sticker/GIF picker + text + Voice hold-to-record / Send)
        var mediaPickerOpen by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(SC.SurfaceHigh).tap({ mediaPickerOpen = true }),
                contentAlignment = Alignment.Center,
            ) {
                MIcon("mood", 20.dp, SC.OnSurface)
            }
            Box(
                Modifier.weight(1f).heightIn(min = 46.dp).clip(SS.Full).background(SC.SurfaceHigh)
                    .border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.isEmpty()) Txt("Message...", ST.BodyMd, SC.OnSurfaceVariant)
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    textStyle = ST.BodyMd.copy(color = SC.OnSurface),
                    cursorBrush = SolidColor(SC.Primary),
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
            }
            if (draft.trim().isNotEmpty()) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(SC.Primary).tap({
                        val text = draft.trim()
                        if (text.isEmpty()) return@tap
                        val editTarget = editingMsg
                        val replyTarget = replyingTo
                        draft = ""
                        editingMsg = null
                        replyingTo = null
                        errorMsg = null
                        scope.launch {
                            if (editTarget != null) {
                                vm.chatRepo.editMessage(editTarget.id, text)
                            } else {
                                val rp = replyTarget?.let { com.zemx.soundly.data.ReplyPreview(it.id, it.from, it.text, it.kind) }
                                val res = vm.chatRepo.send(vm.user.id, peerId, text, replyTo = replyTarget?.id, replyPreview = rp)
                                res.onFailure { e -> errorMsg = e.message }
                            }
                        }
                    }),
                    contentAlignment = Alignment.Center,
                ) {
                    MIcon(if (editingMsg != null) "check" else "send", 20.dp, SC.OnPrimary)
                }
            } else {
                VoiceRecordButton(vm = vm, peerId = peerId) { voiceId, durSec ->
                    scope.launch {
                        val payload = kotlinx.serialization.json.buildJsonObject {
                            put("id", kotlinx.serialization.json.JsonPrimitive(voiceId))
                            put("durationSec", kotlinx.serialization.json.JsonPrimitive(durSec))
                        }
                        val rp = replyingTo?.let { com.zemx.soundly.data.ReplyPreview(it.id, it.from, it.text, it.kind) }
                        val rid = replyingTo?.id
                        replyingTo = null
                        vm.chatRepo.sendRich(vm.user.id, peerId, "voice", "Voice note", payload, replyTo = rid, replyPreview = rp)
                    }
                }
            }
        }
        // Long-press message action sheet
        menuMsg?.let { target ->
            val isMine = target.from == vm.user.id
            ModalBottomSheet(
                onDismissRequest = { menuMsg = null },
                containerColor = SC.Surface,
                shape = SS.SheetTop,
                dragHandle = null,
            ) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().padding(bottom = 4.dp), contentAlignment = Alignment.Center) { SheetHandle() }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        QUICK_EMOJIS.forEach { emoji ->
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(SC.SurfaceHigh).tap({
                                    menuMsg = null
                                    scope.launch { vm.chatRepo.react(target.id, emoji) }
                                }, 0.9f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Txt(emoji, ST.HeadlineMd)
                            }
                        }
                    }
                    Divider()
                    SettingRow("reply", "Reply", null, {
                        replyingTo = target
                        editingMsg = null
                        menuMsg = null
                    })
                    SettingRow("forward", "Forward", null, {
                        forwardingMsg = target
                        menuMsg = null
                        scope.launch { forwardFriends = runCatching { vm.api.friends() }.getOrDefault(emptyList()) }
                    })
                    if (target.text.isNotBlank()) {
                        SettingRow("content_copy", "Copy", null, {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(target.text))
                            vm.say("Copied")
                            menuMsg = null
                        })
                    }
                    if (isMine && target.kind == "text") {
                        SettingRow("edit", "Edit", null, {
                            editingMsg = target
                            replyingTo = null
                            draft = target.text
                            menuMsg = null
                        })
                    }
                    SettingRow("delete_outline", "Delete for me", null, {
                        menuMsg = null
                        scope.launch { vm.chatRepo.deleteMessage(target.id, forEveryone = false) }
                    })
                    if (isMine) {
                        SettingRow("delete_forever", "Delete for everyone", "Removes for both people", {
                            menuMsg = null
                            scope.launch { vm.chatRepo.deleteMessage(target.id, forEveryone = true) }
                        })
                    }
                }
            }
        }
        // Forward friend picker sheet
        forwardingMsg?.let { fwd ->
            ModalBottomSheet(
                onDismissRequest = { forwardingMsg = null },
                containerColor = SC.Surface,
                shape = SS.SheetTop,
                dragHandle = null,
            ) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SheetHandle() }
                    Txt("Forward to friend", ST.TitleLg)
                    if (forwardFriends.isEmpty()) {
                        Txt("No friends found yet.", ST.BodyMd, SC.OnSurfaceVariant, Modifier.padding(vertical = 12.dp))
                    } else {
                        forwardFriends.take(15).forEach { f ->
                            Row(
                                Modifier.fillMaxWidth().clip(SS.Md).tap({
                                    forwardingMsg = null
                                    scope.launch {
                                        if (fwd.kind == "text") vm.chatRepo.send(vm.user.id, f.id, fwd.text)
                                        else vm.chatRepo.sendRich(vm.user.id, f.id, fwd.kind, fwd.text, fwd.payload)
                                        vm.say("Forwarded to ${f.name}")
                                    }
                                }, 0.97f).padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(f.name, f.avatarUrl, Modifier.size(38.dp), hue = (f.name.hashCode() and 0xffff) % 360)
                                Txt(f.name, ST.TitleMd, modifier = Modifier.weight(1f))
                                MIcon("send", 18.dp, SC.Primary)
                            }
                        }
                    }
                }
            }
        }
        if (mediaPickerOpen) {
            ChatMediaPickerSheet(
                vm = vm,
                onDismiss = { mediaPickerOpen = false },
                onSendSticker = { sha ->
                    scope.launch {
                        val payload = kotlinx.serialization.json.buildJsonObject {
                            put("id", kotlinx.serialization.json.JsonPrimitive(sha))
                        }
                        val rp = replyingTo?.let { com.zemx.soundly.data.ReplyPreview(it.id, it.from, it.text, it.kind) }
                        val rid = replyingTo?.id
                        replyingTo = null
                        vm.chatRepo.sendRich(vm.user.id, peerId, "sticker", "Sticker", payload, replyTo = rid, replyPreview = rp)
                    }
                },
                onSendGif = { gif ->
                    scope.launch {
                        val payload = kotlinx.serialization.json.buildJsonObject {
                            put("id", kotlinx.serialization.json.JsonPrimitive(gif.id))
                            put("url", kotlinx.serialization.json.JsonPrimitive(gif.url))
                        }
                        val rp = replyingTo?.let { com.zemx.soundly.data.ReplyPreview(it.id, it.from, it.text, it.kind) }
                        val rid = replyingTo?.id
                        replyingTo = null
                        vm.chatRepo.sendRich(vm.user.id, peerId, "gif", gif.title.ifBlank { "GIF" }, payload, replyTo = rid, replyPreview = rp)
                    }
                },
            )
        }
    }
}

@Composable
private fun ChatSongCard(apiBase: String, sid: String, title: String, artist: String, onPlay: () -> Unit) {
    Column(
        Modifier
            .widthIn(max = 270.dp)
            .clip(SS.Lg)
            .background(SC.SurfaceHigh)
            .border(1.dp, SC.OutlineVariant, SS.Lg)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Txt("Listen to this", ST.LabelSm, SC.Primary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (sid.isNotBlank()) {
                coil.compose.AsyncImage(
                    model = "$apiBase/api/thumb/$sid",
                    contentDescription = title,
                    modifier = Modifier.size(48.dp).clip(SS.Md),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            }
            Column(Modifier.weight(1f)) {
                Txt(title, ST.TitleMd, SC.OnSurface, maxLines = 1)
                if (artist.isNotBlank()) Txt(artist, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
            }
            if (sid.isNotBlank()) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(SC.Primary).tap(onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    MIcon("play_arrow", 20.dp, SC.OnPrimary, filled = true)
                }
            }
        }
    }
}

@Composable
fun SocialBannerOverlay(
    vm: AppVm,
    onOpenChat: (userId: String, name: String, avatarUrl: String?) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val banner = vm.chatRepo.banner ?: return
    val scope = rememberCoroutineScope()
    LaunchedEffect(banner) {
        delay(4500)
        if (vm.chatRepo.banner == banner) vm.chatRepo.banner = null
    }
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        when (banner) {
            is SocialBanner.Dm -> {
                Row(
                    Modifier.fillMaxWidth().clip(SS.Lg).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Lg)
                        .tap({
                            vm.chatRepo.banner = null
                            onOpenChat(banner.userId, banner.name, banner.avatarUrl)
                        }).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(banner.name, banner.avatarUrl, Modifier.size(38.dp), hue = (banner.name.hashCode() and 0xffff) % 360)
                    Column(Modifier.weight(1f)) {
                        Txt(banner.name, ST.TitleMd, maxLines = 1)
                        Txt(banner.text, ST.BodyMd, SC.OnSurfaceVariant, maxLines = 1)
                    }
                    MIcon("chat", 18.dp, SC.Primary)
                }
            }
            is SocialBanner.Followed -> {
                Row(
                    Modifier.fillMaxWidth().clip(SS.Lg).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Lg)
                        .tap({
                            vm.chatRepo.banner = null
                            onOpenProfile(banner.userId)
                        }).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(banner.name, banner.avatarUrl, Modifier.size(38.dp), hue = (banner.name.hashCode() and 0xffff) % 360)
                    Txt("${banner.name} followed you", ST.TitleMd, maxLines = 1, modifier = Modifier.weight(1f))
                    Pill(
                        text = "Follow back",
                        onClick = {
                            vm.chatRepo.banner = null
                            scope.launch {
                                runCatching { vm.api.followUser(banner.userId) }
                                vm.say("Followed ${banner.name}")
                            }
                        },
                        kind = 0,
                        height = 32.dp,
                        hPad = 12.dp,
                        textStyle = ST.LabelSm,
                    )
                }
            }
        }
    }
}

private fun sameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

private fun formatDayHeader(ms: Long): String {
    val now = System.currentTimeMillis()
    if (sameDay(ms, now)) return "Today"
    if (sameDay(ms, now - 86400_000L)) return "Yesterday"
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))
}

private fun formatShortTime(ms: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
