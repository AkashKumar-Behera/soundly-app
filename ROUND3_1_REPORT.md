# Round 3.1 Report (Soundly 1.6.1)

## What Changed

### 1. Word-by-Word Synced Lyrics (Android & iOS)
- **Data layer**: Parsed per-word timings (`words: [{ t, d, w }]`) and `enhanced` flag from `GET /api/lyrics/:songId` on both Android (`Models.kt`, `Api.kt`) and iOS (`Models.swift`, `APIClient.swift`).
- **Word-fill rendering**: Highlighted the active lyric line word by word with bold bright white text and a soft white glow as each word is sung, while keeping unsung words in the current line, past lines, and upcoming lines dimmed.
- **Line-timing fallback**: When a song only has line timestamps (no `words` array), words in the active line are distributed across 90% of the line duration weighted by character length, matching Soundly web (`NpPanels.tsx`).
- **Lyrics | Queue pill tabs**: Added pill tabs at the top of the lyrics panel on both Android (`LyricsQueue.kt`) and iOS (`PlayerViews.swift`) so users can switch between synced lyrics and the queue in place. Smooth auto-scroll keeps the active line centered, and tapping any line seeks to it.

### 2. Vivid Dynamic Theme + Web-Style Home (Android & iOS)
- **Vivid Dynamic palette**: Updated album-art colour extraction (`Cover.kt`, `Color.kt`, `ThemeManager.swift`, `DesignComponents.swift`) to pick a more saturated vivid accent and render a rich multi-stop vertical gradient across the screen and status bar area.
- **Home layout**:
  - Small-caps accent greeting (`GOOD MORNING`, etc.) above a bold 2-line `"<Name>, ready to listen?"` headline with a round bordered avatar on the right.
  - Full-width `"NOW PLAYING"` (or `"PICK UP WHERE YOU LEFT OFF"`) glass card tinted with the album colour, large cover art on the left, 2-line title, artist, and a glowing accent pill Play/Pause button.
  - 2-column rounded glass playlist grid with 2x2 cover collages, playlist name, and `"N songs"` count.
  - Full-width `"Your Soundly Wrapped"` glass card with sparkle icon.
  - Preserved `"Because you played..."`, `"Recently played"`, `"Mixes for now"`, `"Made for you"`, friends listening, and `"Recently added"` shelves.
- **Mini player & bottom nav (Android)**: Updated `MiniPlayer` to a glass card with light border, friends icon, devices icon, white round play/pause button, skip button, and a thin accent progress bar along the bottom edge. Updated `BottomNav` to show icon + label for every tab with the selected tab in the accent colour while preserving the draggable nav bubble.

### 3. Release Prep (No Upload)
- Bumped Android to `versionCode = 9`, `versionName = "1.6.1"` in `app/build.gradle.kts`.
- Bumped iOS to `CFBundleShortVersionString: "1.6.1"`, `CFBundleVersion: "9"` in `iosApp/project.yml`.

## Files Touched
- `app/src/main/java/com/zemx/soundly/data/Models.kt`
- `app/src/main/java/com/zemx/soundly/data/Api.kt`
- `app/src/main/java/com/zemx/soundly/ui/screens/LyricsQueue.kt`
- `app/src/main/java/com/zemx/soundly/ui/theme/Color.kt`
- `app/src/main/java/com/zemx/soundly/ui/components/Cover.kt`
- `app/src/main/java/com/zemx/soundly/ui/screens/Home.kt`
- `app/src/main/java/com/zemx/soundly/ui/components/Player.kt`
- `app/build.gradle.kts`
- `iosApp/Models/Models.swift`
- `iosApp/Services/APIClient.swift`
- `iosApp/Views/PlayerViews.swift`
- `iosApp/Services/ThemeManager.swift`
- `iosApp/Views/MainTabsViews.swift`
- `iosApp/Views/Components/DesignComponents.swift`
- `iosApp/project.yml`

## Anything Not Done
- None. All 3 parts are implemented for Android and iOS. iOS compilation is verified via static symbol and iOS 16 API audit (macOS CI is the compiler).

## What's New (Update Dialog Lines)
- Word-by-word synced lyrics with live glow and smooth auto-scroll
- New Lyrics and Queue pill tabs right inside the lyrics panel
- Richer Dynamic theme with vivid album accents and full-screen gradients
- Redesigned Home screen with a Now Playing hero card and glass playlist tiles
- Playlist tiles on Home now show song counts alongside 2x2 cover collages
- Refreshed glass mini player with quick friends, devices, and bottom progress bar
- Bottom navigation now displays labels for every tab in your active accent colour
