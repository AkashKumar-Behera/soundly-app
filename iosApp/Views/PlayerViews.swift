import SwiftUI

// MARK: - Full-Screen Player Overlay (Now Playing + Lyrics + Queue)

struct PlayerOverlayView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let namespace: Namespace.ID

    @State private var dragOffset: CGFloat = 0

    private func closePlayer() {
        Haptics.light()
        withAnimation(.interactiveSpring(response: 0.38, dampingFraction: 0.86)) {
            dragOffset = 0
            vm.showPlayer = false
        }
    }

    var body: some View {
        GeometryReader { geo in
            let fullH = geo.size.height + geo.safeAreaInsets.top + geo.safeAreaInsets.bottom
            let screenH = max(1, fullH)
            let progress = min(1.0, max(0.0, dragOffset / screenH))
            let cardScale = reduceMotion ? 1.0 : (1.0 - progress * 0.08)
            let cardRadius = reduceMotion ? 0.0 : (progress * 36.0)

            ZStack {
                Color.black
                    .opacity(0.65 * (1.0 - progress))
                    .ignoresSafeArea()
                    .allowsHitTesting(false)

                ZStack {
                    // Opaque full-screen album-art glow backdrop
                    theme.background
                    RadialGradient(
                        colors: [theme.ambientGlow.opacity(0.36), Color.clear],
                        center: .top,
                        startRadius: 30,
                        endRadius: 420
                    )
                    .allowsHitTesting(false)
                    .animation(.easeInOut(duration: 0.7), value: theme.activeSongHue)

                    Group {
                        if vm.showLyrics {
                            LyricsOverlayContent()
                                .transition(.opacity)
                        } else {
                            nowPlayingContent
                        }
                    }
                    .padding(.top, geo.safeAreaInsets.top)
                    .padding(.bottom, geo.safeAreaInsets.bottom)
                }
                .frame(width: geo.size.width, height: fullH)
                .clipShape(RoundedRectangle(cornerRadius: cardRadius, style: .continuous))
                .scaleEffect(cardScale, anchor: .center)
                .offset(y: max(0, dragOffset))
                .ignoresSafeArea()
            }
            .simultaneousGesture(
                DragGesture(minimumDistance: 14)
                    .onChanged { value in
                        let dy = value.translation.height
                        let dx = value.translation.width
                        guard dy > 0, abs(dy) > abs(dx) else { return }
                        dragOffset = dy
                    }
                    .onEnded { value in
                        let dy = value.translation.height
                        let dx = value.translation.width
                        let velocityY = value.predictedEndTranslation.height - dy
                        if dy > screenH * 0.25 || (dy > 40 && velocityY > 240) {
                            if vm.showLyrics {
                                withAnimation(.interactiveSpring(response: 0.38, dampingFraction: 0.86)) {
                                    vm.showLyrics = false
                                    dragOffset = 0
                                }
                            } else {
                                closePlayer()
                            }
                        } else if dy < -60 && abs(dy) > abs(dx) && !vm.showLyrics {
                            withAnimation(.interactiveSpring(response: 0.38, dampingFraction: 0.86)) {
                                dragOffset = 0
                            }
                            vm.showQueue = true
                        } else {
                            withAnimation(.interactiveSpring(response: 0.38, dampingFraction: 0.86)) {
                                dragOffset = 0
                            }
                        }
                    }
            )
        }
        .sheet(isPresented: $vm.showQueue) {
            QueueSheetView()
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
    }

    private var nowPlayingContent: some View {
        let song = player.currentSong
        return VStack(spacing: 18) {
            // Top bar
            HStack {
                Button {
                    closePlayer()
                } label: {
                    Image(systemName: "chevron.down")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(theme.onSurface)
                        .frame(width: 44, height: 44)
                        .contentShape(Circle())
                        .liquidGlass(cornerRadius: 22)
                }
                .buttonStyle(ScalePressStyle())

                Spacer()

                VStack(spacing: 2) {
                    Text(player.remoteDeviceName.map { "Playing on \($0)" } ?? "Playing from \(player.sourceLabel)")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(theme.onSurface)
                        .lineLimit(1)
                    Text(theme.preset == .dynamic ? "Dynamic colour · \(theme.dynamicTintName)" : "Soundly")
                        .font(.system(size: 11))
                        .foregroundStyle(theme.onSurfaceMuted)
                }

                Spacer()

                Button {
                    if let song { vm.openOptions(for: song, fromPlayer: true) }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(theme.onSurface)
                        .frame(width: 44, height: 44)
                        .contentShape(Circle())
                        .liquidGlass(cornerRadius: 22)
                }
                .buttonStyle(ScalePressStyle())
            }
            .padding(.horizontal, 22)
            .padding(.top, 8)

            Spacer(minLength: 4)

            // Album Artwork
            CoverArtView(song: song, size: 300, cornerRadius: 28)
                .matchedGeometryEffect(id: "player_cover", in: namespace, isSource: vm.showPlayer)

            Spacer(minLength: 4)

            // Track Info + Like
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(song?.title ?? "Nothing playing")
                        .font(.system(size: 22, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                        .lineLimit(1)
                        .matchedGeometryEffect(id: "player_title", in: namespace, isSource: vm.showPlayer)
                    Text(song?.artist ?? "")
                        .font(.system(size: 15))
                        .foregroundStyle(theme.onSurfaceMuted)
                        .lineLimit(1)
                }
                Spacer()
                if let song {
                    Button {
                        vm.toggleLike(song)
                    } label: {
                        let liked = vm.isLiked(song)
                        Image(systemName: liked ? "heart.fill" : "heart")
                            .font(.system(size: 22, weight: .semibold))
                            .foregroundStyle(liked ? theme.accent : theme.onSurfaceMuted)
                            .frame(width: 46, height: 46)
                            .liquidGlass(cornerRadius: 23)
                    }
                    .buttonStyle(ScalePressStyle())
                }
            }
            .padding(.horizontal, 26)

            // Playback error banner + Request button if YouTube failed
            if let err = player.lastPlaybackError {
                HStack(spacing: 10) {
                    Text(err)
                        .font(.system(size: 12))
                        .foregroundStyle(.orange)
                    Spacer()
                    if SessionStore.shared.showRequestButton, let s = song, s.isYouTube, let vid = s.ytVideoId {
                        Button("Request") {
                            let yt = YtResult(youtubeId: vid, title: s.title, channel: s.artist, durationSec: s.durationSec, thumbnail: "", songId: nil, requestStatus: nil)
                            vm.requestYouTubeSong(yt)
                        }
                        .font(.system(size: 12, weight: .bold))
                        .foregroundStyle(theme.onAccent)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(theme.accent, in: Capsule())
                    }
                }
                .padding(.horizontal, 26)
            }

            // Seek Slider & Mono Timestamps (isolated observer)
            PlayerSeekSection()
                .padding(.horizontal, 26)

            // Transport Controls (Liquid Glass + Morphing Play/Pause)
            SoundlyGlassContainer(spacing: 18) {
                HStack(spacing: 22) {
                    Button {
                        Haptics.light()
                        player.previous()
                    } label: {
                        Image(systemName: "backward.fill")
                            .font(.system(size: 24, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 56, height: 56)
                            .soundlyGlass(in: Circle())
                    }
                    .buttonStyle(ScalePressStyle())

                    Button {
                        Haptics.medium()
                        player.togglePlayPause()
                    } label: {
                        ZStack {
                            if player.isLoading {
                                ProgressView().tint(theme.onSurface)
                            } else {
                                Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                                    .font(.system(size: 26, weight: .bold))
                                    .foregroundStyle(theme.onSurface)
                            }
                        }
                        .frame(width: player.isPlaying ? 72 : 84, height: 64)
                        .soundlyTintedGlass(
                            tint: theme.accent.opacity(0.42),
                            in: RoundedRectangle(cornerRadius: player.isPlaying ? 20 : 32, style: .continuous)
                        )
                        .animation(reduceMotion ? nil : .spring(response: 0.3, dampingFraction: 0.72), value: player.isPlaying)
                    }
                    .buttonStyle(ScalePressStyle())

                    Button {
                        Haptics.light()
                        player.next()
                    } label: {
                        Image(systemName: "forward.fill")
                            .font(.system(size: 24, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 56, height: 56)
                            .soundlyGlass(in: Circle())
                    }
                    .buttonStyle(ScalePressStyle())
                }
            }

            // Shuffle & Repeat Split Row
            HStack(spacing: 12) {
                Button {
                    Haptics.light()
                    player.shuffle.toggle()
                } label: {
                    Label("Shuffle", systemImage: "shuffle")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(player.shuffle ? theme.onAccent : theme.onSurface)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(player.shuffle ? theme.accent : theme.surfaceContainer.opacity(0.7), in: Capsule())
                }
                .buttonStyle(ScalePressStyle())

                Button {
                    Haptics.light()
                    player.cycleRepeat()
                } label: {
                    let label = player.repeatMode == 2 ? "Repeat one" : "Repeat"
                    let icon = player.repeatMode == 2 ? "repeat.1" : "repeat"
                    Label(label, systemImage: icon)
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(player.repeatMode > 0 ? theme.onAccent : theme.onSurface)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(player.repeatMode > 0 ? theme.accent : theme.surfaceContainer.opacity(0.7), in: Capsule())
                }
                .buttonStyle(ScalePressStyle())
            }
            .padding(.horizontal, 26)

            // Karaoke Vocal/Music Mix Card (when active)
            if vm.karaoke.on {
                VStack(spacing: 6) {
                    HStack {
                        Text("Music")
                        Spacer()
                        Text(vm.karaoke.loading ? "Loading karaoke…" : "Karaoke Mix")
                            .foregroundStyle(theme.accent)
                        Spacer()
                        Text("Vocals")
                    }
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(theme.onSurfaceMuted)
                    Slider(value: $vm.karaoke.mix, in: -1...1)
                        .tint(theme.accent)
                }
                .padding(12)
                .liquidGlass(cornerRadius: 16)
                .padding(.horizontal, 26)
            }

            // Bottom Pill Toolbar
            HStack(spacing: 0) {
                toolbarBtn("quote.bubble") { vm.showLyrics = true }
                toolbarBtn("list.bullet") { vm.showQueue = true }
                if vm.karaoke.status == "done" || vm.karaoke.canRequest {
                    toolbarBtn("mic.fill", active: vm.karaoke.on) { vm.toggleKaraoke() }
                }
                toolbarBtn("moon.zzz", active: player.sleepTimerEnd != nil || player.sleepAtEndOfSong) { vm.showSleepSheet = true }
                if let song {
                    ShareLink(item: "\(APIClient.shared.baseURL)/s/song/\(song.id)") {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .frame(maxWidth: .infinity, minHeight: 44)
                    }
                }
                toolbarBtn("airplayaudio", active: player.remoteDeviceName != nil) { vm.showDevicesSheet = true }
            }
            .padding(.horizontal, 8)
            .soundlyGlass(in: Capsule())
            .padding(.horizontal, 22)
            .padding(.bottom, 14)
        }
    }

    private func toolbarBtn(_ icon: String, active: Bool = false, action: @escaping () -> Void) -> some View {
        Button {
            Haptics.light()
            action()
        } label: {
            Image(systemName: icon)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(active ? theme.accent : theme.onSurface)
                .frame(maxWidth: .infinity, minHeight: 44)
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Isolated Seek Section (Only View Observing PlaybackProgress on Now Playing)

struct PlayerSeekSection: View {
    @ObservedObject var progress = AudioPlayerService.shared.progressState
    @EnvironmentObject var theme: ThemeManager

    var body: some View {
        VStack(spacing: 6) {
            Slider(
                value: Binding(
                    get: { progress.currentTime },
                    set: { AudioPlayerService.shared.seek(to: $0) }
                ),
                in: 0...max(1, progress.duration)
            )
            .tint(theme.accent)

            HStack {
                Text(formatTime(Int(progress.currentTime)))
                Spacer()
                Text(formatTime(Int(progress.duration)))
            }
            .font(.system(size: 12, weight: .medium, design: .monospaced))
            .foregroundStyle(theme.onSurfaceMuted)
        }
    }
}

// MARK: - Lyrics Screen Overlay

struct LyricsOverlayContent: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @ObservedObject var progress = AudioPlayerService.shared.progressState
    @State private var activeTab: String = "lyrics"

    private var activeIndex: Int? {
        guard vm.lyrics.synced else { return nil }
        let tNow = progress.currentTime + 0.25
        var lastMatch: Int? = nil
        for (idx, line) in vm.lyrics.lines.enumerated() {
            if let t = line.timeSec, t <= tNow {
                lastMatch = idx
            }
        }
        return lastMatch
    }

    private func resolvedWords(for index: Int) -> [LyricWord] {
        let lines = vm.lyrics.lines
        guard index >= 0 && index < lines.count else { return [] }
        let line = lines[index]
        if !line.words.isEmpty { return line.words }
        guard let start = line.timeSec else { return [] }
        let nextT = (index + 1 < lines.count) ? lines[index + 1].timeSec : nil
        let rawDur = nextT != nil ? (nextT! - start) : 4.0
        let dur = min(8.0, max(0.8, rawDur))
        let span = dur * 0.9
        let source = line.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "♪" : line.text
        let tokens = source.split(whereSeparator: { $0.isWhitespace }).map(String.init)
        guard !tokens.isEmpty else { return [] }
        func weight(_ w: String) -> Int {
            w.unicodeScalars.filter { CharacterSet.alphanumerics.contains($0) }.count + 1
        }
        let total = max(1, tokens.reduce(0) { $0 + weight($1) })
        var acc = 0
        return tokens.map { token in
            let wt = start + (Double(acc) / Double(total)) * span
            let wWeight = weight(token)
            acc += wWeight
            let wd = max(0.22, (Double(wWeight) / Double(total)) * span)
            return LyricWord(timeSec: wt, durationSec: wd, text: token)
        }
    }

    private func wordByWordText(for index: Int, nowSec: Double) -> Text {
        let words = resolvedWords(for: index)
        guard !words.isEmpty else {
            return Text(vm.lyrics.lines[index].text)
                .font(.system(size: 26, weight: .bold))
                .foregroundColor(.white)
        }
        var combined = Text("")
        for (idx, w) in words.enumerated() {
            let frac: Double
            if nowSec >= w.timeSec + w.durationSec {
                frac = 1.0
            } else if nowSec <= w.timeSec {
                frac = 0.0
            } else {
                frac = min(1.0, max(0.0, (nowSec - w.timeSec) / w.durationSec))
            }
            let alpha = 0.36 + 0.64 * frac
            let suffix = idx < words.count - 1 ? " " : ""
            let part = Text(w.text + suffix)
                .font(.system(size: 26, weight: frac > 0.2 ? .bold : .semibold))
                .foregroundColor(Color.white.opacity(alpha))
            combined = combined + part
        }
        return combined
    }

    var body: some View {
        VStack(spacing: 12) {
            HStack(spacing: 12) {
                Button {
                    vm.showLyrics = false
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(theme.onSurface)
                        .frame(width: 40, height: 40)
                        .liquidGlass(cornerRadius: 20)
                }

                CoverArtView(song: player.currentSong, size: 36, cornerRadius: 8)

                VStack(alignment: .leading, spacing: 2) {
                    Text(player.currentSong?.title ?? "")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                        .lineLimit(1)
                    Text(player.currentSong?.artist ?? "")
                        .font(.system(size: 12))
                        .foregroundStyle(theme.onSurfaceMuted)
                        .lineLimit(1)
                }

                Spacer()

                Button {
                    if let s = player.currentSong { vm.openOptions(for: s, fromPlayer: true) }
                } label: {
                    Image(systemName: "ellipsis")
                        .foregroundStyle(theme.onSurface)
                        .frame(width: 40, height: 40)
                        .liquidGlass(cornerRadius: 20)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 8)

            // Lyrics | Queue pill tabs
            HStack(spacing: 4) {
                ForEach(["lyrics", "queue"], id: \.self) { tab in
                    let isSelected = activeTab == tab
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) { activeTab = tab }
                    } label: {
                        Text(tab == "lyrics" ? "Lyrics" : "Queue")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(isSelected ? Color.white : Color.white.opacity(0.6))
                            .padding(.horizontal, 18)
                            .padding(.vertical, 7)
                            .background(
                                Capsule().fill(isSelected ? Color.white.opacity(0.18) : Color.clear)
                            )
                    }
                }
            }
            .padding(4)
            .background(Capsule().fill(Color.white.opacity(0.08)))

            if activeTab == "queue" {
                QueueSheetView()
            } else if vm.lyricsLoading {
                Spacer()
                ProgressView("Loading lyrics…")
                    .tint(theme.accent)
                    .foregroundStyle(theme.onSurfaceMuted)
                Spacer()
            } else if !vm.lyrics.found || vm.lyrics.lines.isEmpty {
                Spacer()
                EmptyStateView(icon: "quote.bubble", title: "No lyrics yet", message: "No lyrics for this song yet.")
                Spacer()
            } else {
                ScrollViewReader { proxy in
                    ScrollView(showsIndicators: false) {
                        LazyVStack(alignment: .leading, spacing: 20) {
                            let nowSec = progress.currentTime + 0.25
                            ForEach(Array(vm.lyrics.lines.enumerated()), id: \.element.id) { idx, line in
                                let isActive = vm.lyrics.synced && activeIndex == idx
                                let isPast = vm.lyrics.synced && (activeIndex != nil && idx < activeIndex!)
                                Group {
                                    if isActive {
                                        wordByWordText(for: idx, nowSec: nowSec)
                                            .shadow(color: Color.white.opacity(0.35), radius: 10, x: 0, y: 0)
                                    } else {
                                        Text(line.text)
                                            .font(.system(size: 21, weight: .semibold))
                                            .foregroundStyle(
                                                !vm.lyrics.synced
                                                    ? Color.white.opacity(0.85)
                                                    : (isPast ? Color.white.opacity(0.30) : Color.white.opacity(0.42))
                                            )
                                    }
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .scaleEffect(isActive ? 1.02 : 1.0, anchor: .leading)
                                .animation(.easeInOut(duration: 0.2), value: isActive)
                                .id(idx)
                                .onTapGesture {
                                    if let t = line.timeSec {
                                        Haptics.light()
                                        player.seek(to: t)
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 26)
                        .padding(.vertical, 64)
                    }
                    .onChange(of: activeIndex) { newIdx in
                        if let newIdx, activeTab == "lyrics" {
                            withAnimation(.easeInOut(duration: 0.35)) {
                                proxy.scrollTo(newIdx, anchor: .center)
                            }
                        }
                    }
                }
            }

            // Bottom Controls
            VStack(spacing: 10) {
                Slider(
                    value: Binding(get: { player.currentTime }, set: { player.seek(to: $0) }),
                    in: 0...max(1, player.duration)
                )
                .tint(theme.accent)

                HStack {
                    let fullText = vm.lyrics.lines.map(\.text).joined(separator: "\n")
                    ShareLink(item: fullText) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 18))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 44, height: 44)
                            .liquidGlass(cornerRadius: 22)
                    }
                    Spacer()
                    Button {
                        Haptics.light()
                        player.togglePlayPause()
                    } label: {
                        Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 22, weight: .bold))
                            .foregroundStyle(theme.onAccent)
                            .frame(width: 64, height: 52)
                            .background(theme.accent, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    }
                    Spacer()
                    Button {
                        vm.showLyrics = false
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 18))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 44, height: 44)
                            .liquidGlass(cornerRadius: 22)
                    }
                }
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 16)
        }
    }
}

// MARK: - Queue Sheet

struct QueueSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 12) {
                HStack {
                    Text("Up next")
                        .font(.system(size: 22, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    Spacer()
                    if !player.upNext.isEmpty {
                        Button("Clear") {
                            player.clearUpNext()
                        }
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(theme.accent)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 16)

                if let cur = player.currentSong {
                    HStack(spacing: 12) {
                        CoverArtView(song: cur, size: 46, cornerRadius: 10)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Now playing")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(theme.accent)
                            Text(cur.title)
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundStyle(theme.onSurface)
                                .lineLimit(1)
                        }
                        Spacer()
                        Button {
                            player.togglePlayPause()
                        } label: {
                            Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                                .foregroundStyle(theme.onSurface)
                                .frame(width: 38, height: 38)
                                .liquidGlass(cornerRadius: 19)
                        }
                    }
                    .padding(12)
                    .liquidGlass(cornerRadius: 16)
                    .padding(.horizontal, 20)
                }

                if player.upNext.isEmpty {
                    EmptyStateView(icon: "list.bullet", title: "Queue is empty", message: "Nothing queued after this song.")
                } else {
                    List {
                        ForEach(Array(player.upNext.enumerated()), id: \.element.id) { idx, song in
                            SongRowView(song: song) {
                                player.jumpTo(index: player.currentIndex + 1 + idx)
                            } onMore: {
                                vm.openOptions(for: song)
                            }
                            .listRowBackground(Color.clear)
                            .listRowSeparator(.hidden)
                        }
                        .onDelete { offsets in
                            for o in offsets.sorted(by: >) {
                                player.removeFromQueue(at: o)
                            }
                        }
                        .onMove { from, to in
                            player.moveInQueue(from: from, to: to)
                        }
                    }
                    .listStyle(.plain)
                    .scrollContentBackground(.hidden)
                }
            }
        }
    }
}

// MARK: - MiniPlayer Long-Press Menu Sheet

struct MiniPlayerMenuSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 10) {
                Text("Playback controls")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundStyle(theme.onSurface)
                    .padding(.top, 14)

                menuRow(icon: "shuffle", title: player.shuffle ? "Shuffle: On" : "Shuffle: Off") {
                    player.shuffle.toggle()
                    dismiss()
                }
                menuRow(icon: player.repeatMode == 2 ? "repeat.1" : "repeat", title: "Repeat: \(player.repeatMode == 0 ? "Off" : (player.repeatMode == 1 ? "All" : "One"))") {
                    player.cycleRepeat()
                    dismiss()
                }
                menuRow(icon: "moon.zzz", title: "Sleep timer") {
                    dismiss()
                    vm.showSleepSheet = true
                }
                menuRow(icon: "airplayaudio", title: "Connect to a device") {
                    dismiss()
                    vm.showDevicesSheet = true
                }
                Spacer()
            }
            .padding(.horizontal, 20)
        }
    }

    private func menuRow(icon: String, title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: icon)
                    .font(.system(size: 18))
                    .foregroundStyle(theme.accent)
                    .frame(width: 28)
                Text(title)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(theme.onSurface)
                Spacer()
            }
            .padding(14)
            .liquidGlass(cornerRadius: 16)
        }
        .buttonStyle(ScalePressStyle())
    }
}
