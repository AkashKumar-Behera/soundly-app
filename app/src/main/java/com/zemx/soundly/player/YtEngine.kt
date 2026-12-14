package com.zemx.soundly.player

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.zemx.soundly.data.Song
import com.zemx.soundly.data.YtResult
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

/**
 * Plays YouTube on the phone with NewPipeExtractor: no server involved while just listening.
 * A YouTube song is a Song with id "yt:VIDEOID" and the media uri "yt://VIDEOID"; the real audio address is looked up
 * right when ExoPlayer opens it (addresses expire, so they are never stored). Caveats: the extractor can break whenever
 * YouTube changes (update the library and ship through the in-app update), YouTube's terms do not allow downloading,
 * and some videos are age- or region-locked and will fail to play.
 */
@UnstableApi
object YtEngine {
    const val PREFIX = "yt:"
    /** Uploading a finished song to the Soundly backend needs a server route that does not exist yet (see deploy/README-upload.md). */
    const val UPLOAD_ENABLED = false

    private data class CachedUrl(val url: String, val expiresAtMs: Long, val alts: List<String> = emptyList())

    private var ready = false
    private val urls = ConcurrentHashMap<String, CachedUrl>()
    private val relatedCache = ConcurrentHashMap<String, List<Song>>()
    /** Cap concurrent NewPipeExtractor resolves to 2 so rapid skipping never floods YouTube. */
    private val gate = Semaphore(2)
    private val http = OkHttpClient()

    private val downloader = object : Downloader() {
        override fun execute(request: NpRequest): NpResponse {
            val b = Request.Builder().url(request.url())
            request.headers().forEach { (k, vs) -> b.removeHeader(k); vs.forEach { v -> b.addHeader(k, v) } }
            if (request.headers()["User-Agent"] == null) b.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0")
            val body = request.dataToSend()?.let { okhttp3.RequestBody.create(null, it) }
            b.method(request.httpMethod(), body ?: if (request.httpMethod() == "POST") okhttp3.RequestBody.create(null, ByteArray(0)) else null)
            http.newCall(b.build()).execute().use { r ->
                if (r.code == 429) throw ReCaptchaException("rate limited", request.url())
                return NpResponse(r.code, r.message, r.headers.toMultimap(), r.body?.string(), r.request.url.toString())
            }
        }
    }

    @Synchronized private fun init() { if (!ready) { NewPipe.init(downloader, Localization.DEFAULT); ready = true } }

    fun isYt(id: String) = id.startsWith(PREFIX)
    fun videoId(id: String) = id.removePrefix(PREFIX)

    fun song(r: YtResult) = Song(PREFIX + r.youtubeId, r.title, r.channel, durationSec = r.durationSec, hasThumb = true, youtubeId = r.youtubeId, hue = (r.title.hashCode() and 0xffff) % 360)
    fun thumb(id: String) = "https://i.ytimg.com/vi/${videoId(id)}/hqdefault.jpg"

    /** Centre-crops a YouTube thumbnail to a clean 1:1 square, trimming YouTube's baked-in 4:3 letterbox bars first. */
    fun cropSquare(bmp: android.graphics.Bitmap): android.graphics.Bitmap {
        val w = bmp.width; val h = bmp.height
        if (w <= 0 || h <= 0) return bmp
        // 4:3 YouTube thumbnails (hqdefault 480x360, sddefault 640x480) have 12.5% black bars top & bottom.
        val is4x3 = kotlin.math.abs(w * 3 - h * 4) <= 8
        val bar = if (is4x3) (h / 8) else 0
        val usableH = (h - bar * 2).coerceAtLeast(1)
        val side = minOf(w, usableH)
        val x = ((w - side) / 2).coerceAtLeast(0)
        val y = (bar + (usableH - side) / 2).coerceAtLeast(0)
        return android.graphics.Bitmap.createBitmap(bmp, x, y, side.coerceAtMost(w - x), side.coerceAtMost(h - y))
    }

    private fun extractVideoId(url: String): String? =
        Regex("(?:v=|youtu\\.be/|shorts/)([\\w-]{11})").find(url)?.groupValues?.get(1)

    private fun cacheRelated(videoId: String, info: StreamInfo) {
        val songs = info.relatedItems.orEmpty().filterIsInstance<StreamInfoItem>().mapNotNull { item ->
            val vid = extractVideoId(item.url ?: "") ?: return@mapNotNull null
            if (vid == videoId) return@mapNotNull null
            val title = item.name?.trim().orEmpty(); if (title.isBlank()) return@mapNotNull null
            val dur = item.duration.toInt().coerceAtLeast(0)
            if (dur > 900) return@mapNotNull null // skip long mixes/livestreams
            Song(PREFIX + vid, title, item.uploaderName?.trim().orEmpty().ifBlank { "YouTube" }, durationSec = dur, hasThumb = true, youtubeId = vid, hue = (title.hashCode() and 0xffff) % 360)
        }.distinctBy { it.id }
        if (songs.isNotEmpty()) relatedCache[videoId] = songs
    }

    /** Related / Up Next YouTube songs for a video. Uses the cached list from [audioUrl] or fetches [StreamInfo]. */
    fun related(videoId: String): List<Song> {
        relatedCache[videoId]?.let { return it }
        init()
        val info = StreamInfo.getInfo("https://www.youtube.com/watch?v=$videoId")
        cacheRelated(videoId, info)
        return relatedCache[videoId].orEmpty()
    }

    private fun parseExpiryMs(url: String): Long {
        val sec = Regex("[?&]expire=(\\d{9,12})").find(url)?.groupValues?.get(1)?.toLongOrNull()
        val now = System.currentTimeMillis()
        return if (sec != null && sec * 1000L > now + 60_000L) (sec * 1000L - 300_000L) else (now + 4 * 3600_000L)
    }

    /** Drops any cached stream URL for [videoId] so the next resolve fetches a fresh one. */
    fun invalidate(videoId: String) {
        urls.keys.filter { it.startsWith("$videoId:") }.forEach { urls.remove(it) }
    }

    /** Background prefetch of [videoId] (best-effort, ignores errors). */
    fun prefetch(videoId: String) {
        runCatching { audioUrl(videoId) }
    }

    /**
     * Audio stream address matched to quality / data-saver settings.
     * Concurrency-limited (max 2), caches until YouTube's `expire` timestamp, retries with backoff on 403/429
     * and falls back to alternate audio formats/itags on retry.
     */
    fun audioUrl(videoId: String, preferAlt: Boolean = false): String {
        val app = runCatching { com.zemx.soundly.SoundlyApp.instance }.getOrNull()
        val saverOnMobile = app != null && app.session.dataSaver && !app.player.onWifi()
        val quality = if (saverOnMobile) "low" else app?.session?.quality ?: "auto"
        val cacheKey = "$videoId:$quality"
        val now = System.currentTimeMillis()
        urls[cacheKey]?.let { c ->
            if (c.expiresAtMs > now) {
                if (preferAlt && c.alts.isNotEmpty()) return c.alts.first()
                if (!preferAlt) return c.url
            }
        }
        gate.acquire()
        try {
            // Re-check cache after acquiring semaphore in case a concurrent prefetch just finished.
            if (!preferAlt) {
                urls[cacheKey]?.let { c -> if (c.expiresAtMs > System.currentTimeMillis()) return c.url }
            }
            init()
            var lastErr: Throwable? = null
            for (attempt in 0..2) {
                try {
                    val info = StreamInfo.getInfo("https://www.youtube.com/watch?v=$videoId")
                    cacheRelated(videoId, info)
                    val streams = info.audioStreams.filter { it.content.isNotBlank() }
                    val m4a = streams.filter { it.format?.suffix == "m4a" }.sortedBy { it.averageBitrate }
                    val other = streams.filter { it.format?.suffix != "m4a" }.sortedBy { it.averageBitrate }
                    val primaryList = if (preferAlt && other.isNotEmpty()) other else m4a.ifEmpty { other }
                    val pick = when (quality) {
                        "low" -> primaryList.firstOrNull { it.averageBitrate >= 48 } ?: primaryList.firstOrNull()
                        "normal" -> primaryList.minByOrNull { kotlin.math.abs(it.averageBitrate - 128) }
                        else -> primaryList.lastOrNull()
                    } ?: error("No audio stream for this video")
                    val altUrls = (other + m4a).map { it.content }.filter { it != pick.content }.distinct()
                    urls[cacheKey] = CachedUrl(pick.content, parseExpiryMs(pick.content), altUrls)
                    return pick.content
                } catch (e: ReCaptchaException) {
                    lastErr = e
                    Thread.sleep(1500L * (attempt + 1))
                } catch (e: Throwable) {
                    lastErr = e
                    val isRate = e.message?.contains("403") == true || e.message?.contains("429") == true
                    if (attempt < 2) Thread.sleep(if (isRate) 1200L * (attempt + 1) else 350L * (attempt + 1))
                }
            }
            throw lastErr ?: IllegalStateException("No audio stream for $videoId")
        } finally {
            gate.release()
        }
    }

    /** Wraps a data source so "yt://ID" is replaced by the real address when it opens. */
    fun resolving(inner: DataSource.Factory): DataSource.Factory = ResolvingDataSource.Factory(inner) { spec: DataSpec ->
        if (spec.uri.scheme == "yt") spec.buildUpon().setUri(Uri.parse(audioUrl(spec.uri.host ?: spec.uri.schemeSpecificPart.trimStart('/')))).build() else spec
    }
}
