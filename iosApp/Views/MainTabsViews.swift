import SwiftUI

// MARK: - 1. Home Tab

struct HomeTabView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @ObservedObject var deviceLink = DeviceLinkService.shared

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 26) {
                // Header: small-caps accent greeting + big bold 2-line title + round avatar
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(vm.greeting.uppercased())
                            .font(.system(size: 12, weight: .bold))
                            .tracking(1.4)
                            .foregroundStyle(theme.accent)
                        let first = vm.user.firstName.trimmingCharacters(in: .whitespacesAndNewlines)
                        Text(first.isEmpty ? "Ready to listen?" : "\(first), ready to listen?")
                            .font(.system(size: 30, weight: .bold))
                            .foregroundStyle(.white)
                            .lineLimit(2)
                    }
                    Spacer()
                    Button {
                        Haptics.light()
                        vm.navigate(to: .profile)
                    } label: {
                        AvatarView(name: vm.user.name, urlString: vm.user.avatarUrl, size: 44)
                            .overlay(Circle().stroke(Color.white.opacity(0.22), lineWidth: 1.5))
                    }
                    .buttonStyle(ScalePressStyle())
                }
                .padding(.horizontal, 22)
                .padding(.top, 12)

                // Big NOW PLAYING glass card
                if let hero = player.currentSong ?? vm.recent.first ?? vm.recentlyAdded.first {
                    let isCurrent = player.currentSong?.id == hero.id
                    let isHeroPlaying = isCurrent && player.isPlaying
                    HStack(spacing: 16) {
                        CoverArtView(song: hero, size: 104, cornerRadius: 16)
                        VStack(alignment: .leading, spacing: 6) {
                            Text(isCurrent ? "NOW PLAYING" : "PICK UP WHERE YOU LEFT OFF")
                                .font(.system(size: 11, weight: .bold))
                                .tracking(1.2)
                                .foregroundStyle(theme.accent)
                            Text(hero.title)
                                .font(.system(size: 19, weight: .bold))
                                .foregroundStyle(.white)
                                .lineLimit(2)
                            Text(hero.artist)
                                .font(.system(size: 13))
                                .foregroundStyle(Color.white.opacity(0.72))
                                .lineLimit(1)
                            Button {
                                Haptics.light()
                                if isCurrent {
                                    player.togglePlayPause()
                                } else {
                                    let list = !vm.recent.isEmpty ? vm.recent : (!vm.recentlyAdded.isEmpty ? vm.recentlyAdded : [hero])
                                    let idx = list.firstIndex(where: { $0.id == hero.id }) ?? 0
                                    player.play(songs: list, startIndex: idx, source: "Home")
                                }
                            } label: {
                                HStack(spacing: 6) {
                                    Image(systemName: isHeroPlaying ? "pause.fill" : "play.fill")
                                        .font(.system(size: 13, weight: .bold))
                                    Text(isHeroPlaying ? "Pause" : "Play")
                                        .font(.system(size: 14, weight: .bold))
                                }
                                .foregroundStyle(theme.onAccent)
                                .padding(.horizontal, 18)
                                .padding(.vertical, 8)
                                .background(theme.accent, in: Capsule())
                                .shadow(color: theme.accent.opacity(0.45), radius: 10, x: 0, y: 4)
                            }
                            .buttonStyle(ScalePressStyle())
                            .padding(.top, 2)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(16)
                    .background(
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .fill(
                                LinearGradient(
                                    colors: [theme.accent.opacity(0.22), Color.white.opacity(0.08)],
                                    startPoint: .topLeading,
                                    endPoint: .bottomTrailing
                                )
                            )
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .stroke(Color.white.opacity(0.14), lineWidth: 1)
                    )
                    .padding(.horizontal, 22)
                    .onTapGesture {
                        if isCurrent {
                            vm.showPlayer = true
                        } else {
                            let list = !vm.recent.isEmpty ? vm.recent : (!vm.recentlyAdded.isEmpty ? vm.recentlyAdded : [hero])
                            let idx = list.firstIndex(where: { $0.id == hero.id }) ?? 0
                            player.play(songs: list, startIndex: idx, source: "Home")
                        }
                    }
                }

                // Quick Access 2-Column Glass Grid
                quickAccessGrid
                    .padding(.horizontal, 22)

                // Wrapped Banner
                if vm.wrappedYear != nil {
                    Button {
                        vm.navigate(to: .wrapped)
                    } label: {
                        HStack(spacing: 14) {
                            Image(systemName: "sparkles")
                                .font(.system(size: 20, weight: .bold))
                                .foregroundStyle(theme.accent)
                                .frame(width: 44, height: 44)
                                .background(theme.accent.opacity(0.20), in: Circle())
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Your Soundly Wrapped")
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundStyle(.white)
                                Text("See what you listened to most, as a story.")
                                    .font(.system(size: 13))
                                    .foregroundStyle(Color.white.opacity(0.72))
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .foregroundStyle(Color.white.opacity(0.72))
                        }
                        .padding(14)
                        .background(
                            RoundedRectangle(cornerRadius: 20, style: .continuous)
                                .fill(
                                    LinearGradient(
                                        colors: [theme.accent.opacity(0.22), Color.white.opacity(0.08)],
                                        startPoint: .leading,
                                        endPoint: .trailing
                                    )
                                )
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 20, style: .continuous)
                                .stroke(Color.white.opacity(0.14), lineWidth: 1)
                        )
                    }
                    .buttonStyle(ScalePressStyle())
                    .padding(.horizontal, 22)
                }

                // Because you played A
                if let simA = vm.similarA, !simA.songs.isEmpty {
                    songShelf(title: "Because you played \(simA.seed.title)", songs: simA.songs)
                }

                // Recently Played
                if !vm.recent.isEmpty {
                    songShelf(title: "Recently played", songs: vm.recent, actionTitle: "See all") {
                        vm.navigate(to: .history)
                    }
                }

                // Because you played B
                if let simB = vm.similarB, !simB.songs.isEmpty {
                    songShelf(title: "Because you played \(simB.seed.title)", songs: simB.songs)
                }

                // Mixes for now
                if !vm.moodMixes.isEmpty {
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Mixes for now")
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                            .padding(.horizontal, 22)

                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: 14) {
                                ForEach(vm.moodMixes) { mix in
                                    Button {
                                        Haptics.light()
                                        player.play(songs: mix.songs, startIndex: 0, source: mix.title)
                                    } label: {
                                        VStack(alignment: .leading, spacing: 8) {
                                            PlaylistMosaicCover(
                                                covers: mix.songs.prefix(4).filter { $0.hasThumb }.map(\.id),
                                                hue: mix.hue,
                                                size: 148,
                                                cornerRadius: 20
                                            )
                                            Text(mix.title)
                                                .font(.system(size: 15, weight: .semibold))
                                                .foregroundStyle(theme.onSurface)
                                                .lineLimit(1)
                                            Text("\(mix.songs.count) songs")
                                                .font(.system(size: 12, design: .monospaced))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                        }
                                        .frame(width: 148)
                                    }
                                    .buttonStyle(ScalePressStyle())
                                }
                            }
                            .padding(.horizontal, 22)
                        }
                    }
                }

                // Made for you (Playlists)
                if !vm.playlists.isEmpty {
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Text("Made for you")
                                .font(.system(size: 20, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                            Spacer()
                            Button("See all") { vm.selectedTab = .library }
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(theme.accent)
                        }
                        .padding(.horizontal, 22)

                        ScrollView(.horizontal, showsIndicators: false) {
                            LazyHStack(spacing: 14) {
                                ForEach(vm.playlists) { pl in
                                    Button {
                                        vm.navigate(to: .playlist(id: pl.id))
                                    } label: {
                                        VStack(alignment: .leading, spacing: 8) {
                                            PlaylistMosaicCover(covers: pl.covers, hue: pl.hue, size: 148, cornerRadius: 20)
                                            Text(pl.title)
                                                .font(.system(size: 15, weight: .semibold))
                                                .foregroundStyle(theme.onSurface)
                                                .lineLimit(1)
                                            Text(pl.description.isEmpty ? "\(pl.songCount) songs" : pl.description)
                                                .font(.system(size: 12))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                                .lineLimit(1)
                                        }
                                        .frame(width: 148)
                                    }
                                    .buttonStyle(ScalePressStyle())
                                }
                            }
                            .padding(.horizontal, 22)
                        }
                    }
                }

                // Friends listening now
                if !deviceLink.friendsNow.isEmpty {
                    FriendsListeningPanelView(friends: deviceLink.friendsNow)
                        .padding(.horizontal, 22)
                }

                // Recently added
                if !vm.recentlyAdded.isEmpty {
                    songShelf(title: "Recently added", songs: vm.recentlyAdded)
                }

                if !vm.isLoadingHome && vm.recent.isEmpty && vm.recentlyAdded.isEmpty {
                    EmptyStateView(
                        icon: "music.note.house",
                        title: "Your library is empty",
                        message: "Search for songs or request tracks from YouTube to get started.",
                        buttonTitle: "Explore Search"
                    ) {
                        vm.selectedTab = .search
                    }
                }
            }
            .padding(.bottom, 165)
        }
        .refreshable {
            await vm.refreshAll()
        }
    }

    private var quickAccessGrid: some View {
        let cols = [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)]
        return LazyVGrid(columns: cols, spacing: 10) {
            Button {
                vm.navigate(to: .playlist(id: "liked"))
            } label: {
                HStack(spacing: 10) {
                    ZStack {
                        LinearGradient(colors: [Color(hex: "#FF6B4A"), Color(hex: "#D9385A")], startPoint: .topLeading, endPoint: .bottomTrailing)
                        Image(systemName: "heart.fill")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(.white)
                    }
                    .frame(width: 52, height: 52)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Liked Songs")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                        Text("\(vm.likedSongs.count) songs")
                            .font(.system(size: 12))
                            .foregroundStyle(Color.white.opacity(0.68))
                            .lineLimit(1)
                    }
                    Spacer(minLength: 4)
                }
                .padding(8)
                .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color.white.opacity(0.08)))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(Color.white.opacity(0.14), lineWidth: 1))
            }
            .buttonStyle(ScalePressStyle())

            ForEach(vm.playlists.prefix(5)) { pl in
                Button {
                    vm.navigate(to: .playlist(id: pl.id))
                } label: {
                    HStack(spacing: 10) {
                        PlaylistMosaicCover(covers: pl.covers, hue: pl.hue, size: 52, cornerRadius: 10)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(pl.title)
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(.white)
                                .lineLimit(1)
                            Text("\(pl.songCount) songs")
                                .font(.system(size: 12))
                                .foregroundStyle(Color.white.opacity(0.68))
                                .lineLimit(1)
                        }
                        Spacer(minLength: 4)
                    }
                    .padding(8)
                    .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color.white.opacity(0.08)))
                    .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(Color.white.opacity(0.14), lineWidth: 1))
                }
                .buttonStyle(ScalePressStyle())
            }
        }
    }

    private func songShelf(title: String, songs: [Song], actionTitle: String? = nil, action: (() -> Void)? = nil) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(title)
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(theme.onSurface)
                    .lineLimit(1)
                Spacer()
                if let actionTitle, let action {
                    Button(actionTitle, action: action)
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(theme.accent)
                }
            }
            .padding(.horizontal, 22)

            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: 14) {
                    ForEach(Array(songs.enumerated()), id: \.element.id) { idx, song in
                        VStack(alignment: .leading, spacing: 8) {
                            CoverArtView(song: song, size: 144, cornerRadius: 20)
                            Text(song.title)
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                            Text(song.artist)
                                .font(.system(size: 12))
                                .foregroundStyle(theme.onSurfaceMuted)
                                .lineLimit(1)
                        }
                        .frame(width: 144)
                        .contentShape(Rectangle())
                        .onTapGesture {
                            Haptics.light()
                            player.play(songs: songs, startIndex: idx, source: title)
                        }
                        .onLongPressGesture {
                            Haptics.medium()
                            vm.openOptions(for: song)
                        }
                    }
                }
                .padding(.horizontal, 22)
            }
        }
    }
}

struct FriendsListeningPanelView: View {
    @EnvironmentObject var theme: ThemeManager
    let friends: [FriendActivity]

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Friends listening now")
                .font(.system(size: 20, weight: .bold))
                .foregroundStyle(theme.onSurface)

            VStack(spacing: 10) {
                ForEach(friends) { f in
                    HStack(spacing: 12) {
                        AvatarView(name: f.name, urlString: f.avatarUrl, size: 42)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(f.name)
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                            if let t = f.songTitle {
                                Text("\(t) · \(f.songArtist ?? "")")
                                    .font(.system(size: 13))
                                    .foregroundStyle(theme.onSurfaceMuted)
                                    .lineLimit(1)
                            } else {
                                Text("Online")
                                    .font(.system(size: 13))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                        }
                        Spacer()
                        if f.playing {
                            Image(systemName: "waveform")
                                .foregroundStyle(theme.accent)
                        }
                    }
                    .padding(12)
                    .plainCard(cornerRadius: 16)
                }
            }
        }
    }
}

// MARK: - 2. Search Tab

struct SearchTabView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @ObservedObject var session = SessionStore.shared

    var body: some View {
        VStack(spacing: 0) {
            // Pinned Header + Search Field (never scrolls under status bar clock)
            VStack(spacing: 12) {
                HStack {
                    Text("Search")
                        .font(.system(size: 32, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    Spacer()
                    Button {
                        vm.navigate(to: .requests)
                    } label: {
                        Image(systemName: "text.badge.checkmark")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 40, height: 40)
                            .soundlyGlass(in: Circle())
                    }
                    Button {
                        vm.presentActionSheet(GlassActionSheetConfig(
                            title: "Search options",
                            subtitle: "Library & YouTube",
                            artworkIcon: "magnifyingglass",
                            sections: [
                                GlassActionSection(items: [
                                    GlassActionItem(title: "My requests", icon: "text.badge.checkmark") { vm.navigate(to: .requests) },
                                    GlassActionItem(title: "Clear recent searches", icon: "trash", destructive: true, requiresConfirmation: true) { session.searchHistory = [] }
                                ])
                            ]
                        ))
                    } label: {
                        Image(systemName: "ellipsis")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 40, height: 40)
                            .soundlyGlass(in: Circle())
                    }
                }
                .padding(.horizontal, 22)
                .padding(.top, 8)

                // Search Field (Liquid Glass)
                HStack(spacing: 10) {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(theme.onSurfaceMuted)
                    TextField("Songs, artists, or YouTube...", text: Binding(
                        get: { vm.searchQuery },
                        set: { vm.updateSearch($0) }
                    ))
                    .foregroundStyle(theme.onSurface)
                    .autocorrectionDisabled()
                    .submitLabel(.search)
                    .onSubmit {
                        vm.recordSearchHistory(vm.searchQuery)
                    }
                    if !vm.searchQuery.isEmpty {
                        Button {
                            vm.updateSearch("")
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(theme.onSurfaceMuted)
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .soundlyGlass(in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                .padding(.horizontal, 22)
            }
            .padding(.bottom, 12)

            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 20) {
                    if vm.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        idleSearchContent
                    } else {
                        activeSearchContent
                    }
                }
                .padding(.top, 4)
                .padding(.bottom, 140)
            }
            .clipped()
        }
    }

    private var idleSearchContent: some View {
        VStack(alignment: .leading, spacing: 24) {
            if !session.searchHistory.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text("Recent searches")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Spacer()
                        Button("Clear all") { session.searchHistory = [] }
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(theme.accent)
                    }
                    ForEach(session.searchHistory, id: \.self) { term in
                        HStack {
                            Image(systemName: "clock.arrow.circlepath")
                                .foregroundStyle(theme.onSurfaceMuted)
                            Text(term)
                                .font(.system(size: 15))
                                .foregroundStyle(theme.onSurface)
                            Spacer()
                            Button {
                                session.searchHistory.removeAll { $0 == term }
                            } label: {
                                Image(systemName: "xmark")
                                    .font(.system(size: 13))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                        }
                        .padding(.vertical, 6)
                        .contentShape(Rectangle())
                        .onTapGesture {
                            vm.updateSearch(term)
                        }
                    }
                }
                .padding(.horizontal, 22)
            }

            if !vm.categories.isEmpty {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Browse genres")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                        .padding(.horizontal, 22)

                    let cols = [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)]
                    LazyVGrid(columns: cols, spacing: 12) {
                        ForEach(vm.categories) { cat in
                            Button {
                                vm.navigate(to: .category(label: cat.label, hue: cat.hue))
                            } label: {
                                HStack(spacing: 10) {
                                    Circle()
                                        .fill(Color(hue: Double(cat.hue) / 360.0, saturation: 0.7, brightness: 0.85))
                                        .frame(width: 10, height: 10)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(cat.label)
                                            .font(.system(size: 15, weight: .semibold))
                                            .foregroundStyle(theme.onSurface)
                                            .lineLimit(1)
                                        Text("\(cat.count) songs")
                                            .font(.system(size: 12, design: .monospaced))
                                            .foregroundStyle(theme.onSurfaceMuted)
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 12))
                                        .foregroundStyle(theme.onSurfaceMuted)
                                }
                                .padding(14)
                                .plainCard(cornerRadius: 16)
                            }
                            .buttonStyle(ScalePressStyle())
                        }
                    }
                    .padding(.horizontal, 22)
                }
            }
        }
    }

    private var activeSearchContent: some View {
        VStack(alignment: .leading, spacing: 20) {
            if !vm.suggestions.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(vm.suggestions.prefix(6), id: \.self) { sug in
                            Button {
                                vm.updateSearch(sug)
                                vm.recordSearchHistory(sug)
                            } label: {
                                Label(sug, systemImage: "magnifyingglass")
                                    .font(.system(size: 13, weight: .medium))
                                    .foregroundStyle(theme.onSurface)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .liquidGlass(cornerRadius: 14)
                            }
                        }
                    }
                    .padding(.horizontal, 22)
                }
            }

            // Library Matches
            VStack(alignment: .leading, spacing: 10) {
                Text("In your library")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundStyle(theme.onSurface)
                if vm.searchSongs.isEmpty {
                    Text("No songs match that yet.")
                        .font(.system(size: 14))
                        .foregroundStyle(theme.onSurfaceMuted)
                } else {
                    ForEach(Array(vm.searchSongs.enumerated()), id: \.element.id) { idx, song in
                        SongRowView(song: song, subtitle: "\(song.artist) · Song") {
                            vm.recordSearchHistory(vm.searchQuery)
                            player.play(songs: vm.searchSongs, startIndex: idx, source: "Search")
                        } onMore: {
                            vm.openOptions(for: song)
                        }
                    }
                }
            }
            .padding(.horizontal, 22)

            // YouTube Results
            if vm.isLive {
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text("More from YouTube")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        if vm.ytLoading {
                            ProgressView().tint(theme.accent).scaleEffect(0.8)
                        }
                    }

                    if let err = vm.ytError {
                        Text(err)
                            .font(.system(size: 13))
                            .foregroundStyle(.red.opacity(0.85))
                    } else if !vm.ytLoading && vm.ytResults.isEmpty {
                        Text("YouTube found nothing for “\(vm.searchQuery)”.")
                            .font(.system(size: 14))
                            .foregroundStyle(theme.onSurfaceMuted)
                    } else {
                        let inJam = JamService.shared.state != nil
                        ForEach(vm.ytResults) { yt in
                            let notInLibrary = yt.songId == nil
                            let requested = yt.requestStatus != nil
                            HStack(spacing: 12) {
                                CoverArtView(song: yt.toSong(), size: 48, cornerRadius: 10)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(yt.title)
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundStyle(theme.onSurface)
                                        .lineLimit(1)
                                    HStack(spacing: 6) {
                                        Text("\(yt.channel) · \(formatTime(yt.durationSec))")
                                            .font(.system(size: 12, design: .monospaced))
                                            .foregroundStyle(theme.onSurfaceMuted)
                                            .lineLimit(1)
                                        if inJam && notInLibrary {
                                            Text("Not in Jam")
                                                .font(.system(size: 10, weight: .semibold))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                                .padding(.horizontal, 6)
                                                .padding(.vertical, 2)
                                                .background(theme.surfaceHigh, in: Capsule())
                                        }
                                    }
                                }
                                Spacer()
                                if inJam && notInLibrary {
                                    Button(requested ? "Requested" : "Request") {
                                        if !requested { vm.requestYouTubeSong(yt) }
                                    }
                                    .disabled(requested)
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundStyle(requested ? theme.onSurfaceMuted : theme.onAccent)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(requested ? theme.surfaceHigh : theme.accent, in: Capsule())
                                } else if !inJam && session.showRequestButton && vm.user.role != "listener" && notInLibrary {
                                    Button(requested ? "Requested" : "Request") {
                                        if !requested { vm.requestYouTubeSong(yt) }
                                    }
                                    .disabled(requested)
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundStyle(requested ? theme.onSurfaceMuted : theme.onAccent)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(requested ? theme.surfaceHigh : theme.accent, in: Capsule())
                                }
                                Button {
                                    vm.openOptions(for: yt.toSong())
                                } label: {
                                    Image(systemName: "ellipsis")
                                        .foregroundStyle(theme.onSurfaceMuted)
                                        .frame(width: 30, height: 30)
                                }
                            }
                            .contentShape(Rectangle())
                            .onTapGesture {
                                vm.recordSearchHistory(vm.searchQuery)
                                if inJam && notInLibrary {
                                    vm.say("YouTube songs can't play in Jam — tap Request to save to library")
                                } else {
                                    player.playSingle(yt.toSong(), source: "YouTube")
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }
                }
                .padding(.horizontal, 22)
            }
        }
    }
}

// MARK: - 3. Library Tab

struct LibraryTabView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var session = SessionStore.shared
    @ObservedObject var offline = OfflineManager.shared
    @State private var fabExpanded = false
    @State private var showBlendPicker = false
    @AppStorage("lib_my_open") private var myPlaylistsOpen = true
    @AppStorage("lib_pub_open") private var publicPlaylistsOpen = true

    private var sortedPlaylists: [Playlist] {
        switch session.libSort {
        case "az": return vm.playlists.sorted { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending }
        case "count": return vm.playlists.sorted { $0.songCount > $1.songCount }
        default: return vm.playlists
        }
    }

    private var myPlaylists: [Playlist] {
        sortedPlaylists.filter { $0.isOwner || !$0.isPublic }
    }

    private var publicPlaylists: [Playlist] {
        sortedPlaylists.filter { !$0.isOwner && $0.isPublic }
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 18) {
                    // Header
                    HStack {
                        Text("Library")
                            .font(.system(size: 32, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Spacer()
                        Button { vm.selectedTab = .search } label: {
                            Image(systemName: "magnifyingglass")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 40, height: 40)
                                .liquidGlass(cornerRadius: 20)
                        }
                        Button {
                            vm.presentActionSheet(GlassActionSheetConfig(
                                title: "Library options",
                                subtitle: "\(vm.playlists.count) playlists",
                                artworkIcon: "music.note.list",
                                sections: [
                                    GlassActionSection(items: [
                                        GlassActionItem(title: "Sort: recently added", icon: "clock") { session.libSort = "recent" },
                                        GlassActionItem(title: "Sort: A to Z", icon: "textformat.abc") { session.libSort = "az" },
                                        GlassActionItem(title: "Sort: most songs", icon: "number") { session.libSort = "count" },
                                        GlassActionItem(title: session.libGrid ? "Show as list" : "Show as grid", icon: session.libGrid ? "list.bullet" : "square.grid.2x2") { session.libGrid.toggle() }
                                    ]),
                                    GlassActionSection(items: [
                                        GlassActionItem(title: "Create playlist", icon: "text.badge.plus") { vm.showCreatePlaylist = true },
                                        GlassActionItem(title: "Import YouTube playlist", icon: "play.rectangle") { vm.showImportYT = true },
                                        GlassActionItem(title: "Import Spotify playlist", icon: "square.and.arrow.down") { vm.showImportSpotify = true }
                                    ])
                                ]
                            ))
                        } label: {
                            Image(systemName: "ellipsis")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 40, height: 40)
                                .soundlyGlass(in: Circle())
                        }
                    }
                    .padding(.horizontal, 22)
                    .padding(.top, 12)

                    // Quick Chips
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 10) {
                            chipButton("Artists", icon: "person.2.fill") { vm.navigate(to: .artists) }
                            chipButton("History", icon: "clock.fill") { vm.navigate(to: .history) }
                            chipButton("Requests", icon: "text.badge.checkmark") { vm.navigate(to: .requests) }
                            chipButton("Blend", icon: "sparkles.rectangle.stack") { showBlendPicker = true }
                            if vm.wrappedYear != nil {
                                chipButton("Wrapped", icon: "sparkles") { vm.navigate(to: .wrapped) }
                            }
                        }
                        .padding(.horizontal, 22)
                    }

                    // Downloads Card
                    Button { vm.navigate(to: .storage) } label: {
                        HStack(spacing: 14) {
                            Image(systemName: "arrow.down.circle.fill")
                                .font(.system(size: 24))
                                .foregroundStyle(theme.accent)
                                .frame(width: 48, height: 48)
                                .background(theme.accent.opacity(0.15), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Downloads")
                                    .font(.system(size: 16, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                Text("\(offline.savedSongs.count) offline songs · \(formatBytes(offline.usedBytes))")
                                    .font(.system(size: 12, design: .monospaced))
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

                    // Liked Songs Card
                    Button { vm.navigate(to: .playlist(id: "liked")) } label: {
                        HStack(spacing: 14) {
                            ZStack {
                                LinearGradient(colors: [Color(hex: "#FF6B4A"), Color(hex: "#D9385A")], startPoint: .topLeading, endPoint: .bottomTrailing)
                                Image(systemName: "heart.fill")
                                    .font(.system(size: 20, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                            .frame(width: 48, height: 48)
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))

                            VStack(alignment: .leading, spacing: 2) {
                                Text("Liked Songs")
                                    .font(.system(size: 16, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                Text("\(vm.likedSongs.count) songs")
                                    .font(.system(size: 12, design: .monospaced))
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

                    // Collapsible My playlists + Public playlists
                    if sortedPlaylists.isEmpty {
                        Text("My playlists")
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                            .padding(.horizontal, 22)
                        EmptyStateView(
                            icon: "music.note.list",
                            title: "No playlists yet",
                            message: "Create a playlist or import one from YouTube or Spotify.",
                            buttonTitle: "New playlist"
                        ) {
                            vm.showCreatePlaylist = true
                        }
                    } else {
                        Button {
                            withAnimation(.easeInOut(duration: 0.2)) { myPlaylistsOpen.toggle() }
                        } label: {
                            HStack {
                                Text("My playlists (\(myPlaylists.count))")
                                    .font(.system(size: 20, weight: .bold))
                                    .foregroundStyle(theme.onSurface)
                                Spacer()
                                Image(systemName: myPlaylistsOpen ? "chevron.up" : "chevron.down")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                            .padding(.horizontal, 22)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)

                        if myPlaylistsOpen {
                            playlistCollectionView(myPlaylists, subtitlePrefix: "Playlist")
                        }

                        if !publicPlaylists.isEmpty {
                            Button {
                                withAnimation(.easeInOut(duration: 0.2)) { publicPlaylistsOpen.toggle() }
                            } label: {
                                HStack {
                                    Text("Public playlists (\(publicPlaylists.count))")
                                        .font(.system(size: 20, weight: .bold))
                                        .foregroundStyle(theme.onSurface)
                                    Spacer()
                                    Image(systemName: publicPlaylistsOpen ? "chevron.up" : "chevron.down")
                                        .font(.system(size: 14, weight: .semibold))
                                        .foregroundStyle(theme.onSurfaceMuted)
                                }
                                .padding(.horizontal, 22)
                                .padding(.top, 8)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)

                            if publicPlaylistsOpen {
                                playlistCollectionView(publicPlaylists, subtitlePrefix: "Public")
                            }
                        }
                    }
                }
                .padding(.bottom, 170)
            }
            .sheet(isPresented: $showBlendPicker) {
                BlendFriendPickerSheet()
            }

            // Expandable FAB
            VStack(alignment: .trailing, spacing: 10) {
                if fabExpanded {
                    Button {
                        fabExpanded = false
                        vm.showCreatePlaylist = true
                    } label: {
                        Label("New playlist", systemImage: "text.badge.plus")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)
                            .liquidGlass(cornerRadius: 20, opacity: 0.92)
                    }
                    Button {
                        fabExpanded = false
                        vm.showImportYT = true
                    } label: {
                        Label("Import", systemImage: "square.and.arrow.down")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 10)
                            .liquidGlass(cornerRadius: 20, opacity: 0.92)
                    }
                }

                Button {
                    Haptics.light()
                    withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
                        fabExpanded.toggle()
                    }
                } label: {
                    Image(systemName: fabExpanded ? "xmark" : "plus")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundStyle(theme.onAccent)
                        .frame(width: 54, height: 54)
                        .background(theme.accent, in: Circle())
                        .shadow(color: theme.accent.opacity(0.4), radius: 12, y: 4)
                }
                .buttonStyle(ScalePressStyle())
            }
            .padding(.trailing, 20)
            .padding(.bottom, 152)
        }
    }

    private func chipButton(_ title: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Label(title, systemImage: icon)
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(theme.onSurface)
                .padding(.horizontal, 14)
                .padding(.vertical, 9)
                .liquidGlass(cornerRadius: 16)
        }
        .buttonStyle(ScalePressStyle())
    }

    @ViewBuilder
    private func playlistCollectionView(_ items: [Playlist], subtitlePrefix: String) -> some View {
        if session.libGrid {
            let cols = [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)]
            LazyVGrid(columns: cols, spacing: 16) {
                ForEach(items) { pl in
                    Button { vm.navigate(to: .playlist(id: pl.id)) } label: {
                        VStack(alignment: .leading, spacing: 8) {
                            PlaylistMosaicCover(covers: pl.covers, hue: pl.hue, size: 160, cornerRadius: 20)
                            Text(pl.title)
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                            Text("\(subtitlePrefix) · \(pl.songCount)")
                                .font(.system(size: 12, design: .monospaced))
                                .foregroundStyle(theme.onSurfaceMuted)
                        }
                    }
                    .buttonStyle(ScalePressStyle())
                }
            }
            .padding(.horizontal, 22)
        } else {
            VStack(spacing: 10) {
                ForEach(items) { pl in
                    Button { vm.navigate(to: .playlist(id: pl.id)) } label: {
                        HStack(spacing: 12) {
                            PlaylistMosaicCover(covers: pl.covers, hue: pl.hue, size: 54, cornerRadius: 12)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(pl.title)
                                    .font(.system(size: 15, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                Text("\(subtitlePrefix) · \(pl.songCount) songs")
                                    .font(.system(size: 12, design: .monospaced))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(theme.onSurfaceMuted)
                        }
                        .padding(10)
                        .liquidGlass(cornerRadius: 16)
                    }
                    .buttonStyle(ScalePressStyle())
                }
            }
            .padding(.horizontal, 22)
        }
    }
}

struct BlendFriendPickerSheet: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss
    @State private var friends: [FriendUser] = []
    @State private var loading = true
    @State private var creating = false

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("Create a Blend")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    Spacer()
                    Button("Close") { dismiss() }
                        .foregroundStyle(theme.accent)
                }
                .padding(.top, 16)

                Text("Pick a friend to mix both of your top and liked songs into a shared 50-song playlist.")
                    .font(.system(size: 13))
                    .foregroundStyle(theme.onSurfaceMuted)

                if loading {
                    ProgressView().tint(theme.accent).frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if friends.isEmpty {
                    Text("Follow a friend first to create a Blend.")
                        .font(.system(size: 14))
                        .foregroundStyle(theme.onSurfaceMuted)
                        .padding(.top, 20)
                    Spacer()
                } else {
                    ScrollView {
                        VStack(spacing: 10) {
                            ForEach(friends) { f in
                                Button {
                                    guard !creating else { return }
                                    creating = true
                                    Task {
                                        if let pid = try? await APIClient.shared.createBlendPlaylist(userId: f.id) {
                                            await vm.refreshPlaylists()
                                            dismiss()
                                            vm.navigate(to: .playlist(id: pid))
                                        } else {
                                            vm.say("Could not create Blend")
                                            creating = false
                                        }
                                    }
                                } label: {
                                    HStack(spacing: 12) {
                                        AvatarView(name: f.name, urlString: f.avatarUrl, size: 42)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(f.name)
                                                .font(.system(size: 15, weight: .semibold))
                                                .foregroundStyle(theme.onSurface)
                                            Text(f.mutual ? "Mutual friend" : "Following")
                                                .font(.system(size: 12))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                        }
                                        Spacer()
                                        Image(systemName: "sparkles")
                                            .foregroundStyle(theme.accent)
                                    }
                                    .padding(12)
                                    .liquidGlass(cornerRadius: 14)
                                }
                                .buttonStyle(ScalePressStyle())
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 20)
        }
        .task {
            loading = true
            friends = (try? await APIClient.shared.friends()) ?? []
            loading = false
        }
    }
}

// MARK: - 4. Jam Tab

struct JamTabView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var jam = JamService.shared
    @State private var joinCode = ""
    @State private var activeTab = 0 // 0 = Queue, 1 = Chat, 2 = Members
    @State private var chatDraft = ""
    @State private var kickTarget: JamMember? = nil

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 20) {
                HStack {
                    Text("Jam")
                        .font(.system(size: 32, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    Spacer()
                    Button {
                        if let st = jam.state {
                            let isHost = st.hostId != nil && st.hostId == vm.user.id
                            var items: [GlassActionItem] = []
                            if isHost {
                                items.append(GlassActionItem(title: st.locked ? "Unlock room" : "Lock room", icon: st.locked ? "lock.open" : "lock") {
                                    jam.setHostLock(!st.locked)
                                })
                                items.append(GlassActionItem(title: st.hostOnlySkip ? "Allow everyone to skip" : "Host-only skip", icon: "forward.end") {
                                    jam.setHostOnlySkip(!st.hostOnlySkip)
                                })
                            }
                            items.append(GlassActionItem(title: "Copy code (\(st.code))", icon: "doc.on.doc") {
                                UIPasteboard.general.string = st.code
                                vm.toast("Code copied")
                            })
                            items.append(GlassActionItem(title: "Copy invite link", icon: "link") {
                                UIPasteboard.general.string = "\(APIClient.shared.baseURL)/room/\(st.code)"
                                vm.toast("Invite link copied")
                            })
                            items.append(GlassActionItem(title: "Jam notifications", icon: "bell") { vm.navigate(to: .notifications) })

                            vm.presentActionSheet(GlassActionSheetConfig(
                                title: "Jam · \(st.code)",
                                subtitle: "\(max(1, st.members.count)) listening",
                                artworkIcon: "person.2.wave.2.fill",
                                sections: [
                                    GlassActionSection(items: items),
                                    GlassActionSection(items: [
                                        GlassActionItem(title: "Leave Jam", icon: "rectangle.portrait.and.arrow.right", destructive: true, requiresConfirmation: true) {
                                            jam.leave()
                                        }
                                    ])
                                ]
                            ))
                        } else {
                            vm.presentActionSheet(GlassActionSheetConfig(
                                title: "Jam",
                                subtitle: "Listen together",
                                artworkIcon: "person.2.wave.2.fill",
                                sections: [
                                    GlassActionSection(items: [
                                        GlassActionItem(title: "Start a Jam", icon: "play.circle.fill") { Task { await jam.createAndJoin() } },
                                        GlassActionItem(title: "Jam notifications", icon: "bell") { vm.navigate(to: .notifications) }
                                    ])
                                ]
                            ))
                        }
                    } label: {
                        Image(systemName: "ellipsis")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 44, height: 44)
                            .contentShape(Circle())
                            .soundlyGlass(in: Circle(), interactive: false)
                    }
                    .buttonStyle(ScalePressStyle())
                }
                .padding(.horizontal, 22)
                .padding(.top, 12)

                if let st = jam.state {
                    let isHost = st.hostId != nil && st.hostId == vm.user.id
                    // Active Jam Session Card
                    VStack(spacing: 16) {
                        HStack {
                            Circle()
                                .fill(st.connected ? Color.green : Color.orange)
                                .frame(width: 8, height: 8)
                            Text(st.connected ? "Listening live · \(max(1, st.members.count)) people" : "Connecting…")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                            Spacer()
                            Text(st.code)
                                .font(.system(size: 13, weight: .bold, design: .monospaced))
                                .foregroundStyle(theme.accent)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(theme.accent.opacity(0.15), in: Capsule())
                        }

                        if st.queue.indices.contains(st.index) {
                            let cur = st.queue[st.index]
                            HStack(spacing: 12) {
                                CoverArtView(song: cur, size: 52, cornerRadius: 12)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(cur.title)
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundStyle(theme.onSurface)
                                        .lineLimit(1)
                                    Text("\(cur.artist) · Synced")
                                        .font(.system(size: 13))
                                        .foregroundStyle(theme.accent)
                                        .lineLimit(1)
                                }
                                Spacer()
                            }
                        }

                        HStack(spacing: 10) {
                            Button {
                                vm.showInviteSheet = true
                            } label: {
                                Label("Invite", systemImage: "person.badge.plus")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(theme.onAccent)
                                    .frame(maxWidth: .infinity, minHeight: 44)
                                    .background(theme.accent, in: Capsule())
                            }
                            .buttonStyle(ScalePressStyle())

                            Button {
                                jam.leave()
                            } label: {
                                Text("Leave")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(.red)
                                    .padding(.horizontal, 20)
                                    .frame(minHeight: 44)
                                    .liquidGlass(cornerRadius: 22)
                            }
                            .buttonStyle(ScalePressStyle())
                        }
                    }
                    .padding(18)
                    .liquidGlass(cornerRadius: 24)
                    .padding(.horizontal, 22)

                    // Segmented Tabs: Queue | Chat | Members
                    HStack(spacing: 4) {
                        let tabTitles = [
                            "Queue",
                            (jam.chatUnread > 0 && activeTab != 1) ? "Chat (\(jam.chatUnread))" : "Chat",
                            "Members (\(max(1, st.members.count)))"
                        ]
                        ForEach(0..<3, id: \.self) { idx in
                            let selected = activeTab == idx
                            Button {
                                Haptics.selection()
                                activeTab = idx
                                jam.chatOpen = (idx == 1)
                                if idx == 1 { jam.markChatRead() }
                            } label: {
                                Text(tabTitles[idx])
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundStyle(selected ? theme.onAccent : theme.onSurfaceMuted)
                                    .frame(maxWidth: .infinity, minHeight: 40)
                                    .background(selected ? theme.accent : Color.clear, in: Capsule())
                                    .contentShape(Capsule())
                            }
                            .buttonStyle(ScalePressStyle())
                        }
                    }
                    .padding(4)
                    .liquidGlass(cornerRadius: 24)
                    .padding(.horizontal, 22)

                    if activeTab == 0 {
                        // Shared Queue
                        HStack {
                            Text("Shared queue")
                                .font(.system(size: 19, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                            Spacer()
                            Button("+ Add track") { vm.showAddTrackSheet = true }
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(theme.accent)
                                .frame(minHeight: 44)
                        }
                        .padding(.horizontal, 22)

                        VStack(spacing: 6) {
                            ForEach(Array(st.queue.enumerated()), id: \.offset) { idx, song in
                                SongRowView(song: song, subtitle: "\(song.artist) · \(formatTime(song.durationSec))") {
                                    jam.jump(to: idx)
                                } onMore: {
                                    vm.openOptions(for: song)
                                }
                            }
                        }
                    } else if activeTab == 1 {
                        // Jam Chat
                        VStack(alignment: .leading, spacing: 10) {
                            if !vm.user.isPro && !vm.user.isAdmin {
                                Text("Jam chat is a Soundly Pro perk. Upgrade to send messages in Jam rooms.")
                                    .font(.system(size: 13))
                                    .foregroundStyle(theme.onSurfaceMuted)
                                    .padding(14)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .plainCard(cornerRadius: 16)
                            }
                            if jam.chatMessages.isEmpty {
                                Text("No messages yet. Say hi!")
                                    .font(.system(size: 14))
                                    .foregroundStyle(theme.onSurfaceMuted)
                                    .padding(.vertical, 8)
                            } else {
                                ForEach(jam.chatMessages, id: \.id) { (msg: JamChatMessage) in
                                    if msg.isSystem {
                                        Text(msg.text)
                                            .font(.system(size: 11, weight: .medium))
                                            .foregroundStyle(theme.onSurfaceMuted)
                                            .frame(maxWidth: .infinity, alignment: .center)
                                            .padding(.vertical, 2)
                                    } else {
                                        let isMine = msg.userId == vm.user.id || msg.userName == vm.user.name
                                        HStack(alignment: .bottom, spacing: 8) {
                                            if isMine { Spacer(minLength: 40) }
                                            if !isMine {
                                                AvatarView(name: msg.userName, urlString: msg.avatarUrl, size: 28)
                                            }
                                            VStack(alignment: isMine ? .trailing : .leading, spacing: 2) {
                                                if !isMine {
                                                    Text(msg.userName)
                                                        .font(.system(size: 11, weight: .bold))
                                                        .foregroundStyle(theme.accent)
                                                }
                                                Text(msg.text)
                                                    .font(.system(size: 14))
                                                    .foregroundStyle(isMine ? theme.onAccent : theme.onSurface)
                                                    .padding(.horizontal, 12)
                                                    .padding(.vertical, 8)
                                                    .background(isMine ? theme.accent : theme.surfaceHigh, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                            }
                                            if !isMine { Spacer(minLength: 40) }
                                        }
                                    }
                                }
                            }
                            HStack(spacing: 8) {
                                ForEach(["🔥", "❤️", "🎵", "👏", "😂"], id: \.self) { emo in
                                    Button {
                                        jam.sendChat(text: emo)
                                    } label: {
                                        Text(emo)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(theme.surfaceHigh, in: Capsule())
                                    }
                                    .buttonStyle(ScalePressStyle())
                                }
                            }
                            HStack(spacing: 8) {
                                TextField("Say something...", text: $chatDraft)
                                    .foregroundStyle(theme.onSurface)
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .background(theme.surfaceHigh, in: Capsule())
                                Button {
                                    let t = chatDraft.trimmingCharacters(in: .whitespacesAndNewlines)
                                    guard !t.isEmpty else { return }
                                    chatDraft = ""
                                    jam.sendChat(text: t)
                                } label: {
                                    Image(systemName: "paperplane.fill")
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundStyle(theme.onAccent)
                                        .frame(width: 44, height: 44)
                                        .background(theme.accent, in: Circle())
                                }
                                .buttonStyle(ScalePressStyle())
                            }
                        }
                        .padding(.horizontal, 22)
                    } else {
                        // Members List
                        VStack(spacing: 8) {
                            ForEach(st.members) { m in
                                let isMe = m.id == vm.user.id
                                let isMemberHost = st.hostId != nil && st.hostId == m.id
                                HStack(spacing: 12) {
                                    Button {
                                        if !isMe { vm.navigate(to: .friendProfile(m.id)) }
                                    } label: {
                                        HStack(spacing: 12) {
                                            AvatarView(name: m.name, urlString: m.avatarUrl, size: 42)
                                            HStack(spacing: 6) {
                                                Text(m.name)
                                                    .font(.system(size: 15, weight: .semibold))
                                                    .foregroundStyle(theme.onSurface)
                                                if isMe {
                                                    Text("(you)").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                                                }
                                                if isMemberHost {
                                                    Text("👑 Host").font(.system(size: 11, weight: .bold)).foregroundStyle(theme.accent)
                                                }
                                                if m.isPro {
                                                    Text("PRO").font(.system(size: 10, weight: .bold)).foregroundStyle(theme.accent)
                                                }
                                            }
                                            Spacer()
                                        }
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)

                                    if isHost && !isMe {
                                        Button("Kick") {
                                            kickTarget = m
                                        }
                                        .font(.system(size: 12, weight: .bold))
                                        .foregroundStyle(.red)
                                        .padding(.horizontal, 12)
                                        .frame(height: 36)
                                        .background(Color.red.opacity(0.15), in: Capsule())
                                        .buttonStyle(ScalePressStyle())
                                    }
                                }
                                .padding(12)
                                .plainCard(cornerRadius: 16)
                            }
                        }
                        .padding(.horizontal, 22)
                        .confirmationDialog(
                            "Remove \(kickTarget?.name ?? "member")?",
                            isPresented: Binding(get: { kickTarget != nil }, set: { if !$0 { kickTarget = nil } }),
                            titleVisibility: .visible
                        ) {
                            Button("Kick", role: .destructive) {
                                if let target = kickTarget {
                                    jam.kickMember(userId: target.id)
                                }
                                kickTarget = nil
                            }
                            Button("Cancel", role: .cancel) { kickTarget = nil }
                        }
                    }
                } else {
                    EmptyStateView(
                        icon: "person.2.wave.2.fill",
                        title: "Listen together",
                        message: "Start a live Jam room and sync playback with friends in real time.",
                        buttonTitle: "Start a Jam"
                    ) {
                        Task { await jam.createAndJoin() }
                    }

                    if let err = jam.error {
                        Text(err)
                            .font(.system(size: 13))
                            .foregroundStyle(.red)
                            .padding(.horizontal, 22)
                    }

                    // Join Field
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Join a friend's Jam")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        HStack(spacing: 10) {
                            TextField("6-CHAR CODE", text: $joinCode)
                                .font(.system(size: 16, weight: .bold, design: .monospaced))
                                .textInputAutocapitalization(.characters)
                                .autocorrectionDisabled()
                                .foregroundStyle(theme.onSurface)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 12)
                                .liquidGlass(cornerRadius: 14)
                            Button("Join") {
                                jam.join(code: joinCode)
                            }
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(theme.onAccent)
                            .padding(.horizontal, 20)
                            .padding(.vertical, 12)
                            .background(theme.accent, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                            .disabled(joinCode.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                        }
                    }
                    .padding(18)
                    .liquidGlass(cornerRadius: 20)
                    .padding(.horizontal, 22)

                    JamFriendsSectionView()
                        .padding(.horizontal, 22)
                }
            }
            .padding(.bottom, 200)
        }
    }
}

private struct JamFriendsSectionView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var jam = JamService.shared
    @ObservedObject var chat = ChatService.shared
    @State private var friends: [FriendUser] = []
    @State private var loading = true

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("Friends")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundStyle(theme.onSurface)
                Spacer()
                Button("Find") {
                    vm.showFriendsSheet = true
                }
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(theme.onSurface)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(theme.surfaceHigh, in: Capsule())
            }

            if !loading && friends.isEmpty {
                Text("Follow friends to chat or start a Jam together.")
                    .font(.system(size: 14))
                    .foregroundStyle(theme.onSurfaceMuted)
            }

            ForEach(friends) { f in
                let now = DeviceLinkService.shared.friendsNow.first(where: { $0.userId == f.id })
                let thread = chat.threads.first(where: { $0.userId == f.id })
                let unread = thread?.unread ?? 0
                HStack(spacing: 12) {
                    ZStack(alignment: .bottomTrailing) {
                        AvatarView(name: f.name, urlString: f.avatarUrl, size: 42)
                        if now != nil {
                            Circle()
                                .fill(theme.accent)
                                .frame(width: 11, height: 11)
                                .overlay(Circle().stroke(theme.background, lineWidth: 2))
                        }
                    }

                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            Text(f.name)
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                            if unread > 0 {
                                Text("\(unread)")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundStyle(theme.onAccent)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 1)
                                    .background(theme.accent, in: Capsule())
                            }
                        }
                        let sub: String = {
                            if let title = now?.songTitle {
                                return "\(title) · \(now?.songArtist ?? "")"
                            }
                            if let last = thread?.lastText, !last.isEmpty {
                                return last
                            }
                            return f.mutual ? "Mutual friend" : "Following"
                        }()
                        Text(sub)
                            .font(.system(size: 12))
                            .foregroundStyle(theme.onSurfaceMuted)
                            .lineLimit(1)
                    }

                    Spacer()

                    Button("Chat") {
                        vm.navigate(to: .chat(userId: f.id, name: f.name, avatarUrl: f.avatarUrl))
                    }
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(theme.onSurface)
                    .padding(.horizontal, 12)
                    .frame(height: 32)
                    .background(theme.surfaceHigh, in: Capsule())

                    Button("Jam") {
                        Task {
                            let curCode = jam.state?.code ?? ""
                            if let code = try? await APIClient.shared.inviteToJam(code: curCode, userId: f.id) {
                                if jam.state == nil { jam.join(code: code) }
                                vm.say("Invited \(f.name) to Jam")
                            } else {
                                vm.say("Could not send Jam invite")
                            }
                        }
                    }
                    .font(.system(size: 12, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .padding(.horizontal, 12)
                    .frame(height: 32)
                    .background(theme.accent, in: Capsule())
                }
                .padding(12)
                .liquidGlass(cornerRadius: 16)
                .contentShape(Rectangle())
                .onTapGesture {
                    vm.navigate(to: .chat(userId: f.id, name: f.name, avatarUrl: f.avatarUrl))
                }
            }
        }
        .task {
            loading = true
            friends = (try? await APIClient.shared.friends()) ?? []
            loading = false
            await chat.refreshThreads()
        }
    }
}
