# Round 3.2 Report (Soundly 1.6.2)

## What Changed

### Server (`C:\Development\soundly-missyou\api`)
- **Migration `0038_chat_upgrade.sql`**:
  - Added `reply_to TEXT`, `edited_at INTEGER`, and `deleted_for TEXT` columns to `direct_messages`.
  - Created `dm_reactions (message_id, user_id, emoji, created_at)` table + index.
  - Created `link_previews (url, title, description, image, site_name, fetched_at)` table for 24-hour metadata caching.
- **Chat routes (`api/src/routes/chats.ts`)**:
  - `GET /api/chats/:userId`: filters out messages deleted for the current user (`deleted_for`), returns `replyTo`, `replyPreview`, `editedAt`, and `reactions` (backward compatible with 1.6 / 1.6.1).
  - `POST /api/chats/:userId`: accepts optional `replyTo` and returns `replyPreview` + empty `reactions`.
  - `POST /api/chats/messages/:id/react`: toggles or sets a per-user emoji reaction and pushes `dm_react` live over AgentHub.
  - `PATCH /api/chats/messages/:id`: edits own text messages, sets `edited_at`, and pushes `dm_edit` live.
  - `DELETE /api/chats/messages/:id?scope=me|everyone`: deletes for self (`deleted_for`) or hard-deletes for everyone (no placeholder), pushing `dm_delete` live.
- **Link preview route (`api/src/routes/link-preview.ts`, mounted at `/api/link-preview`)**:
  - `GET /api/link-preview?url=...`: validates `http:`/`https:`, blocks `localhost`, `.local`, `.internal`, and IP literals, fetches with a 5 s timeout, reads up to 512 KB of HTML, parses `og:*`, `twitter:*`, and `<title>`, and caches in D1 `link_previews` for 24 hours.
- Verified with `npx tsc --noEmit` (passed with 0 errors).

### Android & iOS (`C:\Development\soundly-android`)
1. **Long-press message menu**: React (quick emoji row), Reply (with quoted preview in bubble & composer banner), Forward (friend picker), Copy, Edit (own text messages only, shows `edited`), Delete for me, and Delete for everyone (removes completely with no placeholder). Live updates via `dm_edit`, `dm_delete`, and `dm_react` over realtime socket.
2. **Seen / delivered / sent ticks**: Status ticks on own messages using `pending` and `readAt`, updating live when the friend opens the chat.
3. **"Listen to this" song card & song link rendering**: Added `"Share to friend"` in song options menus (player & song rows) with a friend picker that sends a playable song card. Also detects Soundly song links (`/s/song/<id>`) in message text and renders them as playable song cards.
4. **WhatsApp-style link previews**: Non-Soundly `http(s)` URLs in chat messages fetch metadata from `GET /api/link-preview`, cache locally, and render a tappable preview card (image, site name, title, description).
5. **Live top mini-player seek bar on chat screen**: Bound the chat screen's top mini-player progress bar to real-time playback position (`vm.player.pos` on Android, `AudioPlayerService.shared.progressState` on iOS).
6. **Song Refresh / Repair button + Admin Repair list**:
   - Added a Refresh/Repair icon button on the right of the song menu sheet title row (Android `Sheets.kt`, iOS `SheetsViews.swift`). On tap, clears any cached offline copy, retries playback once if currently playing, and calls `POST /api/songs/:id/repair`.
   - Server (`songs.ts`, `admin.ts`, migration `0039_song_repairs.sql`) rate-limits reports (5 per 10 min per user), checks the stored R2 object (existence, size, expected size, bitrate/duration sanity, content type), deletes ONLY that one confirmed-broken R2 file and queues it via the existing `createUpgradeJob` + `wakeAgent` pipeline, or marks it `retry only` if the file looks fine.
   - Added a dedicated `"Repair list"` tab in the Admin panel (Android `Admin.kt`, iOS `AdminAndAuthViews.swift`) showing song, reporter, time, status, and a manual `"Re-download"` action (`POST /api/admin/repairs/:id/redownload`).
7. **Home-screen widgets (Android + iOS)**:
   - Replaced emoji text characters in `SoundlyWidget.kt` with crisp Material vector drawables (`ic_widget_play`, `ic_widget_pause`, `ic_widget_prev`, `ic_widget_next`, `ic_widget_heart`, `ic_widget_heart_outline`) tinted from the active theme palette (including custom dynamic seed colour).
   - Added optimistic play/pause flip on widget tap and live Glance `updateAll` on every play, pause, skip, song change, seek, and like/unlike in `SoundlyApp.kt`.
   - Added `refreshFriendsWidget` in `FriendsNowWidget.kt`.
   - Updated iOS `FriendsNowWidget.swift` to use the active theme accent colour from the App Group `UserDefaults` with iOS 16 `#available(iOS 17.0, *)` compatibility, and wired `WidgetCenter.shared.reloadAllTimelines()` on theme and playback state changes (`ThemeManager.swift`, `AudioPlayerService.swift`).
8. **Lyrics screen + Karaoke confirm (Android + iOS)**:
   - Made the full-screen lyrics view Lyrics-only (`LyricsQueue.kt` on Android, `PlayerViews.swift` on iOS) by removing the Lyrics/Queue pill tab switcher; Queue stays reachable from the player's Queue button.
   - Added a `"Request karaoke version?"` confirmation dialog (Request / Cancel, with song title) before sending a karaoke request from the mic button (`NowPlaying.kt` on Android, `PlayerViews.swift` on iOS).
9. **Jam tab top (Android + iOS)**:
   - Removed the big `"Listen together"` card from the Jam tab (`Jam.kt` on Android, `MainTabsViews.swift` on iOS) so `"Join a friend's Jam"` and the Friends list move right up to the top. `"Start a Jam"` stays in the top-right 3-dots menu.
10. **Release prep**: Bumped Android to `versionCode = 10`, `versionName = "1.6.2"` and iOS to `1.6.2` (`CFBundleVersion: "10"`).

## Migrations Added
- `C:\Development\soundly-missyou\api\migrations\0038_chat_upgrade.sql`
- `C:\Development\soundly-missyou\api\migrations\0039_song_repairs.sql`

## New Routes
- `POST /api/chats/messages/:id/react`
- `PATCH /api/chats/messages/:id`
- `DELETE /api/chats/messages/:id?scope=me|everyone`
- `GET /api/link-preview?url=...`
- `POST /api/songs/:id/repair`
- `GET /api/admin/repairs`
- `POST /api/admin/repairs/:id/redownload`

## Files Touched
- Server: `api/migrations/0038_chat_upgrade.sql`, `api/migrations/0039_song_repairs.sql`, `api/src/routes/chats.ts`, `api/src/routes/link-preview.ts`, `api/src/routes/songs.ts`, `api/src/routes/admin.ts`, `api/src/index.ts`
- Android: `app/src/main/java/com/zemx/soundly/data/ChatRepository.kt`, `app/src/main/java/com/zemx/soundly/player/DeviceLink.kt`, `app/src/main/java/com/zemx/soundly/AppVm.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/SocialScreens.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/Sheets.kt`, `app/src/main/java/com/zemx/soundly/ui/screens/Admin.kt`, `app/build.gradle.kts`
- iOS: `iosApp/Models/Models.swift`, `iosApp/Services/APIClient.swift`, `iosApp/Services/DeviceLinkService.swift`, `iosApp/Services/ChatService.swift`, `iosApp/Views/SocialViews.swift`, `iosApp/Views/SheetsViews.swift`, `iosApp/Views/AdminAndAuthViews.swift`, `iosApp/project.yml`

## Anything Not Done
- None. Server TypeScript check passes; iOS Swift symbols and iOS 16 compatibility verified statically (macOS CI is the compiler).

## What's New (Update Dialog Lines)
- Long-press any chat message to react, reply, forward, copy, edit, or delete
- Delete for everyone removes messages cleanly for both people
- Sent, delivered, and seen ticks on your chat messages that update live
- Share any song directly to a friend as a playable "Listen to this" card
- Soundly song links in chat now render as playable song cards
- Rich link preview cards for shared web links in chat
- Fixed the chat screen's top mini-player progress bar to move in real time
- New Refresh / Repair button in the song menu to retry and auto-repair broken tracks
