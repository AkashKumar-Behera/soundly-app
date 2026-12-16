package com.zemx.soundly.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

data class FriendPlaylist(val id: String, val name: String, val coverUrl: String?, val songCount: Int)

data class FriendProfile(
    val id: String,
    val name: String,
    val avatarUrl: String?,
    val isPro: Boolean,
    val followers: Int,
    val following: Int,
    val isFollowing: Boolean,
    val followsYou: Boolean,
    val canChat: Boolean,
    val playlists: List<FriendPlaylist>,
    val topSongs: List<Song>,
    val nowPlaying: FriendNow?,
)

data class MessageReaction(val userId: String, val emoji: String)

data class ReplyPreview(val id: String, val from: String, val text: String, val kind: String = "text")

data class LinkPreviewData(val url: String, val title: String?, val description: String?, val image: String?, val siteName: String?)

data class DirectMessage(
    val id: String,
    val from: String,
    val to: String,
    val text: String,
    val at: Long,
    val readAt: Long?,
    val pending: Boolean = false,
    val kind: String = "text",
    val payload: JsonObject? = null,
    val replyTo: String? = null,
    val replyPreview: ReplyPreview? = null,
    val editedAt: Long? = null,
    val reactions: List<MessageReaction> = emptyList(),
)

data class GifItem(val id: String, val title: String, val previewUrl: String, val url: String, val width: Int, val height: Int)

data class ChatThread(
    val userId: String,
    val userName: String,
    val avatarUrl: String?,
    val lastText: String,
    val lastAt: Long,
    val lastFromMe: Boolean,
    val unread: Int,
)

sealed class SocialBanner {
    data class Dm(val userId: String, val name: String, val avatarUrl: String?, val text: String) : SocialBanner()
    data class Followed(val userId: String, val name: String, val avatarUrl: String?) : SocialBanner()
}

suspend fun Api.friendProfile(userId: String): FriendProfile? {
    val root = call("GET", "/api/friends/$userId/profile").obj() ?: return null
    val u = root["user"].obj() ?: return null
    val playlists = root["playlists"].arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        FriendPlaylist(
            id = o.str("id") ?: return@mapNotNull null,
            name = o.str("name") ?: "Playlist",
            coverUrl = o.str("coverUrl"),
            songCount = o.int("songCount") ?: 0,
        )
    }
    val topSongs = root["topSongs"].arr().orEmpty().mapNotNull { it.obj()?.let(::jamTrack) }
    val npObj = root["nowPlaying"].obj()
    val nowPlaying = npObj?.let { np ->
        val sObj = np["song"].obj()
        val song = sObj?.let {
            val sid = it.str("id") ?: return@let null
            val title = it.str("title") ?: ""
            Song(sid, title, it.str("artist") ?: "", hasThumb = it.bool("hasThumb"), hue = hueOf(sid + title))
        }
        val at = (np["at"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: System.currentTimeMillis()
        FriendNow(
            userId = u.str("id") ?: userId,
            name = u.str("name") ?: "",
            avatarUrl = u.str("avatarUrl"),
            song = song,
            playing = np.bool("playing"),
            at = at,
        )
    }
    return FriendProfile(
        id = u.str("id") ?: userId,
        name = u.str("name") ?: "Listener",
        avatarUrl = u.str("avatarUrl"),
        isPro = u.bool("pro") || u.bool("isPro"),
        followers = root.int("followers") ?: 0,
        following = root.int("following") ?: 0,
        isFollowing = root.bool("isFollowing"),
        followsYou = root.bool("followsYou"),
        canChat = root.bool("canChat"),
        playlists = playlists,
        topSongs = topSongs,
        nowPlaying = nowPlaying,
    )
}

suspend fun Api.friendFollowList(userId: String, kind: String): List<FriendUser> {
    val root = call("GET", "/api/friends/$userId/$kind").obj() ?: return emptyList()
    val arr = (root["users"].arr() ?: root["friends"].arr()).orEmpty()
    return arr.mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        FriendUser(
            id = o.str("id") ?: return@mapNotNull null,
            name = o.str("name") ?: "",
            avatarUrl = o.str("avatarUrl") ?: o.str("avatar_url"),
            following = o.bool("following") || o.bool("isFollowing"),
            username = o.str("username") ?: "",
        )
    }
}

suspend fun Api.chatsList(): List<ChatThread> {
    val root = call("GET", "/api/chats").obj() ?: return emptyList()
    return root["chats"].arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val u = o["user"].obj() ?: return@mapNotNull null
        val last = o["last"].obj()
        ChatThread(
            userId = u.str("id") ?: return@mapNotNull null,
            userName = u.str("name") ?: "Listener",
            avatarUrl = u.str("avatarUrl"),
            lastText = last?.str("text") ?: "",
            lastAt = (last?.get("at") as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L,
            lastFromMe = last?.bool("fromMe") == true,
            unread = o.int("unread") ?: 0,
        )
    }
}

suspend fun Api.chatsUnreadCount(): Int {
    val root = call("GET", "/api/chats/unread").obj() ?: return 0
    return root.int("count") ?: 0
}

private fun parsePayload(raw: kotlinx.serialization.json.JsonElement?): JsonObject? = when (raw) {
    is JsonObject -> raw
    is JsonPrimitive -> raw.content.takeIf { it.trimStart().startsWith("{") }?.let {
        runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it).obj() }.getOrNull()
    }
    else -> null
}

private fun parseDm(o: JsonObject): DirectMessage? {
    val id = o.str("id") ?: return null
    val at = (o["at"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: System.currentTimeMillis()
    val readAt = (o["readAt"] as? JsonPrimitive)?.doubleOrNull?.toLong()
    val editedAt = (o["editedAt"] as? JsonPrimitive)?.doubleOrNull?.toLong()
    val replyTo = o.str("replyTo")
    val rpObj = o["replyPreview"].obj()
    val replyPreview = rpObj?.let {
        val rid = it.str("id") ?: return@let null
        ReplyPreview(rid, it.str("from") ?: "", it.str("text") ?: "", it.str("kind") ?: "text")
    }
    val reactions = o["reactions"].arr().orEmpty().mapNotNull { e ->
        val ro = e.obj() ?: return@mapNotNull null
        val uid = ro.str("userId") ?: return@mapNotNull null
        val em = ro.str("emoji") ?: return@mapNotNull null
        MessageReaction(uid, em)
    }
    return DirectMessage(
        id = id,
        from = o.str("from") ?: "",
        to = o.str("to") ?: "",
        text = o.str("text") ?: "",
        at = at,
        readAt = readAt,
        kind = o.str("kind") ?: "text",
        payload = parsePayload(o["payload"]),
        replyTo = replyTo,
        replyPreview = replyPreview,
        editedAt = editedAt,
        reactions = reactions,
    )
}

suspend fun Api.chatMessages(userId: String, before: Long? = null, limit: Int = 50): List<DirectMessage> {
    val qs = buildString {
        append("?limit=$limit")
        if (before != null) append("&before=$before")
    }
    val root = call("GET", "/api/chats/$userId$qs").obj() ?: return emptyList()
    return root["messages"].arr().orEmpty().mapNotNull { it.obj()?.let(::parseDm) }
}

suspend fun Api.sendDirectMessage(userId: String, text: String): DirectMessage {
    val root = call("POST", "/api/chats/$userId", buildJsonObject { put("text", text) }).obj()
        ?: throw ApiException(500, "Could not send message")
    return root["message"].obj()?.let(::parseDm) ?: throw ApiException(500, "Invalid response")
}

suspend fun Api.markChatRead(userId: String) {
    call("POST", "/api/chats/$userId/read")
}

class ChatRepository(private val api: Api) {
    var unreadCount by mutableIntStateOf(0)
        private set
    var threads by mutableStateOf<List<ChatThread>>(emptyList())
        private set
    var activePeerId by mutableStateOf<String?>(null)
    var banner by mutableStateOf<SocialBanner?>(null)
    val messagesByPeer = mutableStateMapOf<String, List<DirectMessage>>()

    suspend fun refreshUnread() {
        unreadCount = runCatching { api.chatsUnreadCount() }.getOrDefault(unreadCount)
    }

    suspend fun refreshThreads() {
        val list = runCatching { api.chatsList() }.getOrNull() ?: return
        threads = list
        unreadCount = list.sumOf { it.unread }
    }

    suspend fun loadMessages(peerId: String, before: Long? = null): List<DirectMessage> {
        val loaded = api.chatMessages(peerId, before = before)
        val existing = messagesByPeer[peerId].orEmpty()
        val merged = if (before != null) {
            (loaded + existing).distinctBy { it.id }.sortedBy { it.at }
        } else {
            loaded.sortedBy { it.at }
        }
        messagesByPeer[peerId] = merged
        if (before == null) {
            threads = threads.map { if (it.userId == peerId) it.copy(unread = 0) else it }
            unreadCount = threads.sumOf { it.unread }
        }
        return loaded
    }

    suspend fun sendRich(
        myUserId: String,
        peerId: String,
        kind: String,
        text: String,
        payload: JsonObject? = null,
        replyTo: String? = null,
        replyPreview: ReplyPreview? = null,
    ): Result<DirectMessage> {
        val tempId = "pending-${System.nanoTime()}"
        val optimistic = DirectMessage(tempId, myUserId, peerId, text, System.currentTimeMillis(), null, pending = true, kind = kind, payload = payload, replyTo = replyTo, replyPreview = replyPreview)
        messagesByPeer[peerId] = messagesByPeer[peerId].orEmpty() + optimistic
        return try {
            val body = buildJsonObject {
                put("text", text)
                put("kind", kind)
                if (payload != null) put("payload", payload)
                if (replyTo != null) put("replyTo", replyTo)
            }
            val root = api.call("POST", "/api/chats/$peerId", body).obj()
            val m = root?.get("message").obj()
            val confirmed = m?.let(::parseDm) ?: optimistic.copy(pending = false)
            messagesByPeer[peerId] = messagesByPeer[peerId].orEmpty()
                .filterNot { it.id == tempId || it.id == confirmed.id } + confirmed
            Result.success(confirmed)
        } catch (e: Exception) {
            messagesByPeer[peerId] = messagesByPeer[peerId].orEmpty().filterNot { it.id == tempId }
            Result.failure(e)
        }
    }

    suspend fun send(myUserId: String, peerId: String, text: String, replyTo: String? = null, replyPreview: ReplyPreview? = null): Result<DirectMessage> {
        val tempId = "pending-${System.nanoTime()}"
        val optimistic = DirectMessage(tempId, myUserId, peerId, text, System.currentTimeMillis(), null, pending = true, replyTo = replyTo, replyPreview = replyPreview)
        messagesByPeer[peerId] = messagesByPeer[peerId].orEmpty() + optimistic
        return try {
            val body = buildJsonObject {
                put("text", text)
                if (replyTo != null) put("replyTo", replyTo)
            }
            val root = api.call("POST", "/api/chats/$peerId", body).obj()
            val confirmed = root?.get("message").obj()?.let(::parseDm) ?: throw ApiException(500, "Invalid response")
            messagesByPeer[peerId] = messagesByPeer[peerId].orEmpty()
                .filterNot { it.id == tempId || it.id == confirmed.id } + confirmed
            Result.success(confirmed)
        } catch (e: Exception) {
            messagesByPeer[peerId] = messagesByPeer[peerId].orEmpty().filterNot { it.id == tempId }
            val msg = when {
                e.message?.contains("not_allowed") == true -> "Follow them to chat"
                e.message?.contains("slow_down") == true -> "Too fast, wait a moment"
                else -> e.message ?: "Could not send message"
            }
            Result.failure(Exception(msg))
        }
    }

    suspend fun react(messageId: String, emoji: String) {
        val root = runCatching { api.call("POST", "/api/chats/messages/$messageId/react", buildJsonObject { put("emoji", emoji) }).obj() }.getOrNull() ?: return
        val reactions = root["reactions"].arr().orEmpty().mapNotNull { e ->
            val ro = e.obj() ?: return@mapNotNull null
            MessageReaction(ro.str("userId") ?: return@mapNotNull null, ro.str("emoji") ?: return@mapNotNull null)
        }
        onIncomingReact(messageId, reactions)
    }

    suspend fun editMessage(messageId: String, newText: String): Boolean {
        val root = runCatching { api.call("PATCH", "/api/chats/messages/$messageId", buildJsonObject { put("text", newText) }).obj() }.getOrNull() ?: return false
        val editedAt = (root["editedAt"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: System.currentTimeMillis()
        onIncomingEdit(messageId, newText, editedAt)
        return true
    }

    suspend fun deleteMessage(messageId: String, forEveryone: Boolean): Boolean {
        val scope = if (forEveryone) "everyone" else "me"
        val ok = runCatching { api.call("DELETE", "/api/chats/messages/$messageId?scope=$scope") }.isSuccess
        if (ok) onIncomingDelete(messageId)
        return ok
    }

    val linkPreviews = mutableStateMapOf<String, LinkPreviewData?>()

    suspend fun fetchLinkPreview(url: String): LinkPreviewData? {
        if (linkPreviews.containsKey(url)) return linkPreviews[url]
        val enc = java.net.URLEncoder.encode(url, "UTF-8")
        val root = runCatching { api.call("GET", "/api/link-preview?url=$enc").obj() }.getOrNull()
        val data = root?.let {
            val title = it.str("title")
            val desc = it.str("description")
            val img = it.str("image")
            val site = it.str("siteName")
            if (title.isNullOrBlank() && desc.isNullOrBlank() && img.isNullOrBlank()) null
            else LinkPreviewData(it.str("url") ?: url, title, desc, img, site)
        }
        linkPreviews[url] = data
        return data
    }

    fun onIncomingEdit(messageId: String, newText: String, editedAt: Long) {
        messagesByPeer.keys.toList().forEach { peer ->
            val list = messagesByPeer[peer] ?: return@forEach
            if (list.any { it.id == messageId }) {
                messagesByPeer[peer] = list.map { if (it.id == messageId) it.copy(text = newText, editedAt = editedAt) else it }
            }
        }
    }

    fun onIncomingDelete(messageId: String) {
        messagesByPeer.keys.toList().forEach { peer ->
            val list = messagesByPeer[peer] ?: return@forEach
            if (list.any { it.id == messageId }) {
                messagesByPeer[peer] = list.filterNot { it.id == messageId }
            }
        }
    }

    fun onIncomingReact(messageId: String, reactions: List<MessageReaction>) {
        messagesByPeer.keys.toList().forEach { peer ->
            val list = messagesByPeer[peer] ?: return@forEach
            if (list.any { it.id == messageId }) {
                messagesByPeer[peer] = list.map { if (it.id == messageId) it.copy(reactions = reactions) else it }
            }
        }
    }

    suspend fun markRead(peerId: String) {
        runCatching { api.markChatRead(peerId) }
        threads = threads.map { if (it.userId == peerId) it.copy(unread = 0) else it }
        unreadCount = threads.sumOf { it.unread }
    }

    fun onIncomingDm(myUserId: String, msgObj: JsonObject, fromObj: JsonObject?): Boolean {
        val msg = parseDm(msgObj) ?: return false
        val peerId = if (msg.from == myUserId) msg.to else msg.from
        val list = messagesByPeer[peerId].orEmpty()
        if (list.none { it.id == msg.id }) {
            messagesByPeer[peerId] = (list + msg).sortedBy { it.at }
        }
        val fromMe = msg.from == myUserId
        if (!fromMe && activePeerId != peerId) {
            unreadCount += 1
            val fromName = fromObj?.str("name") ?: "Friend"
            val fromAvatar = fromObj?.str("avatarUrl")
            banner = SocialBanner.Dm(peerId, fromName, fromAvatar, msg.text)
            return true
        }
        return false
    }

    fun onIncomingRead(byUserId: String, atMs: Long) {
        val list = messagesByPeer[byUserId] ?: return
        messagesByPeer[byUserId] = list.map { m ->
            if (m.to == byUserId && m.readAt == null) m.copy(readAt = atMs) else m
        }
    }

    fun onIncomingFollowed(byUserId: String, name: String, avatarUrl: String?) {
        banner = SocialBanner.Followed(byUserId, name, avatarUrl)
    }
}
