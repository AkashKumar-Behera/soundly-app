import SwiftUI
import UIKit

/// Re-enables native iOS interactive left-edge swipe-back on every NavigationStack pushed screen
/// even when `.navigationBarHidden(true)` is used for custom headers.
extension UINavigationController: @retroactive UIGestureRecognizerDelegate {
    override open func viewDidLoad() {
        super.viewDidLoad()
        interactivePopGestureRecognizer?.delegate = self
    }

    public func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
        guard gestureRecognizer === interactivePopGestureRecognizer else { return true }
        guard viewControllers.count > 1 else { return false }
        let location = gestureRecognizer.location(in: view)
        return location.x < 36
    }

    public func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
        return false
    }
}

@main
struct SoundlyApp: App {
    @StateObject private var vm = AppViewModel.shared
    @StateObject private var theme = ThemeManager.shared
    @StateObject private var player = AudioPlayerService.shared
    @Environment(\.scenePhase) private var scenePhase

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
                .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in
                    DeviceLinkService.shared.ensureConnected()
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

    private var isInDirectChat: Bool {
        if case .chat = vm.navPath.last { return true }
        return false
    }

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

            // Floating Mini Player + Liquid Glass Tab Bar (sits above NavigationStack in z-order)
            if vm.navPath.isEmpty && !vm.showSignIn {
                VStack(spacing: 8) {
                    if let song = player.currentSong {
                        MiniPlayerBar(song: song, namespace: playerNamespace, isSource: !vm.showPlayer)
                            .opacity(vm.showPlayer ? 0 : 1)
                            .allowsHitTesting(!vm.showPlayer)
                    }
                    FloatingTabBar(namespace: tabNamespace)
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 2)
                .zIndex(10)
            } else if let song = player.currentSong, !vm.showSignIn, !isInDirectChat {
                MiniPlayerBar(song: song, namespace: playerNamespace, isSource: !vm.showPlayer)
                    .opacity(vm.showPlayer ? 0 : 1)
                    .allowsHitTesting(!vm.showPlayer)
                    .padding(.horizontal, 14)
                    .padding(.bottom, 4)
                    .zIndex(10)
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

            // In-app social banner (DM / followed)
            VStack {
                SocialBannerOverlayView()
                Spacer()
            }
            .zIndex(25)

            // Full-screen Now Playing Overlay
            if vm.showPlayer {
                PlayerOverlayView(namespace: playerNamespace)
                    .transition(.opacity)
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

            // Shared Custom Glass Action Sheet
            if let sheetConfig = vm.activeActionSheet {
                GlassActionSheetOverlay(config: sheetConfig) {
                    vm.dismissActionSheet()
                }
                .zIndex(60)
            }
        }
        .animation(.interactiveSpring(response: 0.38, dampingFraction: 0.86), value: vm.showPlayer)
        .animation(.spring(response: 0.34, dampingFraction: 0.84), value: vm.activeActionSheet != nil)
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
        .fullScreenCover(isPresented: $vm.showFriendsSheet) {
            FriendsSheetView()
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
        case .friendProfile(let uid): FriendProfileView(userId: uid)
        case .chats: ChatsListView()
        case .chat(let uid, let name, let avatar): DirectChatView(peerId: uid, peerName: name, peerAvatar: avatar)
        }
    }
}

// MARK: - Floating Liquid Glass Tab Bar

struct FloatingTabBar: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let namespace: Namespace.ID

    @State private var dragOffsetX: CGFloat = 0
    @State private var isDragging = false
    @State private var lastCrossedIndex: Int = -1

    private var tabs: [MainTab] { MainTab.allCases }
    private var selectedIndex: Int { tabs.firstIndex(of: vm.selectedTab) ?? 0 }

    var body: some View {
        SoundlyGlassContainer(spacing: 8) {
            GeometryReader { geo in
                let count = max(1, tabs.count)
                let tabW = geo.size.width / CGFloat(count)
                let baseX = CGFloat(selectedIndex) * tabW
                let clampedX = min(max(0, baseX + dragOffsetX), CGFloat(count - 1) * tabW)

                ZStack(alignment: .leading) {
                    // Draggable highlight bubble on the selected tab
                    Capsule()
                        .fill(theme.accent.opacity(0.18))
                        .frame(width: max(0, tabW - 4), height: geo.size.height)
                        .offset(x: clampedX + 2)
                        .soundlyGlassID("tab_bubble", in: namespace)
                        .gesture(
                            DragGesture(minimumDistance: 0)
                                .onChanged { value in
                                    isDragging = true
                                    dragOffsetX = value.translation.width
                                    let center = baseX + tabW / 2 + value.translation.width
                                    let hovered = min(count - 1, max(0, Int(center / tabW)))
                                    if hovered != lastCrossedIndex {
                                        lastCrossedIndex = hovered
                                        Haptics.light()
                                    }
                                }
                                .onEnded { value in
                                    let center = baseX + tabW / 2 + value.translation.width
                                    let target = min(count - 1, max(0, Int(center / tabW)))
                                    withAnimation(reduceMotion ? nil : .spring(response: 0.32, dampingFraction: 0.82)) {
                                        isDragging = false
                                        dragOffsetX = 0
                                        if target != selectedIndex {
                                            vm.selectedTab = tabs[target]
                                            CrashReporter.shared.currentScreen = tabs[target].rawValue
                                        }
                                    }
                                    lastCrossedIndex = -1
                                }
                        )

                    HStack(spacing: 0) {
                        ForEach(tabs) { tab in
                            let selected = vm.selectedTab == tab
                            Button {
                                Haptics.selection()
                                vm.selectedTab = tab
                                CrashReporter.shared.currentScreen = tab.rawValue
                            } label: {
                                VStack(spacing: 3) {
                                    Image(systemName: tab.icon)
                                        .font(.system(size: 18, weight: selected ? .bold : .medium))
                                    Text(tab.title)
                                        .font(.system(size: 10, weight: selected ? .semibold : .medium))
                                }
                                .foregroundStyle(selected ? theme.accent : theme.onSurfaceMuted)
                                .frame(maxWidth: .infinity, minHeight: 44)
                                .padding(.vertical, 6)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(ScalePressStyle())
                            .allowsHitTesting(!selected)
                        }
                    }
                }
            }
            .frame(height: 56)
            .animation(isDragging || reduceMotion ? nil : .spring(response: 0.32, dampingFraction: 0.82), value: vm.selectedTab)
            .padding(.horizontal, 6)
            .padding(.vertical, 5)
            .soundlyGlass(in: Capsule(), interactive: false)
        }
    }
}

// MARK: - Floating Mini Player (Isolated Progress Ring)

struct MiniPlayerProgressRing: View {
    @EnvironmentObject var vm: AppViewModel
    @ObservedObject var progress = AudioPlayerService.shared.progressState
    @EnvironmentObject var theme: ThemeManager
    let isLoading: Bool
    let isPlaying: Bool

    private var isInDirectChat: Bool {
        if case .chat = vm.navPath.last { return true }
        return false
    }

    var body: some View {
        ZStack {
            Circle()
                .stroke(theme.outline, lineWidth: 2.5)
                .frame(width: 38, height: 38)
            Circle()
                .trim(from: 0, to: progress.fraction)
                .stroke(theme.accent, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .frame(width: 38, height: 38)
            if isLoading {
                ProgressView()
                    .tint(theme.accent)
                    .scaleEffect(0.75)
            } else {
                Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(theme.onSurface)
            }
        }
    }
}

struct MiniPlayerBar: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    let song: Song
    let namespace: Namespace.ID
    let isSource: Bool

    private var isInDirectChat: Bool {
        if case .chat = vm.navPath.last { return true }
        return false
    }

    var body: some View {
        HStack(spacing: 8) {
            Button {
                Haptics.light()
                withAnimation(.interactiveSpring(response: 0.38, dampingFraction: 0.86)) {
                    vm.showPlayer = true
                }
            } label: {
                HStack(spacing: 12) {
                    CoverArtView(song: song, size: 46, cornerRadius: 11)
                        .matchedGeometryEffect(id: "player_cover", in: namespace, isSource: isSource)

                    VStack(alignment: .leading, spacing: 2) {
                        Text(song.title)
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .lineLimit(1)
                            .matchedGeometryEffect(id: "player_title", in: namespace, isSource: isSource)
                        Text(player.remoteDeviceName.map { "Playing on \($0)" } ?? song.artist)
                            .font(.system(size: 12))
                            .foregroundStyle(player.remoteDeviceName != nil ? theme.accent : theme.onSurfaceMuted)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 4)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .simultaneousGesture(
                LongPressGesture(minimumDuration: 0.45).onEnded { _ in
                    Haptics.medium()
                    vm.showMiniPlayerMenu = true
                }
            )

            Button {
                Haptics.light()
                player.togglePlayPause()
            } label: {
                MiniPlayerProgressRing(isLoading: player.isLoading, isPlaying: player.isPlaying)
                    .frame(width: 44, height: 44)
                    .contentShape(Circle())
            }
            .buttonStyle(ScalePressStyle())

            Button {
                Haptics.light()
                player.next()
            } label: {
                Image(systemName: "forward.fill")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.onSurface)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(ScalePressStyle())
        }
        .padding(.leading, 12)
        .padding(.trailing, 6)
        .padding(.vertical, 6)
        .soundlyGlass(in: RoundedRectangle(cornerRadius: 22, style: .continuous), interactive: false)
        .simultaneousGesture(
            DragGesture(minimumDistance: 18)
                .onEnded { value in
                    if value.translation.height < -30 {
                        withAnimation(.interactiveSpring(response: 0.38, dampingFraction: 0.86)) {
                            vm.showPlayer = true
                        }
                    } else if value.translation.width < -45 {
                        player.next()
                    } else if value.translation.width > 45 {
                        player.previous()
                    }
                }
        )
    }
}
