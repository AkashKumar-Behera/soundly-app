package com.zemx.soundly.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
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
    val repeat: Boolean = false,
    val source: String = "",
) {
    val song: Song? get() = queue.getOrNull(index)
    val upNext: List<Song> get() = if (index in queue.indices) queue.drop(index + 1) else emptyList()
}

/**
 * One player for the whole app. Real songs go through Media3 ExoPlayer (shared with [PlaybackService] for the
 * notification and lock screen). Demo songs have no audio, so they are simulated with a clock so the UI is alive offline.
 */
class PlayerController(private val context: Context, private val api: Api, private val session: Session) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val exo: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(OkHttpDataSource.Factory(api.client)))
        .setAudioAttributes(AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    private var sim = false
    private var ticker: Job? = null
    private var controller: MediaController? = null
    private var listenedMs = 0L
    private var reportedSong: String? = null

    /** Set by the jam so local controls are mirrored to the room. */
    var onUserAction: ((String, Long) -> Unit)? = null

    init {
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!sim) { _ui.update { it.copy(playing = isPlaying) }; if (isPlaying) startTicker() }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (sim) return
                flushPlay()
                _ui.update { it.copy(index = exo.currentMediaItemIndex.coerceAtLeast(0), positionMs = 0, durationMs = durationOf(it, exo.currentMediaItemIndex)) }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (sim) return
                if (state == Player.STATE_READY) _ui.update { it.copy(durationMs = if (exo.duration > 0) exo.duration else durationOf(it, it.index)) }
                if (state == Player.STATE_ENDED) _ui.update { it.copy(playing = false) }
            }
        })
    }

    private fun durationOf(ui: PlayerUi, i: Int) = (ui.queue.getOrNull(i)?.durationSec ?: 0) * 1000L

    private fun mediaItem(s: Song) = MediaItem.Builder()
        .setMediaId(s.id)
        .setUri(api.streamUrl(s.id).toUri())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album.ifBlank { null })
                .apply { if (s.hasThumb) setArtworkUri(api.thumbUrl(s.id).toUri()) }.build(),
        ).build()

    private fun connectService() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        f.addListener({ controller = runCatching { f.get() }.getOrNull() }, ContextCompat.getMainExecutor(context))
    }

    fun play(songs: List<Song>, index: Int = 0, source: String = "") {
        if (songs.isEmpty()) return
        flushPlay()
        val i = index.coerceIn(songs.indices)
        sim = songs[i].demo
        _ui.update { it.copy(queue = songs, index = i, playing = true, positionMs = 0, durationMs = songs[i].durationSec * 1000L, source = source) }
        if (sim) {
            exo.stop(); exo.clearMediaItems()
        } else {
            exo.setMediaItems(songs.map(::mediaItem), i, 0)
            exo.shuffleModeEnabled = _ui.value.shuffle
            exo.repeatMode = if (_ui.value.repeat) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
            exo.prepare(); exo.play()
            connectService()
        }
        startTicker()
    }

    fun toggle() {
        val s = _ui.value
        if (s.song == null) return
        val target = !s.playing
        if (sim) _ui.update { it.copy(playing = target) } else if (target) exo.play() else exo.pause()
        onUserAction?.invoke(if (target) "resume" else "pause", s.positionMs)
        startTicker()
    }

    fun next() {
        val s = _ui.value
        if (sim) {
            val n = when {
                s.shuffle && s.queue.size > 1 -> (s.queue.indices - s.index).random()
                s.index + 1 < s.queue.size -> s.index + 1
                s.repeat -> 0
                else -> -1
            }
            if (n < 0) _ui.update { it.copy(playing = false, positionMs = 0) }
            else _ui.update { it.copy(index = n, positionMs = 0, durationMs = durationOf(it, n)) }
        } else exo.seekToNextMediaItem()
        onUserAction?.invoke("next", 0)
    }

    fun previous() {
        val s = _ui.value
        if (s.positionMs > 3000 || s.index <= 0) seekTo(0)
        else if (sim) _ui.update { it.copy(index = it.index - 1, positionMs = 0, durationMs = durationOf(it, it.index - 1)) }
        else exo.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) {
        val m = ms.coerceAtLeast(0)
        if (!sim) exo.seekTo(m)
        _ui.update { it.copy(positionMs = m) }
        onUserAction?.invoke("seek", m)
    }

    fun jumpTo(index: Int) {
        val s = _ui.value
        if (index !in s.queue.indices) return
        if (sim) _ui.update { it.copy(index = index, positionMs = 0, durationMs = durationOf(it, index), playing = true) }
        else { exo.seekTo(index, 0); exo.play() }
        onUserAction?.invoke("jump:$index", 0)
    }

    fun setShuffle(on: Boolean) { _ui.update { it.copy(shuffle = on) }; exo.shuffleModeEnabled = on }
    fun setRepeat(on: Boolean) { _ui.update { it.copy(repeat = on) }; exo.repeatMode = if (on) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF }

    fun enqueue(song: Song) {
        val s = _ui.value
        if (s.queue.isEmpty()) { play(listOf(song), 0, "Queue"); return }
        _ui.update { it.copy(queue = it.queue + song) }
        if (!sim && !song.demo) exo.addMediaItem(mediaItem(song))
    }

    fun clearUpNext() {
        val s = _ui.value
        if (s.index !in s.queue.indices) return
        if (!sim && exo.mediaItemCount > s.index + 1) exo.removeMediaItems(s.index + 1, exo.mediaItemCount)
        _ui.update { it.copy(queue = it.queue.take(it.index + 1)) }
    }

    fun removeAt(index: Int) {
        val s = _ui.value
        if (index !in s.queue.indices || index == s.index) return
        if (!sim) exo.removeMediaItem(index)
        _ui.update { it.copy(queue = it.queue.toMutableList().also { q -> q.removeAt(index) }, index = if (index < it.index) it.index - 1 else it.index) }
    }

    fun setLiked(songId: String, liked: Boolean) {
        _ui.update { st -> st.copy(queue = st.queue.map { if (it.id == songId) it.copy(liked = liked) else it }) }
    }

    private fun flushPlay() {
        val id = reportedSong ?: return
        val secs = (listenedMs / 1000).toInt()
        reportedSong = null; listenedMs = 0
        if (secs >= 15 && !id.startsWith("demo") && session.tokenValue != null) scope.launch { runCatching { api.reportPlay(id, secs, session.deviceId) } }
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
                    val np = s.positionMs + 250
                    if (s.durationMs > 0 && np >= s.durationMs) next() else _ui.update { it.copy(positionMs = np) }
                } else {
                    _ui.update { it.copy(positionMs = exo.currentPosition.coerceAtLeast(0), durationMs = if (exo.duration > 0) exo.duration else it.durationMs) }
                }
            }
        }
    }
}
