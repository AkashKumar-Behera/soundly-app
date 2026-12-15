import SwiftUI

// MARK: - Artist Detail

struct ArtistDetailView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    let artistName: String
    @State private var songs: [Song] = []
    @State private var ytMore: [YtResult] = []
    @State private var loading = true

    private var info: ArtistInfo? {
        vm.artists.first { $0.name.caseInsensitiveCompare(artistName) == .orderedSame }
    }

    private var albums: [(album: String, cover: Song)] {
        var seen = Set<String>()
        var result: [(String, Song)] = []
        for s in songs where !s.album.isEmpty {
            if seen.insert(s.album).inserted {
                result.append((s.album, s))
            }
        }
        return result
    }

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 20) {
                    HStack {
                        PageHeaderView(title: artistName) { dismiss() }
                        ShareLink(item: "\(APIClient.shared.baseURL)/artist/\(artistName)") {
                            Image(systemName: "square.and.arrow.up")
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 40, height: 40)
                                .liquidGlass(cornerRadius: 20)
                        }
                        .padding(.trailing, 20)
                    }

                    VStack(spacing: 12) {
                        AvatarView(name: artistName, urlString: info?.imageUrl, size: 96)
                        Text(artistName)
                            .font(.system(size: 24, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Text("\(songs.count) songs in Soundly")
                            .font(.system(size: 13, design: .monospaced))
                            .foregroundStyle(theme.onSurfaceMuted)

                        HStack(spacing: 12) {
                            Button {
                                player.shuffle = true
                                player.play(songs: songs.shuffled(), startIndex: 0, source: artistName)
                            } label: {
                                Label("Shuffle", systemImage: "shuffle")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                    .padding(.horizontal, 20)
                                    .padding(.vertical, 11)
                                    .liquidGlass(cornerRadius: 22)
                            }
                            Button {
                                player.play(songs: songs, startIndex: 0, source: artistName)
                            } label: {
                                Label("Play", systemImage: "play.fill")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(theme.onAccent)
                                    .padding(.horizontal, 24)
                                    .padding(.vertical, 11)
                                    .background(theme.accent, in: Capsule())
                            }
                        }
                    }
                    .frame(maxWidth: .infinity)

                    if loading {
                        ProgressView().tint(theme.accent).frame(maxWidth: .infinity, minHeight: 120)
                    } else if songs.isEmpty {
                        EmptyStateView(icon: "music.mic", title: "No songs yet", message: "No songs by \(artistName) in the library yet.")
                    } else {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Popular")
                                .font(.system(size: 19, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                            ForEach(Array(songs.prefix(10).enumerated()), id: \.element.id) { idx, song in
                                SongRowView(song: song, subtitle: song.plays.isEmpty ? formatTime(song.durationSec) : "\(song.plays) plays", trackNumber: "\(idx + 1)") {
                                    player.play(songs: songs, startIndex: idx, source: artistName)
                                } onMore: {
                                    vm.openOptions(for: song)
                                }
                            }
                        }
                        .padding(.horizontal, 22)

                        if !albums.isEmpty {
                            VStack(alignment: .leading, spacing: 12) {
                                Text("Discography")
                                    .font(.system(size: 19, weight: .bold))
                                    .foregroundStyle(theme.onSurface)
                                let cols = [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)]
                                LazyVGrid(columns: cols, spacing: 14) {
                                    ForEach(albums, id: \.album) { item in
                                        Button {
                                            vm.navigate(to: .album(album: item.album, artist: artistName))
                                        } label: {
                                            VStack(alignment: .leading, spacing: 6) {
                                                CoverArtView(song: item.cover, size: 158, cornerRadius: 18)
                                                Text(item.album)
                                                    .font(.system(size: 14, weight: .semibold))
                                                    .foregroundStyle(theme.onSurface)
                                                    .lineLimit(1)
                                                Text("Album")
                                                    .font(.system(size: 12))
                                                    .foregroundStyle(theme.onSurfaceMuted)
                                            }
                                        }
                                        .buttonStyle(ScalePressStyle())
                                    }
                                }
                            }
                            .padding(.horizontal, 22)
                        }
                    }

                    if vm.isLive && vm.user.role != "listener" && !ytMore.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack {
                                Text("On YouTube")
                                    .font(.system(size: 19, weight: .bold))
                                    .foregroundStyle(theme.onSurface)
                                Spacer()
                                if let bid = info?.browseId {
                                    Button("Request all") {
                                        Task {
                                            _ = try? await APIClient.shared.requestArtist(browseId: bid, name: artistName, imageUrl: info?.imageUrl)
                                            vm.toast("Artist import requested")
                                        }
                                    }
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundStyle(theme.onAccent)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(theme.accent, in: Capsule())
                                }
                            }
                            ForEach(ytMore) { yt in
                                SongRowView(song: yt.toSong(), subtitle: "\(yt.channel) · \(formatTime(yt.durationSec))") {
                                    player.playSingle(yt.toSong(), source: "YouTube")
                                } onMore: {
                                    vm.openOptions(for: yt.toSong())
                                }
                            }
                        }
                        .padding(.horizontal, 22)
                    }
                }
                .padding(.bottom, 120)
            }
        }
        .task {
            loading = true
            if vm.isLive {
                songs = (try? await APIClient.shared.search(q: artistName))?.filter {
                    $0.artist.localizedCaseInsensitiveContains(artistName)
                } ?? []
                if let bid = info?.browseId {
                    ytMore = (try? await APIClient.shared.artistYoutubeSongs(browseId: bid)) ?? []
                }
            } else {
                songs = DemoCatalog.songs.filter { $0.artist.localizedCaseInsensitiveContains(artistName) }
            }
            loading = false
        }
    }
}

// MARK: - Album Detail

struct AlbumDetailView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    let albumName: String
    let artistName: String
    @State private var songs: [Song] = []
    @State private var loading = true

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 18) {
                    HStack {
                        PageHeaderView(title: albumName) { dismiss() }
                        Button {
                            vm.presentActionSheet(GlassActionSheetConfig(
                                title: albumName,
                                subtitle: "\(artistName) · \(songs.count) songs",
                                artworkSong: songs.first,
                                sections: [
                                    GlassActionSection(items: [
                                        GlassActionItem(title: "Go to artist", icon: "person") { vm.navigate(to: .artist(name: artistName)) },
                                        GlassActionItem(title: "Save all offline", icon: "arrow.down.circle") {
                                            Task {
                                                for s in songs { await OfflineManager.shared.download(s) }
                                                vm.toast("Saved album offline")
                                            }
                                        }
                                    ])
                                ]
                            ))
                        } label: {
                            Image(systemName: "ellipsis")
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 40, height: 40)
                                .soundlyGlass(in: Circle())
                        }
                        .padding(.trailing, 20)
                    }

                    CoverArtView(song: songs.first, size: 224, cornerRadius: 24)
                        .shadow(color: .black.opacity(0.45), radius: 22, y: 10)

                    VStack(spacing: 4) {
                        Text(albumName)
                            .font(.system(size: 22, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                        Text("\(artistName) · Album · \(songs.count) songs")
                            .font(.system(size: 13))
                            .foregroundStyle(theme.onSurfaceMuted)
                    }

                    HStack(spacing: 14) {
                        Button {
                            player.shuffle = true
                            player.play(songs: songs.shuffled(), startIndex: 0, source: albumName)
                        } label: {
                            Image(systemName: "shuffle")
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 46, height: 46)
                                .liquidGlass(cornerRadius: 23)
                        }
                        Button {
                            Task {
                                for s in songs { await OfflineManager.shared.download(s) }
                                vm.toast("Downloading album…")
                            }
                        } label: {
                            Image(systemName: "arrow.down.circle")
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 46, height: 46)
                                .liquidGlass(cornerRadius: 23)
                        }
                        Button {
                            player.play(songs: songs, startIndex: 0, source: albumName)
                        } label: {
                            Label("Play", systemImage: "play.fill")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(theme.onAccent)
                                .padding(.horizontal, 28)
                                .padding(.vertical, 12)
                                .background(theme.accent, in: Capsule())
                        }
                    }

                    if loading {
                        ProgressView().tint(theme.accent).padding(40)
                    } else {
                        VStack(spacing: 6) {
                            ForEach(Array(songs.enumerated()), id: \.element.id) { idx, song in
                                SongRowView(song: song, trackNumber: String(format: "%02d", idx + 1)) {
                                    player.play(songs: songs, startIndex: idx, source: albumName)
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
        .task {
            loading = true
            if vm.isLive {
                songs = (try? await APIClient.shared.search(q: albumName))?.filter {
                    $0.album.localizedCaseInsensitiveCompare(albumName) == .orderedSame
                } ?? []
            } else {
                songs = DemoCatalog.songs.filter { $0.album.localizedCaseInsensitiveCompare(albumName) == .orderedSame }
            }
            loading = false
        }
    }
}

// MARK: - Playlist Detail (Stitch Design + Drag-to-Reorder + Swipe Actions)

struct PlaylistDetailView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    let playlistId: String
    @State private var playlist: Playlist? = nil
    @State private var songs: [Song] = []
    @State private var loading = true
    @State private var editMode: EditMode = .inactive
    @State private var showRename = false
    @State private var renameText = ""
    @State private var showDeleteConfirm = false

    private var isLiked: Bool { playlistId == "liked" }
    private var canEdit: Bool { !isLiked && (playlist?.isOwner == true || vm.user.isAdmin) }

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            VStack(spacing: 0) {
                // Pinned Top Bar
                HStack {
                    PageHeaderView(title: isLiked ? "Liked Songs" : (playlist?.title ?? "Playlist")) { dismiss() }
                    if editMode == .active {
                        Button("Done") {
                            withAnimation { editMode = .inactive }
                            saveOrder()
                        }
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(theme.onAccent)
                        .padding(.horizontal, 14).padding(.vertical, 8)
                        .background(theme.accent, in: Capsule())
                        .padding(.trailing, 20)
                    } else {
                        Button {
                            var sections: [GlassActionSection] = [
                                GlassActionSection(items: [
                                    GlassActionItem(title: "Save all offline", icon: "arrow.down.circle") {
                                        Task {
                                            for s in songs { await OfflineManager.shared.download(s) }
                                            vm.toast("Saved playlist offline")
                                        }
                                    },
                                    GlassActionItem(title: "Add songs", icon: "plus.circle") {
                                        dismiss()
                                        vm.selectedTab = .search
                                    }
                                ])
                            ]
                            if canEdit {
                                sections.append(GlassActionSection(items: [
                                    GlassActionItem(title: "Rename", icon: "pencil") {
                                        renameText = playlist?.title ?? ""
                                        showRename = true
                                    },
                                    GlassActionItem(title: "Reorder songs", icon: "line.3.horizontal") {
                                        withAnimation { editMode = .active }
                                    },
                                    GlassActionItem(title: playlist?.isPublic == true ? "Make private" : "Make public", icon: playlist?.isPublic == true ? "lock" : "globe") {
                                        Task {
                                            let nextPub = !(playlist?.isPublic ?? false)
                                            try? await APIClient.shared.setPlaylistPublic(id: playlistId, isPublic: nextPub)
                                            playlist?.isPublic = nextPub
                                            vm.toast(nextPub ? "Playlist is now public" : "Playlist is now private")
                                        }
                                    }
                                ]))
                                sections.append(GlassActionSection(items: [
                                    GlassActionItem(title: "Delete playlist", icon: "trash", destructive: true, requiresConfirmation: true) {
                                        Task {
                                            try? await APIClient.shared.deletePlaylist(id: playlistId)
                                            await vm.refreshAll()
                                            dismiss()
                                        }
                                    }
                                ]))
                            }
                            vm.presentActionSheet(GlassActionSheetConfig(
                                title: isLiked ? "Liked Songs" : (playlist?.title ?? "Playlist"),
                                subtitle: "\(songs.count) songs",
                                artworkSong: songs.first,
                                artworkIcon: isLiked ? "heart.fill" : "music.note.list",
                                sections: sections
                            ))
                        } label: {
                            Image(systemName: "ellipsis")
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 40, height: 40)
                                .soundlyGlass(in: Circle())
                        }
                        .padding(.trailing, 20)
                    }
                }

                List {
                    // Header Hero Section
                    VStack(spacing: 16) {
                        if isLiked {
                            ZStack {
                                LinearGradient(colors: [Color(hex: "#FF6B4A"), Color(hex: "#D9385A")], startPoint: .topLeading, endPoint: .bottomTrailing)
                                Image(systemName: "heart.fill")
                                    .font(.system(size: 72))
                                    .foregroundStyle(.white)
                            }
                            .frame(width: 204, height: 204)
                            .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                        } else {
                            PlaylistMosaicCover(covers: playlist?.covers ?? [], hue: playlist?.hue ?? 14, size: 204, cornerRadius: 24)
                        }

                        VStack(spacing: 4) {
                            Text(isLiked ? "Liked Songs" : (playlist?.title ?? ""))
                                .font(.system(size: 22, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                            let totalSec = songs.reduce(0) { $0 + $1.durationSec }
                            Text("By \(isLiked ? vm.user.name : (playlist?.owner ?? vm.user.name)) · \(songs.count) songs · \(formatTime(totalSec))")
                                .font(.system(size: 13))
                                .foregroundStyle(theme.onSurfaceMuted)
                        }

                        HStack(spacing: 12) {
                            Button {
                                player.shuffle = true
                                player.play(songs: songs.shuffled(), startIndex: 0, source: isLiked ? "Liked Songs" : (playlist?.title ?? "Playlist"))
                            } label: {
                                Label("Shuffle", systemImage: "shuffle")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                    .padding(.horizontal, 20)
                                    .padding(.vertical, 11)
                                    .soundlyGlass(in: Capsule())
                            }
                            .buttonStyle(.plain)

                            Button {
                                player.play(songs: songs, startIndex: 0, source: isLiked ? "Liked Songs" : (playlist?.title ?? "Playlist"))
                            } label: {
                                Label("Play", systemImage: "play.fill")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(theme.onAccent)
                                    .padding(.horizontal, 26)
                                    .padding(.vertical, 11)
                                    .background(theme.accent, in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)

                    if loading {
                        ProgressView().tint(theme.accent)
                            .frame(maxWidth: .infinity, minHeight: 80)
                            .listRowBackground(Color.clear)
                            .listRowSeparator(.hidden)
                    } else if songs.isEmpty {
                        EmptyStateView(icon: "music.note.list", title: "No songs yet", message: "Add songs from Search to build this playlist.", buttonTitle: "Add songs") {
                            dismiss()
                            vm.selectedTab = .search
                        }
                        .listRowBackground(Color.clear)
                        .listRowSeparator(.hidden)
                    } else {
                        ForEach(Array(songs.enumerated()), id: \.element.id) { idx, song in
                            SongRowView(song: song) {
                                player.play(songs: songs, startIndex: idx, source: isLiked ? "Liked Songs" : (playlist?.title ?? "Playlist"))
                            } onMore: {
                                vm.openOptions(for: song)
                            }
                            .listRowBackground(Color.clear)
                            .listRowSeparator(.hidden)
                            .swipeActions(edge: .leading, allowsFullSwipe: true) {
                                Button {
                                    Haptics.light()
                                    player.addToQueue(song)
                                    vm.toast("Added to queue")
                                } label: {
                                    Label("Queue", systemImage: "text.append")
                                }
                                .tint(theme.accent)
                            }
                            .swipeActions(edge: .trailing, allowsFullSwipe: canEdit) {
                                if canEdit {
                                    Button(role: .destructive) {
                                        removeSong(song)
                                    } label: {
                                        Label("Remove", systemImage: "trash")
                                    }
                                }
                            }
                        }
                        .onMove { from, to in
                            guard canEdit else { return }
                            songs.move(fromOffsets: from, toOffset: to)
                            saveOrder()
                        }
                    }

                    Color.clear
                        .frame(height: 110)
                        .listRowBackground(Color.clear)
                        .listRowSeparator(.hidden)
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
                .environment(\.editMode, $editMode)
            }
        }
        .task { await load() }
        .alert("Rename playlist", isPresented: $showRename) {
            TextField("Playlist name", text: $renameText)
            Button("Save") {
                Task {
                    try? await APIClient.shared.renamePlaylist(id: playlistId, title: renameText)
                    playlist?.title = renameText
                    await vm.refreshAll()
                }
            }
            Button("Cancel", role: .cancel) {}
        }
        .alert("Delete playlist?", isPresented: $showDeleteConfirm) {
            Button("Delete", role: .destructive) {
                Task {
                    try? await APIClient.shared.deletePlaylist(id: playlistId)
                    await vm.refreshAll()
                    dismiss()
                }
            }
            Button("Cancel", role: .cancel) {}
        }
    }

    private func load() async {
        loading = true
        if isLiked {
            songs = vm.likedSongs
        } else if vm.isLive {
            if let (pl, list) = try? await APIClient.shared.playlistDetail(id: playlistId) {
                playlist = pl
                songs = list
            }
        } else {
            playlist = DemoCatalog.playlists.first { $0.id == playlistId }
            songs = DemoCatalog.songs
        }
        loading = false
    }

    private func removeSong(_ song: Song) {
        songs.removeAll { $0.id == song.id }
        Task { try? await APIClient.shared.removeFromPlaylist(playlistId: playlistId, songId: song.id) }
    }

    private func saveOrder() {
        guard canEdit else { return }
        let ids = songs.map(\.id)
        Task { try? await APIClient.shared.reorderPlaylist(id: playlistId, songIds: ids) }
    }
}

// MARK: - Category / Genre Detail

struct CategoryDetailView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    let label: String
    let hue: Int
    @State private var songs: [Song] = []
    @State private var loading = true

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 18) {
                    PageHeaderView(title: label) { dismiss() }

                    ZStack(alignment: .bottomLeading) {
                        LinearGradient(
                            colors: [
                                Color(hue: Double(hue) / 360.0, saturation: 0.65, brightness: 0.55),
                                Color(hue: Double((hue + 40) % 360) / 360.0, saturation: 0.7, brightness: 0.25)
                            ],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        )
                        HStack {
                            Image(systemName: "music.note.list")
                                .font(.system(size: 32, weight: .bold))
                            Text(label)
                                .font(.system(size: 28, weight: .bold))
                        }
                        .foregroundStyle(.white)
                        .padding(20)
                    }
                    .frame(height: 140)
                    .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                    .padding(.horizontal, 22)

                    HStack(spacing: 12) {
                        Button {
                            player.shuffle = true
                            player.play(songs: songs.shuffled(), startIndex: 0, source: label)
                        } label: {
                            Label("Shuffle", systemImage: "shuffle")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .padding(.horizontal, 20)
                                .padding(.vertical, 11)
                                .liquidGlass(cornerRadius: 22)
                        }
                        Button {
                            player.play(songs: songs, startIndex: 0, source: label)
                        } label: {
                            Label("Play", systemImage: "play.fill")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(theme.onAccent)
                                .padding(.horizontal, 24)
                                .padding(.vertical, 11)
                                .background(theme.accent, in: Capsule())
                        }
                    }

                    if loading {
                        ProgressView().tint(theme.accent).padding(40)
                    } else if songs.isEmpty {
                        EmptyStateView(icon: "music.note", title: "No songs in \(label)", message: "Try searching for songs instead.", buttonTitle: "Search songs") {
                            dismiss()
                            vm.selectedTab = .search
                        }
                    } else {
                        VStack(spacing: 6) {
                            ForEach(Array(songs.enumerated()), id: \.element.id) { idx, song in
                                SongRowView(song: song) {
                                    player.play(songs: songs, startIndex: idx, source: label)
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
        .task {
            loading = true
            songs = vm.isLive ? ((try? await APIClient.shared.categorySongs(label: label)) ?? []) : DemoCatalog.songs
            loading = false
        }
    }
}

// MARK: - Artists Grid Screen

struct ArtistsScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    private var filtered: [ArtistInfo] {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if q.isEmpty { return vm.artists }
        return vm.artists.filter { $0.name.localizedCaseInsensitiveContains(q) }
    }

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 16) {
                    PageHeaderView(title: "Artists") { dismiss() }

                    TextField("Find an artist", text: $query)
                        .foregroundStyle(theme.onSurface)
                        .padding(13)
                        .liquidGlass(cornerRadius: 16)
                        .padding(.horizontal, 22)

                    if filtered.isEmpty {
                        EmptyStateView(icon: "person.2", title: "No artists found", message: "Artists from your library will appear here.")
                    } else {
                        let cols = [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())]
                        LazyVGrid(columns: cols, spacing: 18) {
                            ForEach(filtered) { a in
                                Button {
                                    vm.navigate(to: .artist(name: a.name))
                                } label: {
                                    VStack(spacing: 6) {
                                        AvatarView(name: a.name, urlString: a.imageUrl, size: 76)
                                        Text(a.name)
                                            .font(.system(size: 13, weight: .semibold))
                                            .foregroundStyle(theme.onSurface)
                                            .lineLimit(1)
                                        Text("\(a.songCount) songs")
                                            .font(.system(size: 11, design: .monospaced))
                                            .foregroundStyle(theme.onSurfaceMuted)
                                    }
                                }
                                .buttonStyle(ScalePressStyle())
                            }
                        }
                        .padding(.horizontal, 22)
                    }
                }
                .padding(.bottom, 120)
            }
        }
    }
}

// MARK: - Listening History Screen

struct ListeningHistoryView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    @State private var items: [HistoryItem] = []
    @State private var loading = true
    @State private var offset = 0

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            ScrollView(showsIndicators: false) {
                VStack(spacing: 12) {
                    PageHeaderView(title: "Listening history") { dismiss() }

                    if loading && items.isEmpty {
                        ProgressView().tint(theme.accent).padding(40)
                    } else if items.isEmpty {
                        EmptyStateView(icon: "clock", title: "No history yet", message: "Songs you listen to will show up here.")
                    } else {
                        LazyVStack(spacing: 6) {
                            ForEach(Array(items.enumerated()), id: \.element.id) { idx, item in
                                SongRowView(song: item.song, subtitle: "\(item.song.artist) · \(item.whenText)") {
                                    player.play(songs: items.map(\.song), startIndex: idx, source: "History")
                                } onMore: {
                                    vm.openOptions(for: item.song)
                                }
                                .onAppear {
                                    if idx == items.count - 5 {
                                        Task { await loadMore() }
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 22)
                    }
                }
                .padding(.bottom, 120)
            }
        }
        .task { await loadMore() }
    }

    private func loadMore() async {
        guard vm.isLive else { loading = false; return }
        let page = (try? await APIClient.shared.historyPage(limit: 50, offset: offset)) ?? []
        items.append(contentsOf: page)
        offset += page.count
        loading = false
    }
}

// MARK: - Wrapped Story Screen

struct WrappedScreenView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    @State private var range = "year"
    @State private var data: WrappedData? = nil
    @State private var loading = true
    @State private var page = 0

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            VStack(spacing: 14) {
                HStack {
                    PageHeaderView(title: "Wrapped") { dismiss() }
                    if vm.user.isAdmin {
                        Picker("Range", selection: $range) {
                            Text("Year").tag("year")
                            Text("30d").tag("30d")
                            Text("All").tag("all")
                        }
                        .pickerStyle(.segmented)
                        .frame(width: 170)
                        .padding(.trailing, 18)
                    }
                }

                // 6-segment progress bar
                HStack(spacing: 4) {
                    ForEach(0..<6, id: \.self) { i in
                        Capsule()
                            .fill(i <= page ? theme.accent : theme.outline)
                            .frame(height: 3)
                    }
                }
                .padding(.horizontal, 22)

                if loading {
                    Spacer()
                    ProgressView("Building your Wrapped…").tint(theme.accent)
                    Spacer()
                } else if let w = data, !w.empty {
                    TabView(selection: $page) {
                        // 1. Total time
                        wrappedCard(title: "Total listening time") {
                            Text("\(w.minutes) min")
                                .font(.system(size: 46, weight: .heavy, design: .monospaced))
                                .foregroundStyle(theme.accent)
                            Text("\(w.plays) plays · \(w.uniqueSongs) unique songs · \(w.activeDays) active days")
                                .font(.system(size: 14))
                                .foregroundStyle(theme.onSurfaceMuted)
                                .multilineTextAlignment(.center)
                        }.tag(0)

                        // 2. Top song
                        wrappedCard(title: "Your #1 song") {
                            if let top = w.topSongs.first {
                                CoverArtView(song: top.song, size: 180, cornerRadius: 22)
                                Text(top.song.title).font(.system(size: 22, weight: .bold)).foregroundStyle(theme.onSurface)
                                Text("\(top.song.artist) · \(top.plays) plays").foregroundStyle(theme.onSurfaceMuted)
                                Button("Play it") {
                                    player.playSingle(top.song, source: "Wrapped")
                                }
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(theme.onAccent)
                                .padding(.horizontal, 24).padding(.vertical, 10)
                                .background(theme.accent, in: Capsule())
                            }
                        }.tag(1)

                        // 3. Top 5 songs
                        wrappedCard(title: "Top 5 songs") {
                            VStack(spacing: 8) {
                                ForEach(Array(w.topSongs.prefix(5).enumerated()), id: \.element.id) { i, ws in
                                    SongRowView(song: ws.song, subtitle: "\(ws.plays) plays · \(ws.minutes) min", trackNumber: "\(i + 1)") {
                                        player.playSingle(ws.song, source: "Wrapped")
                                    } onMore: {
                                        vm.openOptions(for: ws.song)
                                    }
                                }
                            }
                        }.tag(2)

                        // 4. Top 5 artists
                        wrappedCard(title: "Top 5 artists") {
                            VStack(spacing: 10) {
                                ForEach(Array(w.topArtists.prefix(5).enumerated()), id: \.element.id) { i, wa in
                                    HStack(spacing: 12) {
                                        Text("\(i + 1)").font(.system(size: 14, weight: .bold, design: .monospaced)).foregroundStyle(theme.accent)
                                        AvatarView(name: wa.name, urlString: nil, size: 40)
                                        VStack(alignment: .leading) {
                                            Text(wa.name).font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                                            Text("\(wa.plays) plays · \(wa.minutes) min").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                                        }
                                        Spacer()
                                    }
                                }
                            }
                        }.tag(3)

                        // 5. Peak hour
                        wrappedCard(title: "Listening by hour") {
                            Text("Peak hour: \(w.peakHour):00")
                                .font(.system(size: 24, weight: .bold, design: .monospaced))
                                .foregroundStyle(theme.accent)
                            if let bd = w.bestDay {
                                Text("Best day: \(bd) (\(w.bestDayMinutes) min)")
                                    .font(.system(size: 14))
                                    .foregroundStyle(theme.onSurfaceMuted)
                            }
                        }.tag(4)

                        // 6. Persona
                        wrappedCard(title: "Your listening persona") {
                            Text(w.personaTitle.isEmpty ? "Night Owl" : w.personaTitle)
                                .font(.system(size: 32, weight: .heavy))
                                .foregroundStyle(theme.accent)
                            Text(w.personaBlurb)
                                .font(.system(size: 15))
                                .foregroundStyle(theme.onSurface)
                                .multilineTextAlignment(.center)
                            Text("Longest streak: \(w.streakLongest) days · Current: \(w.streakCurrent) days")
                                .font(.system(size: 13, design: .monospaced))
                                .foregroundStyle(theme.onSurfaceMuted)
                        }.tag(5)
                    }
                    .tabViewStyle(.page(indexDisplayMode: .never))

                    HStack {
                        Button("Back") { if page > 0 { page -= 1 } }
                            .disabled(page == 0)
                            .foregroundStyle(theme.onSurface)
                            .padding(.horizontal, 20).padding(.vertical, 10)
                            .liquidGlass(cornerRadius: 20)
                        Spacer()
                        Button(page == 5 ? "Start over" : "Next") {
                            page = page == 5 ? 0 : page + 1
                        }
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(theme.onAccent)
                        .padding(.horizontal, 22).padding(.vertical, 10)
                        .background(theme.accent, in: Capsule())
                    }
                    .padding(.horizontal, 22)
                    .padding(.bottom, 16)
                } else {
                    Spacer()
                    EmptyStateView(icon: "sparkles", title: "Not enough listening yet", message: "Play more songs and come back to see your Wrapped.")
                    Spacer()
                }
            }
        }
        .task(id: range) {
            loading = true
            let tz = TimeZone.current.secondsFromGMT() / 60
            data = try? await APIClient.shared.wrapped(range: range, tzMinutes: tz)
            loading = false
        }
    }

    private func wrappedCard<Content: View>(title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(spacing: 16) {
            Text(title)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(theme.onSurfaceMuted)
            content()
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .liquidGlass(cornerRadius: 28)
        .padding(.horizontal, 22)
    }
}
