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
}
