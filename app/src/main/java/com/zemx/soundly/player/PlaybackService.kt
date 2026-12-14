package com.zemx.soundly.player

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.MediaItem
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.SettableFuture
import com.zemx.soundly.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.zemx.soundly.SoundlyApp
import okhttp3.Request
import java.util.concurrent.Executors

/**
 * Cover art for the notification and lock screen. /api/thumb needs the session token, which the stock loader does not send,
 * so this one fetches through the app's authenticated client and crops YouTube's 16:9 picture to the square cover.
 */
private class AuthBitmapLoader : BitmapLoader {
    private val executor: ListeningExecutorService = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))
    private val client get() = SoundlyApp.instance.api.client

    override fun supportsMimeType(mimeType: String) = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = executor.submit<Bitmap> { square(BitmapFactory.decodeByteArray(data, 0, data.size)) }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = executor.submit<Bitmap> {
        val local = SoundlyApp.instance.offline.coverFile(uri.lastPathSegment ?: "")
        val isOwn = uri.host == java.net.URI(SoundlyApp.instance.api.base).host
        val isYt = uri.host?.endsWith("ytimg.com") == true
        val bytes = when {
            isOwn -> local?.takeIf { it.exists() }?.readBytes() ?: client.newCall(Request.Builder().url(uri.toString()).build()).execute().use { r ->
                if (!r.isSuccessful) throw java.io.IOException("cover ${r.code}")
                r.body!!.bytes()
            }
            isYt -> client.newCall(Request.Builder().url(uri.toString()).build()).execute().use { r ->
                if (!r.isSuccessful) throw java.io.IOException("yt cover ${r.code}")
                r.body!!.bytes()
            }
            else -> throw java.io.IOException("not our host")
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val sq = if (isYt) YtEngine.cropSquare(raw) else square(raw)
        if (sq.width > 512) Bitmap.createScaledBitmap(sq, 512, 512, true) else sq
    }

    private fun square(b: Bitmap): Bitmap {
        val side = minOf(b.width, b.height)
        val sq = if (b.width == b.height) b else Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
        return if (sq.width > 512) Bitmap.createScaledBitmap(sq, 512, 512, true) else sq
    }
}

/**
 * Background playback and the media browser tree. Besides the notification and lock screen, this is what "Ok Google, pause / next"
 * and Android Auto talk to. The browse tree: Recent, Liked, Playlists (each opens its songs), plus voice and keyboard search.
 */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val api get() = SoundlyApp.instance.api

    private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build()).build()

    private fun songItem(s: Song) = MediaItem.Builder().setMediaId(s.id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(s.title).setArtist(s.artist).setAlbumTitle(s.album.ifBlank { null }).setIsBrowsable(false).setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .apply { if (s.hasThumb) setArtworkUri(Uri.parse(api.thumbUrl(s.id))) }
                .setExtras(Bundle().apply { putInt("duration", s.durationSec); putInt("hue", s.hue) }).build(),
        ).build()

    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val f = SettableFuture.create<T>()
        scope.launch { runCatching { block() }.onSuccess { f.set(it) }.onFailure { f.setException(it) } }
        return f
    }

    private fun signedIn() = SoundlyApp.instance.session.tokenValue != null

    private val callback = object : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: MediaLibraryService.LibraryParams?) =
            Futures.immediateFuture(LibraryResult.ofItem(folder("root", "Soundly"), params))

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> = future {
            val s = SoundlyApp.instance.player.ui.value.queue.firstOrNull { it.id == mediaId }
                ?: SoundlyApp.instance.offline.songs.value.firstOrNull { it.id == mediaId }
            if (s != null) LibraryResult.ofItem(songItem(s), null) else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: MediaLibraryService.LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
            val downloads = SoundlyApp.instance.offline.songs.value.map(::songItem)
            if (parentId == "downloads") {
                return@future LibraryResult.ofItemList(ImmutableList.copyOf(downloads.drop(page * pageSize).take(pageSize.coerceAtLeast(1))), params)
            }
            if (!signedIn()) {
                val rootOffline = if (parentId == "root" && downloads.isNotEmpty()) listOf(folder("downloads", "Downloads")) else emptyList()
                return@future LibraryResult.ofItemList(ImmutableList.copyOf(rootOffline), params)
            }
            val items: List<MediaItem> = when {
                parentId == "root" -> listOf(folder("recent", "Recently played"), folder("liked", "Liked songs"), folder("playlists", "Playlists"), folder("downloads", "Downloads"))
                parentId == "recent" -> api.recent().map(::songItem)
                parentId == "liked" -> api.likes().map(::songItem)
                parentId == "playlists" -> api.playlists().map { folder("pl:${it.id}", it.title) }
                parentId.startsWith("pl:") -> api.playlist(parentId.removePrefix("pl:")).second.map(::songItem)
                else -> emptyList()
            }
            LibraryResult.ofItemList(ImmutableList.copyOf(items.drop(page * pageSize).take(pageSize.coerceAtLeast(1))), params)
        }

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: MediaLibraryService.LibraryParams?): ListenableFuture<LibraryResult<Void>> = future {
            val found = if (signedIn()) api.search(query) else emptyList()
            searchResults[query] = found
            session.notifySearchResultChanged(browser, query, found.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: MediaLibraryService.LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
            val found = searchResults[query] ?: api.search(query)
            LibraryResult.ofItemList(ImmutableList.copyOf(found.drop(page * pageSize).take(pageSize.coerceAtLeast(1)).map(::songItem)), params)
        }

        /** Google Assistant / Android Auto "Play <query> on Soundly" (and empty query -> recent/mix). */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = future {
            val query = mediaItems.firstOrNull()?.requestMetadata?.searchQuery?.trim()
            if (query != null || mediaItems.isEmpty()) {
                val chosen: List<Song> = if (query.isNullOrEmpty()) {
                    if (signedIn()) runCatching { api.recent() }.getOrDefault(emptyList()) else SoundlyApp.instance.offline.songs.value
                } else {
                    val lib = if (signedIn()) runCatching { api.search(query) }.getOrDefault(emptyList()) else emptyList()
                    if (lib.isNotEmpty()) listOf(lib.first())
                    else runCatching { api.ytSearch(query) }.getOrDefault(emptyList()).firstOrNull()?.let { listOf(YtEngine.song(it)) }.orEmpty()
                }
                if (chosen.isNotEmpty()) {
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        SoundlyApp.instance.player.play(chosen, 0, if (query.isNullOrEmpty()) "Recent" else "Assistant")
                    }
                    return@future MediaSession.MediaItemsWithStartPosition(chosen.map(::songItem), 0, 0L)
                }
            }
            MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex.coerceAtLeast(0), startPositionMs)
        }

        /** Browser, voice and Auto send ids only; the stream address and the "play this song" text search are filled in here. */
        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> = future {
            mediaItems.map { item ->
                val q = item.requestMetadata.searchQuery?.trim()
                if (!q.isNullOrEmpty()) {
                    val found = (if (signedIn()) runCatching { api.search(q) }.getOrDefault(emptyList()).firstOrNull() else null)
                        ?: runCatching { api.ytSearch(q) }.getOrDefault(emptyList()).firstOrNull()?.let { YtEngine.song(it) }
                    found?.let(::songItem) ?: item
                } else item
            }.toMutableList()
        }
    }

    private val searchResults = java.util.concurrent.ConcurrentHashMap<String, List<Song>>()

    override fun onCreate() {
        super.onCreate()
        session = MediaLibrarySession.Builder(this, SoundlyApp.instance.player.sessionPlayer, callback).setBitmapLoader(AuthBitmapLoader()).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = SoundlyApp.instance.player.exo
        if (!p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        session?.release()
        session = null
        super.onDestroy()
    }
}
