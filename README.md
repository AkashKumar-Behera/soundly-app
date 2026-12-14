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

## Round 2 (fix list FIXES-1.md)

- Themes: Dark, Dynamic (colours of the playing song across the whole app), Amoled, Halloween, Batman, Christmas
  (graphite, gold and pine with falling snow and a string of lights). Halloween and Batman use the web SVG decor
  (`app/src/main/assets/decor`). Pick one in Settings, the choice is remembered.
- Offline: "Save for offline" streams the file (with your token) into app storage; playback uses the local file,
  Settings > Downloads shows real sizes and free space, delete one or all, Wi-Fi-only switch.
- Requests screen with live status and progress, admin approve/reject; Notifications page (local notifications for
  request approved/ready/failed, Jam joins, finished downloads); About page with the live `/api/health` check.
- Admin panel (admins only): overview and analytics, request queue, songs (edit, delete), users (role, limits, Pro,
  disable), invites and access requests, artist requests, categories, lyrics review, karaoke, limits, activity log.
- Karaoke: from the full player, request stems, then mix vocals and instrumental with a slider.
- Library defaults to a 2-column grid with 2x2 mosaic covers, playlist rename, public/private, reorder, remove, delete,
  YouTube playlist import. Wrapped (story style), History, Artists, Category pages, autoplay of similar songs.
- Player: swipe down to minimise (follows the finger), Back also works; the bottom bar and mini player stay visible.
- Tests: `./gradlew testDebugUnitTest -Dshots=<dir>` renders every screen and the themes headlessly and launches the
  real activity (SmokeTest). Build: `./gradlew assembleDebug`.

## Jam (matches the web)

- Same server rooms as the web: `POST /api/rooms` returns the 6 character code (letters without 0/O/1/I), then the app
  opens `wss://soundly.zemx.in/api/rooms/<CODE>/ws` with your token and the web's Origin. Messages are the web's:
  `play`, `jump`, `toggle`, `seek`, `next {from}`, `enqueue`, with `state` and `members` coming back. The participant
  list is exactly what the server sends; alone you see "Just you for now". Reconnects up to six times like the web.
- Share text and link are the web's: `https://soundly.zemx.in/room/<CODE>`.
- Opening that link (or `soundly://jam/<CODE>`) joins the room in the app, signing in first if needed; it also works
  while the app is open.
- **One-tap opening needs `deploy/assetlinks.json`** (package `com.zemx.soundly`, SHA-256 of this machine's debug
  keystore) to be served at `https://soundly.zemx.in/.well-known/assetlinks.json`. It is not deployed from here. Until
  it is, Android shows "Open with Soundly" or you can enable "Open supported links" in the app's info. A release
  build signed with another key needs its own fingerprint added to that file.

## Still demo or not verified

- Without a session every screen shows demo data from the Stitch designs (generated covers, simulated playback).
- Never installed on a device: media notification artwork and buttons, offline playback, karaoke stems, notifications
  and gesture feel are built from the API and Media3 docs but not seen on hardware.
- Games are not built (out of scope). The Cast button opens Android's cast/Bluetooth settings.
- Jam: reordering the shared queue is not supported by the server.

## Round 3 (J1 to J26)
- **Install this one:** `app/build/outputs/apk/release/app-release.apk` (minified, signed with the debug key, release speed). `app-debug.apk` is slower.
- Updates: the app reads `version.json` (deploy/README-update.md). Every build must be signed with the same key. Bump `versionCode` in `app/build.gradle.kts` each release.
- Spotify import works from the public embed page (max 100 tracks). Optional Web API keys go in git-ignored `local.properties` as `spotify.clientId` / `spotify.clientSecret`.
- YouTube on the phone (NewPipeExtractor) can break when YouTube changes; stream addresses expire; some videos are locked; YouTube's terms do not allow downloading. Upload to the backend is off until the route in `deploy/README-upload.md` exists.
- Jam chat is built but off (`JamChat.ENABLED`) until the room server relays chat: `deploy/README-jam-chat.md`.
- Cache size limits (Settings > Downloads and storage) apply on the next app start; Clear works at once.
- Not verified without a device: Assistant voice commands, Android Auto, lock screen art, install flow, real YouTube playback, scroll feel at 120 Hz, ripple and slide feel.

## Round 4 (K1 to K18, L1)
- Portrait only (L1). Landscape is not built.
- Devices (K2) speak the web's own protocol on `/api/live`; no server change was needed. "Play together" (clock-synced) is not in the app.
- Crash reports, sleep timer, equalizer, fade, queue drag/swipe, search suggestions and voice, share links, widget, alarm, mood mixes, backdrop/visualizer are in. Friends (K17) and Jam chat (J25) are built but off; specs in `deploy/`.
- Alarm: Android may stop alarms on battery-saver phones (Xiaomi/MIUI, OnePlus, Samsung "sleeping apps"). Allow autostart and unrestricted battery for Soundly.
- Android Auto (K7): the browse tree exists (Recent, Liked, Playlists, Downloads, search); not tested with a head unit or the Desktop Head Unit.


## iOS App (`iosApp/`)
Native SwiftUI iOS client (`com.zemx.soundly`, iOS 16+) structured with MVVM (`Models/`, `Services/`, `ViewModels/`, `Views/`) and generated via XcodeGen (`iosApp/project.yml`):
- **Playback:** `AVPlayer` with background audio (`UIBackgroundModes: audio`), `MPNowPlayingInfoCenter`, and `MPRemoteCommandCenter` lock-screen controls.
- **YouTube & R2 Fallback:** On-device InnerTube audio stream extraction with automatic fallback to `https://soundly.zemx.in/api/stream/<id>`.
- **Auth & Features:** Google Sign-In via `ASWebAuthenticationSession`, watch-code linking, invite-code validation, Home, Search, Library, Playlists, Requests, Floating Mini Player, Full Player, Queue, Lyrics, Jam star view + Pro chat, Friends search, Profile, Pro screen, and Settings.
- **CI Build:** `.github/workflows/ios-unsigned-ipa.yml` builds an unsigned `Soundly-unsigned.ipa` artifact on `macos-15` for sideloading (AltStore / SideStore).
