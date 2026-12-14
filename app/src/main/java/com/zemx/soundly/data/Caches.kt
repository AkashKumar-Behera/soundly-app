package com.zemx.soundly.data

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import okhttp3.MediaType.Companion.toMediaTypeOrNull

/** The limits offered in Settings, in MB. Images 500 MB to 4 GB, songs 500 MB to 8 GB. */
object CacheLimits {
    val image = listOf(500, 1024, 2048, 4096)
    val song = listOf(500, 1024, 2048, 4096, 8192)
    const val IMAGE_DEFAULT = 500
    const val SONG_DEFAULT = 1024
    fun clampImage(mb: Int) = mb.coerceIn(500, 4096)
    fun clampSong(mb: Int) = mb.coerceIn(500, 8192)
}

/**
 * Songs you listen to (90% or more) stay on the phone so they play offline later. Separate from manual downloads, which are never
 * evicted: this is a Media3 SimpleCache with least-recently-used eviction at the limit chosen in Settings. The limit applies when the
 * app next starts (the evictor is fixed when the cache opens); Clear works at once.
 */
@UnstableApi
class SongCache(private val context: Context, private val session: Session) {
    private val dir = File(context.filesDir, "songcache").also { it.mkdirs() }
    val cache: SimpleCache = SimpleCache(dir, LeastRecentlyUsedCacheEvictor(CacheLimits.clampSong(session.songCacheMb).toLong() * 1024 * 1024), StandaloneDatabaseProvider(context))

    private val prefs = context.getSharedPreferences("songcache_index", Context.MODE_PRIVATE)
    private val _songs = MutableStateFlow<List<Song>>(load())
    /** Songs known to be fully cached, newest first. */
    val songs: StateFlow<List<Song>> = _songs
    private val _bytes = MutableStateFlow(cache.cacheSpace)
    val usedBytes: StateFlow<Long> = _bytes

    private fun load(): List<Song> = runCatching {
        Json.parseToJsonElement(prefs.getString("songs", "[]") ?: "[]").jsonArray.map { e ->
            val o = e.jsonObject
            Song(o["id"]!!.jsonPrimitive.content, o["t"]!!.jsonPrimitive.content, o["a"]!!.jsonPrimitive.content, o["al"]!!.jsonPrimitive.content, o["d"]!!.jsonPrimitive.int, hasThumb = o["th"]!!.jsonPrimitive.content == "true", hue = o["h"]!!.jsonPrimitive.int)
        }
    }.getOrDefault(emptyList()).filter { isCached(it.id) }

    private fun persist(list: List<Song>) {
        prefs.edit().putString("songs", buildJsonArray {
            list.forEach { add(buildJsonObject { put("id", it.id); put("t", it.title); put("a", it.artist); put("al", it.album); put("d", it.durationSec); put("th", it.hasThumb); put("h", it.hue) }) }
        }.toString()).apply()
    }

    fun refreshSize() { _bytes.value = cache.cacheSpace }

    fun isCached(id: String): Boolean = cache.getCachedSpans(id).isNotEmpty() && runCatching { cache.getContentMetadata(id).let { m -> val len = androidx.media3.datasource.cache.ContentMetadata.getContentLength(m); len > 0 && cache.isCached(id, 0, len) } }.getOrDefault(false)

    /** A song was played to 90% or more: make sure the rest is stored, then list it. */
    suspend fun keep(song: Song, upstream: okhttp3.OkHttpClient, url: String) = withContext(Dispatchers.IO) {
        if (_songs.value.any { it.id == song.id }) return@withContext
        runCatching {
            val factory = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(OkHttpDataSource.Factory(upstream))
            CacheWriter(factory.createDataSource(), DataSpec.Builder().setUri(url).setKey(song.id).build(), null, null).cache()
        }
        if (isCached(song.id)) {
            val list = (listOf(song) + _songs.value.filter { it.id != song.id }).take(1000)
            _songs.value = list; persist(list)
        }
        refreshSize()
        if (isCached(song.id) && !song.id.startsWith("demo") && com.zemx.soundly.player.YtEngine.isYt(song.id) && com.zemx.soundly.player.YtEngine.UPLOAD_ENABLED) uploadToLibrary(song, upstream)
    }

    /** Sends a fully listened YouTube song to the backend (see deploy/README-upload.md; off until the route exists). Reads the bytes back out of the cache. */
    private fun uploadToLibrary(song: Song, client: okhttp3.OkHttpClient) = runCatching {
        val base = com.zemx.soundly.BuildConfig.API_BASE
        val ds = CacheDataSource.Factory().setCache(cache).setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE).createDataSource()
        val tmp = File(context.cacheDir, "upload-${song.id.hashCode()}.m4a")
        ds.open(DataSpec.Builder().setUri("yt://${song.youtubeId}").setKey(song.id).build())
        tmp.outputStream().use { out -> val b = ByteArray(64 * 1024); while (true) { val n = ds.read(b, 0, b.size); if (n < 0) break; out.write(b, 0, n) } }
        ds.close()
        val url = "$base/api/songs/from-device?youtubeId=${song.youtubeId}&title=${java.net.URLEncoder.encode(song.title, "UTF-8")}&channel=${java.net.URLEncoder.encode(song.artist, "UTF-8")}&durationSec=${song.durationSec}"
        client.newCall(okhttp3.Request.Builder().url(url).post(okhttp3.RequestBody.create("audio/mp4".toMediaTypeOrNull(), tmp)).build()).execute().close()
        tmp.delete()
    }

    /** Drop songs that the LRU evictor removed. */
    fun prune() { val keep = _songs.value.filter { isCached(it.id) }; if (keep.size != _songs.value.size) { _songs.value = keep; persist(keep) }; refreshSize() }

    fun clear() {
        cache.keys.toList().forEach { runCatching { cache.removeResource(it) } }
        _songs.value = emptyList(); persist(emptyList()); refreshSize()
    }

    fun dataSourceFactory(upstream: okhttp3.OkHttpClient): CacheDataSource.Factory =
        CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(OkHttpDataSource.Factory(upstream))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}
