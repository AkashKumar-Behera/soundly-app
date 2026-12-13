# Task: build the native Soundly Android app (Kotlin + Jetpack Compose)

Read CLAUDE.md first and follow it.

## Goal
A native Android app for Soundly that looks EXACTLY like the Google Stitch dark design. The owner will put the app next to the Stitch screens and compare them, so spacing, sizes, radii, colours, fonts, icons and layout must match the references as closely as Compose allows. Only the dark theme. No light theme.

## Design reference (the source of truth)
`design/stitch/stitch_soundly_premium_music_player/` has 20 folders, one per screen. Each has:
- `code.html`: the exact Stitch export (Tailwind classes, tailwind config with colours/fonts/radii in the <head>). Some files are large because images are embedded as base64; read the markup, skip the base64.
- `screen.png`: a render of that HTML at 412 dp width, 2x scale. LOOK at every PNG before building that screen.

Screens: home_dark, now_playing_dark (MASTER player design), now_playing_dynamic_tint_alt (same player, tint taken from the cover), search_dark, library_dark, jam_dark, jam_invite_join_dark, song_options_dark (bottom sheet), add_to_playlist_dark (sheet), create_playlist_dark (sheet), queue_dark, full_lyrics_dark, artist_page_dark, album_page_dark, playlist_detail_dark, profile_dark, settings_dark, downloads_dark, song_request_status_dark, empty_loading_states_dark.

Steps for the design:
1. Read every code.html head + body and every screen.png. Extract the design tokens (colours, typography, radii, spacing, elevation) into `ui/theme` (Color.kt, Type.kt, Shape.kt, Theme.kt). Use the same fonts as the HTML (bundle them from Google Fonts as downloadable fonts or res/font). Icons: use the same Material Symbols the HTML uses (material-icons-extended or Material Symbols font).
2. Style: dark graphite base, green accent like the Soundly logo (design/brand), dynamic colour tinted from the current song's cover (use androidx.palette on the cover bitmap and animate the background wash like now_playing_dynamic_tint_alt). Material 3 Expressive feel: wavy seek bar, shape-morphing play/pause button, button groups, floating toolbar, FAB menu where the design shows them.
3. Shared components first: top app bar, song row, card, chips, mini player, bottom nav (exactly as in the design), bottom sheet with dimmed parent, wavy seek bar, morphing play button.

## App structure
- Single-activity Compose app, Navigation Compose, bottom nav (Home, Search, Library, Jam - follow the design), persistent mini player above the nav, full Now Playing as an expanding screen, sheets as ModalBottomSheet.
- Package `com.zemx.soundly`, app name "Soundly", minSdk 26, targetSdk/compileSdk latest stable installed in the SDK, Kotlin 2.x, Compose BOM, Material3 (latest with Expressive APIs if available, otherwise build the components by hand).
- Launcher icon from design/brand (soundly-icon.svg -> adaptive icon vector drawable, maskable-512.png for reference).
- Playback: Media3 ExoPlayer + MediaSessionService (background play, notification, lock screen controls).
- Images: Coil.

## Backend (existing, do not change it)
Soundly API at https://soundly.zemx.in (Cloudflare Worker + Hono + D1 + R2). Read the web source READ ONLY to learn routes and auth:
- `C:\Development\Spotify clone\api\src\index.ts` (route mounts: /api/auth, /api/me, /api/songs, /api/stream, /api/thumb, /api/likes, /api/plays, /api/playlists, /api/requests, /api/rooms, /api/lyrics, /api/artists, /api/categories, /api/radio, /api/wrapped ...), `api/src/routes/*.ts`, `api/src/auth.ts`, `api/src/session.ts`.
- `C:\Development\Spotify clone\src\` for how the web app calls the API (fetch wrappers, types, stream URLs, jam/room WebSocket).
Wire real data where it is clear (songs, home shelves, search, playlists, likes, library, stream playback, lyrics, queue, requests, jam rooms). Login: Soundly uses Google sign-in + session cookie; pick the simplest working way for a native app (for example a sign-in WebView/Custom Tab on soundly.zemx.in that hands the session back, or whatever the API already supports) and explain it in README. Keep a demo-data fallback so every screen still renders without login or network.

## Build
- Gradle wrapper (Kotlin DSL, version catalog). JDK 21 is installed (JAVA_HOME). Android SDK at C:\Users\akash\AppData\Local\Android\Sdk (put sdk.dir in local.properties, git-ignored).
- Run `gradlew assembleDebug` until it builds clean. APK at app/build/outputs/apk/debug/app-debug.apk.
- Add Compose @Preview for each screen.
- git init, .gitignore (build, .gradle, local.properties, *.keystore), commit locally in small steps. No push.

## Order of work
1. Tokens + theme + shared components. 2. Home, Now Playing (master), mini player, nav. 3. Search, Library, Jam. 4. Sheets, Queue, Lyrics. 5. Artist, Album, Playlist. 6. Profile, Settings, Downloads, Requests, Jam invite, Empty/loading. 7. API + playback wiring. 8. assembleDebug green.
After each group, compare your Compose screen with screen.png and fix differences.

When done, write a short README.md (how to build, login method, what is wired to the real API, what is still demo) and print a summary: screens done, build result, APK path, anything left.
