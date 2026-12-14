# Server work needed: friends and "listening now"

The backend has no follow graph or presence. The app has the switch ("Share my listening activity", off by default, saved on the phone) and a disabled `Friends.ENABLED` flag; nothing is sent today.

## Tables
- `follows(follower_id, followee_id, created_at, PRIMARY KEY (follower_id, followee_id))`
- `users.share_activity INTEGER DEFAULT 0` (the privacy toggle, per user)

## Routes
- `POST /api/friends/:userId` follow, `DELETE /api/friends/:userId` unfollow, `GET /api/friends` list (id, name, avatar).
- `PUT /api/me/privacy { shareActivity }`.
- `GET /api/friends/now` returns, for people you follow who have `share_activity = 1`, `{ userId, name, avatarUrl, song: { id, title, artist, hasThumb }, playing, at }`.

## Presence
The `/api/live` socket (AGENT_HUB) already carries each device's `state` (title, artist, songId, playing). The hub can fan a user's state out to followers who are connected, only when `share_activity` is on, as `{ type: "friend", userId, name, state }`. No new storage is needed for "now"; history of activity is not stored.

## App
Set `Friends.ENABLED = true`, fill `Api.friendsNow()`, and add the panel on Home and in Profile (the data class `FriendNow` is ready).
