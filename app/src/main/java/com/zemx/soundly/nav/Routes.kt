package com.zemx.soundly.nav

import android.net.Uri

/** Route strings. Screens get a single `go(route)` callback and never see the NavController. */
object Routes {
    const val Home = "home"
    const val Search = "search"
    const val Library = "library"
    const val Jam = "jam"
    val Tabs = listOf(Home, Search, Library, Jam)

    const val Profile = "profile"
    const val Settings = "settings"
    const val Storage = "storage"
    const val Requests = "requests"
    const val Artists = "artists"
    const val History = "history"
    const val Wrapped = "wrapped"
    const val Notifications = "notifications"
    const val About = "about"
    const val Admin = "admin"
    const val SignIn = "signin"

    private fun e(s: String) = Uri.encode(s.ifBlank { "-" })
    fun d(s: String?) = Uri.decode(s ?: "").let { if (it == "-") "" else it }

    fun artist(name: String) = "artist/${e(name)}"
    fun album(album: String, artist: String) = "album/${e(album.ifBlank { artist })}/${e(artist)}"
    fun playlist(id: String) = "playlist/${e(id)}"
    fun category(label: String) = "category/${e(label)}"
    const val Chats = "chats"
    fun friendProfile(userId: String) = "friend/${e(userId)}"
    fun directChat(userId: String, name: String, avatarUrl: String?) = "chat/${e(userId)}/${e(name)}/${e(avatarUrl ?: "")}"
    const val Back = "back"
    /** Opens the full-screen player. */
    const val Player = "player"
}
