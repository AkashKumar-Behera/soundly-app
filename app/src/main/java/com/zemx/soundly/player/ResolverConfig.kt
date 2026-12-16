package com.zemx.soundly.player

import java.util.concurrent.ConcurrentHashMap

/**
 * Remote YouTube resolver config, 5-hour on-device URL cache, and instant-intro URL helper.
 */
object ResolverConfig {
    data class ClientSpec(val name: String, val version: String, val enabled: Boolean = true)
    private data class CachedUrl(val url: String, val expiresAtMs: Long)

    private const val CACHE_TTL_MS = 5L * 3600L * 1000L
    private val urlCache = ConcurrentHashMap<String, CachedUrl>()

    @Volatile
    var clients: List<ClientSpec> = listOf(
        ClientSpec("ANDROID_VR", "1.60.19", true),
        ClientSpec("IOS", "20.10.4", true),
        ClientSpec("WEB_EMBEDDED_PLAYER", "1.20250101.01.00", true),
    )

    @Volatile
    var instantStartEnabled: Boolean = true

    fun cachedStreamUrl(videoId: String): String? {
        val entry = urlCache[videoId] ?: return null
        if (System.currentTimeMillis() > entry.expiresAtMs) {
            urlCache.remove(videoId)
            return null
        }
        return entry.url
    }

    fun cacheStreamUrl(videoId: String, url: String) {
        urlCache[videoId] = CachedUrl(url, System.currentTimeMillis() + CACHE_TTL_MS)
    }

    fun introUrl(baseUrl: String, videoId: String): String? =
        if (instantStartEnabled) "$baseUrl/api/intros/$videoId" else null
}
