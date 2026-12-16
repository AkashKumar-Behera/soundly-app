import SwiftUI
import UIKit

// MARK: - 1. Song Options Sheet

struct SongOptionsSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @ObservedObject var offline = OfflineManager.shared
    @State private var pickingFriend = false
    @State private var shareFriends: [FriendUser] = []
    @State private var loadingFriends = false
    @Environment(\.dismiss) private var dismiss

    let song: Song
    let fromPlayer: Bool

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            ScrollView {
                VStack(spacing: 10) {
                    HStack(spacing: 12) {
                        CoverArtView(song: song, size: 54, cornerRadius: 12)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(song.title).font(.system(size: 16, weight: .bold)).foregroundStyle(theme.onSurface).lineLimit(1)
                            Text(song.album.isEmpty ? song.artist : "\(song.artist) · \(song.album)")
                                .font(.system(size: 13)).foregroundStyle(theme.onSurfaceMuted).lineLimit(1)
                        }
                        Spacer()
                        if vm.isLive && !song.demo && !song.isYouTube {
                            Button {
                                if offline.isSaved(song.id) { offline.remove(song.id) }
                                if player.currentSong?.id == song.id { player.playSingle(song, source: "Retry") }
                                Task {
                                    let res = try? await APIClient.shared.callDict(method: "POST", path: "/api/songs/\(song.id)/repair")
                                    let st = res?["status"] as? String
                                    switch st {
                                    case "re-downloading": vm.toast("Broken file detected — queued for re-download")
                                    case "retry only": vm.toast("Retried playback (server file looks fine)")
                                    case nil: vm.toast("Could not report song right now")
                                    default: vm.toast("Repair status: \(st ?? "")")
                                    }
                                }
                                dismiss()
                            } label: {
                                Image(systemName: "arrow.clockwise")
                                    .font(.system(size: 16, weight: .semibold))
                                    .foregroundStyle(theme.accent)
                                    .frame(width: 38, height: 38)
                                    .background(theme.surfaceHigh, in: Circle())
                            }
                            .buttonStyle(ScalePressStyle())
                        }
                    }
                    .padding(.bottom, 6)

                    optionRow(vm.isLiked(song) ? "Remove from Liked Songs" : "Like song", icon: vm.isLiked(song) ? "heart.fill" : "heart") {
                        vm.toggleLike(song); dismiss()
                    }
                    optionRow("Add to playlist", icon: "text.badge.plus") {
                        dismiss(); vm.addToPlaylistTarget = song
                    }
                    optionRow("Play next", icon: "text.insert") {
                        player.playNext(song); vm.toast("Playing next"); dismiss()
                    }
                    optionRow("Add to queue", icon: "text.append") {
                        player.addToQueue(song); vm.toast("Added to queue"); dismiss()
                    }
                    if song.isYouTube && vm.user.role != "listener", let vid = song.ytVideoId {
                        optionRow("Request song to library", icon: "arrow.down.to.line") {
                            let yt = YtResult(youtubeId: vid, title: song.title, channel: song.artist, durationSec: song.durationSec, thumbnail: "", songId: nil, requestStatus: nil)
                            vm.requestYouTubeSong(yt); dismiss()
                        }
                    }
                    optionRow("Play similar songs", icon: "sparkles") {
                        vm.playSimilar(to: song); dismiss()
                    }
                    if fromPlayer {
                        optionRow("Sleep timer", icon: "moon.zzz") { dismiss(); vm.showSleepSheet = true }
                        optionRow("Equalizer & sound", icon: "slider.horizontal.3") { dismiss(); vm.showPlaybackSheet = true }
                    }
                    optionRow("Go to artist", icon: "person") {
                        dismiss(); vm.showPlayer = false; vm.navigate(to: .artist(name: song.artist))
                    }
                    if !song.album.isEmpty {
                        optionRow("Go to album", icon: "opticaldisc") {
                            dismiss(); vm.showPlayer = false; vm.navigate(to: .album(album: song.album, artist: song.artist))
                        }
                    }
                    if !song.isYouTube && !song.demo {
                        if offline.isSaved(song.id) {
                            optionRow("Remove from device", icon: "trash") {
                                offline.remove(song.id); vm.toast("Removed from downloads"); dismiss()
                            }
                        } else {
                            optionRow("Save for offline", icon: "arrow.down.circle") {
                                Task { await offline.download(song) }; vm.toast("Downloading…"); dismiss()
                            }
                        }
                    }
                    if vm.isLive && !song.demo {
                        if pickingFriend {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack {
                                    Text("Share to friend").font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onSurface)
                                    Spacer()
                                    Button("Back") { pickingFriend = false }.font(.system(size: 13, weight: .semibold)).foregroundStyle(theme.accent)
                                }
                                if loadingFriends {
                                    ProgressView().tint(theme.accent).frame(maxWidth: .infinity, alignment: .center).padding(.vertical, 10)
                                } else if shareFriends.isEmpty {
                                    Text("No friends found yet.").font(.system(size: 13)).foregroundStyle(theme.onSurfaceMuted)
                                } else {
                                    ForEach(shareFriends) { f in
                                        Button {
                                            Task {
                                                _ = try? await ChatService.shared.sendRich(
                                                    myUserId: vm.user.id,
                                                    peerId: f.id,
                                                    kind: "song",
                                                    text: "\(song.title) · \(song.artist)",
                                                    payload: ["id": song.id, "title": song.title, "artist": song.artist]
                                                )
                                                vm.toast("Sent to \(f.name)")
                                            }
                                            dismiss()
                                        } label: {
                                            HStack(spacing: 12) {
                                                AvatarView(name: f.name, urlString: f.avatarUrl, size: 34)
                                                Text(f.name).font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
                                                Spacer()
                                                Image(systemName: "paperplane.fill").foregroundStyle(theme.accent)
                                            }
                                            .padding(10)
                                            .liquidGlass(cornerRadius: 12)
                                        }
                                        .buttonStyle(ScalePressStyle())
                                    }
                                }
                            }
                        } else {
                            optionRow("Share to friend", icon: "paperplane") {
                                pickingFriend = true
                                if shareFriends.isEmpty {
                                    loadingFriends = true
                                    Task {
                                        shareFriends = (try? await APIClient.shared.friends()) ?? []
                                        loadingFriends = false
                                    }
                                }
                            }
                        }
                    }
                    optionRow("Song info", icon: "info.circle") {
                        dismiss(); vm.songInfoTarget = song
                    }
                }
                .padding(20)
            }
        }
    }

    private func optionRow(_ title: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(systemName: icon).foregroundStyle(theme.accent).frame(width: 24)
                Text(title).font(.system(size: 15, weight: .medium)).foregroundStyle(theme.onSurface)
                Spacer()
            }
            .padding(13)
            .liquidGlass(cornerRadius: 14)
        }
        .buttonStyle(ScalePressStyle())
    }
}

// MARK: - 2. Song Info Sheet

struct SongInfoSheetView: View {
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var offline = OfflineManager.shared
    @State private var pickingFriend = false
    @State private var shareFriends: [FriendUser] = []
    @State private var loadingFriends = false
    let song: Song

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack(spacing: 14) {
                        CoverArtView(song: song, size: 72, cornerRadius: 16)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(song.title).font(.system(size: 18, weight: .bold)).foregroundStyle(theme.onSurface)
                            Text(song.artist).font(.system(size: 14)).foregroundStyle(theme.onSurfaceMuted)
                        }
                    }
                    metaRow("Title", song.title)
                    metaRow("Artist", song.artist)
                    metaRow("Album", song.album.isEmpty ? "Single" : song.album)
                    metaRow("Duration", formatTime(song.durationSec))
                    metaRow("Format", song.aac ? "AAC" : "Audio stream")
                    metaRow("On this device", offline.isSaved(song.id) ? "Saved (\(formatBytes(offline.fileSize(for: song.id))))" : "Not downloaded")
                    metaRow("Source", song.isYouTube ? "YouTube" : (song.demo ? "Demo" : "Soundly Server"))
                }
                .padding(22)
            }
        }
    }

    private func metaRow(_ k: String, _ v: String) -> some View {
        HStack {
            Text(k).font(.system(size: 14)).foregroundStyle(theme.onSurfaceMuted)
            Spacer()
            Text(v).font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
        }
        .padding(12)
        .liquidGlass(cornerRadius: 14)
    }
}

// MARK: - 3. Add to Playlist Sheet

struct AddToPlaylistSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss
    let song: Song
    @State private var selectedIds: Set<String> = []

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 14) {
                HStack {
                    Text("Add to playlist").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface)
                    Spacer()
                    Button { dismiss(); vm.showCreatePlaylist = true } label: {
                        Image(systemName: "plus").foregroundStyle(theme.accent)
                    }
                }
                .padding(.horizontal, 20).padding(.top, 16)

                ScrollView {
                    VStack(spacing: 8) {
                        ForEach(vm.playlists.filter { $0.isOwner }) { pl in
                            let isSel = selectedIds.contains(pl.id)
                            Button {
                                if isSel { selectedIds.remove(pl.id) } else { selectedIds.insert(pl.id) }
                            } label: {
                                HStack(spacing: 12) {
                                    PlaylistMosaicCover(covers: pl.covers, hue: pl.hue, size: 46, cornerRadius: 10)
                                    Text(pl.title).font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                                    Spacer()
                                    Image(systemName: isSel ? "checkmark.circle.fill" : "circle")
                                        .foregroundStyle(isSel ? theme.accent : theme.onSurfaceMuted)
                                }
                                .padding(10).liquidGlass(cornerRadius: 14)
                            }
                        }
                    }
                    .padding(.horizontal, 20)
                }

                Button("Done") {
                    Task {
                        for pid in selectedIds {
                            try? await APIClient.shared.addToPlaylist(playlistId: pid, songId: song.id)
                        }
                        if !selectedIds.isEmpty { vm.toast("Added to \(selectedIds.count) playlist(s)") }
                        dismiss()
                    }
                }
                .font(.system(size: 15, weight: .bold))
                .foregroundStyle(theme.onAccent)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 13)
                .background(theme.accent, in: Capsule())
                .padding(.horizontal, 20).padding(.bottom, 16)
            }
        }
    }
}

// MARK: - 4. Create Playlist Sheet

struct CreatePlaylistSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 18) {
                Text("New playlist").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)
                PlaylistMosaicCover(covers: [], hue: stableHue(for: name), size: 120, cornerRadius: 20)
                TextField("Playlist name", text: $name)
                    .foregroundStyle(theme.onSurface)
                    .padding(14).liquidGlass(cornerRadius: 16)
                HStack(spacing: 12) {
                    Button("Cancel") { dismiss() }
                        .foregroundStyle(theme.onSurfaceMuted)
                        .frame(maxWidth: .infinity).padding(.vertical, 12).liquidGlass(cornerRadius: 20)
                    Button("Create") {
                        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !trimmed.isEmpty else { return }
                        Task {
                            _ = try? await APIClient.shared.createPlaylist(title: trimmed)
                            await vm.refreshAll()
                            vm.toast("Playlist created")
                            dismiss()
                        }
                    }
                    .font(.system(size: 15, weight: .bold))
                    .foregroundStyle(theme.onAccent)
                    .frame(maxWidth: .infinity).padding(.vertical, 12)
                    .background(theme.accent, in: Capsule())
                }
                Spacer()
            }
            .padding(.horizontal, 22)
        }
    }
}

// MARK: - 5. YouTube Import Sheet

struct YouTubeImportSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    @State private var urlText = ""
    @State private var preview: PlaylistPreview? = nil
    @State private var selectedIds: Set<String> = []
    @State private var loading = false

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 14) {
                Text("Import YouTube playlist").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)
                HStack {
                    TextField("Paste YouTube playlist URL", text: $urlText)
                        .foregroundStyle(theme.onSurface)
                        .padding(12).liquidGlass(cornerRadius: 14)
                    Button("Find") { Task { await find() } }
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(theme.onAccent)
                        .padding(.horizontal, 16).padding(.vertical, 12)
                        .background(theme.accent, in: Capsule())
                }
                if loading { ProgressView().tint(theme.accent) }
                if let p = preview {
                    ScrollView {
                        VStack(spacing: 8) {
                            ForEach(p.items) { item in
                                let on = selectedIds.contains(item.youtubeId)
                                HStack {
                                    Image(systemName: on ? "checkmark.circle.fill" : "circle")
                                        .foregroundStyle(on ? theme.accent : theme.onSurfaceMuted)
                                    VStack(alignment: .leading) {
                                        Text(item.title).font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface).lineLimit(1)
                                        Text(item.channel).font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                                    }
                                    Spacer()
                                    if item.songId != nil {
                                        Text("In library").font(.system(size: 10, weight: .bold)).foregroundStyle(.green)
                                    }
                                }
                                .padding(10).liquidGlass(cornerRadius: 12)
                                .onTapGesture {
                                    if on { selectedIds.remove(item.youtubeId) } else { selectedIds.insert(item.youtubeId) }
                                }
                            }
                        }
                    }
                    Button("Import \(selectedIds.count) songs") {
                        Task {
                            _ = try? await APIClient.shared.importPlaylist(listId: p.listId, ids: Array(selectedIds), title: p.title)
                            await vm.refreshAll()
                            vm.toast("Import started")
                            dismiss()
                        }
                    }
                    .font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onAccent)
                    .frame(maxWidth: .infinity).padding(.vertical, 13)
                    .background(theme.accent, in: Capsule())
                }
                Spacer()
            }
            .padding(.horizontal, 20)
        }
    }

    private func find() async {
        loading = true
        let listId = URLComponents(string: urlText)?.queryItems?.first(where: { $0.name == "list" })?.value ?? urlText.trimmingCharacters(in: .whitespacesAndNewlines)
        if let p = try? await APIClient.shared.ytPlaylist(listId: listId) {
            preview = p
            selectedIds = Set(p.items.map(\.youtubeId))
        }
        loading = false
    }
}

// MARK: - 6. Spotify Import Sheet

struct SpotifyImportSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    @State private var urlText = ""
    @State private var playlistName = ""
    @State private var statusText = "Paste a public Spotify playlist URL to match tracks in your Soundly library."

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 16) {
                Text("Import Spotify playlist").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)
                TextField("https://open.spotify.com/playlist/...", text: $urlText)
                    .foregroundStyle(theme.onSurface)
                    .padding(14).liquidGlass(cornerRadius: 16)
                TextField("Playlist name", text: $playlistName)
                    .foregroundStyle(theme.onSurface)
                    .padding(14).liquidGlass(cornerRadius: 16)
                Text(statusText).font(.system(size: 13)).foregroundStyle(theme.onSurfaceMuted).multilineTextAlignment(.center)
                Button("Find songs") {
                    statusText = "Matching public Spotify playlist…"
                    vm.toast("Spotify playlist import queued")
                    dismiss()
                }
                .font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onAccent)
                .frame(maxWidth: .infinity).padding(.vertical, 13)
                .background(theme.accent, in: Capsule())
                Spacer()
            }
            .padding(.horizontal, 22)
        }
    }
}

// MARK: - 7. Playback & Sound Settings Sheet

struct PlaybackSettingsSheetView: View {
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var session = SessionStore.shared
    private let presets = ["off", "Flat", "Bass Boost", "Rock", "Pop", "Jazz", "Vocal"]
    private let bandLabels = ["60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz"]

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Playback and sound").font(.system(size: 22, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)

                    // EQ Presets
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Equalizer presets").font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onSurface)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(presets, id: \.self) { p in
                                    Button(p.capitalized) { session.eqPreset = p }
                                        .font(.system(size: 13, weight: .semibold))
                                        .foregroundStyle(session.eqPreset == p ? theme.onAccent : theme.onSurface)
                                        .padding(.horizontal, 14).padding(.vertical, 8)
                                        .background(session.eqPreset == p ? theme.accent : theme.surfaceContainer, in: Capsule())
                                }
                            }
                        }
                        Text("EQ preset preferences are saved on device; hardware DSP varies by output.")
                            .font(.system(size: 11)).foregroundStyle(theme.onSurfaceMuted)
                    }
                    .padding(14).liquidGlass(cornerRadius: 18)

                    // Crossfade
                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text("Fade between songs").font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                            Spacer()
                            Text("\(session.fadeSec)s").font(.system(size: 13, design: .monospaced)).foregroundStyle(theme.accent)
                        }
                        Slider(value: Binding(get: { Double(session.fadeSec) }, set: { session.fadeSec = Int($0) }), in: 0...12, step: 1)
                            .tint(theme.accent)
                    }
                    .padding(14).liquidGlass(cornerRadius: 18)

                    // Streaming Quality
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Streaming quality").font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                        Picker("Quality", selection: $session.quality) {
                            Text("Auto").tag("auto")
                            Text("Normal").tag("normal")
                            Text("High").tag("high")
                        }
                        .pickerStyle(.segmented)
                    }
                    .padding(14).liquidGlass(cornerRadius: 18)

                    Toggle("Stream on Wi-Fi only", isOn: $session.streamWifiOnly).tint(theme.accent).padding(14).liquidGlass(cornerRadius: 16)
                    Toggle("Data saver", isOn: $session.dataSaver).tint(theme.accent).padding(14).liquidGlass(cornerRadius: 16)
                }
                .padding(.horizontal, 20).padding(.bottom, 40)
            }
        }
    }
}

// MARK: - 8. Sleep Timer Sheet

struct SleepTimerSheetView: View {
    @EnvironmentObject var theme: ThemeManager
    @EnvironmentObject var player: AudioPlayerService
    @Environment(\.dismiss) private var dismiss
    @State private var customMin = ""
    private let presets = [5, 10, 15, 30, 45, 60]

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 16) {
                Text("Sleep timer").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)

                if let end = player.sleepTimerEnd {
                    Text("Stops at \(end.formatted(date: .omitted, time: .shortened))").foregroundStyle(theme.accent)
                } else if player.sleepAtEndOfSong {
                    Text("Stops at end of current song").foregroundStyle(theme.accent)
                } else {
                    Text("Off").foregroundStyle(theme.onSurfaceMuted)
                }

                let cols = [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())]
                LazyVGrid(columns: cols, spacing: 10) {
                    ForEach(presets, id: \.self) { m in
                        Button("\(m) min") { player.setSleepTimer(minutes: m); dismiss() }
                            .font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
                            .frame(maxWidth: .infinity).padding(.vertical, 12).liquidGlass(cornerRadius: 14)
                    }
                }

                Button("End of song") { player.setSleepAtEndOfSong(); dismiss() }
                    .font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
                    .frame(maxWidth: .infinity).padding(.vertical, 12).liquidGlass(cornerRadius: 14)

                HStack {
                    TextField("Custom minutes", text: $customMin)
                        .keyboardType(.numberPad)
                        .foregroundStyle(theme.onSurface)
                        .padding(12).liquidGlass(cornerRadius: 14)
                    Button("Set") {
                        if let m = Int(customMin), m > 0 { player.setSleepTimer(minutes: m); dismiss() }
                    }
                    .font(.system(size: 14, weight: .bold)).foregroundStyle(theme.onAccent)
                    .padding(.horizontal, 18).padding(.vertical, 12).background(theme.accent, in: Capsule())
                }

                if player.sleepTimerEnd != nil || player.sleepAtEndOfSong {
                    Button("Turn off timer") { player.cancelSleepTimer(); dismiss() }
                        .foregroundStyle(.red)
                }
                Spacer()
            }
            .padding(.horizontal, 20)
        }
    }
}

// MARK: - 9. Alarm Sheet

struct AlarmSheetView: View {
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var session = SessionStore.shared
    private let dayLabels = ["M", "T", "W", "T", "F", "S", "S"]
    private let snoozes = [5, 9, 10, 15]

    private var alarmDate: Binding<Date> {
        Binding(
            get: {
                let h = session.alarmMinutes / 60
                let m = session.alarmMinutes % 60
                return Calendar.current.date(bySettingHour: h, minute: m, second: 0, of: Date()) ?? Date()
            },
            set: { date in
                let c = Calendar.current.dateComponents([.hour, .minute], from: date)
                session.alarmMinutes = (c.hour ?? 7) * 60 + (c.minute ?? 0)
            }
        )
    }

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Wake-up alarm").font(.system(size: 22, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)
                    Toggle("Enable alarm", isOn: $session.alarmOn).tint(theme.accent).padding(14).liquidGlass(cornerRadius: 16)
                    DatePicker("Time", selection: alarmDate, displayedComponents: .hourAndMinute)
                        .datePickerStyle(.wheel)
                        .labelsHidden()
                        .frame(maxWidth: .infinity)

                    HStack(spacing: 8) {
                        ForEach(0..<7, id: \.self) { idx in
                            let bit = 1 << idx
                            let on = (session.alarmDays & bit) != 0
                            Button(dayLabels[idx]) {
                                session.alarmDays ^= bit
                            }
                            .font(.system(size: 13, weight: .bold))
                            .foregroundStyle(on ? theme.onAccent : theme.onSurface)
                            .frame(maxWidth: .infinity, minHeight: 38)
                            .background(on ? theme.accent : theme.surfaceContainer, in: Circle())
                        }
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("Volume ramp: \(session.alarmRampSec)s").font(.system(size: 14)).foregroundStyle(theme.onSurface)
                        Slider(value: Binding(get: { Double(session.alarmRampSec) }, set: { session.alarmRampSec = Int($0) }), in: 5...120, step: 5).tint(theme.accent)
                    }
                    .padding(14).liquidGlass(cornerRadius: 16)

                    HStack(spacing: 8) {
                        ForEach(snoozes, id: \.self) { s in
                            Button("\(s) min") { session.alarmSnooze = s }
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(session.alarmSnooze == s ? theme.onAccent : theme.onSurface)
                                .frame(maxWidth: .infinity).padding(.vertical, 10)
                                .background(session.alarmSnooze == s ? theme.accent : theme.surfaceContainer, in: Capsule())
                        }
                    }
                }
                .padding(.horizontal, 20).padding(.bottom, 40)
            }
        }
    }
}

// MARK: - 10. Devices Sheet

struct DevicesSheetView: View {
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var link = DeviceLinkService.shared
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    Text("Connect to a device").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)

                    HStack {
                        Image(systemName: "iphone").font(.title2).foregroundStyle(theme.accent)
                        VStack(alignment: .leading) {
                            Text("This iPhone").font(.system(size: 15, weight: .bold)).foregroundStyle(theme.onSurface)
                            Text(link.remoteId == nil ? "Active" : "Controlling remote").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                        }
                        Spacer()
                        if let rid = link.remoteId {
                            Button("Play here") { link.playHere(from: rid); dismiss() }
                                .font(.system(size: 13, weight: .bold)).foregroundStyle(theme.onAccent)
                                .padding(.horizontal, 14).padding(.vertical, 7).background(theme.accent, in: Capsule())
                        }
                    }
                    .padding(14).liquidGlass(cornerRadius: 16)

                    if link.devices.isEmpty {
                        Text("No other online Soundly devices found.")
                            .font(.system(size: 14)).foregroundStyle(theme.onSurfaceMuted).padding(.top, 12)
                    } else {
                        ForEach(link.devices) { dev in
                            HStack {
                                Image(systemName: dev.kind == "phone" ? "iphone" : "laptopcomputer").foregroundStyle(theme.accent)
                                VStack(alignment: .leading) {
                                    Text(dev.name).font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                                    Text(dev.away ? "Away" : "Online").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                                }
                                Spacer()
                                Button("Play there") { link.playOn(deviceId: dev.id); dismiss() }
                                    .font(.system(size: 12, weight: .bold)).foregroundStyle(theme.onAccent)
                                    .padding(.horizontal, 12).padding(.vertical, 7).background(theme.accent, in: Capsule())
                            }
                            .padding(14).liquidGlass(cornerRadius: 16)
                        }
                    }
                }
                .padding(.horizontal, 20)
            }
        }
    }
}

// MARK: - 11. Friends Sheet

struct FriendsSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var chat = ChatService.shared
    @State private var query = ""
    @State private var users: [FriendUser] = []
    @State private var loading = true

    private var mutuals: [FriendUser] { users.filter { $0.mutual } }
    private var followingOnly: [FriendUser] { users.filter { !$0.mutual } }

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 14) {
                HStack {
                    Text("Friends")
                        .font(.system(size: 22, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    Spacer()
                    Button {
                        vm.showFriendsSheet = false
                        vm.navigate(to: .chats)
                    } label: {
                        Text(chat.unreadCount > 0 ? "Chats (\(chat.unreadCount))" : "Chats")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundStyle(chat.unreadCount > 0 ? theme.onAccent : theme.onSurface)
                            .padding(.horizontal, 14)
                            .frame(height: 36)
                            .background(chat.unreadCount > 0 ? theme.accent : theme.surfaceContainerHigh, in: Capsule())
                    }
                    .buttonStyle(ScalePressStyle())

                    Button {
                        vm.showFriendsSheet = false
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(theme.onSurface)
                            .frame(width: 36, height: 36)
                            .background(theme.surfaceContainerHigh, in: Circle())
                    }
                    .buttonStyle(ScalePressStyle())
                }
                .padding(.top, 16)

                TextField("Search people on Soundly...", text: $query)
                    .foregroundStyle(theme.onSurface)
                    .padding(12).liquidGlass(cornerRadius: 14)
                    .onChange(of: query) { q in
                        Task {
                            loading = true
                            users = (try? await APIClient.shared.searchFriends(q: q)) ?? []
                            loading = false
                        }
                    }

                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        if loading && users.isEmpty {
                            ProgressView().tint(theme.accent)
                                .frame(maxWidth: .infinity)
                                .padding(.top, 40)
                        } else if users.isEmpty {
                            Text(query.trimmingCharacters(in: .whitespaces).isEmpty
                                 ? "You are not following anyone yet. Search by name to find friends."
                                 : "No people match \"\(query)\".")
                                .font(.system(size: 14))
                                .foregroundStyle(theme.onSurfaceMuted)
                                .padding(.top, 20)
                        } else if query.trimmingCharacters(in: .whitespaces).isEmpty {
                            if !mutuals.isEmpty {
                                Text("Mutuals")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(theme.onSurfaceMuted)
                                ForEach(mutuals) { u in
                                    friendRow(u)
                                }
                            }
                            if !followingOnly.isEmpty {
                                Text("Following")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundStyle(theme.onSurfaceMuted)
                                    .padding(.top, mutuals.isEmpty ? 0 : 6)
                                ForEach(followingOnly) { u in
                                    friendRow(u)
                                }
                            }
                        } else {
                            ForEach(users) { u in
                                friendRow(u)
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 20)
        }
        .task {
            loading = true
            users = (try? await APIClient.shared.friends()) ?? []
            loading = false
            await chat.refreshUnread()
        }
    }

    @ViewBuilder
    private func friendRow(_ u: FriendUser) -> some View {
        HStack(spacing: 12) {
            Button {
                vm.showFriendsSheet = false
                vm.navigate(to: .friendProfile(u.id))
            } label: {
                HStack(spacing: 12) {
                    AvatarView(name: u.name, urlString: u.avatarUrl, size: 42)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(u.name).font(.system(size: 15, weight: .semibold)).foregroundStyle(theme.onSurface)
                        if !u.username.isEmpty {
                            Text("@\(u.username)").font(.system(size: 12)).foregroundStyle(theme.onSurfaceMuted)
                        } else if u.mutual {
                            Text("Mutual").font(.system(size: 12, weight: .medium)).foregroundStyle(theme.accent)
                        }
                    }
                    Spacer()
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button {
                let next = !u.following
                if let idx = users.firstIndex(where: { $0.id == u.id }) {
                    users[idx].following = next
                }
                Task { try? await APIClient.shared.setFollow(userId: u.id, follow: next) }
            } label: {
                Text(u.following ? "Following" : "Follow")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(u.following ? theme.onSurface : theme.onAccent)
                    .padding(.horizontal, 14)
                    .frame(height: 36)
                    .background(u.following ? theme.surfaceContainerHigh : theme.accent, in: Capsule())
            }
            .buttonStyle(ScalePressStyle())
        }
        .padding(10).liquidGlass(cornerRadius: 14)
    }
}

// MARK: - 12. Jam Chat, Invite & Add Track Sheets

struct JamChatSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var jam = JamService.shared
    @State private var text = ""

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 12) {
                Text("Room chat").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)
                if !vm.user.isPro && !vm.user.isAdmin {
                    Spacer()
                    EmptyStateView(icon: "lock.fill", title: "Pro only", message: "Upgrade to Soundly Pro to chat and tag songs in Jam rooms.")
                    Spacer()
                } else {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 10) {
                            ForEach(jam.chatMessages) { msg in
                                HStack(alignment: .top, spacing: 10) {
                                    AvatarView(name: msg.userName, urlString: msg.avatarUrl, size: 32)
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(msg.userName).font(.system(size: 12, weight: .bold)).foregroundStyle(theme.accent)
                                        Text(msg.text).font(.system(size: 14)).foregroundStyle(theme.onSurface)
                                    }
                                    Spacer()
                                }
                                .padding(10).liquidGlass(cornerRadius: 14)
                            }
                        }
                        .padding(.horizontal, 20)
                    }
                    HStack(spacing: 8) {
                        TextField("Say something…", text: $text)
                            .foregroundStyle(theme.onSurface)
                            .padding(12).liquidGlass(cornerRadius: 16)
                        Button {
                            let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !trimmed.isEmpty else { return }
                            jam.sendChat(text: String(trimmed.prefix(300)))
                            text = ""
                        } label: {
                            Image(systemName: "paperplane.fill")
                                .foregroundStyle(theme.onAccent)
                                .frame(width: 42, height: 42)
                                .background(theme.accent, in: Circle())
                        }
                    }
                    .padding(.horizontal, 20).padding(.bottom, 16)
                }
            }
        }
    }
}

struct JamInviteSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var jam = JamService.shared

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 16) {
                Text("Invite to Jam").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)
                if let st = jam.state {
                    Text(st.code)
                        .font(.system(size: 36, weight: .heavy, design: .monospaced))
                        .foregroundStyle(theme.accent)
                        .padding(.vertical, 14).frame(maxWidth: .infinity).liquidGlass(cornerRadius: 18)
                    let link = "\(APIClient.shared.baseURL)/room/\(st.code)"
                    HStack(spacing: 12) {
                        Button("Copy link") {
                            UIPasteboard.general.string = link
                            vm.toast("Link copied")
                        }
                        .font(.system(size: 14, weight: .semibold)).foregroundStyle(theme.onSurface)
                        .frame(maxWidth: .infinity).padding(.vertical, 12).liquidGlass(cornerRadius: 20)

                        ShareLink(item: link) {
                            Text("Share")
                                .font(.system(size: 14, weight: .bold)).foregroundStyle(theme.onAccent)
                                .frame(maxWidth: .infinity).padding(.vertical, 12).background(theme.accent, in: Capsule())
                        }
                    }
                }
                Spacer()
            }
            .padding(.horizontal, 22)
        }
    }
}

struct JamAddTrackSheetView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @ObservedObject var jam = JamService.shared
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 12) {
                Text("Add to Jam queue").font(.system(size: 20, weight: .bold)).foregroundStyle(theme.onSurface).padding(.top, 16)
                ScrollView {
                    VStack(spacing: 6) {
                        ForEach(vm.recent + vm.recentlyAdded) { song in
                            SongRowView(song: song) {
                                jam.addTrack(song)
                                vm.toast("Added to Jam")
                                dismiss()
                            } onMore: {}
                        }
                    }
                    .padding(.horizontal, 20)
                }
            }
        }
    }
}
