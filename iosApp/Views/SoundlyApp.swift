import SwiftUI

@main
struct SoundlyApp: App {
    @StateObject private var vm = AppViewModel.shared
    @StateObject private var theme = ThemeManager.shared
    @StateObject private var player = AudioPlayerService.shared

    var body: some Scene {
        WindowGroup {
            RootShellView()
                .environmentObject(vm)
                .environmentObject(theme)
                .environmentObject(player)
                .preferredColorScheme(.dark)
                .task {
                    await vm.bootstrap()
                }
                .onOpenURL { url in
                    vm.handleDeepLink(url)
                }
        }
    }
}

struct RootShellView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Namespace private var tabNamespace
    @Namespace private var playerNamespace

    var body: some View {
        ZStack(alignment: .bottom) {
            NavigationStack(path: $vm.navPath) {
                ZStack {
                    AmbientGlowBackdrop()

                    Group {
                        switch vm.selectedTab {
                        case .home: HomeTabView()
                        case .search: SearchTabView()
                        case .library: LibraryTabView()
                        case .jam: JamTabView()
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
                .navigationBarHidden(true)
                .navigationDestination(for: AppRoute.self) { route in
                    routeView(for: route)
                        .navigationBarHidden(true)
                }
            }

            // Floating Mini Player + Liquid Glass Tab Bar
            if vm.navPath.isEmpty && !vm.showSignIn {
                VStack(spacing: 10) {
                    if let song = player.currentSong, !vm.showPlayer {
                        MiniPlayerBar(song: song, namespace: playerNamespace)
                            .transition(.move(edge: .bottom).combined(with: .opacity))
                    }
                    FloatingTabBar(namespace: tabNamespace)
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 8)
            } else if let song = player.currentSong, !vm.showPlayer, !vm.showSignIn {
                MiniPlayerBar(song: song, namespace: playerNamespace)
                    .padding(.horizontal, 16)
                    .padding(.bottom, 12)
            }

            // Snackbar Toast
            if let snack = vm.snack {
                HStack(spacing: 12) {
                    Text(snack.text)
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(theme.onSurface)
                        .lineLimit(2)
                    Spacer()
                    if let action = snack.action, let route = snack.route {
                        Button(action) {
                            vm.snack = nil
                            vm.navigate(to: route)
                        }
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(theme.accent)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .liquidGlass(cornerRadius: 16, opacity: 0.9)
                .padding(.horizontal, 20)
                .padding(.bottom, vm.navPath.isEmpty ? 148 : 88)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }

            // Full-screen Now Playing Overlay
            if vm.showPlayer {
                PlayerOverlayView(namespace: playerNamespace)
                    .transition(reduceMotion ? .opacity : .asymmetric(insertion: .move(edge: .bottom), removal: .move(edge: .bottom)))
                    .zIndex(20)
            }

            // Sign In Overlay
            if vm.showSignIn {
                SignInOverlayView()
                    .transition(.opacity)
                    .zIndex(30)
            }

            // Update Overlay
            if let upd = vm.updateInfo {
                UpdateOverlayView(info: upd)
                    .zIndex(40)
            }

            // Alarm Ringing Overlay
            if vm.alarmRinging {
                AlarmRingingOverlayView()
                    .zIndex(50)
            }
        }
        .animation(.spring(response: 0.35, dampingFraction: 0.85), value: vm.showPlayer)
        .animation(.easeInOut(duration: 0.25), value: vm.snack)
        // Global Sheets
        .sheet(item: $vm.songOptionsTarget) { song in
            SongOptionsSheetView(song: song, fromPlayer: vm.optionsFromPlayer)
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
        .sheet(item: $vm.songInfoTarget) { song in
            SongInfoSheetView(song: song)
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
        .sheet(item: $vm.addToPlaylistTarget) { song in
            AddToPlaylistSheetView(song: song)
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showCreatePlaylist) {
            CreatePlaylistSheetView()
                .presentationDetents([.medium])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showImportYT) {
            YouTubeImportSheetView()
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showImportSpotify) {
            SpotifyImportSheetView()
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showPlaybackSheet) {
            PlaybackSettingsSheetView()
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showSleepSheet) {
            SleepTimerSheetView()
                .presentationDetents([.medium])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showAlarmSheet) {
            AlarmSheetView()
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showDevicesSheet) {
            DevicesSheetView()
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showFriendsSheet) {
            FriendsSheetView()
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showJamChatSheet) {
            JamChatSheetView()
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showInviteSheet) {
            JamInviteSheetView()
                .presentationDetents([.medium])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showAddTrackSheet) {
            JamAddTrackSheetView()
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showMiniPlayerMenu) {
            MiniPlayerMenuSheetView()
                .presentationDetents([.height(300)])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $vm.showProUpsell) {
            ProUpsellSheetView(feature: vm.proUpsellFeature)
                .presentationDetents([.medium])
                .presentationDragIndicator(.visible)
        }
    }

    @ViewBuilder
    private func routeView(for route: AppRoute) -> some View {
        switch route {
        case .profile: ProfileScreenView()
        case .settings: SettingsScreenView()
        case .themes: ThemesScreenView()
        case .customThemeBuilder: CustomThemeBuilderView()
        case .storage: DownloadsStorageView()
        case .requests: SongRequestsScreenView()
        case .artists: ArtistsScreenView()
        case .artist(let name): ArtistDetailView(artistName: name)
        case .album(let album, let artist): AlbumDetailView(albumName: album, artistName: artist)
        case .playlist(let id): PlaylistDetailView(playlistId: id)
        case .category(let label, let hue): CategoryDetailView(label: label, hue: hue)
        case .history: ListeningHistoryView()
        case .wrapped: WrappedScreenView()
        case .notifications: NotificationsSettingsView()
        case .about: AboutScreenView()
        case .pro: SoundlyProScreenView()
        case .admin: AdminPanelView()
        }
    }
}

// MARK: - Floating Liquid Glass Tab Bar

struct FloatingTabBar: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let namespace: Namespace.ID

    var body: some View {
        HStack(spacing: 4) {
            ForEach(MainTab.allCases) { tab in
                let selected = vm.selectedTab == tab
                Button {
                    Haptics.selection()
                    if reduceMotion {
                        vm.selectedTab = tab
                    } else {
                        withAnimation(.spring(response: 0.32, dampingFraction: 0.78)) {
                            vm.selectedTab = tab
                        }
                    }
                    CrashReporter.shared.currentScreen = tab.rawValue
                } label: {
                    VStack(spacing: 4) {
                        Image(systemName: tab.icon)
                            .font(.system(size: 18, weight: selected ? .bold : .medium))
                        Text(tab.title)
                            .font(.system(size: 11, weight: selected ? .semibold : .medium))
                    }
                    .foregroundStyle(selected ? theme.accent : theme.onSurfaceMuted)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background {
                        if selected {
                            Capsule()
                                .fill(theme.accent.opacity(0.16))
                                .matchedGeometryEffect(id: "tab_bubble", in: namespace)
                        }
                    }
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 6)
        .liquidGlass(cornerRadius: 28, opacity: 0.80)
        .shadow(color: .black.opacity(0.45), radius: 18, y: 8)
    }
}

// MARK: - Floating Mini Player

struct MiniPlayerBar: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    let song: Song
    let namespace: Namespace.ID

    var body: some View {
        HStack(spacing: 12) {
            CoverArtView(song: song, size: 48, cornerRadius: 12)
                .matchedGeometryEffect(id: "player_cover", in: namespace)

            VStack(alignment: .leading, spacing: 2) {
                Text(song.title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.onSurface)
                    .lineLimit(1)
                Text(player.remoteDeviceName.map { "Playing on \($0)" } ?? song.artist)
                    .font(.system(size: 12))
                    .foregroundStyle(player.remoteDeviceName != nil ? theme.accent : theme.onSurfaceMuted)
                    .lineLimit(1)
            }

            Spacer(minLength: 4)

            Button {
                Haptics.light()
                player.togglePlayPause()
            } label: {
                ZStack {
                    Circle()
                        .stroke(theme.outline, lineWidth: 2.5)
                        .frame(width: 40, height: 40)
                    Circle()
                        .trim(from: 0, to: player.progress)
                        .stroke(theme.accent, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                        .frame(width: 40, height: 40)
                    if player.isLoading {
                        ProgressView()
                            .tint(theme.accent)
                            .scaleEffect(0.75)
                    } else {
                        Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                    }
                }
            }
            .buttonStyle(ScalePressStyle())

            Button {
                Haptics.light()
                player.next()
            } label: {
                Image(systemName: "forward.fill")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(theme.onSurface)
                    .frame(width: 34, height: 34)
            }
            .buttonStyle(ScalePressStyle())
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .liquidGlass(cornerRadius: 22, opacity: 0.85)
        .shadow(color: .black.opacity(0.42), radius: 16, y: 6)
        .contentShape(Rectangle())
        .onTapGesture {
            Haptics.light()
            vm.showPlayer = true
        }
        .onLongPressGesture {
            Haptics.medium()
            vm.showMiniPlayerMenu = true
        }
        .gesture(
            DragGesture(minimumDistance: 24)
                .onEnded { value in
                    if value.translation.height < -30 {
                        vm.showPlayer = true
                    } else if value.translation.width < -45 {
                        player.next()
                    } else if value.translation.width > 45 {
                        player.previous()
                    }
                }
        )
    }
}
