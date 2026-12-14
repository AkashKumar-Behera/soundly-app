# Endpoint needed: songs played from YouTube on the phone

The app plays YouTube songs on the device (NewPipeExtractor, see `YtEngine.kt`). After a song is played to about 90% it is kept in the song cache and, when `YtEngine.UPLOAD_ENABLED = true`, sent to the backend so it joins the library.

## What exists today (read only)
Songs enter the library only through the download agent: `api/src/routes/agent.ts` (`PUT /api/agent/upload`, `POST /api/agent/jobs/:id/complete`), guarded by `requireAgent` (the agent secret). A normal user token cannot call these, and `POST /api/youtube/import` / the request flow only create download *jobs*. So no existing route fits, and the web repo was not changed.

## Proposed route
`POST /api/songs/from-device?youtubeId=ID&title=...&channel=...&durationSec=N`
- Auth: user token. Allowed roles: same as requesting a song (not `listener`); apply the daily limit, `max_duration_sec`, and the admin approval rule.
- Body: raw audio bytes (`audio/mp4`), max about 30 MB.
- Server: reject if `songs.youtube_id` already exists (return 200 with the existing song id); check the duration against `durationSec`; put the object in R2 like `agent/upload` does; insert the `songs` row (title, artist=channel, youtube_id, r2_key, duration); audit `song.from_device`.
- Response: `201 { songId }`.

Once the route is deployed, set `UPLOAD_ENABLED = true` in `YtEngine.kt` and release a new version (see README-update.md).

## Caveats
NewPipeExtractor breaks when YouTube changes; stream addresses expire; some videos are age or region locked; YouTube's terms do not allow downloading.
