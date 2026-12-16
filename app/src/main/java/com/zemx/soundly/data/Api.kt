package com.zemx.soundly.data

import com.zemx.soundly.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : Exception(message)

internal val json = Json { ignoreUnknownKeys = true; isLenient = true }

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arr(): JsonArray? = this as? JsonArray
internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
internal fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }
/** Accepts true/false and the 0/1 that raw SQL columns come back as (history rows send `hasThumb: 1`). */
internal fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.doubleOrNull?.let { d -> d != 0.0 }) } ?: false

internal fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

/** Talks to the existing Soundly API. Auth is the same Bearer session token the Wear OS app uses. */
class Api(private val session: Session) {
    val base: String = BuildConfig.API_BASE

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .addInterceptor(Interceptor { chain ->
            val token = session.tokenValue
            val req = chain.request()
            // Only ever send the token to our own API host.
            if (token != null && req.url.host == java.net.URI(base).host) {
                chain.proceed(req.newBuilder().header("Authorization", "Bearer $token").build())
            } else chain.proceed(req)
        })
        .build()

    fun thumbUrl(songId: String) = "$base/api/thumb/$songId"
    fun streamUrl(songId: String) = "$base/api/stream/$songId"

    internal suspend fun call(method: String, path: String, body: JsonObject? = null): JsonElement = withContext(Dispatchers.IO) {
        val rb = when {
            body != null -> body.toString().toRequestBody("application/json".toMediaType())
            method == "GET" || method == "HEAD" -> null
            else -> "{}".toRequestBody("application/json".toMediaType())
        }
        val req = Request.Builder().url(base + path).method(method, rb)
            .header("Origin", base) // state-changing calls need an allowed Origin when a cookie is used; harmless with a Bearer token
            .build()
        client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val msg = runCatching { json.parseToJsonElement(text).obj()?.str("error") }.getOrNull() ?: "http_${res.code}"
                throw ApiException(res.code, msg)
            }
            if (text.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(text)
        }
    }

    // ---------- mapping ----------
    fun hueOf(s: String): Int = (s.fold(7) { a, c -> a * 31 + c.code } and 0x7fffffff) % 360

    fun song(o: JsonObject): Song {
        val id = o.str("id") ?: o.str("songId") ?: ""
        val title = o.str("title") ?: ""
        return Song(
            id = id, title = title, artist = o.str("artist") ?: "Unknown Artist", album = o.str("album") ?: "",
            durationSec = o.int("duration") ?: o.int("durationSec") ?: 0,
            hasThumb = o.bool("hasThumb"), youtubeId = o.str("youtubeId"), liked = o.bool("liked"),
            hue = hueOf(id + title), aac = o.bool("aac"),
        )
    }

    private fun songs(e: JsonElement, key: String = "songs") = e.obj()?.get(key).arr().orEmpty().mapNotNull { it.obj()?.let(::song) }

    // ---------- auth ----------
    data class Pairing(val code: String, val secret: String, val expiresIn: Int)

    suspend fun pairStart(deviceName: String): Pairing {
        val r = call("POST", "/api/watch/pair/start", buildJsonObject { put("name", deviceName) }).obj()!!
        return Pairing(r.str("code")!!, r.str("secret")!!, r.int("expiresInSeconds") ?: 600)
    }

    /** Returns the token once the user approved the code in the web app, or null while still pending. */
    suspend fun pairPoll(p: Pairing): String? {
        val r = call("POST", "/api/watch/pair/poll", buildJsonObject { put("code", p.code); put("secret", p.secret) }).obj()!!
        return r.str("token")
    }

    /** The shared read-only preview account: the server answers with a session cookie. */
    suspend fun guestToken(): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$base/api/auth/guest").post("{}".toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw ApiException(res.code, "guest_failed")
            res.headers("Set-Cookie").firstNotNullOfOrNull { c ->
                c.substringBefore(';').takeIf { it.startsWith("soundly_session=") }?.substringAfter('=')
            } ?: throw ApiException(500, "no_session")
        }
    }

    suspend fun logout() { runCatching { call("POST", "/api/auth/logout") } }

    suspend fun me(): UserInfo {
        val o = call("GET", "/api/me").obj()!!
        return UserInfo(
            o.str("id") ?: "", o.str("name") ?: "", o.str("email") ?: "", o.str("role") ?: "member", o.str("avatarUrl"), o.bool("guest"),
            canRequestDirect = o.bool("canRequestDirect"), dailyLimit = o.int("dailyRequestLimit") ?: 0, requestsToday = o.int("requestsToday") ?: 0,
            isPro = o.bool("isPro"), proUntil = o.str("proUntil"),
        )
    }

    // ---------- library ----------
    suspend fun recent(): List<Song> = songs(call("GET", "/api/plays/recent"))
    suspend fun newest(limit: Int = 30): List<Song> = songs(call("GET", "/api/songs?limit=$limit"))
    suspend fun search(q: String): List<Song> = songs(call("GET", "/api/songs?limit=30&q=${enc(q)}"))
    suspend fun likes(): List<Song> = songs(call("GET", "/api/likes"))
    suspend fun like(id: String, on: Boolean) { call(if (on) "PUT" else "DELETE", "/api/likes/$id") }
    suspend fun top(): List<Song> = songs(call("GET", "/api/plays/top?limit=20"))

    suspend fun playlists(): List<Playlist> = call("GET", "/api/playlists").obj()?.get("playlists").arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val title = o.str("title") ?: ""
        Playlist(
            id = o.str("id") ?: "", title = title, songCount = o.int("songCount") ?: 0,
            coverSongId = o.get("covers").arr()?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull },
            covers = o.get("covers").arr().orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            hue = o.int("hue") ?: hueOf(title), isOwner = o.bool("isOwner"), owner = o.str("ownerName") ?: "",
            description = o.str("description") ?: "", isPublic = o.bool("isPublic"),
        )
    }

    suspend fun playlist(id: String): Pair<Playlist, List<Song>> {
        val o = call("GET", "/api/playlists/$id").obj()!!
        val title = o.str("title") ?: ""
        val covers = o.get("covers").arr().orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val pl = Playlist(id, title, o.int("songCount") ?: 0, covers.firstOrNull(), o.int("hue") ?: hueOf(title), o.bool("isOwner"), o.str("ownerName") ?: "",
            covers = covers, description = o.str("description") ?: "", isPublic = o.bool("isPublic"))
        return pl to songs(o)
    }

    suspend fun createPlaylist(title: String): String = call("POST", "/api/playlists", buildJsonObject { put("title", title) }).obj()?.str("id") ?: ""
    suspend fun addToPlaylist(playlistId: String, songId: String) { call("POST", "/api/playlists/$playlistId/songs", buildJsonObject { put("songId", songId) }) }
    suspend fun removeFromPlaylist(playlistId: String, songId: String) { call("DELETE", "/api/playlists/$playlistId/songs/$songId") }
    suspend fun deletePlaylist(id: String) { call("DELETE", "/api/playlists/$id") }

    suspend fun history(limit: Int = 20): List<HistoryItem> = call("GET", "/api/plays/history?limit=$limit").obj()?.get("plays").arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val id = o.str("songId") ?: return@mapNotNull null
        val title = o.str("title") ?: ""
        HistoryItem(Song(id, title, o.str("artist") ?: "", hasThumb = o.bool("hasThumb"), hue = hueOf(id + title)), o.str("at") ?: "")
    }

    suspend fun reportPlay(songId: String, seconds: Int, deviceId: String) {
        call("POST", "/api/plays", buildJsonObject { put("songId", songId); put("seconds", seconds); put("deviceId", deviceId); put("deviceName", "Soundly Android") })
    }

    suspend fun artists(): List<ArtistInfo> = call("GET", "/api/artists").obj()?.get("artists").arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        ArtistInfo(o.str("name") ?: return@mapNotNull null, o.str("imageUrl"), o.int("songCount") ?: 0, o.str("browseId"))
    }

    suspend fun categories(): List<String> = call("GET", "/api/categories").obj()?.get("categories").arr().orEmpty().mapNotNull { it.obj()?.str("label") }
    suspend fun categorySongs(label: String): List<Song> = songs(call("GET", "/api/categories/${enc(label).replace("+", "%20")}/songs"))
    suspend fun radio(songId: String): List<Song> =
        songs(call("GET", "/api/radio/$songId"))

    // ---------- lyrics ----------
    suspend fun lyrics(songId: String): Lyrics {
        val o = call("GET", "/api/lyrics/$songId").obj() ?: return Lyrics(emptyList(), false, false)
        val synced = o["synced"].arr()
        if (synced != null && synced.isNotEmpty()) {
            val lines = synced.mapNotNull { it.obj() }.map { l ->
                val t = (l["time"] as? JsonPrimitive)?.doubleOrNull ?: (l["t"] as? JsonPrimitive)?.doubleOrNull ?: (l["start"] as? JsonPrimitive)?.doubleOrNull
                val words = l["words"].arr().orEmpty().mapNotNull { w ->
                    val wo = w.obj() ?: return@mapNotNull null
                    val wt = (wo["t"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                    val wd = (wo["d"] as? JsonPrimitive)?.doubleOrNull ?: 0.25
                    val wText = wo.str("w") ?: return@mapNotNull null
                    LyricWord(wt.toFloat(), wd.toFloat().coerceAtLeast(0.05f), wText)
                }
                LyricLine(t?.toFloat(), l.str("text") ?: "", words)
            }.filter { it.text.isNotBlank() || it.words.isNotEmpty() }
            if (lines.isNotEmpty()) {
                val enhanced = (o["enhanced"] as? JsonPrimitive)?.booleanOrNull == true || lines.any { it.words.isNotEmpty() }
                return Lyrics(lines, lines.any { it.timeSec != null }, true, enhanced)
            }
        }
        val plain = o.str("plain")
        if (!plain.isNullOrBlank()) return Lyrics(plain.lines().filter { it.isNotBlank() }.map { LyricLine(null, it) }, false, true)
        return Lyrics(emptyList(), false, false)
    }

    // ---------- youtube + requests ----------
    suspend fun suggest(q: String): List<String> = call("GET", "/api/youtube/suggest?q=${enc(q)}").obj()?.get("suggestions").arr().orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    suspend fun ytSearch(q: String): List<YtResult> = call("GET", "/api/youtube/search?q=${enc(q)}").obj()?.get("results").arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        YtResult(o.str("youtubeId") ?: return@mapNotNull null, o.str("title") ?: "", o.str("channel") ?: "", o.int("durationSec") ?: 0, o.str("thumbnail") ?: "", o.str("songId"), o.str("requestStatus"))
    }

    suspend fun requests(): List<RequestJob> = call("GET", "/api/requests").obj()?.get("requests").arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        RequestJob(
            o.str("id") ?: "", o.str("title") ?: "", o.str("channel") ?: "", o.str("status") ?: "",
            o["progress"]?.let { (it as? JsonPrimitive)?.doubleOrNull?.let { d -> if (d <= 1.0) (d * 100).toInt() else d.toInt() } },
            o.int("etaSec"), o.int("ahead"), o.str("songId"), o.str("youtubeId"), o.str("createdAt") ?: "",
            userName = o.str("userName") ?: "", rejectReason = o.str("rejectReason") ?: "", stage = o.str("stage") ?: "",
            speedBps = (o["speedBps"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L,
        )
    }

    suspend fun request(r: YtResult) {
        call("POST", "/api/requests", buildJsonObject {
            put("youtubeId", r.youtubeId); put("title", r.title); put("channel", r.channel); put("durationSec", r.durationSec)
        })
    }

    // ---------- jam ----------
    suspend fun newRoomCode(): String = call("POST", "/api/rooms").obj()?.str("code") ?: ""

    fun roomSocketRequest(code: String): Request =
        Request.Builder().url("${base.replaceFirst("https", "wss")}/api/rooms/$code/ws").header("Origin", base).build()

    fun jamTrack(o: JsonObject): Song = Song(
        id = o.str("id") ?: "", title = o.str("title") ?: "", artist = o.str("artist") ?: "", album = o.str("album") ?: "",
        durationSec = o.int("duration") ?: 0, hasThumb = o.bool("thumb") || o.bool("hasThumb") || !o.str("thumbUrl").isNullOrBlank(), hue = o.int("hue") ?: 200,
    )

    companion object { fun parseJsonStatic(text: String): JsonObject? = runCatching { json.parseToJsonElement(text).obj() }.getOrNull() }

    fun parseJson(text: String): JsonObject? = runCatching { json.parseToJsonElement(text).obj() }.getOrNull()
    fun jsonObj(e: JsonElement?) = e.obj()
    fun jsonArr(e: JsonElement?) = e.arr()
    fun jsonStr(o: JsonObject, k: String) = o.str(k)
    fun jsonInt(o: JsonObject, k: String) = o.int(k)
    fun jsonBool(o: JsonObject, k: String) = o.bool(k)
}
