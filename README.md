# Soundly for Android

Native Kotlin + Jetpack Compose client for [Soundly](https://soundly.zemx.in). Dark theme only, built to match the
Google Stitch designs in `design/stitch/stitch_soundly_premium_music_player/`.

## Build

```
gradlew assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Needs JDK 21 and the Android SDK (`sdk.dir` in the git-ignored
`local.properties`). compileSdk/targetSdk 36, minSdk 26, Kotlin 2.1, Compose BOM 2025.06, Media3 1.7, Coil 2.

Screens can be rendered headlessly (no device) and compared with the Stitch `screen.png` files:

```
gradlew testDebugUnitTest -Dshots=<output dir>
```

`ShotTest` renders every `@Preview` at 412 dp / 2x; `SmokeTest` launches the real activity and walks
home -> player -> queue -> lyrics offline to catch crashes.

## Design system

`ui/theme` holds the tokens copied from the Stitch tailwind config (`Color.kt`, `Type.kt`, `Shape.kt`, `Theme.kt`).
Inter and JetBrains Mono are bundled in `res/font`. Icons are the same Material Symbols Outlined font the HTML uses
(ligature names such as `play_arrow`, FILL axis for filled variants). Shared pieces live in `ui/components`:
wavy seek bar, shape-morphing play button, connected button groups, floating toolbar, FAB menu (Library), mini player,
bottom nav with the pill indicator, bottom sheets with a dimmed parent, empty/loading states. The now-playing wash is
tinted from the cover with `androidx.palette` (generated covers use their hue) and animates between songs. Settings has
a switch for dynamic colour.

## Sign in

The API uses Google sign-in with a cookie, and Google refuses OAuth inside embedded WebViews. The API already has a
native-friendly flow for the Wear OS app, so the phone uses it:

1. The app calls `POST /api/watch/pair/start` and shows a 6 digit code.
2. In the web app open **Settings -> Watch** and type the code (`/api/watch/pair/approve`).
3. The app polls `/api/watch/pair/poll` and receives its own session token (valid 365 days).

The token is stored in app-private preferences and sent only to `soundly.zemx.in` as `Authorization: Bearer ...`.
Nothing secret is in the repo. "Preview as guest" uses the read-only guest session (`/api/auth/guest`), and
"Continue with demo data" skips sign in. Log out is in Settings.

## What is wired to the real API (when signed in)

- Home: recently played, newest songs, playlists. Library: playlists, create playlist, add to playlist.
- Search: library search, YouTube search, "Request song" (`/api/requests`), request status with live progress polling.
- Playback: Media3 ExoPlayer streaming `/api/stream/{id}` with range requests, `MediaSessionService` for background
  play, notification and lock screen controls, queue, shuffle/repeat, play reporting (`/api/plays`).
- Likes (`/api/likes`), lyrics (`/api/lyrics/{id}`, synced lines follow playback), covers (`/api/thumb/{id}`).
- Profile: listening history, counts. Artist and album pages are built from library search results.
- Jam: create a room code, join by code, WebSocket sync of play/pause/seek/next/enqueue (`/api/rooms/{code}/ws`),
  invite sheet with copy/share link.

## Demo or not done yet

- Without a session every screen shows demo data from the Stitch designs (generated gradient covers, simulated playback
  clock instead of audio).
- Downloads / offline mode: the screen and settings exist, but nothing is stored offline yet (the real list is empty).
- Artist photos, follower counts and "monthly listeners" are demo only; real artist pages show library songs.
- Song info, Cast, Audio quality and Notifications rows are informational. Light/System theme buttons answer
  "dark only". Playlist covers can't be chosen (covers come from the first songs).
- Notification artwork: `/api/thumb` needs the token, so the media notification may not show a cover.
- Jam: remote control of the room from the full player is partly mirrored (toggle, seek, next, jump); reordering the
  shared queue is not supported by the server.
- Not tested on a device: the APK was never installed anywhere. Playback and the Jam socket were only exercised
  against the API source, not live.
