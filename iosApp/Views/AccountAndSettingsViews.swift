import SwiftUI
import UIKit

// MARK: - Profile Screen

struct ProfileScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @ObservedObject var deviceLink = DeviceLinkService.shared
    @Environment(\.dismiss) private var dismiss
    @State private var showAvatarDialog = false

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 20) {
                    HStack {
                        PageHeaderView(title: "Profile") { dismiss() }
                        Button {
                            vm.navigate(to: .settings)
                        } label: {
                            Image(systemName: "gearshape.fill")
                                .font(.system(size: 18))
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 40, height: 40)
                                .liquidGlass(cornerRadius: 20)
                        }
                        .padding(.trailing, 20)
                    }

                    // User Identity
                    VStack(spacing: 10) {
                        ZStack(alignment: .bottomTrailing) {
                            AvatarView(name: vm.user.name, urlString: vm.user.avatarUrl, size: 84)
                            if vm.isLive && !vm.user.guest {
                                Button { showAvatarDialog = true } label: {
                                    Image(systemName: "pencil")
                                        .font(.system(size: 12, weight: .bold))
                                        .foregroundStyle(theme.onAccent)
                                        .frame(width: 28, height: 28)
                                        .background(theme.accent, in: Circle())
                                }
                            }
                        }

                        HStack(spacing: 8) {
                            Text(vm.user.name)
                                .font(.system(size: 22, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                            if vm.user.isPro || vm.user.isAdmin {
                                ProBadge()
                            }
                        }
                        Text("@\(vm.user.handle) · \(vm.user.role)\(vm.user.isPro ? " · Pro" : "")")
                            .font(.system(size: 13))
                            .foregroundStyle(theme.onSurfaceMuted)
                    }

                    // 3 Stat Cards
                    HStack(spacing: 10) {
                        statCard(value: "\(vm.playlists.count)", label: "Playlists") {
                            dismiss()
                            vm.selectedTab = .library
                        }
                        statCard(value: "\(vm.likedSongs.count)", label: "Liked") {
                            vm.navigate(to: .playlist(id: "liked"))
                        }
                        statCard(value: vm.user.dailyLimit > 0 ? "\(vm.user.requestsToday)/\(vm.user.dailyLimit)" : "\(vm.history.count)", label: "Requested") {
                            vm.navigate(to: .requests)
                        }
                    }
                    .padding(.horizontal, 22)

                    // Navigation Rows
                    VStack(spacing: 8) {
                        navRow("Song requests", icon: "text.badge.checkmark") { vm.navigate(to: .requests) }
                        if vm.wrappedYear != nil {
                            navRow("Wrapped", icon: "sparkles") { vm.navigate(to: .wrapped) }
                        }
                        navRow("Listening history", icon: "clock") { vm.navigate(to: .history) }
                        if vm.isLive {
                            navRow("Friends", icon: "person.2") { vm.showFriendsSheet = true }
                        }
                        if vm.user.isAdmin {
                            navRow("Admin panel", icon: "shield.lefthalf.filled") { vm.navigate(to: .admin) }
                        }
                    }
                    .padding(.horizontal, 22)

                    if !deviceLink.friendsNow.isEmpty {
                        FriendsListeningPanelView(friends: deviceLink.friendsNow)
                            .padding(.horizontal, 22)
                    }

                    // Recently Played
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Recently played")
                            .font(.system(size: 19, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        if vm.history.isEmpty {
                            Text("Nothing played yet.")
                                .font(.system(size: 14))
                                .foregroundStyle(theme.onSurfaceMuted)
                        } else {
                            ForEach(Array(vm.history.prefix(15).enumerated()), id: \.element.id) { idx, item in
                                SongRowView(song: item.song, subtitle: "\(item.song.artist) · \(item.whenText)") {
                                    player.play(songs: vm.history.map(\.song), startIndex: idx, source: "History")
                                } onMore: {
                                    vm.openOptions(for: item.song)
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 120)
            }
        }
        .confirmationDialog("Profile picture", isPresented: $showAvatarDialog) {
            Button("Reset to default", role: .destructive) {
                Task {
                    try? await APIClient.shared.resetAvatar()
                    await vm.refreshAll()
                    vm.toast("Avatar reset")
                }
            }
            Button("Cancel", role: .cancel) {}
        }
    }

    private func statCard(value: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Text(value)
                    .font(.system(size: 20, weight: .bold, design: .monospaced))
                    .foregroundStyle(theme.onSurface)
                Text(label)
                    .font(.system(size: 12))
                    .foregroundStyle(theme.onSurfaceMuted)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .liquidGlass(cornerRadius: 18)
        }
        .buttonStyle(ScalePressStyle())
    }

    private func navRow(_ title: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: icon)
                    .foregroundStyle(theme.accent)
                    .frame(width: 24)
                Text(title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(theme.onSurface)
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.onSurfaceMuted)
            }
            .padding(14)
            .liquidGlass(cornerRadius: 16)
        }
        .buttonStyle(ScalePressStyle())
    }
}

// MARK: - Settings Screen

struct SettingsScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var session = SessionStore.shared
    @ObservedObject var offline = OfflineManager.shared
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 18) {
                    PageHeaderView(title: "Settings") { dismiss() }

                    // Soundly Pro Card
                    Button { vm.navigate(to: .pro) } label: {
                        HStack(spacing: 14) {
                            Image(systemName: "crown.fill")
                                .font(.system(size: 22))
                                .foregroundStyle(theme.onAccent)
                                .frame(width: 46, height: 46)
                                .background(theme.accent, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 6) {
                                    Text("Soundly Pro")
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(theme.onSurface)
                                    ProBadge()
                                }
                                Text(vm.user.isPro || vm.user.isAdmin ? "Active · All perks unlocked" : "Icons, custom themes, bigger Jams & more")
                                    .font(.system(size: 12))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(theme.onSurfaceMuted)
                        }
                        .padding(14)
                        .liquidGlass(cornerRadius: 20)
                    }
                    .buttonStyle(ScalePressStyle())
                    .padding(.horizontal, 22)

                    // Themes Entry
                    Button { vm.navigate(to: .themes) } label: {
                        HStack(spacing: 14) {
                            Circle()
                                .fill(theme.accent)
                                .frame(width: 32, height: 32)
                                .overlay(Circle().stroke(Color.white.opacity(0.25), lineWidth: 2))
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Themes")
                                    .font(.system(size: 16, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                Text("Current: \(theme.preset.title)")
                                    .font(.system(size: 12))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(theme.onSurfaceMuted)
                        }
                        .padding(14)
                        .liquidGlass(cornerRadius: 18)
                    }
                    .buttonStyle(ScalePressStyle())
                    .padding(.horizontal, 22)

                    // Switches
                    VStack(spacing: 10) {
                        toggleRow("Autoplay", isOn: $session.autoplay)
                        toggleRow("Download on Wi-Fi only", isOn: $session.wifiOnly)
                        toggleRow("Offline mode", isOn: $session.offlineMode)
                        toggleRow("Show my song to friends", isOn: $session.shareActivity)
                        toggleRow("Show Request button", isOn: $session.showRequestButton)
                    }
                    .padding(.horizontal, 22)

                    // Action Rows
                    VStack(spacing: 8) {
                        settingRow("Alarm", icon: "alarm") { vm.showAlarmSheet = true }
                        settingRow("Playback and sound", icon: "slider.horizontal.3") { vm.showPlaybackSheet = true }
                        settingRow("Downloads and storage", icon: "arrow.down.circle", detail: formatBytes(offline.usedBytes)) { vm.navigate(to: .storage) }
                        settingRow("Import Spotify playlist", icon: "square.and.arrow.down") { vm.showImportSpotify = true }
                        settingRow("Notifications", icon: "bell") { vm.navigate(to: .notifications) }
                        settingRow("Song requests", icon: "text.badge.checkmark") { vm.navigate(to: .requests) }
                        if vm.wrappedYear != nil {
                            settingRow("Wrapped", icon: "sparkles") { vm.navigate(to: .wrapped) }
                        }
                        settingRow("Listening history", icon: "clock") { vm.navigate(to: .history) }
                        if vm.user.isAdmin {
                            settingRow("Admin panel", icon: "shield.lefthalf.filled") { vm.navigate(to: .admin) }
                        }
                        settingRow("Account", icon: "person.circle") {
                            if vm.isLive { vm.navigate(to: .profile) } else { vm.showSignIn = true }
                        }
                        Button {
                            Task { await vm.checkForUpdateManual() }
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "arrow.triangle.2.circlepath")
                                    .font(.system(size: 16, weight: .semibold))
                                    .foregroundStyle(theme.accent)
                                    .frame(width: 34, height: 34)
                                    .background(theme.accent.opacity(0.14), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                                Text(vm.checkingUpdate ? "Checking for updates…" : "Check for updates")
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                Spacer()
                                if vm.checkingUpdate {
                                    ProgressView().tint(theme.accent)
                                } else {
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(theme.onSurfaceMuted)
                                }
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .plainCard(cornerRadius: 16)
                        }
                        .buttonStyle(ScalePressStyle())
                        .disabled(vm.checkingUpdate)
                        settingRow("About", icon: "info.circle", detail: "v\(UpdaterService.shared.currentVersionName)") { vm.navigate(to: .about) }
                    }
                    .padding(.horizontal, 22)

                    // Log out / Sign in
                    Button {
                        if vm.isLive {
                            Task { await vm.logout() }
                        } else {
                            vm.showSignIn = true
                        }
                    } label: {
                        Text(vm.isLive ? "Log out" : "Sign in")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(vm.isLive ? .red : theme.onAccent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(vm.isLive ? theme.surfaceContainer : theme.accent, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    }
                    .buttonStyle(ScalePressStyle())
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 120)
            }
        }
    }

    private func toggleRow(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            Text(title)
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(theme.onSurface)
        }
        .tint(theme.accent)
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .liquidGlass(cornerRadius: 16)
    }

    private func settingRow(_ title: String, icon: String, detail: String? = nil, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: icon)
                    .foregroundStyle(theme.accent)
                    .frame(width: 24)
                Text(title)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(theme.onSurface)
                Spacer()
                if let detail {
                    Text(detail)
                        .font(.system(size: 12, design: .monospaced))
                        .foregroundStyle(theme.onSurfaceMuted)
                }
                Image(systemName: "chevron.right")
                    .font(.system(size: 12))
                    .foregroundStyle(theme.onSurfaceMuted)
            }
            .padding(14)
            .liquidGlass(cornerRadius: 16)
        }
        .buttonStyle(ScalePressStyle())
    }
}

// MARK: - Themes Screen

struct ThemesScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 20) {
                    PageHeaderView(title: "Themes", subtitle: "Saved on this device only") { dismiss() }

                    // Preset Grid
                    let cols = [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)]
                    LazyVGrid(columns: cols, spacing: 12) {
                        ForEach(SoundlyThemePreset.allCases.filter { $0 != .custom }) { preset in
                            let selected = theme.preset == preset
                            Button {
                                Haptics.selection()
                                withAnimation(.easeInOut(duration: 0.3)) {
                                    theme.preset = preset
                                }
                            } label: {
                                VStack(alignment: .leading, spacing: 10) {
                                    HStack {
                                        Circle()
                                            .fill(Color(hex: preset.previewBgHex))
                                            .frame(width: 28, height: 28)
                                            .overlay(Circle().stroke(Color.white.opacity(0.2), lineWidth: 1))
                                        Circle()
                                            .fill(Color(hex: preset.previewAccentHex))
                                            .frame(width: 28, height: 28)
                                            .offset(x: -10)
                                        Spacer()
                                        if selected {
                                            Image(systemName: "checkmark.circle.fill")
                                                .foregroundStyle(theme.accent)
                                        }
                                    }
                                    Text(preset.title)
                                        .font(.system(size: 15, weight: .bold))
                                        .foregroundStyle(theme.onSurface)
                                    Text(preset.blurb)
                                        .font(.system(size: 11))
                                        .foregroundStyle(theme.onSurfaceMuted)
                                        .lineLimit(2)
                                }
                                .padding(14)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .liquidGlass(cornerRadius: 20)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 20, style: .continuous)
                                        .stroke(selected ? theme.accent : Color.clear, lineWidth: 2)
                                )
                            }
                            .buttonStyle(ScalePressStyle())
                        }
                    }
                    .padding(.horizontal, 22)

                    if theme.preset == .dynamic {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("Dynamic style")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                            HStack(spacing: 10) {
                                ForEach(DynamicStyle.allCases) { style in
                                    Button {
                                        theme.dynamicStyle = style
                                    } label: {
                                        Text(style.title)
                                            .font(.system(size: 14, weight: .semibold))
                                            .foregroundStyle(theme.dynamicStyle == style ? theme.onAccent : theme.onSurface)
                                            .frame(maxWidth: .infinity)
                                            .padding(.vertical, 10)
                                            .background(theme.dynamicStyle == style ? theme.accent : theme.surfaceContainer, in: Capsule())
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 22)
                    }

                    // Custom Theme Builder Entry
                    Button {
                        vm.navigate(to: .customThemeBuilder)
                    } label: {
                        HStack(spacing: 14) {
                            Image(systemName: "paintpalette.fill")
                                .font(.system(size: 22))
                                .foregroundStyle(theme.onAccent)
                                .frame(width: 46, height: 46)
                                .background(theme.accent, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Custom Theme Builder")
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundStyle(theme.onSurface)
                                Text("Pick your own accent & background colour with live preview")
                                    .font(.system(size: 12))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(theme.onSurfaceMuted)
                        }
                        .padding(14)
                        .liquidGlass(cornerRadius: 20)
                    }
                    .buttonStyle(ScalePressStyle())
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 120)
            }
        }
    }
}

// MARK: - Custom Theme Builder (On-Device Only)

struct CustomThemeBuilderView: View {
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    @State private var pickedAccent: Color = Color(hex: ThemeManager.shared.customAccentHex)
    @State private var pickedBg: Color = Color(hex: ThemeManager.shared.customBgHex)

    private let accentSwatches = ["#FF6B4A", "#FF3B6B", "#A855F7", "#3B82F6", "#10B981", "#F59E0B", "#EC4899", "#06B6D4"]
    private let bgSwatches = ["#0E0D0C", "#000000", "#11131A", "#140E18", "#0B1410", "#18120E", "#0F172A", "#1C1917"]

    var body: some View {
        ZStack {
            pickedBg.ignoresSafeArea()
            RadialGradient(colors: [pickedAccent.opacity(0.24), .clear], center: .top, startRadius: 20, endRadius: 340)
                .ignoresSafeArea()

            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 22) {
                    PageHeaderView(title: "Custom Theme", subtitle: "Saved on this device only") { dismiss() }

                    // Live Preview Card
                    VStack(alignment: .leading, spacing: 14) {
                        Text("Live preview")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(.white.opacity(0.65))
                        HStack(spacing: 12) {
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(pickedAccent.gradient)
                                .frame(width: 56, height: 56)
                                .overlay(Image(systemName: "music.note").font(.title2).foregroundStyle(.black.opacity(0.75)))
                            VStack(alignment: .leading, spacing: 3) {
                                Text("Midnight Charcoal")
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundStyle(.white)
                                Text("Aarav Sen · Soundly")
                                    .font(.system(size: 13))
                                    .foregroundStyle(.white.opacity(0.65))
                            }
                            Spacer()
                            Image(systemName: "play.fill")
                                .foregroundStyle(.black)
                                .frame(width: 40, height: 40)
                                .background(pickedAccent, in: Circle())
                        }
                        Capsule()
                            .fill(.white.opacity(0.15))
                            .frame(height: 4)
                            .overlay(alignment: .leading) {
                                Capsule().fill(pickedAccent).frame(width: 140, height: 4)
                            }
                    }
                    .padding(18)
                    .background(pickedBg.lighter(by: 0.08).opacity(0.85), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(Color.white.opacity(0.12), lineWidth: 1))
                    .padding(.horizontal, 22)

                    // Accent Picker
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Text("Accent colour")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(.white)
                            Spacer()
                            ColorPicker("", selection: $pickedAccent, supportsOpacity: false)
                                .labelsHidden()
                        }
                        HStack(spacing: 10) {
                            ForEach(accentSwatches, id: \.self) { hex in
                                Circle()
                                    .fill(Color(hex: hex))
                                    .frame(width: 32, height: 32)
                                    .overlay(Circle().stroke(.white, lineWidth: pickedAccent.toHex() == hex ? 2.5 : 0))
                                    .onTapGesture {
                                        Haptics.selection()
                                        pickedAccent = Color(hex: hex)
                                    }
                            }
                        }
                    }
                    .padding(16)
                    .liquidGlass(cornerRadius: 20)
                    .padding(.horizontal, 22)

                    // Background Picker
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Text("Background colour")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(.white)
                            Spacer()
                            ColorPicker("", selection: $pickedBg, supportsOpacity: false)
                                .labelsHidden()
                        }
                        HStack(spacing: 10) {
                            ForEach(bgSwatches, id: \.self) { hex in
                                Circle()
                                    .fill(Color(hex: hex))
                                    .frame(width: 32, height: 32)
                                    .overlay(Circle().stroke(.white.opacity(0.4), lineWidth: 1))
                                    .overlay(Circle().stroke(pickedAccent, lineWidth: pickedBg.toHex() == hex ? 2.5 : 0))
                                    .onTapGesture {
                                        Haptics.selection()
                                        pickedBg = Color(hex: hex)
                                    }
                            }
                        }
                    }
                    .padding(16)
                    .liquidGlass(cornerRadius: 20)
                    .padding(.horizontal, 22)

                    // Apply Button
                    Button {
                        Haptics.medium()
                        theme.applyCustom(accentHex: pickedAccent.toHex(), bgHex: pickedBg.toHex())
                        dismiss()
                    } label: {
                        Text("Apply custom theme")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.black)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 15)
                            .background(pickedAccent, in: Capsule())
                    }
                    .buttonStyle(ScalePressStyle())
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 120)
            }
        }
    }
}

// MARK: - Downloads & Storage Screen

struct DownloadsStorageView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @ObservedObject var offline = OfflineManager.shared
    @ObservedObject var session = SessionStore.shared
    @Environment(\.dismiss) private var dismiss
    @State private var showDeleteAllConfirm = false

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 18) {
                    PageHeaderView(title: "Downloads") { dismiss() }

                    // Storage summary
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text(formatBytes(offline.usedBytes))
                                .font(.system(size: 24, weight: .bold, design: .monospaced))
                                .foregroundStyle(theme.onSurface)
                            Spacer()
                            Text("\(formatBytes(offline.freeDiskBytes)) free")
                                .font(.system(size: 12, design: .monospaced))
                                .foregroundStyle(theme.onSurfaceMuted)
                        }
                        Text("\(offline.savedSongs.count) songs on this phone")
                            .font(.system(size: 13))
                            .foregroundStyle(theme.onSurfaceMuted)
                        ProgressView(value: min(1.0, Double(offline.usedBytes) / max(1.0, Double(offline.usedBytes + offline.freeDiskBytes))))
                            .tint(theme.accent)
                    }
                    .padding(16)
                    .liquidGlass(cornerRadius: 20)
                    .padding(.horizontal, 22)

                    VStack(spacing: 10) {
                        Toggle("Offline mode", isOn: $session.offlineMode)
                            .tint(theme.accent)
                            .padding(14).liquidGlass(cornerRadius: 16)
                        Toggle("Download on Wi-Fi only", isOn: $session.wifiOnly)
                            .tint(theme.accent)
                            .padding(14).liquidGlass(cornerRadius: 16)
                    }
                    .padding(.horizontal, 22)

                    // Cache Settings
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Caches")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        HStack {
                            Button("Clear image cache") {
                                offline.clearImageCache()
                                vm.toast("Image cache cleared")
                            }
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .padding(.horizontal, 14).padding(.vertical, 9)
                            .liquidGlass(cornerRadius: 14)

                            Spacer()
                            Text("Limit: \(session.songCacheMb) MB")
                                .font(.system(size: 12, design: .monospaced))
                                .foregroundStyle(theme.onSurfaceMuted)
                        }
                    }
                    .padding(16)
                    .liquidGlass(cornerRadius: 20)
                    .padding(.horizontal, 22)

                    // Saved Songs Header
                    HStack {
                        Text("Saved songs")
                            .font(.system(size: 19, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Spacer()
                        if !offline.savedSongs.isEmpty {
                            Button("Delete all") { showDeleteAllConfirm = true }
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(.red)
                        }
                    }
                    .padding(.horizontal, 22)

                    if offline.savedSongs.isEmpty {
                        EmptyStateView(icon: "arrow.down.circle", title: "No offline songs", message: "Save songs from the menu to listen without internet.", buttonTitle: "Browse library") {
                            dismiss()
                            vm.selectedTab = .library
                        }
                    } else {
                        LazyVStack(spacing: 6) {
                            ForEach(Array(offline.savedSongs.enumerated()), id: \.element.id) { idx, song in
                                SongRowView(song: song, subtitle: "\(song.artist) · \(formatBytes(offline.fileSize(for: song.id)))") {
                                    player.play(songs: offline.savedSongs, startIndex: idx, source: "Downloads")
                                } onMore: {
                                    vm.openOptions(for: song)
                                }
                            }
                        }
                        .padding(.horizontal, 22)
                    }
                }
                .padding(.bottom, 120)
            }
        }
        .alert("Delete all offline songs?", isPresented: $showDeleteAllConfirm) {
            Button("Delete all", role: .destructive) { offline.removeAll() }
            Button("Cancel", role: .cancel) {}
        }
    }
}

// MARK: - Song Requests Screen

struct SongRequestsScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 14) {
                    let activeCount = vm.requests.filter { ["downloading", "uploading", "queued"].contains($0.status) }.count
                    HStack {
                        PageHeaderView(title: "Song requests", subtitle: "\(activeCount) in progress · \(vm.user.requestsToday)/\(vm.user.dailyLimit) used today") { dismiss() }
                        Button {
                            dismiss()
                            vm.selectedTab = .search
                        } label: {
                            Image(systemName: "plus")
                                .font(.system(size: 18, weight: .bold))
                                .foregroundStyle(theme.onAccent)
                                .frame(width: 38, height: 38)
                                .background(theme.accent, in: Circle())
                        }
                        .padding(.trailing, 20)
                    }

                    if vm.requests.isEmpty {
                        EmptyStateView(icon: "text.badge.checkmark", title: "No requests yet", message: "Search YouTube and request songs to add them to Soundly.", buttonTitle: "Search songs") {
                            dismiss()
                            vm.selectedTab = .search
                        }
                    } else {
                        VStack(spacing: 12) {
                            ForEach(vm.requests) { req in
                                VStack(alignment: .leading, spacing: 10) {
                                    HStack(spacing: 12) {
                                        CoverArtView(song: Song(id: req.songId ?? "yt:\(req.youtubeId ?? "")", title: req.title, artist: req.channel, hasThumb: true, youtubeId: req.youtubeId), size: 52, cornerRadius: 12)
                                        VStack(alignment: .leading, spacing: 3) {
                                            Text(req.title)
                                                .font(.system(size: 15, weight: .semibold))
                                                .foregroundStyle(theme.onSurface)
                                                .lineLimit(1)
                                            Text("\(req.channel) · \(req.userName)")
                                                .font(.system(size: 12))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                                .lineLimit(1)
                                        }
                                        Spacer()
                                        Text(req.status.replacingOccurrences(of: "_", with: " ").capitalized)
                                            .font(.system(size: 11, weight: .bold))
                                            .foregroundStyle(req.status == "done" ? .green : theme.accent)
                                            .padding(.horizontal, 8).padding(.vertical, 4)
                                            .background(theme.surfaceContainerHigh, in: Capsule())
                                    }

                                    if let p = req.progress, ["downloading", "uploading"].contains(req.status) {
                                        ProgressView(value: Double(p) / 100.0).tint(theme.accent)
                                    }

                                    if !req.rejectReason.isEmpty {
                                        Text("Reason: \(req.rejectReason)")
                                            .font(.system(size: 12))
                                            .foregroundStyle(.red.opacity(0.85))
                                    }

                                    if vm.user.isAdmin && req.status == "pending_approval" {
                                        HStack(spacing: 10) {
                                            Button("Approve") {
                                                Task {
                                                    _ = try? await APIClient.shared.adminCall(method: "POST", path: "/requests/\(req.id)/approve")
                                                    await vm.refreshAll()
                                                }
                                            }
                                            .font(.system(size: 13, weight: .bold))
                                            .foregroundStyle(theme.onAccent)
                                            .padding(.horizontal, 14).padding(.vertical, 7)
                                            .background(theme.accent, in: Capsule())

                                            Button("Reject") {
                                                Task {
                                                    _ = try? await APIClient.shared.adminCall(method: "POST", path: "/requests/\(req.id)/reject")
                                                    await vm.refreshAll()
                                                }
                                            }
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundStyle(.red)
                                            .padding(.horizontal, 14).padding(.vertical, 7)
                                            .liquidGlass(cornerRadius: 16)
                                        }
                                    }
                                }
                                .padding(14)
                                .liquidGlass(cornerRadius: 18)
                            }
                        }
                        .padding(.horizontal, 22)
                    }
                }
                .padding(.bottom, 120)
            }
            .refreshable { await vm.refreshAll() }
        }
    }
}

// MARK: - Notifications Settings

struct NotificationsSettingsView: View {
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var session = SessionStore.shared
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 16) {
                    PageHeaderView(title: "Notifications") { dismiss() }

                    VStack(alignment: .leading, spacing: 10) {
                        Text("Song requests").font(.system(size: 16, weight: .bold)).foregroundStyle(theme.onSurface)
                        flagToggle("Request approved", key: "req_approved")
                        flagToggle("Song ready", key: "req_ready")
                        flagToggle("Request failed or rejected", key: "req_failed")
                    }
                    .padding(.horizontal, 22)

                    VStack(alignment: .leading, spacing: 10) {
                        Text("Listening").font(.system(size: 16, weight: .bold)).foregroundStyle(theme.onSurface)
                        flagToggle("Jam activity", key: "jam_join")
                        flagToggle("Downloads finished", key: "downloads_done")
                    }
                    .padding(.horizontal, 22)

                    Button {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    } label: {
                        Text("Open iOS notification settings")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .liquidGlass(cornerRadius: 18)
                    }
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 120)
            }
        }
    }

    private func flagToggle(_ title: String, key: String) -> some View {
        Toggle(title, isOn: Binding(
            get: { session.notifFlag(key) },
            set: { session.setNotifFlag(key, $0) }
        ))
        .tint(theme.accent)
        .foregroundStyle(theme.onSurface)
        .padding(14)
        .liquidGlass(cornerRadius: 16)
    }
}

// MARK: - About Screen

struct AboutScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    @State private var health: HealthStatus? = nil
    @State private var checking = false
    @State private var showCrashDialog = false
    @State private var showPlaybackLog = false

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 18) {
                    PageHeaderView(title: "About") { dismiss() }

                    VStack(spacing: 8) {
                        Image(systemName: "waveform")
                            .font(.system(size: 40, weight: .bold))
                            .foregroundStyle(theme.onAccent)
                            .frame(width: 84, height: 84)
                            .background(theme.accent, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                        Text("Soundly")
                            .font(.system(size: 24, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Text("Your music, your server")
                            .font(.system(size: 14))
                            .foregroundStyle(theme.onSurfaceMuted)
                    }

                    VStack(spacing: 8) {
                        infoRow("Version", value: "\(UpdaterService.shared.currentVersionName) (\(UpdaterService.shared.currentBuildCode))")
                        infoRow("Device", value: "\(UIDevice.current.model) · iOS \(UIDevice.current.systemVersion)")
                        infoRow("Server", value: APIClient.shared.baseURL)
                        Button { showCrashDialog = true } label: {
                            infoRow("Crash reports", value: "\(CrashReporter.shared.pendingFiles().count) pending")
                        }
                        Button { showPlaybackLog = true } label: {
                            infoRow("Playback log", value: "View / Copy")
                        }
                        Button { Task { await checkHealth() } } label: {
                            let statusText = checking ? "Checking…" : (health == nil ? "Tap to check" : (health!.ok ? "Online · \(health!.ms)ms" : "Cannot reach"))
                            infoRow("Server status", value: statusText)
                        }
                        if let webURL = URL(string: APIClient.shared.baseURL) {
                            Link(destination: webURL) {
                                infoRow("Open Soundly on the web", value: "↗")
                            }
                        }
                    }
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 120)
            }
        }
        .task { await checkHealth() }
        .alert("Crash reports", isPresented: $showCrashDialog) {
            Button("Send now") {
                Task {
                    let count = await CrashReporter.shared.uploadPending(api: APIClient.shared)
                    vm.toast("Uploaded \(count) crash report(s)")
                }
            }
            Button("Clear all", role: .destructive) {
                CrashReporter.shared.clearAll()
                vm.toast("Crash reports cleared")
            }
            Button("Close", role: .cancel) {}
        } message: {
            Text("\(CrashReporter.shared.pendingFiles().count) pending crash report(s) stored on this device.")
        }
        .sheet(isPresented: $showPlaybackLog) {
            PlaybackLogSheetView()
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
    }

    private func checkHealth() async {
        checking = true
        health = await APIClient.shared.health()
        checking = false
    }

    private func infoRow(_ label: String, value: String) -> some View {
        HStack {
            Text(label)
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(theme.onSurface)
            Spacer()
            Text(value)
                .font(.system(size: 13, design: .monospaced))
                .foregroundStyle(theme.onSurfaceMuted)
                .lineLimit(1)
        }
        .padding(14)
        .liquidGlass(cornerRadius: 16)
    }
}

// MARK: - Soundly Pro Screen & Upsell Sheet

struct SoundlyProScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    private let icons = ["Classic", "Dark", "Neon", "Minimal", "Mono", "Festive"]
    private let perks: [(String, String, String)] = [
        ("app.badge", "Alternate app icons", "6 exclusive Soundly icons"),
        ("paintpalette", "Custom accent & AMOLED themes", "Full theme customization"),
        ("sparkles", "Animated avatar & Pro badge", "Stand out in Jam rooms"),
        ("person.2.wave.2", "Bigger Jams + Room Chat", "Chat and tag songs live"),
        ("bolt.fill", "Higher daily request limit", "Request more songs every day"),
        ("waveform", "Highest audio & offline limit", "Best quality streaming"),
        ("mic.fill", "Extra lyric styles & Karaoke", "Vocal/music mix controls"),
        ("square.grid.2x2", "2 extra widgets", "Home screen playback widgets"),
        ("calendar", "Monthly Wrapped", "Recaps all year round")
    ]

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 20) {
                    PageHeaderView(title: "Soundly Pro") { dismiss() }

                    HStack(spacing: 14) {
                        ProBadge()
                        Text(vm.user.isPro || vm.user.isAdmin ? "Active on your account" : "Not active")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Spacer()
                    }
                    .padding(16)
                    .liquidGlass(cornerRadius: 20)
                    .padding(.horizontal, 22)

                    Text("App icon")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                        .padding(.horizontal, 22)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 12) {
                            ForEach(icons, id: \.self) { icon in
                                Button {
                                    if icon != "Classic" && !vm.user.isPro && !vm.user.isAdmin {
                                        vm.proUpsellFeature = "Alternate App Icons"
                                        vm.showProUpsell = true
                                    } else {
                                        let altName: String? = {
                                            switch icon {
                                            case "Midnight", "Dark": return "AppIconMidnight"
                                            case "Sunset", "Festive": return "AppIconSunset"
                                            case "Neon": return "AppIconNeon"
                                            case "Glass", "Minimal": return "AppIconGlass"
                                            case "Mono": return "AppIconMono"
                                            default: return nil
                                            }
                                        }()
                                        UIApplication.shared.setAlternateIconName(altName) { err in
                                            DispatchQueue.main.async {
                                                if err == nil {
                                                    vm.toast("\(icon) icon selected")
                                                } else {
                                                    vm.toast("Could not change icon")
                                                }
                                            }
                                        }
                                    }
                                } label: {
                                    VStack(spacing: 6) {
                                        RoundedRectangle(cornerRadius: 16, style: .continuous)
                                            .fill(theme.accent.opacity(icon == "Classic" ? 1 : 0.35))
                                            .frame(width: 60, height: 60)
                                            .overlay(Image(systemName: "waveform").font(.title2).foregroundStyle(.white))
                                        Text(icon)
                                            .font(.system(size: 12, weight: .medium))
                                            .foregroundStyle(theme.onSurface)
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 22)
                    }

                    Text("All Pro perks")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                        .padding(.horizontal, 22)

                    VStack(spacing: 10) {
                        ForEach(perks, id: \.1) { icon, title, desc in
                            HStack(spacing: 14) {
                                Image(systemName: icon)
                                    .foregroundStyle(theme.accent)
                                    .frame(width: 28)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(title).font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                                    Text(desc).font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                                }
                                Spacer()
                                if vm.user.isPro || vm.user.isAdmin {
                                    Image(systemName: "checkmark.circle.fill").foregroundStyle(.green)
                                } else {
                                    ProBadge()
                                }
                            }
                            .padding(14)
                            .liquidGlass(cornerRadius: 16)
                            .onTapGesture {
                                if !vm.user.isPro && !vm.user.isAdmin {
                                    vm.proUpsellFeature = title
                                    vm.showProUpsell = true
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 22)
                }
                .padding(.bottom, 120)
            }
        }
    }
}

struct ProUpsellSheetView: View {
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss
    let feature: String

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 16) {
                ProBadge()
                Text(feature)
                    .font(.system(size: 22, weight: .bold))
                    .foregroundStyle(theme.onSurface)
                Text("This perk is included with Soundly Pro. Ask your server admin to enable Pro on your account.")
                    .font(.system(size: 14))
                    .foregroundStyle(theme.onSurfaceMuted)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 24)
                Button("Got it") { dismiss() }
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .padding(.horizontal, 32).padding(.vertical, 12)
                    .background(theme.accent, in: Capsule())
            }
            .padding()
        }
    }
}

struct PlaybackLogSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss
    @State private var logText: String = PlaybackLogger.shared.allLogs()

    var body: some View {
        VStack(spacing: 12) {
            HStack {
                Text("Playback log")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(theme.onSurface)
                Spacer()
                Button("Copy") {
                    UIPasteboard.general.string = logText
                    vm.toast("Playback log copied")
                }
                .font(.system(size: 14, weight: .bold))
                .foregroundStyle(theme.accent)

                Button("Clear") {
                    PlaybackLogger.shared.clear()
                    logText = PlaybackLogger.shared.allLogs()
                }
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(.red)
                .padding(.leading, 8)
            }
            .padding(.horizontal, 20)
            .padding(.top, 16)

            ScrollView {
                Text(logText)
                    .font(.system(size: 11, design: .monospaced))
                    .foregroundStyle(theme.onSurface)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .textSelection(.enabled)
                    .padding(14)
            }
            .plainCard(cornerRadius: 16)
            .padding(.horizontal, 16)
            .padding(.bottom, 16)
        }
        .soundlySheetBackground(theme.background)
    }
}
