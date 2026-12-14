package com.zemx.soundly.util

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

data class SpotifyTrack(val title: String, val artists: List<String>, val durationSec: Int)

/** Reading a public Spotify playlist without any developer account, and matching its tracks against Soundly's library. Pure Kotlin so it is unit-tested. */
object SpotifyImport {
    /** Playlist id from open.spotify.com/playlist/ID?si=..., /embed/playlist/ID, or spotify:playlist:ID. */
    fun playlistId(link: String): String? =
        Regex("""(?:playlist[/:])([A-Za-z0-9]{16,32})""").find(link.trim())?.groupValues?.get(1)

    /** The embed page carries its data in <script id="__NEXT_DATA__">; the track list sits at props.pageProps.state.data.entity. */
    fun parseEmbed(html: String): Pair<String, List<SpotifyTrack>>? {
        val raw = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1) ?: return null
        val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() ?: return null
        val entity = find(root, "entity") as? JsonObject ?: return null
        val list = entity["trackList"] as? JsonArray ?: return null
        val title = (entity["name"] ?: entity["title"])?.let { (it as? JsonPrimitive)?.contentOrNull } ?: "Spotify playlist"
        val tracks = list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val t = (o["title"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val artists = ((o["subtitle"] as? JsonPrimitive)?.contentOrNull ?: "").split(",", " ").map { it.trim() }.filter { it.isNotEmpty() }
            val ms = (o["duration"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            SpotifyTrack(t, artists, (ms / 1000).toInt())
        }
        return title to tracks
    }

    private fun find(e: JsonElement, key: String): JsonElement? = when (e) {
        is JsonObject -> e[key]?.takeIf { it is JsonObject && (it["trackList"] != null) } ?: e.values.firstNotNullOfOrNull { find(it, key) }
        is JsonArray -> e.firstNotNullOfOrNull { find(it, key) }
        else -> null
    }

    private val noise = Regex(
        """\(?\b(feat\.?|ft\.?|featuring|with)\b[^)\-]*\)?|[(\[][^)\]]*(remaster(ed)?|version|edit|mix|live|deluxe|mono|stereo|bonus|radio|explicit|from\b)[^)\]]*[)\]]|\s-\s.*(remaster(ed)?|version|edit|mix|live|mono|stereo|radio).*$""",
        RegexOption.IGNORE_CASE,
    )

    /** Lowercase, drop "feat.", "Remastered", brackets and punctuation so "Song (feat. X) - 2011 Remaster" equals "Song". */
    fun normalize(s: String): String = noise.replace(s, " ").lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun tokens(s: String) = normalize(s).split(' ').filter { it.isNotEmpty() }.toSet()

    /** 0..1. Title carries most of the weight, artist breaks ties, duration (when both known) rejects covers and live cuts. */
    fun score(t: SpotifyTrack, title: String, artist: String, durationSec: Int): Double {
        val a = tokens(t.title); val b = tokens(title)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val titleSim = a.intersect(b).size.toDouble() / a.union(b).size
        val want = t.artists.flatMap { tokens(it) }.toSet(); val have = tokens(artist)
        val artistSim = if (want.isEmpty() || have.isEmpty()) 0.5 else want.intersect(have).size.toDouble() / minOf(want.size, have.size)
        val durOk = if (t.durationSec > 0 && durationSec > 0) (if (kotlin.math.abs(t.durationSec - durationSec) <= 8) 1.0 else if (kotlin.math.abs(t.durationSec - durationSec) <= 25) 0.5 else 0.0) else 0.6
        return titleSim * 0.6 + artistSim * 0.25 + durOk * 0.15
    }

    const val MATCH_THRESHOLD = 0.62

    /** Words that make a different recording. A candidate with one of these that the Spotify title lacks is never the original. */
    private val variants = setOf("live", "remix", "cover", "sped", "slowed", "reverb", "nightcore", "karaoke", "instrumental", "acoustic", "mashup", "bootleg", "8d", "flip")

    /** Seconds the durations may differ before a match is only "uncertain", and before it is rejected. */
    const val SURE_SECONDS = 3
    const val MAX_SECONDS = 8

    class Pick<T>(val item: T, val uncertain: Boolean)

    /** The best candidate by title, artist and duration. Duration within 3 s is sure, up to 8 s is uncertain (the user confirms), beyond that rejected; live/cover/remix/sped-up versions are skipped. */
    fun <T> pick(t: SpotifyTrack, candidates: List<T>, title: (T) -> String, artist: (T) -> String, dur: (T) -> Int): Pick<T>? {
        fun raw(x: String) = x.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
        val want = raw(t.title)
        return candidates.mapNotNull { c ->
            val ct = raw(title(c))
            if (ct.any { it in variants && it !in want }) return@mapNotNull null
            val d = if (t.durationSec > 0 && dur(c) > 0) kotlin.math.abs(t.durationSec - dur(c)) else null
            if (d != null && d > MAX_SECONDS) return@mapNotNull null
            val s = score(t, title(c), artist(c), dur(c))
            if (s < MATCH_THRESHOLD) null else Triple(c, s, d == null || d > SURE_SECONDS)
        }.maxByOrNull { it.second }?.let { Pick(it.first, it.third) }
    }

    fun <T> best(t: SpotifyTrack, candidates: List<T>, title: (T) -> String, artist: (T) -> String, dur: (T) -> Int): T? = pick(t, candidates, title, artist, dur)?.item

    /** What to type in the library search: title without noise plus the first artist. */
    fun query(t: SpotifyTrack) = (normalize(t.title) + " " + (t.artists.firstOrNull()?.let { normalize(it) } ?: "")).trim()
}
