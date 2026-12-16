package com.zemx.soundly.data

@androidx.compose.runtime.Immutable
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
    val aac: Boolean = false,
)

@androidx.compose.runtime.Immutable
data class Playlist(
    val id: String,
    val title: String,
    val songCount: Int,
    val coverSongId: String? = null,
    val hue: Int = 200,
    val isOwner: Boolean = true,
    val owner: String = "",
    val demo: Boolean = false,
    /** Ids of the first songs with a cover (up to 4): the 2x2 mosaic is built from them like the web does. */
    val covers: List<String> = emptyList(),
    val description: String = "",
    val isPublic: Boolean = false,
)

@androidx.compose.runtime.Immutable
data class YtResult(
    val youtubeId: String,
    val title: String,
    val channel: String,
    val durationSec: Int,
    val thumbnail: String,
    val songId: String?,
    val requestStatus: String?,
)

@androidx.compose.runtime.Immutable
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
    val userName: String = "",
    val rejectReason: String = "",
    val stage: String = "",
    val speedBps: Long = 0,
)

data class Snack(val text: String, val action: String? = null, val route: String? = null, val id: Long = System.nanoTime())

data class LyricWord(val timeSec: Float, val durationSec: Float, val text: String)

data class LyricLine(val timeSec: Float?, val text: String, val words: List<LyricWord> = emptyList())

data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val found: Boolean, val enhanced: Boolean = false)

@androidx.compose.runtime.Immutable
data class UserInfo(
    val id: String, val name: String, val email: String, val role: String, val avatarUrl: String?, val guest: Boolean,
    val canRequestDirect: Boolean = false, val dailyLimit: Int = 0, val requestsToday: Int = 0, val isPro: Boolean = false, val proUntil: String? = null,
) { val isAdmin get() = role == "admin" }

data class JamMember(val id: String, val name: String, val avatarUrl: String? = null, val isPro: Boolean = false)

data class JamState(
    val code: String,
    val members: List<JamMember>,
    val queue: List<Song>,
    val index: Int,
    val playing: Boolean,
    val connected: Boolean,
    val hostId: String? = null,
    val locked: Boolean = false,
    val hostOnlySkip: Boolean = false,
    val maxMembers: Int = 5,
)

@androidx.compose.runtime.Immutable
data class HistoryItem(val song: Song, val whenText: String)

@androidx.compose.runtime.Immutable
data class ArtistInfo(val name: String, val imageUrl: String?, val songCount: Int, val browseId: String? = null)

fun formatTime(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

data class SongStats(val plays: Int, val likes: Int, val sizeBytes: Long, val addedAt: String, val addedBy: String)
