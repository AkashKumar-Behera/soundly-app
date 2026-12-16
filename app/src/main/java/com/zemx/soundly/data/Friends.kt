package com.zemx.soundly.data

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.zemx.soundly.AppVm
import com.zemx.soundly.ui.components.Avatar
import com.zemx.soundly.ui.components.MIcon
import com.zemx.soundly.ui.components.Pill
import com.zemx.soundly.ui.components.SectionTitle
import com.zemx.soundly.ui.components.SheetHandle
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.tap
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** Friend activity and follow graph, backed by /api/friends and /api/me/privacy. */
object Friends {
    const val ENABLED = true
}

data class FriendUser(
    val id: String,
    val name: String,
    val avatarUrl: String?,
    val following: Boolean,
    val username: String = "",
    val mutual: Boolean = false,
)
data class FriendNow(val userId: String, val name: String, val avatarUrl: String?, val song: Song?, val playing: Boolean, val at: Long)

/** GET /api/friends (list followed with mutual flag) or GET /api/friends/search?q= (min 2 chars). */
suspend fun Api.friends(q: String = ""): List<FriendUser> {
    if (!Friends.ENABLED) return emptyList()
    val trimmed = q.trim()
    val path = if (trimmed.length >= 2) "/api/friends/search?q=${enc(trimmed)}" else "/api/friends"
    val root = call("GET", path).obj()
    val arr = (root?.get("users").arr() ?: root?.get("friends").arr()).orEmpty()
    return arr.mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        FriendUser(
            id = o.str("id") ?: return@mapNotNull null,
            name = o.str("name") ?: "",
            avatarUrl = o.str("avatarUrl") ?: o.str("avatar_url"),
            following = o.bool("isFollowing") || o.bool("following"),
            username = o.str("username") ?: "",
            mutual = o.bool("mutual"),
        )
    }
}

/** GET /api/friends/now: who you follow and what they play (only users with share_activity = 1). */
suspend fun Api.friendsNow(): List<FriendNow> {
    if (!Friends.ENABLED) return emptyList()
    return call("GET", "/api/friends/now").obj()?.get("friends").arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val uid = o.str("userId") ?: return@mapNotNull null
        val sObj = o["song"].obj()
        val s = sObj?.let {
            val sid = it.str("id") ?: return@let null
            val title = it.str("title") ?: ""
            Song(sid, title, it.str("artist") ?: "", hasThumb = it.bool("hasThumb"), hue = hueOf(sid + title))
        }
        val at = (o["at"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: System.currentTimeMillis()
        FriendNow(uid, o.str("name") ?: "", o.str("avatarUrl"), s, o.bool("playing"), at)
    }
}

/** POST /api/friends/:userId: follow a user. */
suspend fun Api.followUser(userId: String) { if (Friends.ENABLED) call("POST", "/api/friends/$userId") }

/** DELETE /api/friends/:userId: unfollow a user. */
suspend fun Api.unfollowUser(userId: String) { if (Friends.ENABLED) call("DELETE", "/api/friends/$userId") }

/** PUT /api/me/privacy { shareActivity }: sync listening activity privacy toggle to server. */
suspend fun Api.setShareActivity(on: Boolean) {
    if (Friends.ENABLED) call("PUT", "/api/me/privacy", buildJsonObject { put("shareActivity", on) })
}

/** POST /api/rooms/:code/invite { userId } — invite a friend to a Jam room. */
suspend fun Api.inviteToJam(code: String, userId: String): String? {
    val c = code.ifBlank { "new" }
    val root = call("POST", "/api/rooms/$c/invite", buildJsonObject { put("userId", userId) }).obj()
    return root?.str("code")
}

/** POST /api/rooms/:code/decline { inviterId } — decline a Jam invite. */
suspend fun Api.declineJamInvite(code: String, inviterId: String) {
    call("POST", "/api/rooms/$code/decline", buildJsonObject { put("inviterId", inviterId) })
}

/** POST /api/playlists/blend { userId, playlistId? } — create or refresh a collaborative Blend playlist. */
suspend fun Api.createBlendPlaylist(userId: String, playlistId: String? = null): String? {
    val body = buildJsonObject {
        put("userId", userId)
        if (!playlistId.isNullOrBlank()) put("playlistId", playlistId)
    }
    return call("POST", "/api/playlists/blend", body).obj()?.str("id")
}

/** "Friends listening now" panel for Home and Profile. */
@Composable
fun FriendsListeningPanel(friends: List<FriendNow>, onPlay: (Song) -> Unit, modifier: Modifier = Modifier) {
    if (!Friends.ENABLED || friends.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Friends listening now")
        friends.forEach { f ->
            Row(
                Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).tap(f.song?.let { s -> { onPlay(s) } }, 0.98f).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(f.name, f.avatarUrl, Modifier.size(40.dp), hue = (f.name.hashCode() and 0xffff) % 360)
                Column(Modifier.weight(1f)) {
                    Txt(f.name, ST.TitleMd, maxLines = 1)
                    Txt(f.song?.let { "${it.title} · ${it.artist}" } ?: "Online", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                }
                if (f.playing) MIcon("graphic_eq", 18.dp, SC.Primary)
            }
        }
    }
}

/** Follow / unfollow people on your Soundly server — full-screen view with Mutuals & Following sections. */
@Composable
fun FriendsSheet(
    vm: AppVm,
    onDismiss: () -> Unit,
    onOpenProfile: (String) -> Unit = {},
    onOpenChats: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<FriendUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(q) {
        if (q.isNotBlank()) delay(220)
        loading = true
        list = runCatching { vm.api.friends(q) }.getOrDefault(emptyList())
        loading = false
    }
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 600.dp)
            .background(SC.Graphite)
            .padding(top = 40.dp)
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(40.dp).clip(SS.Full).background(SC.SurfaceHigh).tap(onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    MIcon("arrow_back", 20.dp, SC.OnSurface)
                }
                Txt("Friends", ST.HeadlineMd)
            }
            val unread = vm.chatRepo.unreadCount
            Pill(
                text = if (unread > 0) "Chats ($unread)" else "Chats",
                onClick = onOpenChats,
                kind = if (unread > 0) 0 else 1,
                height = 36.dp,
                hPad = 14.dp,
                textStyle = ST.LabelMd,
            )
        }
        Box(Modifier.fillMaxWidth().height(48.dp).clip(SS.Full).background(SC.SurfaceHigh).border(1.dp, SC.OutlineVariant, SS.Full).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            if (q.isEmpty()) Txt("Search people on Soundly...", ST.BodyLg, SC.OnSurfaceVariant)
            BasicTextField(q, { q = it }, singleLine = true, textStyle = ST.BodyLg.copy(color = SC.OnSurface), cursorBrush = SolidColor(SC.Primary), modifier = Modifier.fillMaxWidth())
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!loading && list.isEmpty()) {
                Txt(if (q.isBlank()) "You are not following anyone yet. Search by name to find friends." else "No people match \"$q\".", ST.BodyMd, SC.OnSurfaceVariant, maxLines = 3)
            } else if (q.isBlank()) {
                val mutuals = list.filter { it.mutual }
                val followingOnly = list.filter { !it.mutual }
                if (mutuals.isNotEmpty()) {
                    SectionTitle("Mutuals")
                    mutuals.forEach { u ->
                        FriendUserRow(u, onOpenProfile) { next ->
                            list = list.map { if (it.id == u.id) it.copy(following = next) else it }
                            scope.launch {
                                val ok = runCatching { if (next) vm.api.followUser(u.id) else vm.api.unfollowUser(u.id); true }.getOrDefault(false)
                                if (!ok) list = list.map { if (it.id == u.id) it.copy(following = !next) else it }
                                else vm.refreshFriendsNow()
                            }
                        }
                    }
                }
                if (followingOnly.isNotEmpty()) {
                    SectionTitle("Following")
                    followingOnly.forEach { u ->
                        FriendUserRow(u, onOpenProfile) { next ->
                            list = list.map { if (it.id == u.id) it.copy(following = next) else it }
                            scope.launch {
                                val ok = runCatching { if (next) vm.api.followUser(u.id) else vm.api.unfollowUser(u.id); true }.getOrDefault(false)
                                if (!ok) list = list.map { if (it.id == u.id) it.copy(following = !next) else it }
                                else vm.refreshFriendsNow()
                            }
                        }
                    }
                }
            } else {
                list.forEach { u ->
                    FriendUserRow(u, onOpenProfile) { next ->
                        list = list.map { if (it.id == u.id) it.copy(following = next) else it }
                        scope.launch {
                            val ok = runCatching { if (next) vm.api.followUser(u.id) else vm.api.unfollowUser(u.id); true }.getOrDefault(false)
                            if (!ok) list = list.map { if (it.id == u.id) it.copy(following = !next) else it }
                            else vm.refreshFriendsNow()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendUserRow(
    u: FriendUser,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(SS.Lg).background(SC.SurfaceHigh).tap({ onOpenProfile(u.id) }).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(u.name, u.avatarUrl, Modifier.size(40.dp), hue = (u.name.hashCode() and 0xffff) % 360)
        Column(Modifier.weight(1f)) {
            Txt(u.name, ST.TitleMd, maxLines = 1)
            if (u.username.isNotBlank()) Txt("@${u.username}", ST.LabelSm, SC.OnSurfaceVariant, maxLines = 1)
            else if (u.mutual) Txt("Mutual", ST.LabelSm, SC.Primary, maxLines = 1)
        }
        Pill(if (u.following) "Following" else "Follow", { onToggleFollow(!u.following) }, kind = if (u.following) 1 else 0, height = 36.dp, hPad = 14.dp, textStyle = ST.LabelMd)
    }
}
