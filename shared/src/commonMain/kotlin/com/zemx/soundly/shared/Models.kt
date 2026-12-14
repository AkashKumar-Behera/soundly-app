package com.zemx.soundly.shared

import kotlinx.serialization.Serializable

@Serializable
data class SharedSong(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val hasThumb: Boolean = false,
) {
    val isYouTube: Boolean get() = id.startsWith("yt-")
    val youtubeVideoId: String? get() = if (isYouTube) id.removePrefix("yt-") else null
}

@Serializable
data class SharedPlaylist(
    val id: String,
    val title: String,
    val songCount: Int = 0,
    val description: String = "",
)

@Serializable
data class SharedUser(
    val id: String,
    val name: String,
    val email: String = "",
    val avatarUrl: String? = null,
    val role: String = "member",
    val isPro: Boolean = false,
)

@Serializable
data class SharedSettings(
    val showRequestButton: Boolean = false,
    val autoplay: Boolean = true,
)

/** Pure KMP queue manager shared between Android and iOS. */
class QueueManager(private val maxAutoAdded: Int = 50) {
    private val _items = mutableListOf<SharedSong>()
    val items: List<SharedSong> get() = _items
    var currentIndex: Int = 0
        private set

    val current: SharedSong? get() = _items.getOrNull(currentIndex)

    fun replace(songs: List<SharedSong>, startIndex: Int = 0) {
        _items.clear()
        _items.addAll(songs)
        currentIndex = startIndex.coerceIn(0, (_items.lastIndex).coerceAtLeast(0))
    }

    fun appendUnique(songs: List<SharedSong>, autoAdded: Boolean = true) {
        val existing = _items.map { it.id }.toHashSet()
        for (s in songs) {
            if (autoAdded && _items.size >= maxAutoAdded + 1) break
            if (existing.add(s.id)) _items.add(s)
        }
    }

    fun next(): SharedSong? {
        if (currentIndex + 1 >= _items.size) return null
        currentIndex++
        return current
    }

    fun previous(): SharedSong? {
        if (currentIndex <= 0) return null
        currentIndex--
        return current
    }
}
