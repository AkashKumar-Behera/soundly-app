package com.zemx.soundly.player

import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zemx.soundly.data.Api
import com.zemx.soundly.data.Session
import com.zemx.soundly.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** What another device reports it is playing (same fields the web sends). */
data class RemoteState(val playing: Boolean, val title: String, val artist: String, val songId: String, val position: Double, val duration: Double, val at: Long, val thumbUrl: String?)
data class Device(val id: String, val name: String, val kind: String, val state: RemoteState?, val away: Boolean)

/**
 * Spotify-Connect-style devices, speaking the web's own protocol over `/api/live` (read from the web source):
 * hello {id,name,kind}, state {state}, rename, cmd {to,cmd,payload}; the server answers with devices {devices} and cmd {from,cmd,payload}.
 * Commands used: play (take a queue and position), handoff (send me your queue), toggle, next, prev, seek, volume.
 * "Play together" (clock-synced anchors) is not implemented here.
 */
class DeviceLink(private val scope: CoroutineScope, private val api: Api, private val session: Session, private val player: PlayerController) {
    var devices by mutableStateOf<List<Device>>(emptyList())
        private set
    /** The device this phone is controlling (the music plays there), or null when it plays here. */
    var remoteId by mutableStateOf<String?>(null)
        private set
    val remote: Device? get() = devices.firstOrNull { it.id == remoteId }

    /** Optional callback when a followed friend's live playback state arrives over /api/live. */
    var onFriendState: ((userId: String, name: String, state: RemoteState?) -> Unit)? = null
    /** Optional callbacks for real-time direct messages, read receipts, and follow notifications. */
    var onDirectMessage: ((message: JsonObject, from: JsonObject?) -> Unit)? = null
    var onDirectMessageRead: ((byUserId: String, atMs: Long) -> Unit)? = null
    var onDirectMessageEdit: ((messageId: String, text: String, editedAt: Long) -> Unit)? = null
    var onDirectMessageDelete: ((messageId: String) -> Unit)? = null
    var onDirectMessageReact: ((messageId: String, reactions: kotlinx.serialization.json.JsonArray) -> Unit)? = null
    var onFollowed: ((byUserId: String, name: String, avatarUrl: String?) -> Unit)? = null

    private var socket: WebSocket? = null
    private var wanted = false
    private var attempts = 0
    private var beat: Job? = null
    private val myId get() = session.deviceId
    val myName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(40)

    init {
        player.remote = object : PlayerController.RemoteHook {
            override fun intercept(cmd: String, arg: Long): Boolean {
                val id = remoteId ?: return false
                send(buildJsonObject { put("type", "cmd"); put("to", id); put("cmd", cmd); if (cmd == "seek") put("payload", buildJsonObject { put("position", arg / 1000.0) }) else put("payload", JsonNull) })
                return true
            }
        }
        scope.launch { player.ui.collect { publishSoon() } }
    }

    fun start() {
        if (wanted || session.tokenValue == null) return
        wanted = true; open()
    }

    fun stop() { wanted = false; socket?.close(1000, null); socket = null; beat?.cancel(); devices = emptyList(); remoteId = null }

    private fun open() {
        if (!wanted) return
        val req = Request.Builder().url("${api.base.replaceFirst("https", "wss")}/api/live").header("Origin", api.base).build()
        socket = api.client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch { attempts = 0; hello(); startBeat() }
            }
            override fun onMessage(webSocket: WebSocket, text: String) { scope.launch { runCatching { onMessage(Api.parseJsonStatic(text) ?: return@launch) } } }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { scope.launch { reopen(webSocket) } }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { scope.launch { reopen(webSocket) } }
        })
    }

    private suspend fun reopen(ws: WebSocket) {
        if (socket !== ws || !wanted) return
        socket = null; beat?.cancel()
        attempts++
        delay((2000L * attempts).coerceAtMost(30000)); open()
    }

    private fun hello() = send(buildJsonObject { put("type", "hello"); put("id", myId); put("name", myName); put("kind", "phone") }).also { publish() }

    private fun startBeat() { beat?.cancel(); beat = scope.launch { while (isActive) { delay(10000); if (player.ui.value.playing && remoteId == null) publish() } } }

    private fun send(o: JsonObject) { socket?.send(o.toString()) }

    private var publishJob: Job? = null
    private var lastKey = ""
    private fun publishSoon() {
        val u = player.ui.value
        val key = "${u.song?.id}|${u.playing}|$remoteId"
        if (key == lastKey) return
        lastKey = key
        publishJob?.cancel(); publishJob = scope.launch { delay(250); publish() }
    }

    /** Tells the other devices what this one plays. Sends nothing while the music is on another device. */
    fun publish() {
        val u = player.ui.value; val s = u.song
        val st: JsonElement = if (s == null || remoteId != null || s.demo) JsonNull else buildJsonObject {
            put("playing", u.playing); put("title", s.title); put("artist", s.artist); put("songId", s.id)
            put("position", (player.pos.value / 1000).toInt()); put("duration", (u.durationMs / 1000).toInt()); put("at", System.currentTimeMillis())
            if (s.hasThumb) put("thumbUrl", api.thumbUrl(s.id))
        }
        send(buildJsonObject { put("type", "state"); put("state", st) })
    }

    private fun wire(s: Song) = buildJsonObject {
        put("id", s.id); put("title", s.title); put("artist", s.artist); put("album", s.album.ifBlank { "Single" }); put("hue", s.hue); put("hue2", (s.hue + 55) % 360)
        put("src", api.streamUrl(s.id)); put("duration", s.durationSec); if (s.hasThumb) put("thumbUrl", api.thumbUrl(s.id))
    }

    /** Move what is queued here to another device (it starts at the same moment); this phone goes quiet and becomes its remote. */
    fun playOn(id: String) {
        val u = player.ui.value
        if (u.queue.isEmpty()) return
        val from = (u.index - 1).coerceAtLeast(0)
        val songs = u.queue.filter { !it.demo }.drop(from).take(40)
        send(buildJsonObject {
            put("type", "cmd"); put("to", id); put("cmd", "play")
            put("payload", buildJsonObject { put("songs", buildJsonArray { songs.forEach { add(wire(it)) } }); put("index", u.index - from); put("position", player.pos.value / 1000.0); put("playing", true) })
        })
        if (u.playing) player.setPlayingLocal(false)
        remoteId = id; publish()
    }

    /** Bring the music from the device that has it back to this phone. */
    fun playHere(id: String) { send(buildJsonObject { put("type", "cmd"); put("to", id); put("cmd", "handoff"); put("payload", JsonNull) }); remoteId = null }

    fun control(id: String, cmd: String, payload: JsonElement = JsonNull) = send(buildJsonObject { put("type", "cmd"); put("to", id); put("cmd", cmd); put("payload", payload) })

    private fun d(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.doubleOrNull
    private fun s(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    private fun onMessage(o: JsonObject) {
        when (s(o, "type")) {
            "devices" -> devices = (o["devices"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { x ->
                val id = s(x, "id") ?: return@mapNotNull null
                if (id == myId) return@mapNotNull null
                val st = (x["state"] as? JsonObject)?.let { RemoteState((it["playing"] as? JsonPrimitive)?.booleanOrNull ?: false, s(it, "title") ?: "", s(it, "artist") ?: "", s(it, "songId") ?: "", d(it, "position") ?: 0.0, d(it, "duration") ?: 0.0, d(it, "at")?.toLong() ?: 0L, s(it, "thumbUrl")) }
                Device(id, s(x, "name") ?: "Device", s(x, "kind") ?: "web", st, (x["away"] as? JsonPrimitive)?.booleanOrNull ?: false)
            }
            "cmd" -> onCommand(s(o, "from") ?: "", s(o, "cmd") ?: return, o["payload"])
            "friend" -> {
                val uid = s(o, "userId") ?: return
                val name = s(o, "name") ?: "Friend"
                val st = (o["state"] as? JsonObject)?.let { RemoteState((it["playing"] as? JsonPrimitive)?.booleanOrNull ?: false, s(it, "title") ?: "", s(it, "artist") ?: "", s(it, "songId") ?: "", d(it, "position") ?: 0.0, d(it, "duration") ?: 0.0, d(it, "at")?.toLong() ?: System.currentTimeMillis(), s(it, "thumbUrl")) }
                onFriendState?.invoke(uid, name, st)
            }
            "dm" -> {
                val msgObj = o["message"] as? JsonObject ?: return
                val fromObj = o["from"] as? JsonObject
                onDirectMessage?.invoke(msgObj, fromObj)
            }
            "dm_read" -> {
                val by = s(o, "by") ?: return
                val at = d(o, "at")?.toLong() ?: System.currentTimeMillis()
                onDirectMessageRead?.invoke(by, at)
            }
            "dm_edit" -> {
                val id = s(o, "messageId") ?: return
                val text = s(o, "text") ?: return
                val editedAt = d(o, "editedAt")?.toLong() ?: System.currentTimeMillis()
                onDirectMessageEdit?.invoke(id, text, editedAt)
            }
            "dm_delete" -> {
                val id = s(o, "messageId") ?: return
                onDirectMessageDelete?.invoke(id)
            }
            "dm_react" -> {
                val id = s(o, "messageId") ?: return
                val arr = o["reactions"] as? kotlinx.serialization.json.JsonArray ?: return
                onDirectMessageReact?.invoke(id, arr)
            }
            "followed" -> {
                val by = o["by"] as? JsonObject ?: return
                val id = s(by, "id") ?: return
                onFollowed?.invoke(id, s(by, "name") ?: "Someone", s(by, "avatarUrl"))
            }
        }
    }

    private fun onCommand(from: String, cmd: String, payload: JsonElement?) {
        val p = payload as? JsonObject
        when (cmd) {
            "play" -> {
                val songs = (p?.get("songs") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map(api::jamTrack)
                if (songs.isEmpty()) return
                remoteId = null
                val idx = (d(p!!, "index") ?: 0.0).toInt().coerceIn(songs.indices)
                val at = ((d(p, "position") ?: 0.0) * 1000).toLong()
                val playing = (p["playing"] as? JsonPrimitive)?.booleanOrNull != false
                if (player.ui.value.song?.id == songs[idx].id) { player.seekLocal(at); player.setPlayingLocal(playing) }
                else { player.play(songs, idx, "Another device"); if (at > 1000) scope.launch { delay(600); player.seekLocal(at) }; if (!playing) scope.launch { delay(900); player.setPlayingLocal(false) } }
            }
            "toggle" -> player.setPlayingLocal(!player.ui.value.playing)
            "setPlaying" -> player.setPlayingLocal((p?.get("playing") as? JsonPrimitive)?.booleanOrNull ?: true)
            "next" -> player.nextLocal()
            "prev" -> player.previousLocal()
            "seek" -> player.seekLocal(((p?.let { d(it, "position") } ?: 0.0) * 1000).toLong())
            "volume" -> player.setVolume(((p?.let { d(it, "volume") } ?: 1.0)).toFloat().coerceIn(0f, 1f))
            "handoff" -> {
                val u = player.ui.value
                if (u.queue.isNotEmpty()) playOnRaw(from)
            }
        }
        scope.launch { delay(400); publish() }
    }

    /** Answer a handoff: send the queue to whoever asked and stop here (no remote mode: they take over). */
    private fun playOnRaw(to: String) {
        val u = player.ui.value
        val from = (u.index - 1).coerceAtLeast(0)
        val songs = u.queue.filter { !it.demo }.drop(from).take(40)
        send(buildJsonObject {
            put("type", "cmd"); put("to", to); put("cmd", "play")
            put("payload", buildJsonObject { put("songs", buildJsonArray { songs.forEach { add(wire(it)) } }); put("index", u.index - from); put("position", player.pos.value / 1000.0); put("playing", true) })
        })
        player.setPlayingLocal(false)
    }
}
