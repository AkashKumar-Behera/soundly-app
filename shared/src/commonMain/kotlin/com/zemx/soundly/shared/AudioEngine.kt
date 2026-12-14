package com.zemx.soundly.shared

import kotlinx.coroutines.flow.StateFlow

data class PlayerSnapshot(
    val song: SharedSong? = null,
    val playing: Boolean = false,
    val loading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/**
 * Platform-abstracted audio playback engine:
 * - Android: ExoPlayer + MediaLibraryService + Glance widgets
 * - iOS: AVPlayer + MPNowPlayingInfoCenter + MPRemoteCommandCenter
 */
interface AudioEngine {
    val state: StateFlow<PlayerSnapshot>
    fun play(song: SharedSong, streamUrl: String)
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun stop()
}

/**
 * Platform-abstracted YouTube stream resolver:
 * - Android: NewPipeExtractor
 * - iOS: on-device InnerTube / YouTubeKit extractor with Soundly R2 fallback
 */
interface YouTubeResolver {
    suspend fun resolveAudioUrl(videoId: String): String?
}
