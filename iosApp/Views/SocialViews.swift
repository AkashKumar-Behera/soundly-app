import SwiftUI

// MARK: - Friend Profile Screen

struct FriendProfileView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    let userId: String

    @State private var profile: FriendProfile? = nil
    @State private var loading = true
    @State private var followListKind: String? = nil

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            VStack(spacing: 0) {
                PageHeaderView(title: profile?.name ?? "Profile") { vm.pop() }
                if loading {
                    Spacer()
                    ProgressView().tint(theme.accent)
                    Spacer()
                } else if let p = profile {
                    ScrollView(showsIndicators: false) {
                        VStack(spacing: 20) {
                            // Header Card
                            VStack(spacing: 12) {
                                AvatarView(name: p.name, urlString: p.avatarUrl, size: 84)
                                HStack(spacing: 8) {
                                    Text(p.name)
                                        .font(.system(size: 22, weight: .bold))
                                        .foregroundStyle(theme.onSurface)
                                    if p.isPro {
                                        Text("PRO")
                                            .font(.system(size: 11, weight: .bold))
                                            .foregroundStyle(theme.accent)
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 3)
                                            .background(theme.accent.opacity(0.18), in: Capsule())
                                    }
                                }
                                HStack(spacing: 28) {
                                    Button {
                                        followListKind = "followers"
                                    } label: {
                                        VStack(spacing: 2) {
                                            Text("\(p.followers)")
                                                .font(.system(size: 17, weight: .bold))
                                                .foregroundStyle(theme.onSurface)
                                            Text("Followers")
                                                .font(.system(size: 12))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                        }
                                        .frame(minWidth: 64, minHeight: 44)
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(ScalePressStyle())

                                    Button {
                                        followListKind = "following"
                                    } label: {
                                        VStack(spacing: 2) {
                                            Text("\(p.following)")
                                                .font(.system(size: 17, weight: .bold))
                                                .foregroundStyle(theme.onSurface)
                                            Text("Following")
                                                .font(.system(size: 12))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                        }
                                        .frame(minWidth: 64, minHeight: 44)
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(ScalePressStyle())
                                }

                                if p.id != vm.user.id {
                                    HStack(spacing: 12) {
                                        Button {
                                            toggleFollow(p)
                                        } label: {
                                            Text(p.isFollowing ? "Following" : "Follow")
                                                .font(.system(size: 14, weight: .semibold))
                                                .foregroundStyle(p.isFollowing ? theme.onSurface : theme.onAccent)
                                                .padding(.horizontal, 22)
                                                .frame(height: 44)
                                                .background(p.isFollowing ? theme.surfaceHigh : theme.accent, in: Capsule())
                                                .contentShape(Capsule())
                                        }
                                        .buttonStyle(ScalePressStyle())

                                        Button {
                                            if p.canChat {
                                                vm.navigate(to: .chat(userId: p.id, name: p.name, avatarUrl: p.avatarUrl))
                                            } else {
                                                vm.say("Follow them to chat")
                                            }
                                        } label: {
                                            Text(p.canChat ? "Message" : "Follow to chat")
                                                .font(.system(size: 14, weight: .semibold))
                                                .foregroundStyle(p.canChat ? theme.onSurface : theme.onSurfaceMuted)
                                                .padding(.horizontal, 18)
                                                .frame(height: 44)
                                                .background(theme.surfaceHigh, in: Capsule())
                                                .contentShape(Capsule())
                                        }
                                        .buttonStyle(ScalePressStyle())

                                        Button {
                                            Task {
                                                if let pid = try? await APIClient.shared.createBlendPlaylist(userId: p.id) {
                                                    await vm.refreshPlaylists()
                                                    vm.navigate(to: .playlist(id: pid))
                                                } else {
                                                    vm.say("Could not create Blend")
                                                }
                                            }
                                        } label: {
                                            Label("Blend", systemImage: "sparkles")
                                                .font(.system(size: 14, weight: .semibold))
                                                .foregroundStyle(theme.onSurface)
                                                .padding(.horizontal, 16)
                                                .frame(height: 44)
                                                .background(theme.surfaceHigh, in: Capsule())
                                                .contentShape(Capsule())
                                        }
                                        .buttonStyle(ScalePressStyle())
                                    }
                                    .padding(.top, 4)
                                }
                            }
                            .frame(maxWidth: .infinity)
                            .padding(20)
                            .plainCard(cornerRadius: 22)

                            // Now Playing
                            if let np = p.nowPlaying, let title = np.songTitle, let sid = np.songId {
                                VStack(alignment: .leading, spacing: 10) {
                                    Text("Listening now")
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(theme.onSurface)
                                    Button {
                                        let s = Song(id: sid, title: title, artist: np.songArtist ?? "", hasThumb: true, hue: stableHue(for: sid + title))
                                        player.playSingle(s, source: p.name)
                                    } label: {
                                        HStack(spacing: 12) {
                                            Image(systemName: np.playing ? "waveform" : "music.note")
                                                .foregroundStyle(theme.accent)
                                                .frame(width: 28)
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(title)
                                                    .font(.system(size: 15, weight: .semibold))
                                                    .foregroundStyle(theme.onSurface)
                                                    .lineLimit(1)
                                                Text(np.songArtist ?? "")
                                                    .font(.system(size: 13))
                                                    .foregroundStyle(theme.onSurfaceMuted)
                                                    .lineLimit(1)
                                            }
                                            Spacer()
                                            Image(systemName: "play.fill")
                                                .foregroundStyle(theme.onSurface)
                                        }
                                        .padding(14)
                                        .plainCard(cornerRadius: 16)
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(ScalePressStyle())
                                }
                            }

                            // Public Playlists
                            if !p.playlists.isEmpty {
                                VStack(alignment: .leading, spacing: 10) {
                                    Text("Public playlists")
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(theme.onSurface)
                                    ScrollView(.horizontal, showsIndicators: false) {
                                        HStack(spacing: 12) {
                                            ForEach(p.playlists) { pl in
                                                Button {
                                                    vm.navigate(to: .playlist(id: pl.id))
                                                } label: {
                                                    VStack(alignment: .leading, spacing: 6) {
                                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                                            .fill(theme.surfaceHigh)
                                                            .frame(width: 120, height: 120)
                                                            .overlay(
                                                                Image(systemName: "music.note.list")
                                                                    .font(.system(size: 28))
                                                                    .foregroundStyle(theme.accent)
                                                            )
                                                        Text(pl.name)
                                                            .font(.system(size: 14, weight: .semibold))
                                                            .foregroundStyle(theme.onSurface)
                                                            .lineLimit(1)
                                                        Text("\(pl.songCount) songs")
                                                            .font(.system(size: 12))
                                                            .foregroundStyle(theme.onSurfaceMuted)
                                                    }
                                                    .frame(width: 120, alignment: .leading)
                                                    .padding(10)
                                                    .plainCard(cornerRadius: 16)
                                                    .contentShape(Rectangle())
                                                }
                                                .buttonStyle(ScalePressStyle())
                                            }
                                        }
                                    }
                                }
                            }

                            // Top Songs
                            if !p.topSongs.isEmpty {
                                VStack(alignment: .leading, spacing: 8) {
                                    Text("Top songs (30 days)")
                                        .font(.system(size: 16, weight: .bold))
                                        .foregroundStyle(theme.onSurface)
                                    ForEach(Array(p.topSongs.enumerated()), id: \.element.id) { idx, song in
                                        SongRowView(
                                            song: song,
                                            onTap: { player.play(songs: p.topSongs, startIndex: idx, source: "\(p.name)'s top songs") },
                                            onMore: { vm.openOptions(for: song) }
                                        )
                                    }
                                }
                            }

                            Spacer(minLength: 120)
                        }
                        .padding(.horizontal, 20)
                    }
                } else {
                    EmptyStateView(icon: "person.slash", title: "User not found", message: "This profile could not be loaded.")
                    Spacer()
                }
            }
        }
        .task(id: userId) {
            loading = true
            profile = try? await APIClient.shared.friendProfile(userId: userId)
            loading = false
        }
        .sheet(isPresented: Binding(get: { followListKind != nil }, set: { if !$0 { followListKind = nil } })) {
            if let kind = followListKind {
                FollowListSheetView(userId: userId, kind: kind) { uid in
                    followListKind = nil
                    vm.navigate(to: .friendProfile(uid))
                }
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
            }
        }
    }

    private func toggleFollow(_ p: FriendProfile) {
        let next = !p.isFollowing
        var updated = p
        updated.isFollowing = next
        updated.followers = max(0, p.followers + (next ? 1 : -1))
        updated.canChat = next || p.followsYou
        profile = updated
        Task {
            do {
                try await APIClient.shared.setFollow(userId: p.id, follow: next)
            } catch {
                profile = p
            }
        }
    }
}

struct FollowListSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    let userId: String
    let kind: String
    let onOpenProfile: (String) -> Void

    @State private var users: [FriendUser] = []
    @State private var loading = true

    var body: some View {
        NavigationStack {
            List {
                if loading {
                    ProgressView().tint(theme.accent)
                } else if users.isEmpty {
                    Text("No users yet.")
                        .foregroundStyle(theme.onSurfaceMuted)
                } else {
                    ForEach(users, id: \.id) { (u: FriendUser) in
                        HStack(spacing: 12) {
                            Button {
                                onOpenProfile(u.id)
                            } label: {
                                HStack(spacing: 12) {
                                    AvatarView(name: u.name, urlString: u.avatarUrl, size: 40)
                                    Text(u.name)
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundStyle(theme.onSurface)
                                    Spacer()
                                }
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)

                            if u.id != vm.user.id {
                                Button {
                                    let next = !u.following
                                    if let idx = users.firstIndex(where: { $0.id == u.id }) {
                                        users[idx].following = next
                                    }
                                    Task {
                                        try? await APIClient.shared.setFollow(userId: u.id, follow: next)
                                    }
                                } label: {
                                    Text(u.following ? "Following" : "Follow")
                                        .font(.system(size: 13, weight: .semibold))
                                        .foregroundStyle(u.following ? theme.onSurface : theme.onAccent)
                                        .padding(.horizontal, 14)
                                        .frame(height: 36)
                                        .background(u.following ? theme.surfaceHigh : theme.accent, in: Capsule())
                                }
                                .buttonStyle(ScalePressStyle())
                            }
                        }
                        .listRowBackground(Color.clear)
                    }
                }
            }
            .listStyle(.plain)
            .navigationTitle(kind == "followers" ? "Followers" : "Following")
            .navigationBarTitleDisplayMode(.inline)
        }
        .task {
            loading = true
            users = (try? await APIClient.shared.friendFollowList(userId: userId, kind: kind)) ?? []
            loading = false
        }
    }
}

// MARK: - Chats List Screen

struct ChatsListView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var chat = ChatService.shared

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            VStack(spacing: 0) {
                PageHeaderView(title: "Chats") { vm.pop() }
                if chat.threads.isEmpty {
                    EmptyStateView(icon: "bubble.left.and.bubble.right", title: "No messages yet", message: "Follow a friend and tap Message on their profile to start chatting.")
                    Spacer()
                } else {
                    ScrollView(showsIndicators: false) {
                        LazyVStack(spacing: 10) {
                            ForEach(chat.threads) { t in
                                Button {
                                    vm.navigate(to: .chat(userId: t.userId, name: t.userName, avatarUrl: t.avatarUrl))
                                } label: {
                                    HStack(spacing: 12) {
                                        AvatarView(name: t.userName, urlString: t.avatarUrl, size: 46)
                                        VStack(alignment: .leading, spacing: 3) {
                                            HStack {
                                                Text(t.userName)
                                                    .font(.system(size: 15, weight: .semibold))
                                                    .foregroundStyle(theme.onSurface)
                                                    .lineLimit(1)
                                                Spacer()
                                                if t.lastAt > 0 {
                                                    Text(formatChatTime(t.lastAt))
                                                        .font(.system(size: 11))
                                                        .foregroundStyle(theme.onSurfaceMuted)
                                                }
                                            }
                                            HStack {
                                                Text((t.lastFromMe ? "You: " : "") + t.lastText)
                                                    .font(.system(size: 13))
                                                    .foregroundStyle(t.unread > 0 ? theme.onSurface : theme.onSurfaceMuted)
                                                    .lineLimit(1)
                                                Spacer()
                                                if t.unread > 0 {
                                                    Circle()
                                                        .fill(theme.accent)
                                                        .frame(width: 10, height: 10)
                                                }
                                            }
                                        }
                                    }
                                    .padding(14)
                                    .plainCard(cornerRadius: 16)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(ScalePressStyle())
                            }
                            Spacer(minLength: 120)
                        }
                        .padding(.horizontal, 16)
                        .padding(.top, 8)
                    }
                    .refreshable {
                        await chat.refreshThreads()
                    }
                }
            }
        }
        .task {
            await chat.refreshThreads()
        }
    }
}

// MARK: - Direct Chat Screen

struct DirectChatView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @ObservedObject var chat = ChatService.shared
    @ObservedObject var progress = AudioPlayerService.shared.progressState

    let peerId: String
    let peerName: String
    let peerAvatar: String?

    @State private var draft = ""
    @State private var errorMsg: String? = nil
    @State private var loadingOlder = false
    @State private var hasMore = true
    @State private var showMediaPicker = false
    @State private var menuMsg: DirectMessage? = nil
    @State private var replyingTo: DirectMessage? = nil
    @State private var editingMsg: DirectMessage? = nil
    @State private var forwardingMsg: DirectMessage? = nil
    @State private var forwardFriends: [FriendUser] = []

    private let quickEmojis = ["❤️", "😂", "😮", "😢", "🔥", "👍"]

    private func extractSongId(from text: String) -> String? {
        guard let range = text.range(of: #"/s/song/([A-Za-z0-9_-]+)"#, options: .regularExpression) else { return nil }
        return String(text[range]).replacingOccurrences(of: "/s/song/", with: "")
    }

    private func extractFirstURL(from text: String) -> String? {
        guard let range = text.range(of: #"https?://[^\s<>()]+"#, options: .regularExpression) else { return nil }
        return String(text[range])
    }

    private var messages: [DirectMessage] {
        chat.messagesByPeer[peerId] ?? []
    }

    var body: some View {
        ZStack {
            AmbientGlowBackdrop()
            VStack(spacing: 0) {
                // Header
                HStack(spacing: 10) {
                    Button { vm.pop() } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 44, height: 44)
                            .contentShape(Circle())
                            .soundlyGlass(in: Circle(), interactive: false)
                    }
                    .buttonStyle(ScalePressStyle())

                    Button {
                        vm.navigate(to: .friendProfile(peerId))
                    } label: {
                        HStack(spacing: 10) {
                            AvatarView(name: peerName, urlString: peerAvatar, size: 36)
                            Text(peerName)
                                .font(.system(size: 17, weight: .bold))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                            Spacer()
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 8)

                // Thin top mini-player strip (live real-time progress)
                if let curSong = player.currentSong {
                    let dur = max(1, progress.duration > 0 ? progress.duration : Double(curSong.durationSec))
                    let prog = min(1, max(0, progress.currentTime / dur))
                    VStack(spacing: 0) {
                        HStack(spacing: 8) {
                            Image(systemName: "music.note")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(theme.accent)
                            Text(curSong.title)
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                            Spacer()
                            Button {
                                player.togglePlayPause()
                            } label: {
                                Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                    .frame(width: 32, height: 32)
                            }
                            .buttonStyle(.plain)
                            Button {
                                player.next()
                            } label: {
                                Image(systemName: "forward.fill")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                    .frame(width: 32, height: 32)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 4)

                        GeometryReader { g in
                            ZStack(alignment: .leading) {
                                Rectangle().fill(theme.onSurfaceMuted.opacity(0.25))
                                Rectangle().fill(theme.accent).frame(width: g.size.width * prog)
                            }
                        }
                        .frame(height: 2)
                    }
                    .background(theme.surfaceHigh, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .padding(.horizontal, 16)
                    .padding(.bottom, 6)
                    .onTapGesture {
                        vm.showPlayer = true
                    }
                }

                if let errorMsg {
                    Text(errorMsg)
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(.red)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color.red.opacity(0.14), in: RoundedRectangle(cornerRadius: 12))
                        .padding(.horizontal, 16)
                        .padding(.bottom, 6)
                }

                ScrollViewReader { proxy in
                    ScrollView(showsIndicators: false) {
                        LazyVStack(spacing: 8) {
                            if hasMore && messages.count >= 30 {
                                Button {
                                    guard !loadingOlder, let oldest = messages.first?.at else { return }
                                    loadingOlder = true
                                    Task {
                                        let older = await chat.loadMessages(peerId: peerId, before: oldest)
                                        if older.isEmpty { hasMore = false }
                                        loadingOlder = false
                                    }
                                } label: {
                                    Text(loadingOlder ? "Loading..." : "Load older")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(theme.onSurfaceMuted)
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 6)
                                        .background(theme.surfaceHigh, in: Capsule())
                                }
                                .buttonStyle(ScalePressStyle())
                            }

                            let lastMineId = messages.last(where: { $0.from == vm.user.id })?.id
                            ForEach(Array(messages.enumerated()), id: \.element.id) { idx, m in
                                if idx == 0 || !sameChatDay(messages[idx - 1].at, m.at) {
                                    Text(formatChatDay(m.at))
                                        .font(.system(size: 11, weight: .medium))
                                        .foregroundStyle(theme.onSurfaceMuted)
                                        .padding(.vertical, 6)
                                }
                                let isMine = m.from == vm.user.id
                                VStack(alignment: isMine ? .trailing : .leading, spacing: 3) {
                                    if m.kind == "sticker", let sha = m.payload?["id"], !sha.isEmpty,
                                       let url = URL(string: "\(APIClient.shared.baseURL)/api/chat-media/stickers/\(sha)") {
                                        AsyncImage(url: url) { img in
                                            img.resizable().scaledToFit()
                                        } placeholder: {
                                            ProgressView().tint(theme.accent)
                                        }
                                        .frame(width: 140, height: 140)
                                    } else if m.kind == "gif", let u = m.payload?["url"], let url = URL(string: u) {
                                        AsyncImage(url: url) { img in
                                            img.resizable().scaledToFill()
                                        } placeholder: {
                                            ProgressView().tint(theme.accent)
                                        }
                                        .frame(maxWidth: 240, maxHeight: 200)
                                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                                    } else if m.kind == "song", let sid = m.payload?["id"], !sid.isEmpty {
                                        let sTitle = m.payload?["title"] ?? m.text
                                        let sArtist = m.payload?["artist"] ?? ""
                                        VStack(alignment: .leading, spacing: 8) {
                                            Text("Listen to this")
                                                .font(.system(size: 11, weight: .bold))
                                                .foregroundStyle(theme.accent)
                                            HStack(spacing: 10) {
                                                let s = Song(id: sid, title: sTitle, artist: sArtist, hasThumb: true, hue: stableHue(for: sid + sTitle))
                                                CoverArtView(song: s, size: 46, cornerRadius: 10)
                                                VStack(alignment: .leading, spacing: 2) {
                                                    Text(sTitle)
                                                        .font(.system(size: 14, weight: .semibold))
                                                        .foregroundStyle(theme.onSurface)
                                                        .lineLimit(1)
                                                    if !sArtist.isEmpty {
                                                        Text(sArtist)
                                                            .font(.system(size: 12))
                                                            .foregroundStyle(theme.onSurfaceMuted)
                                                            .lineLimit(1)
                                                    }
                                                }
                                                Spacer()
                                                Button {
                                                    let s = Song(id: sid, title: sTitle, artist: sArtist, hasThumb: true, hue: stableHue(for: sid + sTitle))
                                                    player.playSingle(s, source: "Chat")
                                                } label: {
                                                    Image(systemName: "play.fill")
                                                        .font(.system(size: 14, weight: .bold))
                                                        .foregroundStyle(theme.onAccent)
                                                        .frame(width: 34, height: 34)
                                                        .background(theme.accent, in: Circle())
                                                }
                                                .buttonStyle(.plain)
                                            }
                                        }
                                        .padding(12)
                                        .frame(maxWidth: 270, alignment: .leading)
                                        .background(theme.surfaceHigh, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                    } else if m.kind == "voice" {
                                        let durSec = m.payload?["durationSec"] ?? "0"
                                        HStack(spacing: 8) {
                                            Image(systemName: "mic.fill")
                                                .foregroundStyle(isMine ? theme.onAccent : theme.accent)
                                            Text("Voice note · \(durSec)s")
                                                .font(.system(size: 14, weight: .medium))
                                                .foregroundStyle(isMine ? theme.onAccent : theme.onSurface)
                                        }
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 10)
                                        .background(
                                            isMine ? theme.accent : theme.surfaceHigh,
                                            in: RoundedRectangle(cornerRadius: 18, style: .continuous)
                                        )
                                    } else if let linkedSongId = extractSongId(from: m.text) {
                                        let known = (vm.recent + vm.recentlyAdded + vm.likedSongs).first(where: { $0.id == linkedSongId })
                                        VStack(alignment: .leading, spacing: 8) {
                                            Text("Listen to this")
                                                .font(.system(size: 11, weight: .semibold))
                                                .foregroundStyle(theme.accent)
                                            HStack(spacing: 10) {
                                                CoverArtView(song: known, size: 46, cornerRadius: 8)
                                                VStack(alignment: .leading, spacing: 2) {
                                                    Text(known?.title ?? "Shared song")
                                                        .font(.system(size: 14, weight: .semibold))
                                                        .foregroundStyle(theme.onSurface)
                                                        .lineLimit(1)
                                                    Text(known?.artist ?? "Soundly")
                                                        .font(.system(size: 12))
                                                        .foregroundStyle(theme.onSurfaceMuted)
                                                        .lineLimit(1)
                                                }
                                                Spacer(minLength: 4)
                                                Button {
                                                    let s = known ?? Song(id: linkedSongId, title: "Shared song", artist: "Soundly", hasThumb: true, hue: stableHue(for: linkedSongId))
                                                    player.playSingle(s, source: "Chat")
                                                } label: {
                                                    Image(systemName: "play.fill")
                                                        .font(.system(size: 14, weight: .bold))
                                                        .foregroundStyle(theme.onAccent)
                                                        .frame(width: 34, height: 34)
                                                        .background(theme.accent, in: Circle())
                                                }
                                            }
                                        }
                                        .padding(12)
                                        .frame(maxWidth: 270, alignment: .leading)
                                        .background(theme.surfaceHigh, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                                    } else {
                                        VStack(alignment: isMine ? .trailing : .leading, spacing: 4) {
                                            if let rp = m.replyPreview {
                                                HStack(spacing: 6) {
                                                    Capsule().fill(theme.accent).frame(width: 3, height: 24)
                                                    VStack(alignment: .leading, spacing: 1) {
                                                        Text(rp.from == vm.user.id ? "You" : peerName)
                                                            .font(.system(size: 11, weight: .semibold))
                                                            .foregroundStyle(theme.accent)
                                                        Text(rp.text)
                                                            .font(.system(size: 12))
                                                            .foregroundStyle(theme.onSurfaceMuted)
                                                            .lineLimit(1)
                                                    }
                                                }
                                                .padding(.horizontal, 10)
                                                .padding(.vertical, 6)
                                                .background(theme.surfaceContainer, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                                            }
                                            Text(m.text)
                                                .font(.system(size: 15))
                                                .foregroundStyle(isMine ? theme.onAccent : theme.onSurface)
                                                .padding(.horizontal, 14)
                                                .padding(.vertical, 10)
                                                .background(
                                                    isMine ? theme.accent : theme.surfaceHigh,
                                                    in: RoundedRectangle(cornerRadius: 18, style: .continuous)
                                                )
                                                .frame(maxWidth: 280, alignment: isMine ? .trailing : .leading)

                                            if let firstUrl = extractFirstURL(from: m.text) {
                                                if let preview = chat.linkPreviews[firstUrl] {
                                                    Button {
                                                        if let u = URL(string: preview.url) { UIApplication.shared.open(u) }
                                                    } label: {
                                                        VStack(alignment: .leading, spacing: 6) {
                                                            if let imgStr = preview.image, let imgUrl = URL(string: imgStr) {
                                                                AsyncImage(url: imgUrl) { phase in
                                                                    if case .success(let img) = phase {
                                                                        img.resizable().scaledToFill().frame(maxWidth: 270, maxHeight: 120).clipped()
                                                                    }
                                                                }
                                                            }
                                                            VStack(alignment: .leading, spacing: 2) {
                                                                if let site = preview.siteName, !site.isEmpty {
                                                                    Text(site.uppercased()).font(.system(size: 10, weight: .bold)).foregroundStyle(theme.accent)
                                                                }
                                                                if let title = preview.title, !title.isEmpty {
                                                                    Text(title).font(.system(size: 13, weight: .semibold)).foregroundStyle(theme.onSurface).lineLimit(2)
                                                                }
                                                                if let desc = preview.description, !desc.isEmpty {
                                                                    Text(desc).font(.system(size: 11)).foregroundStyle(theme.onSurfaceMuted).lineLimit(2)
                                                                }
                                                            }
                                                            .padding(10)
                                                        }
                                                        .frame(maxWidth: 270, alignment: .leading)
                                                        .background(theme.surfaceHigh, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                                                    }
                                                    .buttonStyle(.plain)
                                                } else {
                                                    Color.clear.frame(height: 0).task { await chat.loadLinkPreview(url: firstUrl) }
                                                }
                                            }
                                        }
                                    }

                                    if !m.reactions.isEmpty {
                                        let grouped = Dictionary(grouping: m.reactions, by: \.emoji)
                                        HStack(spacing: 4) {
                                            ForEach(Array(grouped.keys.sorted()), id: \.self) { em in
                                                let count = grouped[em]?.count ?? 1
                                                Button {
                                                    Task { await chat.react(messageId: m.id, emoji: em) }
                                                } label: {
                                                    Text(count > 1 ? "\(em) \(count)" : em)
                                                        .font(.system(size: 12))
                                                        .padding(.horizontal, 8)
                                                        .padding(.vertical, 3)
                                                        .background(theme.surfaceHigh, in: Capsule())
                                                }
                                            }
                                        }
                                    }

                                    HStack(spacing: 5) {
                                        if m.editedAt != nil {
                                            Text("edited")
                                                .font(.system(size: 10))
                                                .foregroundStyle(theme.onSurfaceMuted)
                                        }
                                        Text(formatChatTime(m.at))
                                            .font(.system(size: 10))
                                            .foregroundStyle(theme.onSurfaceMuted)
                                        if isMine {
                                            Image(systemName: m.pending ? "clock" : (m.readAt != nil ? "checkmark.circle.fill" : "checkmark"))
                                                .font(.system(size: 10))
                                                .foregroundStyle(m.readAt != nil ? theme.accent : theme.onSurfaceMuted)
                                            if m.id == lastMineId && m.readAt != nil {
                                                Text("Seen")
                                                    .font(.system(size: 10, weight: .semibold))
                                                    .foregroundStyle(theme.accent)
                                            }
                                        }
                                    }
                                    .padding(.horizontal, 4)
                                }
                                .frame(maxWidth: .infinity, alignment: isMine ? .trailing : .leading)
                                .contentShape(Rectangle())
                                .onLongPressGesture {
                                    Haptics.light()
                                    menuMsg = m
                                }
                                .id(m.id)
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                    }
                    .onChange(of: messages.count) { _ in
                        if let last = messages.last {
                            withAnimation(.easeOut(duration: 0.2)) {
                                proxy.scrollTo(last.id, anchor: .bottom)
                            }
                            if last.from == peerId {
                                Task { await chat.markRead(peerId: peerId) }
                            }
                        }
                    }
                }

                // Reply or Edit banner
                if editingMsg != nil || replyingTo != nil {
                    HStack(spacing: 10) {
                        Capsule().fill(theme.accent).frame(width: 3, height: 26)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(editingMsg != nil ? "Editing message" : "Replying to \(replyingTo?.from == vm.user.id ? "yourself" : peerName)")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(theme.accent)
                            Text(editingMsg?.text ?? replyingTo?.text ?? "")
                                .font(.system(size: 13))
                                .foregroundStyle(theme.onSurfaceMuted)
                                .lineLimit(1)
                        }
                        Spacer()
                        Button {
                            if editingMsg != nil { draft = "" }
                            editingMsg = nil
                            replyingTo = nil
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(theme.onSurfaceMuted)
                                .frame(width: 28, height: 28)
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(theme.surfaceHigh, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .padding(.horizontal, 12)
                    .padding(.bottom, 4)
                }

                // Input bar (Sticker/GIF picker + text + Voice hold-to-record / Send)
                HStack(spacing: 8) {
                    Button {
                        showMediaPicker = true
                    } label: {
                        Image(systemName: "face.smiling")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 42, height: 42)
                            .background(theme.surfaceHigh, in: Circle())
                    }
                    .buttonStyle(ScalePressStyle())

                    TextField("Message...", text: $draft, axis: .vertical)
                        .lineLimit(1...4)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 11)
                        .background(theme.surfaceHigh, in: Capsule())
                        .foregroundStyle(theme.onSurface)

                    if !draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        Button {
                            sendCurrent()
                        } label: {
                            Image(systemName: "paperplane.fill")
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundStyle(theme.onAccent)
                                .frame(width: 44, height: 44)
                                .background(theme.accent, in: Circle())
                                .contentShape(Circle())
                        }
                        .buttonStyle(ScalePressStyle())
                    } else {
                        VoiceRecordButtonView(peerId: peerId) { voiceId, durSec in
                            Task {
                                _ = try? await APIClient.shared.callDict(
                                    method: "POST",
                                    path: "/api/chats/\(peerId)",
                                    body: ["kind": "voice", "text": "Voice note", "payload": ["id": voiceId, "durationSec": "\(durSec)"]]
                                )
                                _ = await chat.loadMessages(peerId: peerId)
                            }
                        }
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
            }
        }
        .sheet(isPresented: $showMediaPicker) {
            ChatMediaPickerSheet(
                onSendSticker: { sha in
                    Task {
                        _ = try? await APIClient.shared.callDict(
                            method: "POST",
                            path: "/api/chats/\(peerId)",
                            body: ["kind": "sticker", "text": "Sticker", "payload": ["id": sha]]
                        )
                        _ = await chat.loadMessages(peerId: peerId)
                    }
                },
                onSendGif: { gif in
                    Task {
                        _ = try? await APIClient.shared.callDict(
                            method: "POST",
                            path: "/api/chats/\(peerId)",
                            body: ["kind": "gif", "text": gif.title.isEmpty ? "GIF" : gif.title, "payload": ["id": gif.id, "url": gif.url]]
                        )
                        _ = await chat.loadMessages(peerId: peerId)
                    }
                }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(item: $menuMsg) { target in
            let isMine = target.from == vm.user.id
            VStack(spacing: 14) {
                HStack(spacing: 12) {
                    ForEach(quickEmojis, id: \.self) { emoji in
                        Button {
                            menuMsg = nil
                            Task { await chat.react(messageId: target.id, emoji: emoji) }
                        } label: {
                            Text(emoji)
                                .font(.system(size: 24))
                                .frame(width: 44, height: 44)
                                .background(theme.surfaceHigh, in: Circle())
                        }
                    }
                }
                .padding(.top, 12)

                VStack(spacing: 6) {
                    chatMenuRow("Reply", icon: "arrowshape.turn.up.left") {
                        replyingTo = target
                        editingMsg = nil
                        menuMsg = nil
                    }
                    chatMenuRow("Forward", icon: "arrowshape.turn.up.right") {
                        forwardingMsg = target
                        menuMsg = nil
                        Task { forwardFriends = (try? await APIClient.shared.friends()) ?? [] }
                    }
                    if !target.text.isEmpty {
                        chatMenuRow("Copy", icon: "doc.on.doc") {
                            UIPasteboard.general.string = target.text
                            vm.toast("Copied")
                            menuMsg = nil
                        }
                    }
                    if isMine && target.kind == "text" {
                        chatMenuRow("Edit", icon: "pencil") {
                            editingMsg = target
                            replyingTo = nil
                            draft = target.text
                            menuMsg = nil
                        }
                    }
                    chatMenuRow("Delete for me", icon: "trash") {
                        menuMsg = nil
                        Task { await chat.deleteMessage(messageId: target.id, forEveryone: false) }
                    }
                    if isMine {
                        chatMenuRow("Delete for everyone", icon: "trash.fill", destructive: true) {
                            menuMsg = nil
                            Task { await chat.deleteMessage(messageId: target.id, forEveryone: true) }
                        }
                    }
                }
                Spacer()
            }
            .padding(.horizontal, 20)
            .background(theme.background)
            .presentationDetents([.medium])
        }
        .sheet(item: $forwardingMsg) { fwd in
            NavigationStack {
                List(forwardFriends) { f in
                    Button {
                        forwardingMsg = nil
                        Task {
                            if fwd.kind == "text" {
                                _ = try? await chat.send(myUserId: vm.user.id, peerId: f.id, text: fwd.text)
                            } else {
                                _ = try? await chat.sendRich(myUserId: vm.user.id, peerId: f.id, kind: fwd.kind, text: fwd.text, payload: fwd.payload)
                            }
                            vm.toast("Forwarded to \(f.name)")
                        }
                    } label: {
                        HStack(spacing: 12) {
                            AvatarView(name: f.name, urlString: f.avatarUrl, size: 36)
                            Text(f.name).foregroundStyle(theme.onSurface)
                            Spacer()
                            Image(systemName: "paperplane.fill").foregroundStyle(theme.accent)
                        }
                    }
                }
                .navigationTitle("Forward to friend")
                .navigationBarTitleDisplayMode(.inline)
            }
            .presentationDetents([.medium])
        }
        .onAppear {
            chat.activePeerId = peerId
        }
        .onDisappear {
            if chat.activePeerId == peerId { chat.activePeerId = nil }
        }
        .task(id: peerId) {
            _ = await chat.loadMessages(peerId: peerId)
            await chat.markRead(peerId: peerId)
        }
    }

    private func chatMenuRow(_ title: String, icon: String, destructive: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .foregroundStyle(destructive ? Color.red : theme.accent)
                    .frame(width: 24)
                Text(title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(destructive ? Color.red : theme.onSurface)
                Spacer()
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 11)
            .background(theme.surfaceHigh, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
        .buttonStyle(ScalePressStyle())
    }

    private func sendCurrent() {
        let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        let editTarget = editingMsg
        let replyTarget = replyingTo
        draft = ""
        editingMsg = nil
        replyingTo = nil
        errorMsg = nil
        Task {
            if let editTarget {
                await chat.editMessage(messageId: editTarget.id, newText: text)
            } else {
                do {
                    let rp = replyTarget.map { ReplyPreview(id: $0.id, from: $0.from, text: $0.text, kind: $0.kind) }
                    _ = try await chat.send(myUserId: vm.user.id, peerId: peerId, text: text, replyTo: replyTarget?.id, replyPreview: rp)
                } catch {
                    errorMsg = error.localizedDescription
                }
            }
        }
    }
}

// MARK: - In-App Social Banner

struct SocialBannerOverlayView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var chat = ChatService.shared

    var body: some View {
        VStack(spacing: 0) {
            if let banner = chat.banner {
                switch banner {
                case .dm(let uid, let name, let avatar, let text):
                    Button {
                        chat.banner = nil
                        vm.navigate(to: .chat(userId: uid, name: name, avatarUrl: avatar))
                    } label: {
                        HStack(spacing: 12) {
                            AvatarView(name: name, urlString: avatar, size: 38)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(name)
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(theme.onSurface)
                                Text(text)
                                    .font(.system(size: 13))
                                    .foregroundStyle(theme.onSurfaceMuted)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Image(systemName: "bubble.left.fill")
                                .foregroundStyle(theme.accent)
                        }
                        .padding(12)
                        .liquidGlass(cornerRadius: 18)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(ScalePressStyle())

                case .followed(let uid, let name, let avatar):
                    HStack(spacing: 12) {
                        Button {
                            chat.banner = nil
                            vm.navigate(to: .friendProfile(uid))
                        } label: {
                            HStack(spacing: 10) {
                                AvatarView(name: name, urlString: avatar, size: 36)
                                Text("\(name) followed you")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(theme.onSurface)
                                    .lineLimit(1)
                                Spacer(minLength: 4)
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)

                        Button {
                            chat.banner = nil
                            Task {
                                try? await APIClient.shared.setFollow(userId: uid, follow: true)
                                vm.say("Followed \(name)")
                            }
                        } label: {
                            Text("Follow back")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(theme.onAccent)
                                .padding(.horizontal, 12)
                                .frame(height: 34)
                                .background(theme.accent, in: Capsule())
                        }
                        .buttonStyle(ScalePressStyle())
                    }
                    .padding(12)
                    .liquidGlass(cornerRadius: 18)
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .transition(.move(edge: .top).combined(with: .opacity))
    }
}

private func sameChatDay(_ a: Int64, _ b: Int64) -> Bool {
    Calendar.current.isDate(Date(timeIntervalSince1970: Double(a) / 1000.0), inSameDayAs: Date(timeIntervalSince1970: Double(b) / 1000.0))
}

private func formatChatDay(_ ms: Int64) -> String {
    let date = Date(timeIntervalSince1970: Double(ms) / 1000.0)
    if Calendar.current.isDateInToday(date) { return "Today" }
    if Calendar.current.isDateInYesterday(date) { return "Yesterday" }
    let f = DateFormatter()
    f.dateFormat = "MMM d, yyyy"
    return f.string(from: date)
}

private func formatChatTime(_ ms: Int64) -> String {
    let date = Date(timeIntervalSince1970: Double(ms) / 1000.0)
    let f = DateFormatter()
    f.dateFormat = "HH:mm"
    return f.string(from: date)
}
