package com.zemx.soundly

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zemx.soundly.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Everything the screens show. Real data when a session token exists; otherwise the demo data. */
class AppVm(app: Application) : AndroidViewModel(app) {
    private val soundly = app as SoundlyApp
    val api = soundly.api
    val session = soundly.session
    val player = soundly.player
    val token: StateFlow<String?> = session.token
    val live: Boolean get() = session.tokenValue != null

    var user by mutableStateOf(Demo.user)
    var dynamicColor by mutableStateOf(session.dynamicColor)
    var wifiOnly by mutableStateOf(session.wifiOnly)
    var offlineMode by mutableStateOf(session.offlineMode)

    var loading by mutableStateOf(false)
    var recent by mutableStateOf(Demo.recent)
    var quickPicks by mutableStateOf(Demo.quickPicks)
    var madeForYou by mutableStateOf<List<Song>>(emptyList())
    var homePlaylists by mutableStateOf(Demo.homePlaylists)
    var playlists by mutableStateOf(Demo.playlists)
    var likes by mutableStateOf<List<Song>>(emptyList())
    var genres by mutableStateOf(Demo.genres)
    var requests by mutableStateOf(Demo.requests)
    var history by mutableStateOf(Demo.history)
    var artists by mutableStateOf<List<ArtistInfo>>(emptyList())

    var query by mutableStateOf("kiasmos")
    var searchSongs by mutableStateOf(listOf(Demo.afterglow, Demo.looped))
    var ytResults by mutableStateOf(Demo.ytResults)
    private var searchJob: Job? = null

    // sheets
    var optionsSong by mutableStateOf<Song?>(null)
    var playlistPickerSong by mutableStateOf<Song?>(null)
    var createPlaylistOpen by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)

    // sign in
    var pairing by mutableStateOf<Api.Pairing?>(null)
    var signInError by mutableStateOf<String?>(null)
    private var pairJob: Job? = null

    init {
        viewModelScope.launch {
            token.collect { t ->
                if (t != null) loadAll() else resetToDemo()
            }
        }
    }

    private fun resetToDemo() {
        user = Demo.user; recent = Demo.recent; quickPicks = Demo.quickPicks; homePlaylists = Demo.homePlaylists
        playlists = Demo.playlists; likes = emptyList(); genres = Demo.genres; requests = Demo.requests; history = Demo.history
        madeForYou = emptyList(); query = "kiasmos"; searchSongs = listOf(Demo.afterglow, Demo.looped); ytResults = Demo.ytResults
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }

    fun loadAll() = viewModelScope.launch {
        if (!live) return@launch
        loading = true
        safe { api.me() }?.let { user = it }
        val newest = safe { api.newest(30) }
        val rec = safe { api.recent() }
        val pls = safe { api.playlists() }
        safe { api.likes() }?.let { likes = it }
        rec?.let { recent = it.take(10) }
        newest?.let { madeForYou = it.take(12) }
        quickPicks = (rec.orEmpty() + newest.orEmpty()).distinctBy { it.id }.take(4)
        pls?.let { playlists = it; homePlaylists = it.take(8) }
        safe { api.categories() }?.takeIf { it.isNotEmpty() }?.let { genres = it.take(8) }
        safe { api.history(20) }?.let { history = it }
        safe { api.artists() }?.let { artists = it }
        query = ""; searchSongs = newest.orEmpty().take(10); ytResults = emptyList()
        refreshRequests()
        loading = false
    }

    fun refreshRequests() = viewModelScope.launch { if (live) safe { api.requests() }?.let { requests = it } }
    fun refreshPlaylists() = viewModelScope.launch { if (live) safe { api.playlists() }?.let { playlists = it; homePlaylists = it.take(8) } }

    // ---------- sign in ----------
    fun startPairing() {
        pairJob?.cancel()
        signInError = null
        pairJob = viewModelScope.launch {
            try {
                val p = api.pairStart(android.os.Build.MODEL ?: "Android")
                pairing = p
                val deadline = System.currentTimeMillis() + p.expiresIn * 1000L
                while (System.currentTimeMillis() < deadline) {
                    delay(3000)
                    val t = safe { api.pairPoll(p) }
                    if (t != null) { session.save(t); pairing = null; return@launch }
                }
                signInError = "The code expired. Start again."
                pairing = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                signInError = "Could not reach Soundly. Check your connection."
                pairing = null
            }
        }
    }

    fun cancelPairing() { pairJob?.cancel(); pairing = null }

    fun guestSignIn() = viewModelScope.launch {
        try { session.save(api.guestToken()) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { signInError = "Preview is not available right now." }
    }

    fun signOut() = viewModelScope.launch {
        api.logout()
        leaveJam()
        session.clear()
    }

    fun updateDynamic(v: Boolean) { dynamicColor = v; session.dynamicColor = v }
    fun updateWifiOnly(v: Boolean) { wifiOnly = v; session.wifiOnly = v }
    fun updateOffline(v: Boolean) { offlineMode = v; session.offlineMode = v }

    // ---------- search ----------
    fun onQuery(q: String) {
        query = q
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            if (!live) {
                val l = q.trim().lowercase()
                searchSongs = if (l.isEmpty()) Demo.songs else Demo.songs.filter { l in it.title.lowercase() || l in it.artist.lowercase() }
                ytResults = if (l.length >= 2) Demo.ytResults else emptyList()
                return@launch
            }
            if (q.isBlank()) { searchSongs = safe { api.newest(10) }.orEmpty(); ytResults = emptyList(); return@launch }
            safe { api.search(q.trim()) }?.let { searchSongs = it }
            ytResults = if (q.trim().length >= 2 && user.role != "listener") safe { api.ytSearch(q.trim()) }.orEmpty() else emptyList()
        }
    }

    fun requestSong(r: YtResult) = viewModelScope.launch {
        if (!live) { toast = "Sign in to request songs"; return@launch }
        try { api.request(r); toast = "Requested ${r.title}"; refreshRequests() } catch (e: ApiException) {
            toast = when (e.message) { "daily_limit_reached" -> "Daily request limit reached"; "forbidden" -> "Your account cannot request songs"; "already_exists", "song_exists" -> "Already in the library"; else -> "Could not request that song" }
        } catch (e: Exception) { toast = "Could not request that song" }
    }

    // ---------- likes + playlists ----------
    fun toggleLike(song: Song) {
        val now = !song.liked
        player.setLiked(song.id, now)
        likes = if (now) listOf(song.copy(liked = true)) + likes.filter { it.id != song.id } else likes.filter { it.id != song.id }
        recent = recent.map { if (it.id == song.id) it.copy(liked = now) else it }
        if (live && !song.demo) viewModelScope.launch { safe { api.like(song.id, now) } }
    }

    fun createPlaylist(name: String, thenAdd: Song? = null) = viewModelScope.launch {
        val title = name.trim().ifEmpty { return@launch }
        if (!live) {
            playlists = playlists + Playlist("demo-new-${playlists.size}", title, 0, hue = (title.hashCode() and 0x7fffffff) % 360, demo = true)
            toast = "Created $title"
            return@launch
        }
        try {
            val id = api.createPlaylist(title)
            if (thenAdd != null && id.isNotEmpty()) api.addToPlaylist(id, thenAdd.id)
            toast = "Created $title"
            refreshPlaylists()
        } catch (e: Exception) { toast = "Could not create the playlist" }
    }

    fun addToPlaylist(pl: Playlist, song: Song) = viewModelScope.launch {
        if (!live || pl.demo || song.demo) { toast = "Added to ${pl.title}"; return@launch }
        try { api.addToPlaylist(pl.id, song.id); toast = "Added to ${pl.title}"; refreshPlaylists() } catch (e: Exception) { toast = "Could not add to ${pl.title}" }
    }

    suspend fun loadPlaylist(pl: Playlist): List<Song> {
        if (pl.demo || !live) return Demo.songs.take(3)
        return safe { api.playlist(pl.id).second }.orEmpty()
    }

    suspend fun loadLyrics(song: Song): Lyrics {
        if (song.demo || !live) return Demo.lyrics
        return safe { api.lyrics(song.id) } ?: Lyrics(emptyList(), false, false)
    }

    suspend fun artistSongs(name: String): List<Song> {
        if (!live) return Demo.songs.filter { it.artist.equals(name, true) }.ifEmpty { Demo.songs.filter { it.artist == "Kiasmos" } }
        return safe { api.search(name) }.orEmpty().filter { it.artist.contains(name, true) }
    }

    suspend fun albumSongs(album: String, artist: String): List<Song> {
        if (!live) return Demo.songs.filter { it.album == album }.ifEmpty { Demo.songs.take(3) }
        return safe { api.search(album.ifBlank { artist }) }.orEmpty().filter { album.isBlank() || it.album.equals(album, true) }
    }

    fun songById(id: String): Song? = player.ui.value.queue.firstOrNull { it.id == id }
        ?: (Demo.songs + recent + madeForYou + searchSongs + likes).firstOrNull { it.id == id }

    // ---------- jam ----------
    var jam by mutableStateOf<JamState?>(null)
    var jamError by mutableStateOf<String?>(null)
    private var socket: WebSocket? = null
    private var jamClockOffset = 0L

    fun createJam() = viewModelScope.launch {
        if (!live) { jam = JamState("SND482", listOf(JamMember("1", "Akash"), JamMember("2", "Maya")), listOf(Demo.nocturne, Demo.velvet, Demo.midnight), 0, true, true); return@launch }
        try { connectJam(api.newRoomCode()) } catch (e: Exception) { jamError = "Could not start a Jam" }
    }

    fun joinJam(code: String) {
        val c = code.trim().uppercase().removePrefix("SND-").replace("-", "")
        if (!live) { jam = JamState(c.ifEmpty { "SND482" }, listOf(JamMember("1", "Akash"), JamMember("2", "Maya")), listOf(Demo.nocturne, Demo.velvet, Demo.midnight), 0, true, true); return }
        if (!Regex("^[A-HJ-NP-Z2-9]{6}$").matches(c)) { jamError = "That code does not look right"; return }
        connectJam(c)
    }

    private fun connectJam(code: String) {
        leaveJam()
        jamError = null
        jam = JamState(code, emptyList(), emptyList(), -1, false, false)
        socket = api.client.newWebSocket(api.roomSocketRequest(code), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                viewModelScope.launch { jam = jam?.copy(connected = true) }
                webSocket.send(buildJsonObject { put("type", "ping"); put("t", System.currentTimeMillis()) }.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = api.parseJson(text) ?: return
                viewModelScope.launch { onJamMessage(o) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                viewModelScope.launch { if (socket === webSocket) { jam = jam?.copy(connected = false); jamError = "Lost the Jam connection" } }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                viewModelScope.launch { if (socket === webSocket) jam = jam?.copy(connected = false) }
            }
        })
        player.onUserAction = { action, pos -> jamSend(action, pos) }
    }

    private fun onJamMessage(o: kotlinx.serialization.json.JsonObject) {
        when (api.jsonStr(o, "type")) {
            "pong" -> {
                val server = (o["serverNow"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: return
                jamClockOffset = server - System.currentTimeMillis()
            }
            "members" -> {
                val m = api.jsonArr(o["members"]).orEmpty().mapNotNull { api.jsonObj(it) }.map { JamMember(api.jsonStr(it, "id") ?: "", api.jsonStr(it, "name") ?: "") }
                jam = jam?.copy(members = m)
            }
            "state" -> {
                val st = api.jsonObj(o["state"]) ?: return
                val queue = api.jsonArr(st["queue"]).orEmpty().mapNotNull { api.jsonObj(it) }.map(api::jamTrack)
                val index = api.jsonInt(st, "index") ?: -1
                val playing = api.jsonBool(st, "playing")
                jam = jam?.copy(queue = queue, index = index, playing = playing)
                applyJamToPlayer(queue, index, playing, (st["pos"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0, (st["at"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0)
            }
        }
    }

    private var applyingJam = false

    private fun applyJamToPlayer(queue: List<Song>, index: Int, playing: Boolean, pos: Double, at: Double) {
        if (queue.isEmpty() || index !in queue.indices) return
        applyingJam = true
        val cur = player.ui.value
        val serverNow = System.currentTimeMillis() + jamClockOffset
        val target = (pos * 1000 + if (playing) (serverNow - at) else 0.0).toLong().coerceAtLeast(0)
        if (cur.song?.id != queue[index].id || cur.queue.size != queue.size) {
            player.play(queue, index, "Jam"); if (target > 1500) player.seekTo(target)
        } else {
            if (cur.playing != playing) player.toggle()
            if (kotlin.math.abs(cur.positionMs - target) > 2500) player.seekTo(target)
        }
        applyingJam = false
    }

    private fun jamSend(action: String, pos: Long) {
        if (applyingJam) return
        val ws = socket ?: return
        val j = jam ?: return
        val msg = when {
            action == "pause" -> buildJsonObject { put("type", "toggle"); put("playing", false); put("position", pos / 1000.0) }
            action == "resume" -> buildJsonObject { put("type", "toggle"); put("playing", true); put("position", pos / 1000.0) }
            action == "seek" -> buildJsonObject { put("type", "seek"); put("position", pos / 1000.0) }
            action == "next" -> buildJsonObject { put("type", "jump"); put("index", (j.index + 1).coerceAtMost(j.queue.lastIndex.coerceAtLeast(0))) }
            action.startsWith("jump:") -> buildJsonObject { put("type", "jump"); put("index", action.removePrefix("jump:").toIntOrNull() ?: 0) }
            else -> return
        }
        ws.send(msg.toString())
    }

    fun jamEnqueue(song: Song) {
        if (song.demo || !live) { jam = jam?.copy(queue = (jam?.queue.orEmpty()) + song); return }
        socket?.send(buildJsonObject {
            put("type", "enqueue")
            put("track", buildJsonObject {
                put("id", song.id); put("title", song.title); put("artist", song.artist); put("album", song.album)
                put("duration", song.durationSec); put("hue", song.hue); put("hue2", (song.hue + 40) % 360); put("thumb", song.hasThumb)
            })
        }.toString())
    }

    fun jamPlayQueue(index: Int) {
        val j = jam ?: return
        if (socket != null && j.connected) {
            socket?.send(buildJsonObject {
                put("type", "play"); put("index", index)
                put("queue", buildJsonArray { j.queue.forEach { s -> add(buildJsonObject { put("id", s.id); put("title", s.title); put("artist", s.artist); put("album", s.album); put("duration", s.durationSec); put("hue", s.hue); put("hue2", (s.hue + 40) % 360); put("thumb", s.hasThumb) }) } })
            }.toString())
        } else player.play(j.queue, index, "Jam")
    }

    fun leaveJam() {
        socket?.close(1000, "bye"); socket = null
        player.onUserAction = null
        jam = null
    }

    override fun onCleared() { socket?.cancel(); super.onCleared() }
}
