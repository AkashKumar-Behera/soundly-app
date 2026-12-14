package com.zemx.soundly.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request
import java.io.File

/**
 * Real offline songs. A song is streamed from /api/stream/{id} with the session token into app storage (plus its cover), a small
 * index file remembers what each file is, and the player prefers the file over the network. Nothing here is a number we made up:
 * sizes are read from the files on disk.
 */
class OfflineStore(context: Context, private val api: Api, private val session: Session) {
    private val ctx = context.applicationContext
    private val dir = File(context.filesDir, "offline").also { it.mkdirs() }
    private val index = File(dir, "index.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    /** Saved songs, newest first. */
    val songs: StateFlow<List<Song>> = _songs

    private val _busy = MutableStateFlow<Map<String, Float>>(emptyMap())
    /** Songs being saved right now, 0..1. */
    val busy: StateFlow<Map<String, Float>> = _busy

    private val _bytes = MutableStateFlow(0L)
    val usedBytes: StateFlow<Long> = _bytes

    init { load() }

    fun file(id: String) = File(dir, "$id.audio")
    fun coverFile(id: String): File? = File(dir, "$id.cover").takeIf { it.exists() }

    /** The saved file for this song, or null when it is not saved (or the file went missing). */
    fun localFile(id: String): File? = file(id).takeIf { it.exists() && it.length() > 0 }
    fun isSaved(id: String) = _songs.value.any { it.id == id }

    private fun load() {
        val saved = runCatching {
            json.parseToJsonElement(index.readText()).arr().orEmpty().mapNotNull { e ->
                val o = e.obj() ?: return@mapNotNull null
                val id = o.str("id") ?: return@mapNotNull null
                if (localFile(id) == null) return@mapNotNull null
                Song(id, o.str("title") ?: "", o.str("artist") ?: "", o.str("album") ?: "", o.int("duration") ?: 0, hasThumb = o.bool("hasThumb"), hue = o.int("hue") ?: 200, aac = o.bool("aac"))
            }
        }.getOrDefault(emptyList())
        _songs.value = saved
        recount()
    }

    private fun persist() {
        val arr = JsonArray(_songs.value.map { s ->
            buildJsonObject {
                put("id", s.id); put("title", s.title); put("artist", s.artist); put("album", s.album); put("duration", s.durationSec)
                put("hasThumb", s.hasThumb); put("hue", s.hue); put("aac", s.aac)
            }
        })
        runCatching { index.writeText(arr.toString()) }
    }

    private fun recount() { _bytes.value = dir.listFiles().orEmpty().sumOf { if (it.name == "index.json") 0L else it.length() } }

    fun sizeOf(id: String): Long = localFile(id)?.length() ?: 0L

    /** True on mobile data or any metered link (the "Download over Wi-Fi only" switch). */
    fun onMetered(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** Returns null on success or a short reason to show the user. */
    suspend fun save(song: Song): String? = withContext(Dispatchers.IO) {
        if (song.demo || session.tokenValue == null) return@withContext "Sign in to save songs offline"
        if (isSaved(song.id)) return@withContext null
        if (_busy.value.containsKey(song.id)) return@withContext null
        if (session.wifiOnly && onMetered()) return@withContext "Waiting for Wi-Fi: downloads are set to Wi-Fi only"
        _busy.update { it + (song.id to 0f) }
        val tmp = File(dir, "${song.id}.part")
        try {
            api.client.newCall(Request.Builder().url(api.streamUrl(song.id)).build()).execute().use { res ->
                if (!res.isSuccessful) return@withContext if (res.code == 403) "Your account cannot save songs offline" else "Could not download (${res.code})"
                val body = res.body ?: return@withContext "Could not download"
                val total = body.contentLength()
                var got = 0L
                body.byteStream().use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            got += n
                            if (total > 0) _busy.update { it + (song.id to (got.toFloat() / total).coerceIn(0f, 1f)) }
                        }
                    }
                }
            }
            if (!tmp.renameTo(file(song.id))) throw java.io.IOException("rename")
            if (song.hasThumb) runCatching {
                api.client.newCall(Request.Builder().url(api.thumbUrl(song.id)).build()).execute().use { r -> if (r.isSuccessful) File(dir, "${song.id}.cover").writeBytes(r.body!!.bytes()) }
            }
            _songs.update { listOf(song) + it.filter { s -> s.id != song.id } }
            persist(); recount()
            null
        } catch (e: Exception) {
            tmp.delete()
            "Download failed. Check your connection"
        } finally {
            _busy.update { it - song.id }
        }
    }

    fun saveAll(songs: List<Song>, onDone: (Int) -> Unit = {}) {
        scope.launch {
            var ok = 0
            for (s in songs) if (save(s) == null) ok++
            onDone(ok)
        }
    }

    fun remove(id: String) {
        file(id).delete(); File(dir, "$id.cover").delete()
        _songs.update { l -> l.filter { it.id != id } }
        persist(); recount()
    }

    fun clear() {
        dir.listFiles().orEmpty().forEach { it.delete() }
        _songs.value = emptyList()
        recount()
    }
}
