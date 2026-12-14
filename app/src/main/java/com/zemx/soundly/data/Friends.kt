package com.zemx.soundly.data

/**
 * Friend activity. The backend has no follows or presence yet (deploy/README-friends.md), so the app side is built and switched off.
 * [ENABLED] turns on the "Friends listening now" panel and the calls below.
 */
object Friends {
    const val ENABLED = false
}

data class FriendNow(val userId: String, val name: String, val avatarUrl: String?, val song: Song?, val playing: Boolean, val at: Long)

/** GET /api/friends/now (spec): who you follow and what they play, only for people who share their activity. */
suspend fun Api.friendsNow(): List<FriendNow> = emptyList()
