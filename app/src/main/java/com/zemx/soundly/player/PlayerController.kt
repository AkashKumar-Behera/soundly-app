package com.zemx.soundly.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.zemx.soundly.data.Api
import com.zemx.soundly.data.Session
import com.zemx.soundly.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUi(
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    /** 0 off, 1 all, 2 one. */
    val repeatMode: Int = 0,
    /** What the sleep timer is doing, e.g. "12 min" or "End of song", or null. */
    val sleep: String? = null,
    val source: String = "",
    /** Buffering or fetching the stream: the mini player shows a spinner. */
    val loading: Boolean = false,
    /** Name of the other device the music is on (this phone is its remote), or null. */
    val device: String? = null,
    /** True while fetching more Up Next / radio songs for infinite scroll. */
    val loadingMore: Boolean = false,
) {
    val repeat: Boolean get() = repeatMode != 0
    val song: Song? get() = queue.getOrNull(index)
    val upNext: List<Song> get() = if (index in queue.indices) queue.drop(index + 1) else emptyList()
}

/**
 * One player for the whole app. Real songs go through Media3 ExoPlayer (shared with [PlaybackService] for the
 * notification and lock screen). Demo songs have no audio, so they are simulated with a clock so the UI is alive offline.
 */
class PlayerController(private val context: Context, private val api: Api, private val session: Session, private val offline: com.zemx.soundly.data.OfflineStore, private val songCache: com.zemx.soundly.data.SongCache) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val exo: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(YtEngine.resolving(songCache.dataSourceFactory(api.client as okhttp3.OkHttpClient))))
        .setAudioAttributes(AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    /**
     * What the notification and lock screen talk to. It always offers previous and next (the plain ExoPlayer hides them when the
     * queue has one song, which is why the notification had no Next button) and routes every command through this controller,
     * so the demo clock, the Jam mirror and auto-play all see it.
     */
    val sessionPlayer: Player = object : ForwardingPlayer(exo) {
        override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
            .addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM).build()
        override fun isCommandAvailable(command: Int): Boolean = when (command) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
            else -> super.isCommandAvailable(command)
        }
        override fun hasNextMediaItem() = true
        override fun hasPreviousMediaItem() = true
        override fun seekToNext() = this@PlayerController.next()
        override fun seekToNextMediaItem() = this@PlayerController.next()
        override fun seekToPrevious() = this@PlayerController.previous()
        override fun seekToPreviousMediaItem() = this@PlayerController.previous()
        override fun play() = setPlaying(true)
        override fun pause() = setPlaying(false)
        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) = this@PlayerController.setShuffle(shuffleModeEnabled)
        override fun setRepeatMode(repeatMode: Int) = this@PlayerController.setRepeatMode(when (repeatMode) { Player.REPEAT_MODE_ALL -> 1; Player.REPEAT_MODE_ONE -> 2; else -> 0 })

        // Items chosen in a browser (Android Auto, Assistant, other apps) go through the controller so queue, Jam and UI stay in step.
        override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) = playFromItems(mediaItems, startIndex)
        override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) = playFromItems(mediaItems, 0)
        override fun setMediaItem(mediaItem: MediaItem) = playFromItems(listOf(mediaItem), 0)
        override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) = playFromItems(listOf(mediaItem), 0)
        override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) = playFromItems(listOf(mediaItem), 0)
        override fun prepare() {}
    }

    private fun playFromItems(items: List<MediaItem>, start: Int) {
        val songs = items.filter { it.mediaId.isNotBlank() }.map { i ->
            val m = i.mediaMetadata
            Song(i.mediaId, m.title?.toString() ?: "", m.artist?.toString() ?: "", m.albumTitle?.toString() ?: "", m.extras?.getInt("duration") ?: 0, hasThumb = m.artworkUri != null, hue = m.extras?.getInt("hue") ?: 200)
        }
        if (songs.isNotEmpty()) scope.launch { play(songs, start.coerceIn(songs.indices), "Assistant") }
    }

    /** Keep playing similar songs when the queue runs out (the web's "Autoplay"). */
    var autoplay = true
    private var extendJob: Job? = null
    private var autoAddedCount = 0
    private val maxAutoAdded = 50

    private val _ui = MutableStateFlow(PlayerUi(shuffle = session.shuffle, repeatMode = session.repeatMode))

    val eq = Eq(exo, session)

    // ---------- sleep timer, fade between songs ----------
    private var sleepAtMs = 0L
    private var sleepEndOfSong = false
    private var userVolume = 1f
    private var lastVolume = -1f

    /** Stop after [minutes]; the last 10 seconds fade out. */
    fun setSleep(minutes: Int) {
        sleepAtMs = System.currentTimeMillis() + minutes * 60_000L; sleepEndOfSong = false; exo.pauseAtEndOfMediaItems = false
        val lbl = sleepLabel()
        _ui.update { it.copy(sleep = lbl) }
        if (lbl != null) com.zemx.soundly.util.Notifier.postSleep(context, lbl)
    }
    /** Stop when the current song ends. */
    fun setSleepEndOfSong() {
        sleepAtMs = 0; sleepEndOfSong = true; exo.pauseAtEndOfMediaItems = true
        _ui.update { it.copy(sleep = "End of song") }
        com.zemx.soundly.util.Notifier.postSleep(context, "end of song")
    }
    fun cancelSleep() {
        sleepAtMs = 0; sleepEndOfSong = false; exo.pauseAtEndOfMediaItems = false
        _ui.update { it.copy(sleep = null) }; applyVolume(1f)
        com.zemx.soundly.util.Notifier.cancelSleep(context)
    }
    private fun sleepLabel(): String? = when {
        sleepEndOfSong -> "End of song"
        sleepAtMs > 0 -> "${(((sleepAtMs - System.currentTimeMillis()) / 60000) + 1).coerceAtLeast(1)} min"
        else -> null
    }
    private fun applyVolume(factor: Float) {
        val v = userVolume * factor.coerceIn(0f, 1f)
        if (kotlin.math.abs(v - lastVolume) > 0.01f) { lastVolume = v; exo.volume = v }
    }
    /** Runs on every ticker beat: sleep timer countdown and fade at the song edges. */
    private fun tickVolume(posMs: Long, durMs: Long) {
        var f = 1f
        if (sleepAtMs > 0) {
            val left = sleepAtMs - System.currentTimeMillis()
            if (left <= 0) { sleepAtMs = 0; _ui.update { it.copy(sleep = null) }; com.zemx.soundly.util.Notifier.cancelSleep(context); setPlaying(false); applyVolume(1f); return }
            if (left < 10_000) f = left / 10_000f
            val label = sleepLabel()
            if (label != _ui.value.sleep) { _ui.update { it.copy(sleep = label) }; if (label != null) com.zemx.soundly.util.Notifier.postSleep(context, label) }
        }
        val fade = session.fadeSec * 1000L
        if (fade > 0 && durMs > fade * 2) f = minOf(f, (posMs / fade.toFloat()).coerceIn(0f, 1f), ((durMs - posMs) / fade.toFloat()).coerceIn(0f, 1f))
        applyVolume(f)
    }
    val ui: StateFlow<PlayerUi> = _ui

    /**
     * The playback clock. It ticks four times a second on its own flow so only the seek bars redraw: [ui] changes only when the song,
     * the queue or play/pause changes, which keeps every list and screen from recomposing while a song plays.
     */
    private val _pos = MutableStateFlow(0L)
    val pos: StateFlow<Long> = _pos

    private var sim = false
    private var ticker: Job? = null
    private var controller: MediaController? = null
    private var listenedMs = 0L
    private var cachedFor: String? = null
    private var reportedSong: String? = null
    /** Direct YouTube songs already auto-saved to the Soundly server in this session (fires at most once per song). */
    private val autoSavedYt = mutableSetOf<String>()
    /** Token incremented on every track change/skip so stale retry or prefetch results are ignored. */
    private var trackToken = 0L
    private var retryJob: Job? = null
    private var prefetchJob: Job? = null
    private var retryCount = 0
    private var consecutiveAutoSkips = 0

    /** Set by the jam so local controls are mirrored to the room. */
    var onUserAction: ((String, Long) -> Unit)? = null

    init {
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!sim) { _ui.update { it.copy(playing = isPlaying, loading = if (isPlaying) false else it.loading) }; if (isPlaying) startTicker() }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (sim) return
                trackToken++
                retryJob?.cancel()
                retryCount = 0
                flushPlay()
                _pos.value = 0
                stopKaraoke()
                _ui.update { it.copy(index = exo.currentMediaItemIndex.coerceAtLeast(0), positionMs = 0, durationMs = durationOf(it, exo.currentMediaItemIndex), loading = exo.playbackState == Player.STATE_BUFFERING) }
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) onUserAction?.invoke("ended", 0)
                if (sleepEndOfSong) { sleepEndOfSong = false; exo.pauseAtEndOfMediaItems = false; _ui.update { it.copy(sleep = null) }; com.zemx.soundly.util.Notifier.cancelSleep(context) }
                extendQueue()
                prefetchUpNext()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (sim) return
                _ui.update { it.copy(loading = state == Player.STATE_BUFFERING) }
                if (state == Player.STATE_READY) {
                    consecutiveAutoSkips = 0
                    retryCount = 0
                    _ui.update { it.copy(durationMs = if (exo.duration > 0) exo.duration else durationOf(it, it.index)) }
                }
                if (state == Player.STATE_ENDED) { _ui.update { it.copy(playing = false) }; onUserAction?.invoke("ended", 0) }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (sim) return
                val cur = _ui.value.song ?: return
                val tok = trackToken
                if (YtEngine.isYt(cur.id)) {
                    val vid = YtEngine.videoId(cur.id)
                    if (retryCount < 2) {
                        retryCount++
                        val attempt = retryCount
                        _ui.update { it.copy(loading = true) }
                        retryJob?.cancel()
                        retryJob = scope.launch {
                            delay(450L * attempt)
                            if (tok != trackToken || _ui.value.song?.id != cur.id) return@launch
                            kotlinx.coroutines.withContext(Dispatchers.IO) {
                                YtEngine.invalidate(vid)
                                runCatching { YtEngine.audioUrl(vid, preferAlt = attempt >= 1) }
                            }
                            if (tok != trackToken || _ui.value.song?.id != cur.id) return@launch
                            exo.prepare()
                            exo.play()
                        }
                        return
                    }
                    // Final fallback: check if the Soundly server already has this song; otherwise auto-skip so the queue never stops.
                    retryJob?.cancel()
                    retryJob = scope.launch {
                        val serverMatch = if (session.tokenValue != null) {
                            runCatching { api.search(cur.title).firstOrNull { it.youtubeId == vid } }.getOrNull()
                        } else null
                        if (tok != trackToken || _ui.value.song?.id != cur.id) return@launch
                        if (serverMatch != null) {
                            val idx = _ui.value.index
                            if (idx in _ui.value.queue.indices) {
                                _ui.update { st -> st.copy(queue = st.queue.toMutableList().also { it[idx] = serverMatch }) }
                                exo.replaceMediaItem(idx, mediaItem(serverMatch))
                                exo.prepare(); exo.play()
                                return@launch
                            }
                        }
                        _ui.update { it.copy(playing = false, loading = false) }
                        onNotice?.invoke("Skipped ${cur.title} (unavailable)")
                        if (consecutiveAutoSkips < 4 && exo.hasNextMediaItem()) {
                            consecutiveAutoSkips++
                            exo.seekToNextMediaItem()
                            exo.prepare()
                            exo.play()
                        }
                    }
                } else {
                    _ui.update { it.copy(playing = false, loading = false) }
                    onNotice?.invoke("Playback failed")
                }
            }
        })
    }

    private fun durationOf(ui: PlayerUi, i: Int) = (ui.queue.getOrNull(i)?.durationSec ?: 0) * 1000L

    private fun mediaItem(s: Song) = MediaItem.Builder()
        .setMediaId(s.id)
        .setCustomCacheKey(s.id)
        .setUri(if (YtEngine.isYt(s.id)) "yt://${YtEngine.videoId(s.id)}".toUri() else (offline.localFile(s.id)?.let { android.net.Uri.fromFile(it) }) ?: api.streamUrl(s.id).toUri())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album.ifBlank { null })
                .apply { if (YtEngine.isYt(s.id)) setArtworkUri(YtEngine.thumb(s.id).toUri()) else if (s.hasThumb) setArtworkUri(api.thumbUrl(s.id).toUri()) }.build(),
        ).build()

    private fun connectService() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        f.addListener({ controller = runCatching { f.get() }.getOrNull() }, ContextCompat.getMainExecutor(context))
    }

    /** A short message for the user (the app shows it as a snackbar). */
    var onNotice: ((String) -> Unit)? = null

    internal fun onWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun play(songs: List<Song>, index: Int = 0, source: String = "") {
        if (songs.isEmpty()) return
        val want = songs[index.coerceIn(songs.indices)]
        if (session.streamWifiOnly && !want.demo && offline.localFile(want.id) == null && !songCache.isCached(want.id) && !onWifi()) { onNotice?.invoke("Stream on Wi-Fi only is on. Save the song or connect to Wi-Fi."); return }
        flushPlay()
        userAdded.clear()
        trackToken++
        retryJob?.cancel()
        prefetchJob?.cancel()
        extendJob?.cancel()
        retryCount = 0
        consecutiveAutoSkips = 0
        autoAddedCount = 0
        val i = index.coerceIn(songs.indices)
        sim = songs[i].demo
        _pos.value = 0
        stopKaraoke()
        _ui.update { it.copy(queue = songs, index = i, playing = true, positionMs = 0, durationMs = songs[i].durationSec * 1000L, source = source) }
        if (sim) {
            exo.stop(); exo.clearMediaItems()
        } else {
            exo.setMediaItems(songs.map(::mediaItem), i, 0)
            exo.shuffleModeEnabled = _ui.value.shuffle
            exo.repeatMode = exoRepeat(_ui.value.repeatMode)
            exo.prepare(); exo.play()
            connectService()
        }
        startTicker()
        extendQueue()
        prefetchUpNext()
        onUserAction?.invoke("play", 0)
    }

    /** Background-resolves the next 2 YouTube songs in Up Next so pressing Skip is instant. */
    private fun prefetchUpNext() {
        prefetchJob?.cancel()
        if (session.dataSaver && !onWifi()) return
        val nextTwo = _ui.value.upNext.filter { YtEngine.isYt(it.id) }.take(2)
        if (nextTwo.isEmpty()) return
        val tok = trackToken
        prefetchJob = scope.launch(Dispatchers.IO) {
            for (s in nextTwo) {
                if (tok != trackToken) return@launch
                YtEngine.prefetch(YtEngine.videoId(s.id))
            }
        }
    }

    /** Set by [DeviceLink] while this phone is a remote control for another device: user actions are sent there instead. */
    interface RemoteHook { fun intercept(cmd: String, arg: Long): Boolean }
    var remote: RemoteHook? = null

    init { exo.shuffleModeEnabled = session.shuffle; exo.repeatMode = exoRepeat(session.repeatMode) }

    fun toggle() { if (remote?.intercept("toggle", 0) == true) return; setPlaying(!_ui.value.playing) }
    fun setPlayingLocal(target: Boolean) = setPlaying(target)
    fun nextLocal() = nextImpl()
    fun previousLocal() = previousImpl()
    fun seekLocal(ms: Long) = seekImpl(ms)
    fun setVolume(v: Float) { userVolume = v; lastVolume = -1f; exo.volume = v }

    fun setPlaying(target: Boolean) {
        val s = _ui.value
        if (s.song == null || s.playing == target) return
        _ui.update { it.copy(positionMs = _pos.value) }
        if (sim) _ui.update { it.copy(playing = target) } else if (target) exo.play() else exo.pause()
        vocals?.playWhenReady = target; music?.playWhenReady = target
        onUserAction?.invoke(if (target) "resume" else "pause", _pos.value)
        startTicker()
    }

    /** Called by Queue UI when the user scrolls near the bottom of Up Next (loads ~10 more, up to 50 auto-added max). */
    fun loadMoreUpNext() {
        extendQueue(pageSize = 10, force = true)
    }

    /**
     * Auto-fills Up Next with at least 20 songs on single-song start, tops up by ~10 when <5 remain or on scroll,
     * capped at 50 auto-added songs (user-added songs do not count toward the cap).
     */
    private fun extendQueue(pageSize: Int = 20, force: Boolean = false) {
        val s = _ui.value
        val cur = s.song ?: return
        if (!autoplay || onUserAction != null || cur.demo || sim || s.source == "Jam") return
        if (autoAddedCount >= maxAutoAdded) return
        if (extendJob?.isActive == true) return
        val remaining = s.queue.size - 1 - s.index
        if (!force && remaining >= 5) return
        if (session.dataSaver && !onWifi()) return
        val need = minOf(pageSize, maxAutoAdded - autoAddedCount)
        if (need <= 0) return
        val tok = trackToken
        _ui.update { it.copy(loadingMore = true) }
        extendJob = scope.launch {
            try {
                val have = _ui.value.queue.map { it.id }.toMutableSet()
                val seed = _ui.value.queue.lastOrNull() ?: cur
                val collected = mutableListOf<Song>()

                fun addUnique(list: List<Song>) {
                    for (item in list) {
                        if (collected.size >= need) break
                        if (item.id != cur.id && have.add(item.id)) collected += item
                    }
                }

                if (YtEngine.isYt(seed.id)) {
                    val first = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { YtEngine.related(YtEngine.videoId(seed.id)) }.getOrDefault(emptyList()) }
                    addUnique(first)
                    // Second hop if YouTube returned fewer than requested
                    if (collected.size < need) {
                        val hopSeed = collected.lastOrNull() ?: first.lastOrNull()
                        if (hopSeed != null && YtEngine.isYt(hopSeed.id)) {
                            val second = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { YtEngine.related(YtEngine.videoId(hopSeed.id)) }.getOrDefault(emptyList()) }
                            addUnique(second)
                        }
                    }
                } else if (session.tokenValue != null) {
                    val radio = runCatching { api.radio(seed.id) }.getOrDefault(emptyList())
                    addUnique(radio)
                    if (collected.size < need) {
                        val recent = runCatching { api.recent() }.getOrDefault(emptyList())
                        addUnique(recent)
                    }
                    if (collected.size < need) {
                        val newest = runCatching { api.newest(30) }.getOrDefault(emptyList())
                        addUnique(newest)
                    }
                    if (collected.size < need && !seed.youtubeId.isNullOrBlank()) {
                        val ytTopUp = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { YtEngine.related(seed.youtubeId) }.getOrDefault(emptyList()) }
                        addUnique(ytTopUp)
                    }
                }

                if (tok == trackToken && collected.isNotEmpty() && _ui.value.song?.id == cur.id) {
                    autoAddedCount += collected.size
                    _ui.update { it.copy(queue = it.queue + collected) }
                    exo.addMediaItems(collected.map(::mediaItem))
                    prefetchUpNext()
                }
            } finally {
                if (tok == trackToken) _ui.update { it.copy(loadingMore = false) }
            }
        }
    }

    fun next() { if (remote?.intercept("next", 0) == true) return; nextImpl() }
    private fun nextImpl() {
        val s = _ui.value
        if (sim) {
            val n = when {
                s.shuffle && s.queue.size > 1 -> (s.queue.indices - s.index).random()
                s.index + 1 < s.queue.size -> s.index + 1
                s.repeat -> 0
                else -> -1
            }
            _pos.value = 0
            if (n < 0) _ui.update { it.copy(playing = false, positionMs = 0) }
            else _ui.update { it.copy(index = n, positionMs = 0, durationMs = durationOf(it, n)) }
        } else if (exo.hasNextMediaItem()) {
            trackToken++; retryJob?.cancel(); retryCount = 0
            exo.seekToNextMediaItem()
            if (exo.playbackState == Player.STATE_IDLE) { exo.prepare(); exo.play() }
        } else if (s.repeat && s.queue.isNotEmpty()) exo.seekTo(0, 0) else exo.seekTo(0)
        onUserAction?.invoke("next", 0)
    }

    fun previous() { if (remote?.intercept("prev", 0) == true) return; previousImpl() }
    private fun previousImpl() {
        val s = _ui.value
        if (_pos.value > 3000 || s.index <= 0) seekTo(0)
        else if (sim) { _pos.value = 0; _ui.update { it.copy(index = it.index - 1, positionMs = 0, durationMs = durationOf(it, it.index - 1)) } }
        else { exo.seekToPreviousMediaItem(); onUserAction?.invoke("jump:${(s.index - 1).coerceAtLeast(0)}", 0) }
    }

    fun seekTo(ms: Long) { if (remote?.intercept("seek", ms) == true) return; seekImpl(ms) }
    private fun seekImpl(ms: Long) {
        val m = ms.coerceAtLeast(0)
        if (!sim) exo.seekTo(m)
        _pos.value = m
        onUserAction?.invoke("seek", m)
    }

    fun jumpTo(index: Int) {
        val s = _ui.value
        if (index !in s.queue.indices) return
        _pos.value = 0
        if (sim) _ui.update { it.copy(index = index, positionMs = 0, durationMs = durationOf(it, index), playing = true) }
        else { exo.seekTo(index, 0); exo.play() }
        onUserAction?.invoke("jump:$index", 0)
    }

    fun setShuffle(on: Boolean) { session.shuffle = on; _ui.update { it.copy(shuffle = on) }; exo.shuffleModeEnabled = on }
    private fun exoRepeat(m: Int) = when (m) { 1 -> Player.REPEAT_MODE_ALL; 2 -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
    fun setRepeat(on: Boolean) = setRepeatMode(if (on) 1 else 0)
    fun setRepeatMode(m: Int) { val mode = m.coerceIn(0, 2); session.repeatMode = mode; _ui.update { it.copy(repeatMode = mode) }; exo.repeatMode = exoRepeat(mode) }
    /** off -> all -> one -> off */
    fun cycleRepeat() = setRepeatMode((_ui.value.repeatMode + 1) % 3)

    fun enqueue(song: Song) {
        val s = _ui.value
        if (s.queue.isEmpty()) { play(listOf(song), 0, "Queue"); return }
        val manual = s.upNext.takeWhile { it.id in userAdded }.size
        val at = (s.index + 1 + manual).coerceAtMost(s.queue.size)
        userAdded += song.id
        _ui.update { it.copy(queue = it.queue.toMutableList().also { q -> q.add(at, song) }) }
        if (!sim && !song.demo) exo.addMediaItem(at, mediaItem(song))
    }

    /** Songs the user put in the queue by hand ("Playing next" section). */
    private val userAdded = mutableSetOf<String>()
    val userQueued: Set<String> get() = userAdded

    fun playNext(song: Song) {
        val s = _ui.value
        if (s.queue.isEmpty()) { play(listOf(song), 0, "Queue"); return }
        val at = (s.index + 1).coerceAtMost(s.queue.size)
        userAdded += song.id
        _ui.update { it.copy(queue = it.queue.toMutableList().also { q -> q.add(at, song) }) }
        if (!sim && !song.demo) exo.addMediaItem(at, mediaItem(song))
    }

    /** Drag to reorder: move the queue entry at [from] to [to] (the playing song keeps playing and its index follows). */
    fun move(from: Int, to: Int) {
        val s = _ui.value
        if (from !in s.queue.indices || to !in s.queue.indices || from == to || from == s.index) return
        if (!sim) exo.moveMediaItem(from, to)
        _ui.update { st ->
            val q = st.queue.toMutableList(); val item = q.removeAt(from); q.add(to, item)
            val idx = when { st.index in (minOf(from, to)..maxOf(from, to)) -> if (from < st.index && to >= st.index) st.index - 1 else if (from > st.index && to <= st.index) st.index + 1 else st.index; else -> st.index }
            st.copy(queue = q, index = idx)
        }
    }

    fun clearUpNext() {
        val s = _ui.value
        if (s.index !in s.queue.indices) return
        userAdded.clear()
        autoAddedCount = 0
        extendJob?.cancel()
        if (!sim && exo.mediaItemCount > s.index + 1) exo.removeMediaItems(s.index + 1, exo.mediaItemCount)
        _ui.update { it.copy(queue = it.queue.take(it.index + 1), loadingMore = false) }
    }

    fun removeAt(index: Int) {
        val s = _ui.value
        if (index !in s.queue.indices || index == s.index) return
        if (!sim) exo.removeMediaItem(index)
        _ui.update { it.copy(queue = it.queue.toMutableList().also { q -> q.removeAt(index) }, index = if (index < it.index) it.index - 1 else it.index) }
    }

    // ---------- karaoke ----------
    data class Karaoke(val on: Boolean = false, val songId: String? = null, val mix: Float = 0f, val loading: Boolean = false)

    private val _karaoke = MutableStateFlow(Karaoke())
    val karaoke: StateFlow<Karaoke> = _karaoke
    private var vocals: ExoPlayer? = null
    private var music: ExoPlayer? = null

    private fun stemPlayer(songId: String, which: String): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(OkHttpDataSource.Factory(api.client)))
        .build().also { it.setMediaItem(MediaItem.fromUri("${api.base}/api/stem/$songId/$which".toUri())); it.prepare() }

    /** Two extra tracks (vocals, instrumental) follow the song; the song itself goes quiet once both are buffered. */
    fun startKaraoke(songId: String) {
        stopKaraoke()
        vocals = stemPlayer(songId, "vocals"); music = stemPlayer(songId, "instrumental")
        _karaoke.value = Karaoke(true, songId, 0f, loading = true)
        applyMix()
    }

    fun stopKaraoke() {
        vocals?.release(); music?.release(); vocals = null; music = null
        exo.volume = 1f
        if (_karaoke.value.on) _karaoke.value = Karaoke()
    }

    /** -1 = only vocals, 0 = both, +1 = only the music. */
    fun setKaraokeMix(m: Float) {
        _karaoke.update { it.copy(mix = if (kotlin.math.abs(m) < 0.06f) 0f else m.coerceIn(-1f, 1f)) }
        applyMix()
    }

    private fun applyMix() {
        val m = _karaoke.value.mix
        vocals?.volume = if (m <= 0) 1f else 1f - m
        music?.volume = if (m >= 0) 1f else 1f + m
    }

    private fun followKaraoke() {
        val v = vocals ?: return
        val mu = music ?: return
        val ready = v.playbackState == Player.STATE_READY && mu.playbackState == Player.STATE_READY
        if (!ready) { if (exo.volume == 0f) exo.volume = 1f; return }
        if (_karaoke.value.loading) _karaoke.update { it.copy(loading = false) }
        exo.volume = 0f
        val t = exo.currentPosition
        for (p in listOf(v, mu)) {
            if (exo.isPlaying != p.isPlaying) p.playWhenReady = exo.isPlaying
            if (kotlin.math.abs(p.currentPosition - t) > 350) p.seekTo(t)
        }
    }

    fun setLiked(songId: String, liked: Boolean) {
        _ui.update { st -> st.copy(queue = st.queue.map { if (it.id == songId) it.copy(liked = liked) else it }) }
    }

    private fun flushPlay() {
        val id = reportedSong ?: return
        val secs = (listenedMs / 1000).toInt()
        reportedSong = null; listenedMs = 0
        if (secs >= 15 && !id.startsWith("demo") && !id.startsWith("yt:") && session.tokenValue != null) scope.launch { runCatching { api.reportPlay(id, secs, session.deviceId) } }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                delay(250)
                val s = _ui.value
                if (!s.playing || s.song == null) {
                    if (!sim && !exo.isPlaying) break else continue
                }
                val cur = s.song ?: continue
                if (reportedSong != cur.id) { flushPlay(); reportedSong = cur.id }
                listenedMs += 250
                if (sim) {
                    val np = _pos.value + 250
                    if (s.durationMs > 0 && np >= s.durationMs) next() else _pos.value = np
                } else {
                    _pos.value = exo.currentPosition.coerceAtLeast(0)
                    val d = exo.duration
                    if (d > 0 && d != s.durationMs) _ui.update { it.copy(durationMs = d) }
                    followKaraoke()
                    tickVolume(_pos.value, d)
                    if (d > 0 && _pos.value * 10 >= d * 9 && cachedFor != cur.id) {
                        cachedFor = cur.id
                        val song = cur
                        scope.launch {
                            runCatching {
                                val url = if (YtEngine.isYt(song.id)) kotlinx.coroutines.withContext(Dispatchers.IO) { YtEngine.audioUrl(YtEngine.videoId(song.id)) } else api.streamUrl(song.id)
                                songCache.keep(song, api.client as okhttp3.OkHttpClient, url)
                            }
                        }
                    }
                    // Auto-save direct YouTube song to the Soundly server via POST /api/requests once after a real full listen (not on skip).
                    if (d > 0 && YtEngine.isYt(cur.id) && _pos.value * 10 >= d * 9 && listenedMs * 10 >= d * 8 && cur.id !in autoSavedYt && session.tokenValue != null) {
                        autoSavedYt += cur.id
                        val song = cur
                        val durSec = (d / 1000).toInt().coerceAtLeast(song.durationSec)
                        scope.launch {
                            val ok = runCatching {
                                api.request(com.zemx.soundly.data.YtResult(YtEngine.videoId(song.id), song.title, song.artist, durSec, YtEngine.thumb(song.id), null, null))
                                true
                            }.getOrDefault(false)
                            if (ok) onNotice?.invoke("Saved ${song.title} to your Soundly library")
                        }
                    }
                }
            }
        }
    }
}
