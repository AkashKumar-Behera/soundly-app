package com.zemx.soundly.data

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val hasThumb: Boolean = false,
    val youtubeId: String? = null,
    val liked: Boolean = false,
    /** Used for the generated cover (demo data and songs without a cover). */
    val hue: Int = 200,
    val demo: Boolean = false,
    val plays: String = "",
)

data class Playlist(
    val id: String,
    val title: String,
    val songCount: Int,
    val coverSongId: String? = null,
    val hue: Int = 200,
    val isOwner: Boolean = true,
    val owner: String = "",
    val demo: Boolean = false,
)

data class YtResult(
    val youtubeId: String,
    val title: String,
    val channel: String,
    val durationSec: Int,
    val thumbnail: String,
    val songId: String?,
    val requestStatus: String?,
)

data class RequestJob(
    val id: String,
    val title: String,
    val channel: String,
    val status: String,
    val progress: Int?,
    val etaSec: Int?,
    val ahead: Int?,
    val songId: String?,
    val youtubeId: String?,
    val createdAt: String,
)

data class LyricLine(val timeSec: Float?, val text: String)

data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val found: Boolean)

data class UserInfo(val id: String, val name: String, val email: String, val role: String, val avatarUrl: String?, val guest: Boolean)

data class JamMember(val id: String, val name: String)

data class JamState(
    val code: String,
    val members: List<JamMember>,
    val queue: List<Song>,
    val index: Int,
    val playing: Boolean,
    val connected: Boolean,
)

data class HistoryItem(val song: Song, val whenText: String)

data class ArtistInfo(val name: String, val imageUrl: String?, val songCount: Int)

fun formatTime(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
