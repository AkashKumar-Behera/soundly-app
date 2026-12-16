package com.zemx.soundly.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

        // Thin top mini-player strip
        val pUi = vm.shownPlayer(vm.player.ui.collectAsState().value)
        pUi.song?.let { curSong ->
            val prog = if (pUi.durationMs > 0L) (pUi.positionMs.toFloat() / pUi.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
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
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                ) {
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
                                            model = "${vm.api.base}/api/thumb/$sid",
                                            contentDescription = sTitle,
                                            modifier = Modifier.size(48.dp).clip(SS.Md),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Txt(sTitle, ST.TitleMd, SC.OnSurface, maxLines = 1)
                                        if (sArtist.isNotBlank()) Txt(sArtist, ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                                    }
                                    if (sid.isNotBlank()) {
                                        Box(
                                            Modifier.size(36.dp).clip(CircleShape).background(SC.Primary).tap({ vm.playSongId(sid) }),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            MIcon("play_arrow", 20.dp, SC.OnPrimary, filled = true)
                                        }
                                    }
                                }
                            }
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
                            Box(
                                Modifier
                                    .widthIn(max = 280.dp)
                                    .clip(RoundedCornerShape(18.dp, 18.dp, if (isMine) 4.dp else 18.dp, if (isMine) 18.dp else 4.dp))
                                    .background(if (isMine) SC.Primary else SC.SurfaceHigh)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Txt(m.text, ST.BodyMd, if (isMine) SC.OnPrimary else SC.OnSurface, maxLines = 20)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)) {
                        Txt(formatShortTime(m.at), ST.LabelSm, SC.OnSurfaceVariant)
                        if (isMine && idx == lastMineIdx && m.readAt != null) {
                            Txt("Seen", ST.LabelSm, SC.Primary)
                        }
                    }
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
                        draft = ""
                        errorMsg = null
                        scope.launch {
                            val res = vm.chatRepo.send(vm.user.id, peerId, text)
                            res.onFailure { e -> errorMsg = e.message }
                        }
                    }),
                    contentAlignment = Alignment.Center,
                ) {
                    MIcon("send", 20.dp, SC.OnPrimary)
                }
            } else {
                VoiceRecordButton(vm = vm, peerId = peerId) { voiceId, durSec ->
                    scope.launch {
                        val payload = kotlinx.serialization.json.buildJsonObject {
                            put("id", kotlinx.serialization.json.JsonPrimitive(voiceId))
                            put("durationSec", kotlinx.serialization.json.JsonPrimitive(durSec))
                        }
                        vm.chatRepo.sendRich(vm.user.id, peerId, "voice", "Voice note", payload)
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
                        vm.chatRepo.sendRich(vm.user.id, peerId, "sticker", "Sticker", payload)
                    }
                },
                onSendGif = { gif ->
                    scope.launch {
                        val payload = kotlinx.serialization.json.buildJsonObject {
                            put("id", kotlinx.serialization.json.JsonPrimitive(gif.id))
                            put("url", kotlinx.serialization.json.JsonPrimitive(gif.url))
                        }
                        vm.chatRepo.sendRich(vm.user.id, peerId, "gif", gif.title.ifBlank { "GIF" }, payload)
                    }
                },
            )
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
