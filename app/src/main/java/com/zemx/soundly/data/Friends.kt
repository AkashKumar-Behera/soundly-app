package com.zemx.soundly.data

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zemx.soundly.ui.components.Avatar
import com.zemx.soundly.ui.components.MIcon
import com.zemx.soundly.ui.components.SectionTitle
import com.zemx.soundly.ui.components.Txt
import com.zemx.soundly.ui.components.tap
import com.zemx.soundly.ui.theme.SC
import com.zemx.soundly.ui.theme.SS
import com.zemx.soundly.ui.theme.ST

/**
 * Friend activity. The backend has no follows or presence yet (deploy/README-friends.md), so the app side is built and switched off.
 * [ENABLED] turns on the "Friends listening now" panel and the calls below.
 */
object Friends {
    const val ENABLED = false
}

data class FriendNow(val userId: String, val name: String, val avatarUrl: String?, val song: Song?, val playing: Boolean, val at: Long)

/** GET /api/friends/now (spec): who you follow and what they play, only for people who share their activity. */
suspend fun Api.friendsNow(): List<FriendNow> = if (!Friends.ENABLED) emptyList() else emptyList()

/** POST /api/friends/:userId (spec): follow a user once the backend endpoint exists. */
suspend fun Api.followUser(userId: String) { if (Friends.ENABLED) call("POST", "/api/friends/$userId") }

/** DELETE /api/friends/:userId (spec): unfollow a user once the backend endpoint exists. */
suspend fun Api.unfollowUser(userId: String) { if (Friends.ENABLED) call("DELETE", "/api/friends/$userId") }

/** "Friends listening now" panel for Home and Profile; hidden while [Friends.ENABLED] is false. */
@Composable
fun FriendsListeningPanel(friends: List<FriendNow>, onPlay: (Song) -> Unit, modifier: Modifier = Modifier) {
    if (!Friends.ENABLED || friends.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Friends listening now")
        friends.forEach { f ->
            Row(
                Modifier.fillMaxWidth().clip(SS.Lg).background(SC.Surface).tap(f.song?.let { s -> { onPlay(s) } }, 0.98f).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(f.name, f.avatarUrl, Modifier.size(40.dp), hue = (f.name.hashCode() and 0xffff) % 360)
                Column(Modifier.weight(1f)) {
                    Txt(f.name, ST.TitleMd, maxLines = 1)
                    Txt(f.song?.let { "${it.title} · ${it.artist}" } ?: "Online", ST.LabelMd, SC.OnSurfaceVariant, maxLines = 1)
                }
                if (f.playing) MIcon("graphic_eq", 18.dp, SC.Primary)
            }
        }
    }
}
