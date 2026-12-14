package com.zemx.soundly.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** Everything beyond the basics: the pages the web app has (artists, categories, history, wrapped, karaoke, admin ...). */

data class Category(val label: String, val count: Int, val hue: Int)

data class WrappedSong(val song: Song, val plays: Int, val minutes: Int)
data class WrappedData(
    val empty: Boolean, val range: String, val plays: Int, val minutes: Int, val uniqueSongs: Int, val activeDays: Int,
    val topSongs: List<WrappedSong>, val topArtists: List<Triple<String, Int, Int>>, val byHour: List<Int>, val byWeekday: List<Int>,
    val peakHour: Int, val bestDay: String?, val bestDayMinutes: Int, val streakLongest: Int, val streakCurrent: Int,
    val personaTitle: String, val personaBlurb: String,
)

data class PlaylistPreview(val listId: String, val title: String, val channel: String, val total: Int, val items: List<YtResult>)

data class Health(val ok: Boolean, val service: String, val build: String, val ms: Long)

private fun JsonElement?.d(): Double? = (this as? JsonPrimitive)?.doubleOrNull

suspend fun Api.categoriesFull(): List<Category> = call("GET", "/api/categories").obj()?.get("categories").arr().orEmpty().mapNotNull { e ->
    val o = e.obj() ?: return@mapNotNull null
    val label = o.str("label") ?: return@mapNotNull null
    Category(label, o.int("count") ?: 0, o.int("hue") ?: (hueOf(label)))
}

suspend fun Api.songDetail(id: String): Song? = call("GET", "/api/songs/$id").obj()?.let(::song)

suspend fun Api.renamePlaylist(id: String, title: String) { call("PATCH", "/api/playlists/$id", buildJsonObject { put("title", title) }) }
suspend fun Api.setPlaylistPublic(id: String, pub: Boolean) { call("PATCH", "/api/playlists/$id", buildJsonObject { put("isPublic", pub) }) }
suspend fun Api.reorderPlaylist(id: String, songIds: List<String>) {
    call("PUT", "/api/playlists/$id/order", buildJsonObject { put("songIds", buildJsonArray { songIds.forEach { add(JsonPrimitive(it)) } }) })
}

private fun Api.yt(e: JsonElement): List<YtResult> = e.obj()?.let { o -> (o["results"] ?: o["items"] ?: o["songs"]).arr().orEmpty() }.orEmpty().mapNotNull { x ->
    val o = x.obj() ?: return@mapNotNull null
    YtResult(o.str("youtubeId") ?: return@mapNotNull null, o.str("title") ?: "", o.str("channel") ?: "", o.int("durationSec") ?: 0, o.str("thumbnail") ?: "", o.str("songId"), o.str("requestStatus"))
}

suspend fun Api.artistYoutubeSongs(browseId: String): List<YtResult> = yt(call("GET", "/api/artists/$browseId/songs"))
suspend fun Api.ytVideo(id: String): List<YtResult> = yt(call("GET", "/api/youtube/video?id=${enc(id)}"))

suspend fun Api.ytPlaylist(listId: String): PlaylistPreview {
    val o = call("GET", "/api/youtube/playlist?list=${enc(listId)}").obj()!!
    return PlaylistPreview(listId, o.str("title") ?: "Playlist", o.str("channel") ?: "", o.int("total") ?: 0, yt(o))
}

suspend fun Api.importPlaylist(listId: String, ids: List<String>, title: String): String =
    call("POST", "/api/youtube/import", buildJsonObject {
        put("listId", listId); put("title", title); put("ids", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } })
    }).obj()?.str("playlistId") ?: ""

suspend fun Api.requestArtist(browseId: String, name: String, imageUrl: String?): String = call("POST", "/api/artists/request", buildJsonObject {
    put("browseId", browseId); put("name", name); if (imageUrl != null) put("imageUrl", imageUrl)
}).obj()?.str("status") ?: "queued"

suspend fun Api.karaokeStatus(songId: String): String = call("GET", "/api/karaoke/$songId").obj()?.str("status") ?: "none"
suspend fun Api.karaokeRequest(songId: String): String = call("POST", "/api/karaoke/$songId").obj()?.str("status") ?: "pending"

suspend fun Api.health(): Health {
    val t = System.currentTimeMillis()
    val o = call("GET", "/api/health").obj()
    return Health(o?.bool("ok") ?: false, o?.str("service") ?: "", o?.str("build") ?: "", System.currentTimeMillis() - t)
}

suspend fun Api.historyPage(limit: Int, offset: Int): List<HistoryItem> =
    call("GET", "/api/plays/history?limit=$limit&offset=$offset").obj()?.get("plays").arr().orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val id = o.str("songId") ?: o.str("id") ?: return@mapNotNull null
        val title = o.str("title") ?: ""
        HistoryItem(Song(id, title, o.str("artist") ?: "", o.str("album") ?: "", o.int("duration") ?: 0, hasThumb = o.bool("hasThumb"), hue = hueOf(id + title)), o.str("at") ?: o.str("playedAt") ?: "")
    }

suspend fun Api.wrapped(range: String, tzMinutes: Int): WrappedData {
    val o = call("GET", "/api/wrapped?range=$range&tz=$tzMinutes").obj()!!
    if (o.bool("empty")) return WrappedData(true, range, 0, 0, 0, 0, emptyList(), emptyList(), emptyList(), emptyList(), 0, null, 0, 0, 0, "", "")
    val t = o["totals"].obj()
    val streak = o["streak"].obj()
    val persona = o["persona"].obj()
    val best = o["bestDay"].obj()
    return WrappedData(
        false, range, t?.int("plays") ?: 0, t?.int("minutes") ?: 0, t?.int("uniqueSongs") ?: 0, t?.int("activeDays") ?: 0,
        o["topSongs"].arr().orEmpty().mapNotNull { e ->
            val s = e.obj() ?: return@mapNotNull null
            val id = s.str("id") ?: return@mapNotNull null
            WrappedSong(Song(id, s.str("title") ?: "", s.str("artist") ?: "", hasThumb = s.bool("hasThumb"), hue = hueOf(id)), s.int("plays") ?: 0, s.int("minutes") ?: 0)
        },
        o["topArtists"].arr().orEmpty().mapNotNull { e -> e.obj()?.let { a -> Triple(a.str("name") ?: return@let null, a.int("plays") ?: 0, a.int("minutes") ?: 0) } },
        o["byHour"].arr().orEmpty().map { (it as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0 },
        o["byWeekday"].arr().orEmpty().map { (it as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0 },
        o.int("peakHour") ?: 0, best?.str("day"), best?.int("minutes") ?: 0, streak?.int("longest") ?: 0, streak?.int("current") ?: 0,
        persona?.str("title") ?: "", persona?.str("blurb") ?: "",
    )
}

// ---------- admin (generic JSON: the panel renders what the server sends) ----------
suspend fun Api.admin(method: String, path: String, body: JsonObject? = null): JsonObject = call(method, "/api/admin$path", body).obj() ?: JsonObject(emptyMap())

fun JsonObject.s(k: String): String = str(k) ?: ""
fun JsonObject.n(k: String): Int = int(k) ?: 0
fun JsonObject.b(k: String): Boolean = bool(k) || ((this[k] as? JsonPrimitive)?.let { it.doubleOrNull == 1.0 } ?: false)
fun JsonObject.l(k: String): List<JsonObject> = this[k].arr().orEmpty().mapNotNull { it.obj() }
fun JsonObject.o(k: String): JsonObject? = this[k].obj()
fun JsonObject.dbl(k: String): Double = this[k].d() ?: 0.0

suspend fun Api.lyricsAdmin(path: String, post: Boolean = false): JsonObject = call(if (post) "POST" else "GET", "/api/lyrics$path").obj() ?: JsonObject(emptyMap())
