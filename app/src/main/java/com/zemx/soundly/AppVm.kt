package com.zemx.soundly

import com.zemx.soundly.data.Moods
import com.zemx.soundly.data.MoodMix
import androidx.compose.runtime.mutableIntStateOf
import com.zemx.soundly.BuildConfig
import com.zemx.soundly.nav.Routes
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zemx.soundly.data.*
import com.zemx.soundly.ui.theme.ThemeMode
import com.zemx.soundly.util.Notifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Everything the screens show. Real data when a session token exists; otherwise the demo data. */
class AppVm(app: Application) : AndroidViewModel(app) {
    private val soundly = app as SoundlyApp
    val api = soundly.api
    val session = soundly.session
    val player = soundly.player
    val offline = soundly.offline
    val token: StateFlow<String?> = session.token
    val live: Boolean get() = session.tokenValue != null

    var user by mutableStateOf(if (session.tokenValue != null) UserInfo("", "", "", "member", null, false) else Demo.user)
    var themeMode by mutableStateOf(ThemeMode.of(session.theme))
    var dynamicStyle by mutableStateOf(com.zemx.soundly.ui.theme.DynamicStyle.of(session.dynamicStyle))
    var wifiOnly by mutableStateOf(session.wifiOnly)
    var offlineMode by mutableStateOf(session.offlineMode)
    var autoplay by mutableStateOf(session.autoplay)
    var libGrid by mutableStateOf(session.libGrid)
    var libSort by mutableStateOf(session.libSort)
    var visualMode by mutableStateOf(session.visualMode)
    var dataSaver by mutableStateOf(session.dataSaver)
    var shareActivity by mutableStateOf(session.shareActivity)
    var friendsNow by mutableStateOf<List<FriendNow>>(emptyList())
    var friendsOpen by mutableStateOf(false)

    /** Scroll-to-top requests for the tab whose bar item was tapped again. */
    val scrollTop = MutableSharedFlow<String>(extraBufferCapacity = 4)

    var loading by mutableStateOf(false)
    var recent by mutableStateOf(if (live) emptyList() else Demo.recent)
    var quickPicks by mutableStateOf(if (live) emptyList() else Demo.quickPicks)
    var madeForYou by mutableStateOf<List<Song>>(emptyList())
    var moodMixes by mutableStateOf<List<MoodMix>>(emptyList())
    var recentlyAdded by mutableStateOf<List<Song>>(emptyList())
    var homePlaylists by mutableStateOf(if (live) emptyList() else Demo.homePlaylists)
    var playlists by mutableStateOf(if (live) emptyList() else Demo.playlists)
    var likes by mutableStateOf<List<Song>>(emptyList())
    var categories by mutableStateOf(if (live) emptyList() else Demo.genres.mapIndexed { i, g -> Category(g, 0, 150 + i * 50) })
    var requests by mutableStateOf(if (live) emptyList() else Demo.requests)
    var history by mutableStateOf(if (live) emptyList() else Demo.history)
    var artists by mutableStateOf<List<ArtistInfo>>(emptyList())
    var similarA by mutableStateOf<Pair<Song, List<Song>>?>(null)
    var similarB by mutableStateOf<Pair<Song, List<Song>>?>(null)

    var query by mutableStateOf(if (live) "" else "kiasmos")
    var searchSongs by mutableStateOf(if (live) emptyList() else listOf(Demo.afterglow, Demo.looped))
    var ytResults by mutableStateOf(if (live) emptyList() else Demo.ytResults)
    var ytLoading by mutableStateOf(false)
    var ytError by mutableStateOf<String?>(null)
    var searchHistory by mutableStateOf(session.searchHistory)
    private var searchJob: Job? = null

    // sheets
    var optionsSong by mutableStateOf<Song?>(null)
    var optionsFromPlayer by mutableStateOf(false)
    var infoSong by mutableStateOf<Song?>(null)
    var playlistPickerSong by mutableStateOf<Song?>(null)
    var createPlaylistOpen by mutableStateOf(false)
    var snack by mutableStateOf<Snack?>(null)
    /** Short message shown as a snackbar. */
    var toast: String?
        get() = snack?.text
        set(v) { snack = v?.let { Snack(it) } }

    fun say(text: String, action: String? = null, route: String? = null) { snack = Snack(text, action, route) }

    /** Opens the full player (set by the shell). */
    var playerOpen by mutableStateOf(false)
    var playerPanel by mutableStateOf<String?>(null)

    // sign in
    var pairing by mutableStateOf<Api.Pairing?>(null)
    var signInError by mutableStateOf<String?>(null)
    private var pairJob: Job? = null

    val chatRepo = com.zemx.soundly.data.ChatRepository(api)
    val devices = com.zemx.soundly.player.DeviceLink(viewModelScope, api, session, player)

    init {
        player.autoplay = session.autoplay
        devices.onDirectMessage = { msgObj, fromObj ->
            val shouldNotify = chatRepo.onIncomingDm(user.id, msgObj, fromObj)
            if (shouldNotify) {
                val sender = fromObj?.let { api.jsonStr(it, "name") } ?: "Friend"
                val text = api.jsonStr(msgObj, "text") ?: "New message"
                Notifier.post(getApplication(), Notifier.CH_JAM, sender.hashCode(), sender, text)
            }
        }
        devices.onDirectMessageRead = { by, at -> chatRepo.onIncomingRead(by, at) }
        devices.onDirectMessageEdit = { id, text, editedAt -> chatRepo.onIncomingEdit(id, text, editedAt) }
        devices.onDirectMessageDelete = { id -> chatRepo.onIncomingDelete(id) }
        devices.onDirectMessageReact = { id, arr ->
            val list = arr.mapNotNull { e ->
                val o = e as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val uid = (o["userId"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                val em = (o["emoji"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                com.zemx.soundly.data.MessageReaction(uid, em)
            }
            chatRepo.onIncomingReact(id, list)
        }
        devices.onFollowed = { id, name, avatar -> chatRepo.onIncomingFollowed(id, name, avatar) }
        viewModelScope.launch {
            token.collect { t ->
                if (t != null) loadAll() else resetToDemo()
            }
        }
        viewModelScope.launch { watchRequests() }
    }

    private fun resetToDemo() {
        user = Demo.user; recent = Demo.recent; quickPicks = Demo.quickPicks; homePlaylists = Demo.homePlaylists
        playlists = Demo.playlists; likes = emptyList(); categories = Demo.genres.mapIndexed { i, g -> Category(g, 0, 150 + i * 50) }
        requests = Demo.requests; history = Demo.history; artists = emptyList(); similarA = null; similarB = null
        madeForYou = emptyList(); recentlyAdded = emptyList(); query = "kiasmos"; searchSongs = listOf(Demo.afterglow, Demo.looped); ytResults = Demo.ytResults
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }

    fun loadAll() = viewModelScope.launch {
        if (!live) return@launch
        loading = true
        safe { api.me() }?.let { user = it }
        val newest = safe { api.newest(40) }
        val rec = safe { api.recent() }
        val pls = safe { api.playlists() }
        safe { api.likes() }?.let { likes = it }
        rec?.let { recent = it.take(14) }
        recentlyAdded = newest.orEmpty().take(14)
        madeForYou = newest.orEmpty().drop(14).take(12)
        quickPicks = (rec.orEmpty() + newest.orEmpty()).distinctBy { it.id }.take(4)
        pls?.let { playlists = it; homePlaylists = it.take(8) }
        safe { api.categoriesFull() }?.let { categories = it }
        launchMoods()
        if (Friends.ENABLED) {
            safe { api.friendsNow() }?.let { friendsNow = it }
            viewModelScope.launch { chatRepo.refreshUnread() }
        }
        safe { api.history(20) }?.let { history = it }
        safe { api.artists() }?.let { artists = it }
        query = ""; searchSongs = emptyList(); ytResults = emptyList()
        refreshRequests()
        loading = false
        loadSimilar(rec.orEmpty())
    }

    /** "Because you played ...": the radio of the last song, and of one by a different artist. */
    fun loadSimilar(rec: List<Song> = recent) = viewModelScope.launch {
        val a = rec.firstOrNull() ?: return@launch
        val b = rec.firstOrNull { it.artist != a.artist }
        safe { api.radio(a.id) }?.filter { it.id != a.id }?.take(14)?.takeIf { it.isNotEmpty() }?.let { similarA = a to it }
        if (b != null) safe { api.radio(b.id) }?.filter { it.id != b.id }?.take(14)?.takeIf { it.isNotEmpty() }?.let { similarB = b to it }
    }

    fun refreshRequests() = viewModelScope.launch { if (live) safe { api.requests() }?.let { requests = it } }
    fun refreshPlaylists() = viewModelScope.launch { if (live) safe { api.playlists() }?.let { playlists = it; homePlaylists = it.take(8) } }
    fun refreshLikes() = viewModelScope.launch { if (live) safe { api.likes() }?.let { likes = it } }

    /** Live progress without push: poll while something is in flight, and tell the user when it changes. */
    private suspend fun watchRequests() {
        val last = HashMap<String, String>()
        while (true) {
            delay(6000)
            if (!live) continue
            val active = requests.any { it.status in ACTIVE }
            if (!active && !requestsScreenOpen) continue
            val fresh = safe { api.requests() } ?: continue
            for (r in fresh) {
                val before = last[r.id]
                if (before != null && before != r.status) notifyRequest(r)
                last[r.id] = r.status
            }
            requests = fresh
        }
    }

    var requestsScreenOpen by mutableStateOf(false)

    private fun notifyRequest(r: RequestJob) {
        val ctx = getApplication<Application>()
        when (r.status) {
            "queued" -> if (session.flag("req_approved")) Notifier.post(ctx, Notifier.CH_REQUESTS, r.id.hashCode(), "Request approved", "${r.title} is in the download queue")
            "done" -> { loadAll(); if (session.flag("req_ready")) Notifier.post(ctx, Notifier.CH_REQUESTS, r.id.hashCode(), "Ready to play", "${r.title} is in your library") }
            "failed", "rejected" -> if (session.flag("req_failed")) Notifier.post(ctx, Notifier.CH_REQUESTS, r.id.hashCode(), if (r.status == "failed") "Request failed" else "Request declined", r.title + (if (r.rejectReason.isNotBlank()) ": ${r.rejectReason}" else ""))
        }
    }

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
        player.stopKaraoke()
        session.clear()
    }

    fun updateTheme(m: ThemeMode) { themeMode = m; session.theme = m.key; viewModelScope.launch { runCatching { com.zemx.soundly.widget.refreshWidget(getApplication()) } } }
    fun updateDynamicStyle(s: com.zemx.soundly.ui.theme.DynamicStyle) { dynamicStyle = s; session.dynamicStyle = s.key }
    fun updateWifiOnly(v: Boolean) { wifiOnly = v; session.wifiOnly = v }
    fun updateOffline(v: Boolean) { offlineMode = v; session.offlineMode = v }
    fun updateAutoplay(v: Boolean) { autoplay = v; session.autoplay = v; player.autoplay = v }
    fun updateLibGrid(v: Boolean) { libGrid = v; session.libGrid = v }
    fun updateLibSort(v: String) { libSort = v; session.libSort = v }
    fun updateVisualMode(v: String) { visualMode = v; session.visualMode = v }
    fun updateDataSaver(v: Boolean) { dataSaver = v; session.dataSaver = v }
    fun updateShareActivity(v: Boolean) {
        shareActivity = v; session.shareActivity = v
        if (live) viewModelScope.launch { safe { api.setShareActivity(v) } }
    }
    fun refreshFriendsNow() = viewModelScope.launch { if (live && Friends.ENABLED) safe { api.friendsNow() }?.let { friendsNow = it } }

    // ---------- search ----------
    var suggestions by mutableStateOf<List<String>>(emptyList())
    private var suggestJob: kotlinx.coroutines.Job? = null

    fun onQuery(q: String) {
        query = q
        suggestJob?.cancel()
        val t0 = q.trim()
        if (t0.length < 2) suggestions = emptyList()
        else suggestJob = viewModelScope.launch {
            delay(180)
            val libMatches = (recent + likes + recentlyAdded + madeForYou + searchSongs)
                .flatMap { listOf(it.title, it.artist) }
                .filter { it.isNotBlank() && it.contains(t0, true) && !it.equals(t0, true) }
                .distinctBy { it.lowercase() }
                .take(3)
            val ytSugs = if (live) safe { api.suggest(t0) }.orEmpty().filter { !it.equals(t0, true) } else emptyList()
            suggestions = (libMatches + ytSugs).distinctBy { it.lowercase() }.take(6)
        }
        searchJob?.cancel()
        if (q.isBlank()) { ytResults = emptyList(); ytLoading = false; ytError = null; if (live) searchSongs = emptyList(); return }
        searchJob = viewModelScope.launch {
            delay(280)
            if (!live) {
                val l = q.trim().lowercase()
                searchSongs = Demo.songs.filter { l in it.title.lowercase() || l in it.artist.lowercase() }
                ytResults = if (l.length >= 2) Demo.ytResults else emptyList()
                return@launch
            }
            safe { api.search(q.trim()) }?.let { searchSongs = it }
            val t = q.trim()
            if (t.length >= 2 && user.role != "listener") {
                ytLoading = true; ytError = null
                delay(250)
                try {
                    val vid = youtubeVideoId(t)
                    ytResults = if (vid != null) api.ytVideo(vid) else api.ytSearch(t)
                    if (ytResults.isNotEmpty() || searchSongs.isNotEmpty()) rememberSearch(t)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: ApiException) {
                    ytError = SEARCH_ERRORS[e.message] ?: "YouTube search failed"; ytResults = emptyList()
                } catch (e: Exception) { ytError = "Could not reach the server"; ytResults = emptyList() }
                ytLoading = false
            } else ytResults = emptyList()
        }
    }

    private fun youtubeVideoId(t: String): String? = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?v=|shorts/|embed/))([\\w-]{11})").find(t)?.groupValues?.get(1)

    fun rememberSearch(q: String) { searchHistory = (listOf(q) + searchHistory.filter { !it.equals(q, true) }).take(12); session.searchHistory = searchHistory }
    fun forgetSearch(q: String) { searchHistory = searchHistory.filter { it != q }; session.searchHistory = searchHistory }
    fun clearSearchHistory() { searchHistory = emptyList(); session.searchHistory = emptyList() }

    fun requestSong(r: YtResult) = viewModelScope.launch {
        if (!live) { say("Sign in to request songs"); return@launch }
        try {
            api.request(r)
            ytResults = ytResults.map { if (it.youtubeId == r.youtubeId) it.copy(requestStatus = "queued") else it }
            say("Requested: ${r.title}", "View", "requests")
            refreshRequests()
        } catch (e: ApiException) {
            say(REQUEST_ERRORS[e.message] ?: "Could not request that song")
        } catch (e: Exception) { say("Could not reach the server") }
    }

    // ---------- likes + playlists ----------
    fun toggleLike(song: Song) {
        val now = !song.liked
        player.setLiked(song.id, now)
        likes = if (now) listOf(song.copy(liked = now)) + likes.filter { it.id != song.id } else likes.filter { it.id != song.id }
        recent = recent.map { if (it.id == song.id) it.copy(liked = now) else it }
        searchSongs = searchSongs.map { if (it.id == song.id) it.copy(liked = now) else it }
        if (live && !song.demo) viewModelScope.launch { safe { api.like(song.id, now) } }
    }

    fun createPlaylist(name: String, thenAdd: Song? = null) = viewModelScope.launch {
        val title = name.trim().ifEmpty { return@launch }
        if (!live) {
            playlists = playlists + Playlist("demo-new-${playlists.size}", title, 0, hue = (title.hashCode() and 0x7fffffff) % 360, demo = true)
            say("Created $title")
            return@launch
        }
        try {
            val id = api.createPlaylist(title)
            if (thenAdd != null && id.isNotEmpty()) api.addToPlaylist(id, thenAdd.id)
            say("Created $title")
            refreshPlaylists()
        } catch (e: Exception) { say("Could not create the playlist") }
    }

    fun addToPlaylist(pl: Playlist, song: Song) = viewModelScope.launch {
        if (!live || pl.demo || song.demo) { say("Added to ${pl.title}"); return@launch }
        try { api.addToPlaylist(pl.id, song.id); say("Added to ${pl.title}"); refreshPlaylists() } catch (e: Exception) { say("Could not add to ${pl.title}") }
    }

    fun renamePlaylist(pl: Playlist, title: String) = viewModelScope.launch {
        if (title.isBlank()) return@launch
        if (live && !pl.demo) safe { api.renamePlaylist(pl.id, title.trim()) }
        playlists = playlists.map { if (it.id == pl.id) it.copy(title = title.trim()) else it }
        say("Renamed")
    }

    fun deletePlaylist(pl: Playlist, done: () -> Unit) = viewModelScope.launch {
        if (live && !pl.demo) { if (safe { api.deletePlaylist(pl.id) } == null) { say("Could not delete that playlist"); return@launch } }
        playlists = playlists.filter { it.id != pl.id }; homePlaylists = homePlaylists.filter { it.id != pl.id }
        say("Deleted ${pl.title}"); done()
    }

    suspend fun loadPlaylist(pl: Playlist): List<Song> {
        if (pl.id == "liked") { refreshLikes(); return likes }
        if (pl.demo || !live) return Demo.songs.take(3)
        return safe { api.playlist(pl.id).second }.orEmpty()
    }

    suspend fun playlistById(id: String): Playlist? = playlists.firstOrNull { it.id == id } ?: if (live) safe { api.playlist(id).first } else null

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

    suspend fun categorySongs(label: String): List<Song> = if (!live) Demo.songs else safe { api.categorySongs(label) }.orEmpty()

    fun songById(id: String): Song? = player.ui.value.queue.firstOrNull { it.id == id }
        ?: (Demo.songs + recent + madeForYou + searchSongs + likes + recentlyAdded).firstOrNull { it.id == id }

    /** Plays one song by id (e.g. a finished request or shared /s/song/<id> link, including yt-<videoId>). */
    fun playSongId(id: String) = viewModelScope.launch {
        if (com.zemx.soundly.player.YtEngine.isYt(id)) {
            val vid = com.zemx.soundly.player.YtEngine.videoId(id)
            val s = songById(id) ?: run {
                val res = safe { api.ytSearch(vid) }.orEmpty().firstOrNull { it.youtubeId == vid }
                if (res != null) com.zemx.soundly.player.YtEngine.song(res)
                else Song(id, "YouTube track", "YouTube", "", 0, hasThumb = true, hue = (vid.hashCode() and 0xffff) % 360)
            }
            player.play(listOf(s), 0, "Shared link")
            return@launch
        }
        val s = songById(id) ?: safe { api.songDetail(id) } ?: run { say("That song is not available"); return@launch }
        player.play(listOf(s), 0, "Shared link")
    }

    /** Google Assistant "Play <query> on Soundly": server library first, then YouTube; empty query plays recent/mix. */
    fun playFromVoiceSearch(query: String?) = viewModelScope.launch {
        val q = query?.trim().orEmpty()
        if (q.isEmpty()) {
            val pool = recent.ifEmpty { madeForYou }.ifEmpty { recentlyAdded }.ifEmpty { safe { api.recent() }.orEmpty() }
            if (pool.isNotEmpty()) player.play(pool, 0, "Recent")
            else say("No recent songs to play yet")
            return@launch
        }
        val lib = if (live) safe { api.search(q) }.orEmpty() else emptyList()
        if (lib.isNotEmpty()) {
            player.play(listOf(lib.first()), 0, "Assistant")
            return@launch
        }
        val yt = safe { api.ytSearch(q) }.orEmpty()
        if (yt.isNotEmpty()) {
            player.play(listOf(com.zemx.soundly.player.YtEngine.song(yt.first())), 0, "Assistant")
            return@launch
        }
        say("Could not find \"$q\"")
    }

    // ---------- admin quick actions ----------
    fun adminDecide(r: RequestJob, approve: Boolean) = viewModelScope.launch {
        safe { api.admin(if (true) "POST" else "POST", "/requests/${r.id}/${if (approve) "approve" else "reject"}", if (approve) null else kotlinx.serialization.json.buildJsonObject { put("reason", "Rejected by admin") }) }
        refreshRequests()
    }

    // ---------- playlist editing, artists ----------
    fun setPlaylistPublic(pl: Playlist, v: Boolean) = viewModelScope.launch {
        if (live && !pl.demo) safe { api.setPlaylistPublic(pl.id, v) }
        playlists = playlists.map { if (it.id == pl.id) it.copy(isPublic = v) else it }
        say(if (v) "Playlist is public" else "Playlist is private")
    }

    fun saveOrder(pl: Playlist, ids: List<String>) = viewModelScope.launch { if (live && !pl.demo) safe { api.reorderPlaylist(pl.id, ids) } }

    fun removeFromPlaylist(pl: Playlist, song: Song) = viewModelScope.launch {
        if (live && !pl.demo) safe { api.removeFromPlaylist(pl.id, song.id) }
        say("Removed from ${pl.title}"); refreshPlaylists()
    }

    suspend fun artistYoutube(browseId: String): List<YtResult> = safe { api.artistYoutubeSongs(browseId) }.orEmpty()

    fun requestArtist(browseId: String, name: String, image: String?) = viewModelScope.launch {
        if (browseId.isBlank()) { say("This artist can't be requested yet"); return@launch }
        try {
            val st = api.requestArtist(browseId, name, image)
            say(if (st == "pending") "Request sent for admin approval" else "Queued $name's songs", "View", Routes.Requests); refreshRequests()
        } catch (e: Exception) { say(REQUEST_ERRORS[e.message] ?: "Could not request that artist") }
    }

    // ---------- song details, radio, import ----------
    suspend fun songDetail(id: String): Song? = safe { api.songDetail(id) }

    /** Admin only: plays, likes, size and who added it, from the admin song list. */
    suspend fun songStats(song: Song): SongStats? = safe {
        val o = api.admin("GET", "/songs?q=${enc(song.title)}&limit=50").l("songs").firstOrNull { it.s("id") == song.id } ?: return@safe null
        SongStats(o.n("plays"), o.n("likes"), o.dbl("sizeBytes").toLong(), o.s("createdAt"), o.s("addedBy"))
    }

    fun playRadio(song: Song) = viewModelScope.launch {
        if (song.demo || !live) { player.play(Demo.songs.shuffled(), 0, "Radio"); return@launch }
        val more = safe { api.radio(song.id) }.orEmpty().filter { it.id != song.id }
        if (more.isEmpty()) { say("No similar songs found yet"); return@launch }
        player.play(listOf(song) + more, 0, "Radio: ${song.title}")
    }

    suspend fun previewPlaylist(listId: String): PlaylistPreview? = safe { api.ytPlaylist(listId) }
    suspend fun importPlaylist(listId: String, ids: List<String>, title: String): String? = try {
        api.importPlaylist(listId, ids, title).also { refreshPlaylists(); refreshRequests() }
    } catch (e: ApiException) { say(when (e.message) { "import_limit" -> "You have used today's playlist imports"; "forbidden" -> "Your account cannot import playlists"; else -> "Import failed" }); null } catch (e: Exception) { null }

    // ---------- karaoke ----------
    suspend fun karaokeStatus(song: Song): String = if (!live || song.demo || user.role == "listener" && false) "none" else safe { api.karaokeStatus(song.id) } ?: "none"

    fun requestKaraoke(song: Song, done: (String) -> Unit) = viewModelScope.launch {
        when (val st = safe { api.karaokeRequest(song.id) }) {
            null -> say("Could not request karaoke")
            else -> { done(st); say(if (st == "approved" || st == "working") "Karaoke is being made" else if (st == "done") "Karaoke is ready" else "Karaoke requested, waiting for approval") }
        }
    }

    // ---------- offline ----------
    fun saveOffline(song: Song) = viewModelScope.launch {
        if (offline.isSaved(song.id)) { offline.remove(song.id); say("Removed from this device"); return@launch }
        say("Saving ${song.title}…")
        val err = offline.save(song)
        say(err ?: "Saved for offline: ${song.title}")
    }

    fun saveAllOffline(songs: List<Song>) {
        val todo = songs.filter { !it.demo && !offline.isSaved(it.id) }
        if (todo.isEmpty()) { say("Nothing new to save"); return }
        say("Saving ${todo.size} songs…")
        offline.saveAll(todo) { ok ->
            say("Saved $ok of ${todo.size} songs offline")
            if (session.flag("downloads_done")) Notifier.post(getApplication(), Notifier.CH_DOWNLOADS, 7, "Downloads finished", "$ok songs are ready offline")
        }
    }

    // ---------- jam ----------
    var jam by mutableStateOf<JamState?>(null)
    var jamError by mutableStateOf<String?>(null)
    private var socket: WebSocket? = null
    private var jamClockOffset = 0L

    /** A join link (https .../room/CODE or soundly://jam/CODE) that arrived before we could act on it (sign-in first). */
    /** Set when version.json offers a newer build; [updateRequired] when the installed one is below minVersionCode. */
    var update by mutableStateOf<com.zemx.soundly.util.UpdateInfo?>(null)
    var updateDismissed by mutableStateOf(false)
    var checkingUpdate by mutableStateOf(false)
    private var lastUpdateCheck = 0L
    fun checkForUpdate(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUpdateCheck < com.zemx.soundly.util.Updater.CHECK_EVERY_MS) return
        lastUpdateCheck = now
        viewModelScope.launch {
            val info = com.zemx.soundly.util.Updater.fetch(BuildConfig.UPDATE_URL)
            update = info?.takeIf { it.available(BuildConfig.VERSION_CODE) }
        }
    }
    fun checkForUpdateManual() {
        if (checkingUpdate) return
        checkingUpdate = true
        viewModelScope.launch {
            try {
                val info = com.zemx.soundly.util.Updater.fetch(BuildConfig.UPDATE_URL)
                if (info == null) {
                    say("Could not check for updates. Check your connection.")
                } else if (info.available(BuildConfig.VERSION_CODE)) {
                    updateDismissed = false
                    update = info
                } else {
                    say("You're on the latest version (${BuildConfig.VERSION_NAME})")
                }
            } finally {
                checkingUpdate = false
            }
        }
    }
    val updateRequired get() = update?.required(BuildConfig.VERSION_CODE) == true


    var devicesOpen by mutableStateOf(false)
    init {
        devices.onFriendState = { uid, name, st ->
            val song = st?.takeIf { it.songId.isNotBlank() && it.title.isNotBlank() }?.let {
                Song(it.songId, it.title, it.artist, hasThumb = !it.thumbUrl.isNullOrBlank(), hue = api.hueOf(it.songId + it.title))
            }
            val rest = friendsNow.filter { it.userId != uid }
            friendsNow = if (song != null) listOf(FriendNow(uid, name, null, song, st.playing, st.at)) + rest else rest
        }
        viewModelScope.launch { token.collect { if (it != null) devices.start() else devices.stop() } }
    }

    /** What the players show: when the music is on another device, that device's song, state and name. */
    fun shownPlayer(ui: com.zemx.soundly.player.PlayerUi): com.zemx.soundly.player.PlayerUi {
        val r = devices.remote ?: return ui
        val st = r.state ?: return ui.copy(device = r.name)
        return ui.copy(queue = listOf(Song(st.songId, st.title, st.artist, durationSec = st.duration.toInt(), hasThumb = st.thumbUrl != null)), index = 0, playing = st.playing, durationMs = (st.duration * 1000).toLong(), positionMs = (st.position * 1000).toLong(), device = r.name)
    }

    init { player.onNotice = { say(it) } }
    var alarmOpen by mutableStateOf(false)
    private var moodsDay = -1
    private fun launchMoods() {
        val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        if (!live || moodsDay == day) return
        moodsDay = day
        viewModelScope.launch { runCatching { Moods.build(api, categories, likes, recent) }.getOrNull()?.let { moodMixes = it } }
    }
    var playbackOpen by mutableStateOf(false)
    var sleepOpen by mutableStateOf(false)
    var spotifyOpen by mutableStateOf(false)

    // ---------- Jam chat (needs the server relay: see deploy/README-jam-chat.md) ----------
    var chat by mutableStateOf<List<com.zemx.soundly.ui.screens.ChatMessage>>(emptyList())
    var chatUnread by mutableIntStateOf(0)
    var chatOpen by mutableStateOf(false)
    fun sendChat(text: String, song: Song?) {
        socket?.send(buildJsonObject {
            put("type", "chat"); put("text", text)
            if (song != null) put("track", buildJsonObject { put("id", song.id); put("title", song.title); put("artist", song.artist); put("album", song.album); put("duration", song.durationSec); put("hue", song.hue); put("hue2", (song.hue + 40) % 360); put("thumb", song.hasThumb) })
        }.toString())
    }
    fun uploadAvatar(ctx: android.content.Context, uri: android.net.Uri) = viewModelScope.launch {
        try {
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val raw = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return@withContext null
                val side = minOf(raw.width, raw.height)
                val sq = android.graphics.Bitmap.createBitmap(raw, (raw.width - side) / 2, (raw.height - side) / 2, side, side)
                val scaled = if (sq.width > 512) android.graphics.Bitmap.createScaledBitmap(sq, 512, 512, true) else sq
                val out = java.io.ByteArrayOutputStream()
                val fmt = if (android.os.Build.VERSION.SDK_INT >= 30) android.graphics.Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") android.graphics.Bitmap.CompressFormat.WEBP
                scaled.compress(fmt, 85, out)
                out.toByteArray()
            } ?: run { say("Could not read image"); return@launch }
            val url = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val req = okhttp3.Request.Builder()
                    .url("${api.base}/api/me/avatar")
                    .post(okhttp3.RequestBody.create("image/webp".toMediaType(), bytes))
                    .build()
                api.client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
                    val body = r.body?.string().orEmpty()
                    api.parseJson(body)?.let { api.jsonStr(it, "avatarUrl") }
                }
            }
            if (!url.isNullOrBlank()) {
                user = user.copy(avatarUrl = url)
                say("Profile picture updated")
            }
        } catch (_: Exception) {
            say("Could not upload profile picture")
        }
    }

    fun resetAvatar() = viewModelScope.launch {
        val ok = safe { api.call("DELETE", "/api/me/avatar"); true } == true
        if (ok) {
            user = user.copy(avatarUrl = null)
            say("Profile picture reset")
        } else say("Could not reset profile picture")
    }

    private fun onChatMessage(o: kotlinx.serialization.json.JsonObject) {
        val from = api.jsonObj(o["from"])
        val fromId = api.jsonStr(o, "userId") ?: from?.let { api.jsonStr(it, "id") } ?: ""
        val fromName = api.jsonStr(o, "name") ?: from?.let { api.jsonStr(it, "name") } ?: "Listener"
        val avatar = api.jsonStr(o, "avatarUrl") ?: from?.let { api.jsonStr(it, "avatarUrl") }
        val atMs = (o["at"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: System.currentTimeMillis()
        val m = com.zemx.soundly.ui.screens.ChatMessage(
            id = api.jsonStr(o, "id") ?: java.util.UUID.randomUUID().toString(),
            fromId = fromId,
            fromName = fromName,
            text = api.jsonStr(o, "text") ?: "",
            song = api.jsonObj(o["track"])?.let(api::jamTrack),
            at = atMs,
            avatarUrl = avatar,
        )
        chat = (chat + m).takeLast(200)
        if (!chatOpen && m.fromId != user.id && m.fromName != user.name) chatUnread++
    }

    fun jamHostLock(locked: Boolean) {
        socket?.send(buildJsonObject { put("type", "host_lock"); put("locked", locked) }.toString())
    }

    fun jamHostOnlySkip(enabled: Boolean) {
        socket?.send(buildJsonObject { put("type", "host_only_skip"); put("enabled", enabled) }.toString())
    }

    fun jamKickMember(userId: String) {
        socket?.send(buildJsonObject { put("type", "host_kick"); put("userId", userId) }.toString())
    }

    /** A home-screen shortcut waiting for the shell to open its page. */
    var shortcut by mutableStateOf<String?>(null)
    var pendingJoin by mutableStateOf<String?>(null)
    var pendingSong by mutableStateOf<String?>(null)
    private var jamSeed = false
    private var jamAttempts = 0
    private var jamIntentional = false
    private var jamRetry: kotlinx.coroutines.Job? = null

    fun createJam() = viewModelScope.launch {
        if (!live) { jam = JamState("SND482", listOf(JamMember("1", "Akash"), JamMember("2", "Maya")), listOf(Demo.nocturne, Demo.velvet, Demo.midnight), 0, true, true); return@launch }
        try {
            val code = api.newRoomCode()
            if (code.isBlank()) throw IllegalStateException()
            jamSeed = true
            connectJam(code)
        } catch (e: ApiException) {
            jamError = if (e.message == "forbidden") "Your account can't start a Jam" else "Could not start a Jam"
        } catch (e: Exception) { jamError = "Could not reach the server" }
    }

    fun joinJam(code: String) {
        val c = code.trim().uppercase().removePrefix("SND-").replace("-", "")
        if (!live) { jam = JamState(c.ifEmpty { "SND482" }, listOf(JamMember("1", "Akash"), JamMember("2", "Maya")), listOf(Demo.nocturne, Demo.velvet, Demo.midnight), 0, true, true); return }
        if (!Regex("^[A-HJ-NP-Z2-9]{6}$").matches(c)) { jamError = "That code does not look right"; return }
        if (jam?.code == c) return
        jamSeed = false
        connectJam(c)
    }

    /** Entry for deep links. Joins now when signed in, otherwise remembers the code until sign-in finishes. */
    fun openJamLink(code: String) { pendingJoin = code.trim().uppercase() }
    /** Entry for shared song links: signs in first if needed, then plays the song. */
    fun openSongLink(songId: String) { pendingSong = songId.trim() }
    /** Entry for shared invite links (/s/invite/<code>): opens SignIn with the invite code filled. */
    var pendingInvite by mutableStateOf<String?>(null)
    fun openInviteLink(code: String) { pendingInvite = code.trim().uppercase() }
    suspend fun checkInviteValid(code: String): Boolean = safe {
        val c = code.trim().uppercase()
        if (c.isBlank()) false else api.call("GET", "/api/auth/invite/${com.zemx.soundly.data.enc(c)}").obj()?.b("valid") == true
    } == true

    fun googleSignIn(idToken: String, invite: String?) = viewModelScope.launch {
        signInError = null
        try {
            val body = kotlinx.serialization.json.buildJsonObject {
                put("idToken", idToken)
                if (!invite.isNullOrBlank()) put("invite", invite.trim().uppercase())
            }
            val res = api.call("POST", "/api/auth/google/token", body).obj()
            val tok = res?.s("token").orEmpty()
            if (tok.isNotBlank()) {
                session.save(tok)
                pendingInvite = null
            } else {
                signInError = res?.s("error")?.ifBlank { null } ?: "Google sign-in failed"
            }
        } catch (e: Exception) {
            signInError = e.message?.ifBlank { null } ?: "Google sign-in failed"
        }
    }

    private fun connectJam(code: String) {
        val seed = jamSeed
        leaveJam()
        jamSeed = seed
        jamIntentional = false
        jamAttempts = 0
        jamError = null
        jam = JamState(code, emptyList(), emptyList(), -1, false, false)
        openSocket(code)
        player.onUserAction = { action, pos -> jamSend(action, pos) }
    }

    private fun openSocket(code: String) {
        socket = api.client.newWebSocket(api.roomSocketRequest(code), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                viewModelScope.launch { if (socket === webSocket) { jamAttempts = 0; jamError = null; jam = jam?.copy(connected = true) } }
                // A few pings settle on the lowest-latency estimate of the server clock, like the web.
                viewModelScope.launch { repeat(4) { webSocket.send(buildJsonObject { put("type", "ping"); put("t", System.currentTimeMillis()) }.toString()); kotlinx.coroutines.delay(400) } }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = api.parseJson(text) ?: return
                viewModelScope.launch { if (socket === webSocket) onJamMessage(o) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                viewModelScope.launch {
                    if (socket !== webSocket) return@launch
                    when (response?.code) {
                        429 -> { jamError = "That Jam is full"; leaveJam(); return@launch }
                        400, 403 -> { jamError = "Could not join that Jam"; leaveJam(); return@launch }
                    }
                    scheduleJamReconnect(code)
                }
            }

            override fun onClosed(webSocket: WebSocket, code0: Int, reason: String) {
                viewModelScope.launch { if (socket === webSocket && !jamIntentional) scheduleJamReconnect(code) }
            }
        })
    }

    /** Same policy as the web: up to six tries with a growing pause, then leave with a message. */
    private fun scheduleJamReconnect(code: String) {
        jam = jam?.copy(connected = false)
        if (jamAttempts >= 6) { jamError = "Lost connection to the Jam"; leaveJam(); return }
        jamAttempts++
        jamRetry?.cancel()
        jamRetry = viewModelScope.launch {
            kotlinx.coroutines.delay(minOf(1000L * jamAttempts, 5000L))
            if (!jamIntentional && jam?.code == code) openSocket(code)
        }
    }

    private fun onJamMessage(o: kotlinx.serialization.json.JsonObject) {
        when (api.jsonStr(o, "type")) {
            "chat" -> if (com.zemx.soundly.ui.screens.JamChat.ENABLED) onChatMessage(api.jsonObj(o["message"]) ?: o)
            "chat_history" -> if (com.zemx.soundly.ui.screens.JamChat.ENABLED) {
                chat = api.jsonArr(o["messages"]).orEmpty().mapNotNull { api.jsonObj(it) }.map { m ->
                    com.zemx.soundly.ui.screens.ChatMessage(
                        id = api.jsonStr(m, "id") ?: java.util.UUID.randomUUID().toString(),
                        fromId = api.jsonStr(m, "userId") ?: api.jsonStr(m, "fromId") ?: "",
                        fromName = api.jsonStr(m, "name") ?: api.jsonStr(m, "fromName") ?: "Listener",
                        text = api.jsonStr(m, "text") ?: "",
                        song = null,
                        at = (m["at"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: System.currentTimeMillis(),
                        avatarUrl = api.jsonStr(m, "avatarUrl"),
                    )
                }
            }
            "room_meta" -> {
                jam = jam?.copy(
                    hostId = api.jsonStr(o, "hostId"),
                    locked = api.jsonBool(o, "locked"),
                    hostOnlySkip = api.jsonBool(o, "hostOnlySkip"),
                    maxMembers = api.jsonInt(o, "maxMembers") ?: 5,
                )
            }
            "error" -> when (api.jsonStr(o, "error")) {
                "pro_required" -> say("Pro membership required for this action")
                "host_only_skip" -> say("Only the host can skip tracks")
                "kicked" -> { say("You were removed from the Jam by the host"); leaveJam() }
                else -> api.jsonStr(o, "error")?.let { say(it) }
            }
            "pong" -> {
                val server = (o["serverNow"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: return
                jamClockOffset = server - System.currentTimeMillis()
            }
            "members" -> {
                val m = api.jsonArr(o["members"]).orEmpty().mapNotNull { api.jsonObj(it) }.map {
                    JamMember(api.jsonStr(it, "id") ?: "", api.jsonStr(it, "name") ?: "", api.jsonStr(it, "avatarUrl"), api.jsonBool(it, "isPro"))
                }
                val before = jam?.members.orEmpty()
                jam = jam?.copy(members = m)
                val joined = m.filter { n -> before.none { it.id == n.id } && n.id != user.id }
                val left = before.filter { p -> m.none { it.id == p.id } && p.id != user.id }
                if (before.isNotEmpty() && joined.isNotEmpty()) {
                    joined.forEach { jn ->
                        chat = (chat + com.zemx.soundly.ui.screens.ChatMessage("sys-j-${jn.id}-${System.nanoTime()}", "system", "System", "${jn.name} joined the Jam", null, System.currentTimeMillis())).takeLast(200)
                    }
                    say("${joined.first().name} joined the Jam")
                    if (session.flag("jam_join")) Notifier.post(getApplication(), Notifier.CH_JAM, 21, "Jam", "${joined.first().name} joined your Jam")
                }
                if (before.isNotEmpty() && left.isNotEmpty()) {
                    left.forEach { lf ->
                        chat = (chat + com.zemx.soundly.ui.screens.ChatMessage("sys-l-${lf.id}-${System.nanoTime()}", "system", "System", "${lf.name} left the Jam", null, System.currentTimeMillis())).takeLast(200)
                    }
                }
            }
            "state" -> {
                val st = api.jsonObj(o["state"]) ?: return
                val queue = api.jsonArr(st["queue"]).orEmpty().mapNotNull { api.jsonObj(it) }.map(api::jamTrack)
                val index = api.jsonInt(st, "index") ?: -1
                val playing = api.jsonBool(st, "playing")
                // A room this phone just started comes up empty: begin with whatever is playing here (as the web does).
                if (jamSeed && queue.isEmpty()) {
                    jamSeed = false
                    val local = player.ui.value
                    if (local.queue.isNotEmpty() && local.song?.demo != true) { jamSendPlay(local.queue, local.index); return }
                }
                jamSeed = false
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
            action == "play" -> { val u = player.ui.value; jamSendPlay(u.queue, u.index); return }
            action == "next" || action == "ended" -> buildJsonObject { put("type", "next"); put("from", j.index) }
            action.startsWith("jump:") -> buildJsonObject { put("type", "jump"); put("index", action.removePrefix("jump:").toIntOrNull() ?: 0) }
            else -> return
        }
        ws.send(msg.toString())
    }

    fun jamEnqueue(song: Song) {
        if (song.id.startsWith("yt:")) {
            say("YouTube songs can't be added to Jam yet — request it to add to the library")
            return
        }
        if (song.demo || !live) { jam = jam?.copy(queue = (jam?.queue.orEmpty()) + song); return }
        socket?.send(buildJsonObject {
            put("type", "enqueue")
            put("track", buildJsonObject {
                put("id", song.id); put("title", song.title); put("artist", song.artist); put("album", song.album)
                put("duration", song.durationSec); put("hue", song.hue); put("hue2", (song.hue + 40) % 360); put("thumb", song.hasThumb)
            })
        }.toString())
    }

    private fun jamTrackJson(s: Song) = buildJsonObject { put("id", s.id); put("title", s.title); put("artist", s.artist); put("album", s.album); put("duration", s.durationSec); put("hue", s.hue); put("hue2", (s.hue + 40) % 360); put("thumb", s.hasThumb) }

    private fun jamSendPlay(queue: List<Song>, index: Int) {
        val real = queue.filter { !it.demo }
        if (real.isEmpty() || index !in queue.indices) return
        val i = real.indexOfFirst { it.id == queue[index].id }.coerceAtLeast(0)
        socket?.send(buildJsonObject { put("type", "play"); put("index", i); put("queue", buildJsonArray { real.take(300).forEach { add(jamTrackJson(it)) } }) }.toString())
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
        jamIntentional = true; jamSeed = false; jamRetry?.cancel()
        socket?.close(1000, "bye"); socket = null
        player.onUserAction = null
        jam = null
    }

    override fun onCleared() { socket?.cancel(); super.onCleared() }
}

private val ACTIVE = setOf("pending_approval", "queued", "downloading", "uploading")

private val REQUEST_ERRORS = mapOf(
    "already_available" to "That song is already in the library", "already_exists" to "That song is already in the library", "song_exists" to "That song is already in the library",
    "already_requested" to "Someone already requested this song", "daily_limit_reached" to "You have used all of today's requests",
    "forbidden" to "Your account cannot request songs", "invalid_request" to "Could not send that request",
)

private val SEARCH_ERRORS = mapOf(
    "youtube_not_configured" to "YouTube search is not set up on this server yet", "search_limit" to "You have used today's YouTube searches",
    "search_quota" to "YouTube search is busy today, try again tomorrow", "youtube_error" to "YouTube search failed, try again",
    "forbidden" to "Listeners can't request songs",
)
