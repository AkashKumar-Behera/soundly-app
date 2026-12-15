# Soundly iOS — Android Feature & Screen Parity Checklist

| Android file/screen | iOS file | Status |
|---|---|---|
| `nav/AppShell.kt`, `nav/Routes.kt` | `Views/SoundlyApp.swift` (`RootShellView`, `FloatingTabBar`, `MiniPlayerBar`) | Done |
| `ui/screens/Home.kt` | `Views/MainTabsViews.swift` (`HomeTabView`, `FriendsListeningPanelView`) | Done |
| `ui/screens/Search.kt` | `Views/MainTabsViews.swift` (`SearchTabView`) | Done |
| `ui/screens/Library.kt` | `Views/MainTabsViews.swift` (`LibraryTabView`) | Done |
| `ui/screens/Jam.kt` | `Views/MainTabsViews.swift` (`JamTabView`), `Services/JamService.swift` | Done |
| `ui/screens/NowPlaying.kt`, `PlayerOverlay.kt` | `Views/PlayerViews.swift` (`PlayerOverlayView`) | Done |
| `ui/screens/LyricsQueue.kt` (Lyrics) | `Views/PlayerViews.swift` (`LyricsOverlayContent`) | Done |
| `ui/screens/LyricsQueue.kt` (Queue) | `Views/PlayerViews.swift` (`QueueSheetView`) | Done |
| `ui/components/Player.kt` (`MiniPlayerMenuSheet`) | `Views/PlayerViews.swift` (`MiniPlayerMenuSheetView`) | Done |
| `ui/screens/Details.kt` (`ArtistScreen`) | `Views/DetailViews.swift` (`ArtistDetailView`) | Done |
| `ui/screens/Details.kt` (`AlbumScreen`) | `Views/DetailViews.swift` (`AlbumDetailView`) | Done |
| `ui/screens/Details.kt` (`PlaylistScreen`) | `Views/DetailViews.swift` (`PlaylistDetailView`) | Done |
| `ui/screens/More.kt` (`CategoryScreen`) | `Views/DetailViews.swift` (`CategoryDetailView`) | Done |
| `ui/screens/More.kt` (`ArtistsScreen`) | `Views/DetailViews.swift` (`ArtistsScreenView`) | Done |
| `ui/screens/More.kt` (`HistoryScreen`) | `Views/DetailViews.swift` (`ListeningHistoryView`) | Done |
| `ui/screens/More.kt` (`WrappedScreen`) | `Views/DetailViews.swift` (`WrappedScreenView`) | Done |
| `ui/screens/Account.kt` (`ProfileScreen`) | `Views/AccountAndSettingsViews.swift` (`ProfileScreenView`) | Done |
| `ui/screens/Account.kt` (`SettingsScreen`) | `Views/AccountAndSettingsViews.swift` (`SettingsScreenView`) | Done |
| Settings > Themes & Custom Theme Builder | `Views/AccountAndSettingsViews.swift` (`ThemesScreenView`, `CustomThemeBuilderView`), `Services/ThemeManager.swift` | Done |
| `ui/screens/Account.kt` (`DownloadsScreen`) | `Views/AccountAndSettingsViews.swift` (`DownloadsStorageView`), `Services/OfflineManager.swift` | Done |
| `ui/screens/Account.kt` (`RequestsScreen`) | `Views/AccountAndSettingsViews.swift` (`SongRequestsScreenView`) | Done |
| `ui/screens/Account.kt` (`NotificationsScreen`) | `Views/AccountAndSettingsViews.swift` (`NotificationsSettingsView`) | Done |
| `ui/screens/Account.kt` (`AboutScreen`, `CrashReportsDialog`) | `Views/AccountAndSettingsViews.swift` (`AboutScreenView`) | Done |
| `ui/screens/ProPerks.kt` (`ProScreen`, `ProUpsellSheet`) | `Views/AccountAndSettingsViews.swift` (`SoundlyProScreenView`, `ProUpsellSheetView`) | Done |
| `ui/screens/SignIn.kt` | `Views/AdminAndAuthViews.swift` (`SignInOverlayView`), `Services/GoogleAuthService.swift`, `Services/KeychainHelper.swift` | Done |
| `ui/screens/Update.kt`, `util/Updater.kt` | `Views/AdminAndAuthViews.swift` (`UpdateOverlayView`), `Services/UpdaterService.swift` | Done |
| `ui/screens/Playback.kt` (`AlarmRingingOverlay`) | `Views/AdminAndAuthViews.swift` (`AlarmRingingOverlayView`) | Done |
| `ui/screens/Admin.kt` (11 tabs) | `Views/AdminAndAuthViews.swift` (`AdminPanelView`) | Done |
| `ui/screens/Sheets.kt` (`SongOptionsSheet`, `SongInfoSheet`, `AddToPlaylistSheet`, `CreatePlaylistSheet`, `ImportSheet`) | `Views/SheetsViews.swift` | Done |
| `ui/screens/SpotifySheet.kt` | `Views/SheetsViews.swift` (`SpotifyImportSheetView`) | Done |
| `ui/screens/Playback.kt` (`PlaybackSheet`, `SleepSheet`, `AlarmSheet`) | `Views/SheetsViews.swift` (`PlaybackSettingsSheetView`, `SleepTimerSheetView`, `AlarmSheetView`) | Done |
| `ui/screens/Devices.kt`, `player/DeviceLink.kt` | `Views/SheetsViews.swift` (`DevicesSheetView`), `Services/DeviceLinkService.swift` | Done |
| `data/Friends.kt` (`FriendsSheet`) | `Views/SheetsViews.swift` (`FriendsSheetView`) | Done |
| `ui/screens/JamChat.kt`, `InviteSheet`, `AddTrackSheet` | `Views/SheetsViews.swift` (`JamChatSheetView`, `JamInviteSheetView`, `JamAddTrackSheetView`) | Done |
| `data/Api.kt`, `data/ApiMore.kt` | `Services/APIClient.swift` | Done |
| `data/Models.kt` | `Models/Models.swift` | Done |
| `data/Session.kt` | `Services/SessionStore.swift`, `Services/KeychainHelper.swift` | Done |
| `player/PlayerController.kt`, `PlaybackService.kt` | `Services/AudioPlayerService.swift` | Done |
| `player/YtEngine.kt` | `Services/YouTubeResolver.swift` | Done |
| `util/CrashReporter.kt` | `Services/CrashReporter.swift` | Done |

## Fix round 1

| Problem | Cause | Fix | Files |
|---|---|---|---|
| YouTube songs don't play | Innertube IOS 19.29.1 returned HTTP 400 and Piped hosts were dead | Updated to Innertube IOS 20.10.4 (`audio/mp4` + `hlsManifestUrl`) + ANDROID 20.10.38 with required `X-YouTube-Client-*` headers, multi-candidate list, matching `User-Agent` on `AVURLAsset`, KVO item status + 12s timeout + library fallback, removed Piped | `Services/YouTubeResolver.swift`, `Services/AudioPlayerService.swift`, `Services/PlaybackLogger.swift` |
| Downloaded songs don't play | Saved with `.audio` extension which AVFoundation cannot decode | Save with real MIME extension (`.m4a`/`.mp3`/`.aac`/`.webm`), validate HTTP 200/206 + `audio/*`, migrate legacy `.audio` files via magic bytes | `Services/OfflineManager.swift` |
| UI lags & jitters | 0.5s `currentTime` published on `AudioPlayerService`, heavy blur on rows/grids, uncached images, non-lazy stacks, redrawn glow | Isolated `PlaybackProgress` observable, plain fills on rows/grids, in-memory + disk `ImageDiskCache` with ImageIO downsampling, `LazyHStack`/`LazyVStack`, `.drawingGroup()` glow | `Services/AudioPlayerService.swift`, `Views/Components/DesignComponents.swift`, `Views/MainTabsViews.swift`, `Views/PlayerViews.swift` |
| Matched-geometry player close glitch | Duplicate artwork views without `isSource` gating | Set `isSource: !vm.showPlayer` on MiniPlayer and `isSource: vm.showPlayer` on Now Playing with spring `(response: 0.42, dampingFraction: 0.86)` | `Views/SoundlyApp.swift`, `Views/PlayerViews.swift` |
| Search scrolls under status bar clock | Header + SearchField were inside `ScrollView` | Pinned header & SearchField above `.clipped()` `ScrollView` | `Views/MainTabsViews.swift` |
| Jam shows "Disconnected from Jam" | No reconnect backoff; immediately errored on transient close | Added exponential backoff reconnect (4 attempts) + 20s ping keepalive; only show error after failed reconnect | `Services/JamService.swift` |
| Real iOS 26 Liquid Glass missing | Previously only used `.ultraThinMaterial` | Created `GlassKit.swift` with `#available(iOS 26.0, *)` `.glassEffect`, `GlassEffectContainer`, `.glassEffectID`, `.buttonStyle(.glass)` and iOS 16–25 fallbacks; applied to chrome | `Views/Components/GlassKit.swift`, `Views/SoundlyApp.swift`, `Views/PlayerViews.swift`, `Views/MainTabsViews.swift` |
| Floating tab bar too high | Extra bottom padding above safe area | Reduced bottom padding to 2 pt so tab bar sits just above home indicator with mini player directly above it | `Views/SoundlyApp.swift`, `Views/MainTabsViews.swift` |
| Playback diagnostics without a Mac | No in-app playback log viewer | Added `PlaybackLogger` (`os.Logger` + 200-line ring buffer) and Settings > About > "Playback log" sheet with Copy & Clear | `Services/PlaybackLogger.swift`, `Views/AccountAndSettingsViews.swift` |
| Swipe back on every pushed screen | `.navigationBarHidden(true)` disabled `interactivePopGestureRecognizer` | Re-enabled interactive pop gesture via `UINavigationController` delegate extension; swipe-down closes Player, Lyrics, Queue & sheets | `Views/SoundlyApp.swift`, `Views/PlayerViews.swift` |
| Admin panel broken (`not_found`, wrong actions, uneven cards) | Called `/overview`, `/activity`, `/admin/pending` instead of Android paths; showed all actions on every Queue row | Matched exact Android `Admin.kt` paths (`/stats` + `/analytics?days=14`, `/audit?limit=100`, `/submissions/pending`), status-gated Queue/Karaoke actions + thumbnails, uniform full-width `.plainCard` layout | `Views/AdminAndAuthViews.swift` |
| Playlist/Album/Artist/Downloads reorder & rows | Used up/down arrows and inline delete buttons | Replaced with `List` + `.onMove` + `EditMode` drag-to-reorder (saving via `PUT /api/playlists/{id}/order`), swipe-right Add to queue, swipe-left Remove (own playlists), clean 3-dot rows | `Views/DetailViews.swift`, `Views/AccountAndSettingsViews.swift` |
| Plain popup/dropdown menus | System `Menu { ... }` had flat divider rows | Built shared `GlassActionSheetOverlay` (slides up with spring, header artwork/title/subtitle, tinted SF Symbol icon badges, grouped sections, in-sheet destructive confirmation, haptics, drag-down & tap-outside dismiss, iOS 26 `glassEffect` + `.ultraThinMaterial` fallback) and replaced every `Menu` across Search, Library, Jam, Album, Playlist; added long-press on `SongRowView` | `Views/Components/GlassActionSheet.swift`, `ViewModels/AppViewModel.swift`, `Views/SoundlyApp.swift`, `Views/MainTabsViews.swift`, `Views/DetailViews.swift`, `Views/Components/DesignComponents.swift` |
