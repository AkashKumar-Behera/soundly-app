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
