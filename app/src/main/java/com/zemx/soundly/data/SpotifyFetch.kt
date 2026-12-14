package com.zemx.soundly.data

import com.zemx.soundly.BuildConfig
import com.zemx.soundly.util.SpotifyImport
import com.zemx.soundly.util.SpotifyTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

class SpotifyPlaylist(val name: String, val tracks: List<SpotifyTrack>, val note: String)

/** Reads a public Spotify playlist. Embed page first (no account); the Web API only if keys exist in the git-ignored local.properties. Keys are never logged. */
object SpotifyFetch {
    private val http = OkHttpClient()
    val hasKeys get() = BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank() && BuildConfig.SPOTIFY_CLIENT_SECRET.isNotBlank()

    suspend fun load(id: String): SpotifyPlaylist = withContext(Dispatchers.IO) {
        if (hasKeys) runCatching { return@withContext viaApi(id) }
        viaEmbed(id)
    }

    private fun viaEmbed(id: String): SpotifyPlaylist {
        val req = Request.Builder().url("https://open.spotify.com/embed/playlist/$id").header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36").build()
        val html = http.newCall(req).execute().use { r -> if (!r.isSuccessful) error("Spotify returned ${r.code}. Is the playlist public?"); r.body!!.string() }
        val (name, tracks) = SpotifyImport.parseEmbed(html) ?: error("Could not read that playlist. Make sure it is public.")
        if (tracks.isEmpty()) error("That playlist looks empty.")
        val note = "Read ${tracks.size} tracks." + if (tracks.size >= 100) " Spotify's public page shows at most 100 tracks, so a longer playlist is cut off." else ""
        return SpotifyPlaylist(name, tracks, note)
    }

    private fun viaApi(id: String): SpotifyPlaylist {
        val tokenReq = Request.Builder().url("https://accounts.spotify.com/api/token")
            .header("Authorization", okhttp3.Credentials.basic(BuildConfig.SPOTIFY_CLIENT_ID, BuildConfig.SPOTIFY_CLIENT_SECRET))
            .post(FormBody.Builder().add("grant_type", "client_credentials").build()).build()
        val token = http.newCall(tokenReq).execute().use { r -> if (!r.isSuccessful) error("token"); Json.parseToJsonElement(r.body!!.string()).jsonObject["access_token"]!!.jsonPrimitive.content }
        fun get(url: String) = http.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").build()).execute().use { r -> if (!r.isSuccessful) error("api ${r.code}"); Json.parseToJsonElement(r.body!!.string()).jsonObject }
        val head = get("https://api.spotify.com/v1/playlists/$id?fields=name")
        val tracks = mutableListOf<SpotifyTrack>()
        var next: String? = "https://api.spotify.com/v1/playlists/$id/tracks?limit=100&fields=next,items(track(name,duration_ms,artists(name)))"
        while (next != null && tracks.size < 1000) {
            val page = get(next)
            page["items"]?.jsonArray?.forEach { it ->
                val t = it.jsonObject["track"] as? kotlinx.serialization.json.JsonObject ?: return@forEach
                tracks += SpotifyTrack(t["name"]!!.jsonPrimitive.content, t["artists"]?.jsonArray?.map { a -> a.jsonObject["name"]!!.jsonPrimitive.content } ?: emptyList(), (t["duration_ms"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0).toInt() / 1000)
            }
            next = (page["next"] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content
        }
        return SpotifyPlaylist(head["name"]?.jsonPrimitive?.content ?: "Spotify playlist", tracks, "Read ${tracks.size} tracks.")
    }
}
