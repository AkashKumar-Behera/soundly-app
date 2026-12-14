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

    var dynamicStyle: String
        get() = prefs.getString("dynamic_style", "classic") ?: "classic"
        set(v) = prefs.edit().putString("dynamic_style", v).apply()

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

    var shuffle: Boolean
        get() = prefs.getBoolean("shuffle", false)
        set(v) = prefs.edit().putBoolean("shuffle", v).apply()

    /** 0 off, 1 all, 2 one. */
    var repeatMode: Int
        get() = prefs.getInt("repeat_mode", 0)
        set(v) = prefs.edit().putInt("repeat_mode", v).apply()

    /** Fade between songs in seconds (0 = plain gapless). */
    var fadeSec: Int
        get() = prefs.getInt("fade_sec", 0)
        set(v) = prefs.edit().putInt("fade_sec", v.coerceIn(0, 12)).apply()

    /** Equalizer: "off" or a preset name; band levels as comma-separated millibels; bass and loudness 0..1000. */
    var eqPreset: String
        get() = prefs.getString("eq_preset", "off") ?: "off"
        set(v) = prefs.edit().putString("eq_preset", v).apply()
    var eqLevels: String
        get() = prefs.getString("eq_levels", "") ?: ""
        set(v) = prefs.edit().putString("eq_levels", v).apply()
    var eqBass: Int
        get() = prefs.getInt("eq_bass", 0)
        set(v) = prefs.edit().putInt("eq_bass", v).apply()
    var eqLoud: Int
        get() = prefs.getInt("eq_loud", 0)
        set(v) = prefs.edit().putInt("eq_loud", v).apply()

    /** "auto", "normal" or "high": used where the source offers it (the Soundly server serves one file per song today). */
    var quality: String
        get() = prefs.getString("quality", "auto") ?: "auto"
        set(v) = prefs.edit().putString("quality", v).apply()
    var streamWifiOnly: Boolean
        get() = prefs.getBoolean("stream_wifi_only", false)
        set(v) = prefs.edit().putBoolean("stream_wifi_only", v).apply()
    /** On mobile data: lower quality, no visualizer, no prefetch. */
    var dataSaver: Boolean
        get() = prefs.getBoolean("data_saver", false)
        set(v) = prefs.edit().putBoolean("data_saver", v).apply()

    // Alarm: enabled, time, weekdays (bit 0 = Monday), what to play ("liked", "recent" or a song id), volume ramp seconds, snooze minutes.
    var alarmOn: Boolean
        get() = prefs.getBoolean("alarm_on", false)
        set(v) = prefs.edit().putBoolean("alarm_on", v).apply()
    var alarmMinutes: Int
        get() = prefs.getInt("alarm_min", 7 * 60)
        set(v) = prefs.edit().putInt("alarm_min", v).apply()
    var alarmDays: Int
        get() = prefs.getInt("alarm_days", 0b0011111)
        set(v) = prefs.edit().putInt("alarm_days", v).apply()
    var alarmSource: String
        get() = prefs.getString("alarm_source", "liked") ?: "liked"
        set(v) = prefs.edit().putString("alarm_source", v).apply()
    var alarmSongTitle: String
        get() = prefs.getString("alarm_song_title", "") ?: ""
        set(v) = prefs.edit().putString("alarm_song_title", v).apply()
    var alarmRampSec: Int
        get() = prefs.getInt("alarm_ramp", 30)
        set(v) = prefs.edit().putInt("alarm_ramp", v).apply()
    var alarmSnooze: Int
        get() = prefs.getInt("alarm_snooze", 9)
        set(v) = prefs.edit().putInt("alarm_snooze", v).apply()

    /** Behind the full player: "off", "animated" or "visualizer". */
    var visualMode: String
        get() = prefs.getString("visual_mode", "animated") ?: "animated"
        set(v) = prefs.edit().putString("visual_mode", v).apply()

    /** Privacy: share what I am listening to with friends. Off by default; only used once the server supports friends. */
    var shareActivity: Boolean
        get() = prefs.getBoolean("share_activity", false)
        set(v) = prefs.edit().putBoolean("share_activity", v).apply()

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
