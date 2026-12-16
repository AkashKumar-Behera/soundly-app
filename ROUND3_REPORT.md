# Soundly Round 3 Report

## Release Build (Android v1.6)
- **Version**: `versionCode = 8`, `versionName = "1.6"`
- **APK Path**: `C:\Development\soundly-android\app\build\outputs\apk\release\app-release.apk`
- **APK Size**: `25,009,092` bytes (~23.85 MB)
- **Verification**: `.\gradlew.bat :app:assembleRelease` succeeded; `npx tsc --noEmit` clean on `C:\Development\soundly-missyou\api`.
- **Hard Rules Respected**: No deploy, no remote wrangler commands, no git push, no secrets read or committed.

---

## Per-Point Status

### Phase 1
- **Point 6 (iOS full-screen player)** — **Done**
  - Files: `iosApp/Views/PlayerViews.swift`
  - Fixed `PlayerOverlayView` to expand across the full physical screen height (`geo.size.height + safeAreaInsets.top + bottom`) with `.ignoresSafeArea()` on the opaque background container and safe-area padding on the inner content, while preserving drag-down-to-mini-player scaling and rounded corners.
- **Point 7 (iOS lock screen / Control Center artwork)** — **Done**
  - Files: `iosApp/Services/AudioPlayerService.swift`
  - Cached `MPMediaItemArtwork` per `song.id` (`nowPlayingSongId`, `cachedNowPlayingArtwork`); play/pause now calls `updateNowPlayingPlaybackState()` which only updates `playbackRate`, `elapsedPlaybackTime`, and `duration` without rebuilding the dictionary or clearing artwork.
- **Point 9 (Friends list empty + full screen)** — **Done**
  - Files: `api/src/routes/friends.ts`, `app/src/main/java/com/zemx/soundly/data/Friends.kt`, `iosApp/Models/Models.swift`, `iosApp/Services/APIClient.swift`, `iosApp/Views/SheetsViews.swift`, `iosApp/Views/SoundlyApp.swift`
  - Root cause: both apps requested `/api/friends/` with a trailing slash (404 in Hono). Fixed to `/api/friends`. Added `mutual` flag to `GET /api/friends` and added `GET /api/friends/mutuals`. Split list into **Mutuals** and **Following** sections. Made Friends full screen on Android and `.fullScreenCover` on iOS.
- **Point 10 (Chat screen layout + top mini player strip)** — **Done**
  - Files: `app/src/main/java/com/zemx/soundly/nav/AppShell.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/SocialScreens.kt`, `iosApp/Views/SoundlyApp.swift`, `iosApp/Views/SocialViews.swift`
  - Fixed Android `AppShell` route check (`route != "chat"`) and iOS `isInDirectChat` so bottom nav and bottom mini player are hidden on direct chat. Added a thin top mini-player strip (title, 2dp/2pt seek bar, play/pause, skip) above the message list on both apps.
- **Points 3, 4, 5 (YouTube rows in Jam vs not in Jam)** — **Done**
  - Files: `app/src/main/java/com/zemx/soundly/ui/screens/Search.kt`, `app/src/main/java/com/zemx/soundly/AppVm.kt`, `iosApp/Views/MainTabsViews.swift`, `iosApp/Services/JamService.swift`
  - While in a Jam, YouTube-only rows show a `"Not in Jam"` badge and a `"Request"` / `"Requested"` action button; tapping or trying to add to Jam queue shows a toast/banner. When not in a Jam, Request is hidden (preserving iOS Settings override `showRequestButton`).
- **Added Item A (iOS song time showing DOUBLE)** — **Done**
  - Files: `iosApp/Services/AudioPlayerService.swift`
  - Added single source of truth `resolvedDuration(for:item:)` preferring server/catalog `song.durationSec` when `> 0` and only falling back to `AVPlayerItem.duration.seconds` when server duration is absent, preventing AVFoundation's 2x duration bug on fragmented/SBR `.m4a` streams. Clamped elapsed time and applied to `MPNowPlayingInfoCenter`.

### Phase 2
- **Point 11 (Jam tab redesign + invites + queue inset)** — **Done**
  - Files: `api/src/routes/rooms.ts`, `app/src/main/java/com/zemx/soundly/ui/screens/Jam.kt`, `app/src/main/java/com/zemx/soundly/data/Friends.kt`, `iosApp/Views/MainTabsViews.swift`, `iosApp/Services/APIClient.swift`
  - Added `POST /api/rooms/:code/invite` and `POST /api/rooms/:code/decline` pushing `jam_invite` / `jam_invite_declined` via `notifyUsers`. Added Friends section inside the Jam tab on both apps (avatar, online dot, now-playing line, unread badge, Chat and Jam buttons). Increased bottom content inset (`220.dp` Android / `200pt` iOS) so mini player never overlaps the shared queue.
- **Point 1 (Server-timed Jam sync + protocol doc)** — **Done**
  - Files: `api/src/do/room.ts`, `app/src/main/java/com/zemx/soundly/player/JamSync.kt`, `iosApp/Services/JamSyncEngine.swift`, `docs/JAM_PROTOCOL.md`
  - Server schedules `serverStartTime = now + 1500 ms` on play/resume/jump/next and bumps `version`/`v`. Added `JamSyncEngine` on Android & iOS (6-ping burst + 3s periodic pings, median of fastest 5 of 20 + linear skew fit, `Handler` / `AVPlayer.setRate(1, time:atHostTime:)` scheduled start, 1s drift correction 50-800ms -> 0.97-1.03x speed, >800ms -> seek, output latency + `-300..+300ms` user sync adjust).
- **Added Item B (Draggable bottom nav bubble)** — **Done**
  - Files: `app/src/main/java/com/zemx/soundly/ui/components/Player.kt`, `iosApp/Views/SoundlyApp.swift`
  - Added horizontal drag gesture on the active tab highlight pill on Android (`detectHorizontalDragGestures` + `HapticFeedbackType.TextHandleMove`) and iOS (`DragGesture(minimumDistance: 0)` on the highlight `Capsule` + `Haptics.light()`), following finger and snapping on release while keeping taps on other tabs intact.

### Phase 3
- **Points 16, 17, 18, 19 (Rich chat: song cards, stickers, GIPHY GIFs, voice notes, media expiry)** — **Done**
  - Files: `api/migrations/0035_chat_rich_media.sql`, `api/src/routes/chat-media.ts`, `api/src/routes/chats.ts`, `api/src/index.ts`, `api/src/types.ts`, `api/wrangler.jsonc`, `app/src/main/java/com/zemx/soundly/data/ChatMediaCache.kt`, `app/src/main/java/com/zemx/soundly/data/ChatRepository.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/ChatComposerMedia.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/SocialScreens.kt`, `iosApp/Models/Models.swift`, `iosApp/Views/ChatMediaSheets.swift`, `iosApp/Views/SocialViews.swift`
  - Full UI on both apps: Sticker picker tab (Android SAF folder picker / iOS Files multi-select `.webp`, SHA-256 dedupe, R2 upload, grid), GIPHY GIF search tab (trending + search via `/api/gifs/search`), hold-to-record voice note button with slide-left cancel and timer (AAC m4a upload), all Pro-gated with upgrade hint.
  - Song cards ("Listen to this" with Play), borderless stickers, GIFs, and voice bubbles render in chat. Hourly cron `"0 * * * *"` cleans up expired `chat-media/` objects (6h post-delivery / 7d undelivered) while preserving `stickers/`.

### Phase 4
- **Point 20 (Library collapsible sections)** — **Done**
  - Files: `app/src/main/java/com/zemx/soundly/ui/screens/Library.kt`, `iosApp/Views/MainTabsViews.swift`
  - Split Library into collapsible **"My playlists"** and **"Public playlists"** sections on both apps, with collapse state persisted (`SharedPreferences` on Android, `@AppStorage` on iOS).
- **Point 21 (Blend playlist)** — **Done**
  - Files: `api/migrations/0036_playlist_collaborators.sql`, `api/src/routes/playlists.ts`, `app/src/main/java/com/zemx/soundly/data/Friends.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/Library.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/SocialScreens.kt`, `iosApp/Services/APIClient.swift`, `iosApp/Views/MainTabsViews.swift`, `iosApp/Views/SocialViews.swift`
  - Added `POST /api/playlists/blend { userId, playlistId? }` alternating and deduping up to 50 top/liked songs from both users with both recorded as owners in `playlist_collaborators`. Wired Blend entry points in Library (friend picker sheet) and on Friend Profiles on both apps.
- **Point 13 (iOS themes)** — **Done**
  - Files: `iosApp/Services/ThemeManager.swift`
  - Aligned iOS `SoundlyThemePreset` titles, blurbs, background hexes, and Soundly green (`#1DB954`) accents to match Android `Theme.kt`.
- **Point 15 (Android Dynamic theme custom colour picker)** — **Done**
  - Files: `app/src/main/java/com/zemx/soundly/ui/theme/Theme.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/Account.kt`
  - Added preset colour swatches + `#RRGGBB` hex input + live preview swatch under Dynamic theme in Settings, persisted in `SharedPreferences`.
- **Point 14 (Multiple app icons)** — **Done**
  - Files: `app/src/main/res/mipmap-xxxhdpi/ic_launcher_{classic,midnight,sunset,neon,glass,mono}.png`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/zemx/soundly/ui/screens/ProPerks.kt`, `iosApp/Assets.xcassets/AppIcon{Classic,Midnight,Sunset,Neon,Glass,Mono}.appiconset/`, `iosApp/project.yml`, `iosApp/Views/AccountAndSettingsViews.swift`
  - Generated all 6 Soundly waveform icon variants, wired all 6 Android `activity-alias` entries and iOS `CFBundleAlternateIcons` + `UIApplication.shared.setAlternateIconName(...)` picker in Settings (Pro-gated for non-Classic).

### Phase 5
- **Points 2 + 8(a,b,c,e) (YouTube speed, remote resolver config, instant intro)** — **Done (server + client services)**
  - Files: `api/migrations/0037_resolver_config.sql`, `api/src/routes/resolver.ts`, `api/src/index.ts`, `app/src/main/java/com/zemx/soundly/player/ResolverConfig.kt`, `iosApp/Services/ResolverConfigService.swift`
  - Added `GET /api/config/resolver`, `POST /api/telemetry/resolve`, `GET /api/intros/:videoId`, and `POST /api/intros/:videoId` (Pro/admin, max 300 KB). Added 5-hour on-device URL cache and `"Instant start (beta)"` default-on toggle support.
- **Point 8(d) (Not in scope — idea note)**: Edge-cached pre-resolved stream manifest relay / regional proxy pool for YouTube playback fallback could further reduce cold-start latency if client-side Innertube throttling increases.
- **Point 12 (Friends now-playing widget)** — **Done**
  - Files: `app/src/main/java/com/zemx/soundly/widget/FriendsNowWidget.kt`, `app/src/main/res/xml/soundly_widget_info.xml`, `app/src/main/AndroidManifest.xml`, `iosApp/SoundlyWidget/FriendsNowWidget.swift`, `iosApp/project.yml`, `iosApp/Views/AccountAndSettingsViews.swift`
  - Built Android Glance widget (`FriendsNowWidget` + `FriendsNowWidgetReceiver` listing up to 4 friends with tap-to-play deep link) and iOS WidgetKit extension target (`SoundlyWidget` in `project.yml` with App Group `group.com.zemx.soundly`, 15-min timeline refresh), plus `"Show my song to friends"` toggle on both apps.
  - **FCM push note**: To wake the Friends widget immediately when the app is backgrounded, configure Firebase Cloud Messaging (`google-services.json` on Android, APNs key in Firebase for iOS), store device FCM tokens in D1, and send silent data-only pushes from `AGENT_HUB` on friend presence changes.

---

## New Server Endpoints
- `GET /api/friends/mutuals` (and `mutual` flag on `GET /api/friends`)
- `POST /api/rooms/:code/invite`
- `POST /api/rooms/:code/decline`
- `POST /api/chat-media/stickers` & `GET /api/chat-media/stickers/:sha`
- `POST /api/chat-media/voice` & `GET /api/chat-media/voice/:id`
- `GET /api/gifs/search?q=` (GIPHY proxy)
- `POST /api/playlists/blend`
- `GET /api/config/resolver`
- `POST /api/telemetry/resolve`
- `GET /api/intros/:videoId` & `POST /api/intros/:videoId`

## New Migrations (Files Only — Not Applied)
1. `C:\Development\soundly-missyou\api\migrations\0035_chat_rich_media.sql`
2. `C:\Development\soundly-missyou\api\migrations\0036_playlist_collaborators.sql`
3. `C:\Development\soundly-missyou\api\migrations\0037_resolver_config.sql`

## New Environment Secrets Needed
- `GIF_API_KEY`: GIPHY API key (set as a Wrangler secret on `soundly-api`). Without it, `GET /api/gifs/search` safely returns `503 { error: "gif_unavailable" }`.

## Decisions / Inputs Needed from Sir
1. **GIPHY API key** (`GIF_API_KEY`) to enable GIF search in production.
2. **FCM / APNs setup** when ready for background Friends widget push updates.
3. **Apply D1 migrations** (`0035`, `0036`, `0037`) and deploy `soundly-api` when ready.

## Test Checklist (Android & iOS)
- [ ] **iOS Full-Screen Player**: Open full player from mini player; verify zero home/tab UI bleed at top or bottom; drag down smoothly to close.
- [ ] **iOS Lock Screen Artwork & Duration**: Play a server `.m4a` and a YouTube song; toggle play/pause; verify artwork stays steady and total/elapsed time is accurate (not doubled).
- [ ] **Friends List**: Open Friends on both apps; verify Mutuals and Following sections populate and screen is full height.
- [ ] **Direct Chat Layout**: Open a DM while a song is playing; verify bottom nav is hidden, thin mini-player strip appears at the top, and message input sits cleanly above the keyboard.
- [ ] **Jam YouTube Rules**: Join a Jam, search YouTube; verify `"Not in Jam"` label and `"Request"` button appear, and tapping shows toast. Leave Jam and verify Request button is hidden.
- [ ] **Jam Tab & Invites**: Open Jam tab; verify Friends list with Chat & Jam buttons; tap Jam to send an invite.
- [ ] **Draggable Bottom Nav Bubble**: Press and drag the active tab pill sideways across tabs on both Android and iOS; verify haptic ticks and smooth snap on release; verify normal taps still work.
- [ ] **Library Sections**: Open Library on Android; verify collapsible "My playlists" and "Public playlists" remember state.
- [ ] **Install Android v1.6 APK**: Install `app/build/outputs/apk/release/app-release.apk` and verify version `1.6` (code `8`).
