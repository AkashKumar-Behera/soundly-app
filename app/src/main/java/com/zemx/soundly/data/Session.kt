package com.zemx.soundly.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The session token lives in app-private preferences only. Never logged. */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("soundly_session", Context.MODE_PRIVATE)
    private val _token = MutableStateFlow(prefs.getString("token", null))
    val token: StateFlow<String?> = _token

    val tokenValue: String? get() = _token.value

    fun save(token: String) {
        prefs.edit().putString("token", token).apply()
        _token.value = token
    }

    fun clear() {
        prefs.edit().remove("token").apply()
        _token.value = null
    }

    var dynamicColor: Boolean
        get() = prefs.getBoolean("dynamic", true)
        set(v) = prefs.edit().putBoolean("dynamic", v).apply()

    var wifiOnly: Boolean
        get() = prefs.getBoolean("wifi_only", true)
        set(v) = prefs.edit().putBoolean("wifi_only", v).apply()

    var offlineMode: Boolean
        get() = prefs.getBoolean("offline", false)
        set(v) = prefs.edit().putBoolean("offline", v).apply()

    var deviceId: String
        get() = prefs.getString("device", null) ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString("device", it).apply() }
        set(v) = prefs.edit().putString("device", v).apply()

    var theme: String
        get() = prefs.getString("theme", "dark") ?: "dark"
        set(v) = prefs.edit().putString("theme", v).apply()

    /** Library layout, remembered: true = 2-column grid. */
    var libGrid: Boolean
        get() = prefs.getBoolean("lib_grid", true)
        set(v) = prefs.edit().putBoolean("lib_grid", v).apply()

    var imageCacheMb: Int
        get() = prefs.getInt("image_cache_mb", CacheLimits.IMAGE_DEFAULT)
        set(v) = prefs.edit().putInt("image_cache_mb", CacheLimits.clampImage(v)).apply()

    var songCacheMb: Int
        get() = prefs.getInt("song_cache_mb", CacheLimits.SONG_DEFAULT)
        set(v) = prefs.edit().putInt("song_cache_mb", CacheLimits.clampSong(v)).apply()

    var libSort: String
        get() = prefs.getString("lib_sort", "recent") ?: "recent"
        set(v) = prefs.edit().putString("lib_sort", v).apply()

    var autoplay: Boolean
        get() = prefs.getBoolean("autoplay", true)
        set(v) = prefs.edit().putBoolean("autoplay", v).apply()

    fun flag(key: String, default: Boolean = true) = prefs.getBoolean("n_$key", default)
    fun setFlag(key: String, v: Boolean) = prefs.edit().putBoolean("n_$key", v).apply()

    var searchHistory: List<String>
        get() = (prefs.getString("search_history", "") ?: "").split('\n').filter { it.isNotBlank() }
        set(v) = prefs.edit().putString("search_history", v.take(12).joinToString("\n")).apply()
}
