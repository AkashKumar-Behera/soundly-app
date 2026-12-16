import SwiftUI
import AVFoundation
import UniformTypeIdentifiers
import CryptoKit

struct GifSearchItem: Identifiable, Hashable {
    let id: String
    let title: String
    let previewUrl: String
    let url: String
}

/// Pro-gated Sticker & GIF picker sheet for Direct Chat and Jam Chat on iOS.
struct ChatMediaPickerSheet: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    @Environment(\.dismiss) private var dismiss

    let onSendSticker: (String) -> Void
    let onSendGif: (GifSearchItem) -> Void

    @State private var tab = 0 // 0 = Stickers, 1 = GIFs
    @State private var stickerShas: [String] = []
    @State private var showFileImporter = false
    @State private var importing = false

    @State private var gifQuery = ""
    @State private var gifs: [GifSearchItem] = []
    @State private var gifLoading = false
    @State private var gifUnavailable = false

    private var stickerDir: URL {
        let dir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("chat_stickers", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    var body: some View {
        ZStack {
            theme.background.ignoresSafeArea()
            VStack(spacing: 14) {
                if !vm.user.isPro {
                    Spacer()
                    Image(systemName: "sparkles")
                        .font(.system(size: 36))
                        .foregroundStyle(theme.accent)
                    Text("Stickers & GIFs are a Pro feature")
                        .font(.system(size: 19, weight: .bold))
                        .foregroundStyle(theme.onSurface)
                    Text("Upgrade to Soundly Pro to import custom sticker packs, search GIPHY GIFs, and send voice notes.")
                        .font(.system(size: 14))
                        .foregroundStyle(theme.onSurfaceMuted)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 24)
                    Button("Got it") { dismiss() }
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(theme.onAccent)
                        .frame(maxWidth: .infinity, minHeight: 46)
                        .background(theme.accent, in: Capsule())
                        .padding(.horizontal, 24)
                    Spacer()
                } else {
                    HStack(spacing: 6) {
                        Button("Stickers") { tab = 0 }
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(tab == 0 ? theme.onAccent : theme.onSurface)
                            .frame(maxWidth: .infinity, minHeight: 36)
                            .background(tab == 0 ? theme.accent : Color.clear, in: Capsule())
                        if !gifUnavailable {
                            Button("GIFs") { tab = 1 }
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(tab == 1 ? theme.onAccent : theme.onSurface)
                                .frame(maxWidth: .infinity, minHeight: 36)
                                .background(tab == 1 ? theme.accent : Color.clear, in: Capsule())
                        }
                    }
                    .padding(4)
                    .background(theme.surfaceHigh, in: Capsule())
                    .padding(.top, 14)

                    if tab == 0 {
                        HStack {
                            Text("\(stickerShas.count) stickers")
                                .font(.system(size: 13))
                                .foregroundStyle(theme.onSurfaceMuted)
                            Spacer()
                            Button(importing ? "Importing..." : "Import stickers") {
                                showFileImporter = true
                            }
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(theme.onSurface)
                            .padding(.horizontal, 14)
                            .frame(height: 34)
                            .background(theme.surfaceHigh, in: Capsule())
                        }

                        if stickerShas.isEmpty {
                            Text("Tap \"Import stickers\" to select .webp stickers from Files.")
                                .font(.system(size: 14))
                                .foregroundStyle(theme.onSurfaceMuted)
                                .padding(.top, 30)
                            Spacer()
                        } else {
                            ScrollView {
                                let cols = [GridItem(.adaptive(minimum: 74), spacing: 10)]
                                LazyVGrid(columns: cols, spacing: 10) {
                                    ForEach(stickerShas, id: \.self) { sha in
                                        let fileURL = stickerDir.appendingPathComponent("\(sha).webp")
                                        Button {
                                            onSendSticker(sha)
                                            dismiss()
                                        } label: {
                                            if let ui = UIImage(contentsOfFile: fileURL.path) {
                                                Image(uiImage: ui)
                                                    .resizable()
                                                    .scaledToFit()
                                                    .frame(width: 74, height: 74)
                                            } else {
                                                RoundedRectangle(cornerRadius: 10)
                                                    .fill(theme.surfaceHigh)
                                                    .frame(width: 74, height: 74)
                                            }
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }
                    } else {
                        TextField("Search GIFs (GIPHY)...", text: $gifQuery)
                            .foregroundStyle(theme.onSurface)
                            .padding(12)
                            .background(theme.surfaceHigh, in: Capsule())
                            .onChange(of: gifQuery) { _ in
                                Task { await loadGifs() }
                            }

                        if gifLoading && gifs.isEmpty {
                            ProgressView().tint(theme.accent).padding(.top, 30)
                            Spacer()
                        } else {
                            ScrollView {
                                let cols = [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)]
                                LazyVGrid(columns: cols, spacing: 8) {
                                    ForEach(gifs) { g in
                                        Button {
                                            onSendGif(g)
                                            dismiss()
                                        } label: {
                                            AsyncImage(url: URL(string: g.previewUrl)) { img in
                                                img.resizable().scaledToFill()
                                            } placeholder: {
                                                theme.surfaceHigh
                                            }
                                            .frame(height: 110)
                                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 18)
        }
        .fileImporter(isPresented: $showFileImporter, allowedContentTypes: [.webP, .image], allowsMultipleSelection: true) { result in
            guard case .success(let urls) = result else { return }
            importing = true
            Task {
                var count = 0
                for u in urls.prefix(40) {
                    let granted = u.startAccessingSecurityScopedResource()
                    defer { if granted { u.stopAccessingSecurityScopedResource() } }
                    guard let data = try? Data(contentsOf: u), !data.isEmpty, data.count <= 512 * 1024 else { continue }
                    let sha = SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
                    try? data.write(to: stickerDir.appendingPathComponent("\(sha).webp"))
                    _ = await uploadBinary(path: "/api/chat-media/stickers", contentType: "image/webp", data: data)
                    count += 1
                }
                reloadLocalStickers()
                importing = false
                vm.say(count > 0 ? "Imported \(count) stickers" : "No stickers imported")
            }
        }
        .task {
            reloadLocalStickers()
            if vm.user.isPro { await loadGifs() }
        }
    }

    private func reloadLocalStickers() {
        let files = (try? FileManager.default.contentsOfDirectory(at: stickerDir, includingPropertiesForKeys: nil)) ?? []
        stickerShas = files.filter { $0.pathExtension.lowercased() == "webp" }.map { $0.deletingPathExtension().lastPathComponent }
    }

    private func loadGifs() async {
        gifLoading = true
        let q = gifQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        let encoded = q.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        if let o = try? await APIClient.shared.callDict(method: "GET", path: "/api/gifs/search?q=\(encoded)") {
            if (o["error"] as? String) == "gif_unavailable" {
                gifUnavailable = true
                gifs = []
            } else {
                let arr = (o["results"] as? [[String: Any]]) ?? []
                gifs = arr.compactMap { item in
                    guard let id = item["id"] as? String, let url = item["url"] as? String else { return nil }
                    return GifSearchItem(id: id, title: (item["title"] as? String) ?? "", previewUrl: (item["previewUrl"] as? String) ?? url, url: url)
                }
            }
        }
        gifLoading = false
    }

    private func uploadBinary(path: String, contentType: String, data: Data) async -> String? {
        guard let url = URL(string: "\(APIClient.shared.baseURL)\(path)") else { return nil }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue(contentType, forHTTPHeaderField: "Content-Type")
        if let tok = SessionStore.shared.token {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        req.httpBody = data
        guard let (respData, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: respData) as? [String: Any] else { return nil }
        return json["id"] as? String
    }
}

/// Local on-device cache for chat voice notes (Caches/chat_voice/{id}.m4a).
enum ChatVoiceCache {
    static var voiceDir: URL {
        let dir = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("chat_voice", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func fileURL(for id: String) -> URL {
        voiceDir.appendingPathComponent("\(id).m4a")
    }

    static func hasVoice(_ id: String) -> Bool {
        let url = fileURL(for: id)
        guard let attrs = try? FileManager.default.attributesOfItem(atPath: url.path),
              let size = attrs[.size] as? NSNumber else { return false }
        return size.intValue > 0
    }

    @discardableResult
    static func saveVoice(_ id: String, data: Data) -> URL? {
        let url = fileURL(for: id)
        do {
            try data.write(to: url, options: .atomic)
            return url
        } catch {
            return nil
        }
    }
}

/// Hold-to-record voice note button for iOS chat composer (slide left to cancel, max 2 min AAC m4a).
struct VoiceRecordButtonView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var player: AudioPlayerService
    @EnvironmentObject var theme: ThemeManager
    let peerId: String
    let onVoiceSent: (String, Int) -> Void

    @State private var recording = false
    @State private var cancelled = false
    @State private var gestureHandled = false
    @State private var showMicSettingsAlert = false
    @State private var elapsed = 0
    @State private var recorder: AVAudioRecorder? = nil
    @State private var fileURL: URL? = nil
    @State private var timer: Timer? = nil

    var body: some View {
        HStack(spacing: 6) {
            if recording {
                Text(cancelled ? "Release to cancel" : "\(elapsed)s · ← Slide")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(cancelled ? .red : theme.accent)
            }
            Image(systemName: "mic.fill")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(recording ? theme.onAccent : theme.onSurface)
                .frame(width: 42, height: 42)
                .background(recording ? theme.accent : theme.surfaceHigh, in: Circle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { val in
                            if !gestureHandled {
                                gestureHandled = true
                                handleMicPress()
                            }
                            if recording && val.translation.width < -50 { cancelled = true }
                        }
                        .onEnded { _ in
                            gestureHandled = false
                            if recording { stopRecording(send: !cancelled) }
                        }
                )
        }
        .alert("Microphone Access Needed", isPresented: $showMicSettingsAlert) {
            Button("Open Settings") {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Soundly needs microphone permission to record voice notes in chat. Enable it in Settings.")
        }
    }

    private func handleMicPress() {
        guard vm.user.isPro else {
            vm.say("Voice notes are a Pro feature")
            return
        }
        if #available(iOS 17.0, *) {
            switch AVAudioApplication.shared.recordPermission {
            case .granted:
                startRecording()
            case .undetermined:
                AVAudioApplication.requestRecordPermission { granted in
                    if !granted {
                        DispatchQueue.main.async {
                            vm.say("Microphone permission required for voice notes")
                        }
                    }
                }
            case .denied:
                showMicSettingsAlert = true
            @unknown default:
                showMicSettingsAlert = true
            }
        } else {
            let session = AVAudioSession.sharedInstance()
            switch session.recordPermission {
            case .granted:
                startRecording()
            case .undetermined:
                session.requestRecordPermission { granted in
                    if !granted {
                        DispatchQueue.main.async {
                            vm.say("Microphone permission required for voice notes")
                        }
                    }
                }
            case .denied:
                showMicSettingsAlert = true
            @unknown default:
                showMicSettingsAlert = true
            }
        }
    }

    private func startRecording() {
        cancelled = false
        elapsed = 0
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("voice_\(UUID().uuidString).m4a")
        let settings: [String: Any] = [
            AVFormatIDKey: Int(kAudioFormatMPEG4AAC),
            AVSampleRateKey: 44100,
            AVNumberOfChannelsKey: 1,
            AVEncoderAudioQualityKey: AVAudioQuality.medium.rawValue
        ]
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetooth])
            try session.setActive(true)
            let rec = try AVAudioRecorder(url: url, settings: settings)
            guard rec.record(forDuration: 120) else {
                restoreAudioSession()
                vm.say("Could not start voice recording")
                return
            }
            recorder = rec
            fileURL = url
            recording = true
            timer?.invalidate()
            timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { _ in
                elapsed += 1
                if elapsed >= 120 { stopRecording(send: true) }
            }
        } catch {
            restoreAudioSession()
            vm.say("Could not start voice recording")
        }
    }

    private func restoreAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            if !player.isPlaying {
                try session.setActive(false, options: [.notifyOthersOnDeactivation])
            }
        } catch {
            // Never crash on session restoration
        }
    }

    private func stopRecording(send: Bool) {
        timer?.invalidate()
        timer = nil
        recorder?.stop()
        recorder = nil
        restoreAudioSession()
        let dur = max(1, elapsed)
        let url = fileURL
        fileURL = nil
        recording = false
        guard send, let url, let data = try? Data(contentsOf: url), !data.isEmpty else {
            if let url { try? FileManager.default.removeItem(at: url) }
            return
        }
        Task {
            guard let reqURL = URL(string: "\(APIClient.shared.baseURL)/api/chat-media/voice?to=\(peerId)") else { return }
            var req = URLRequest(url: reqURL)
            req.httpMethod = "POST"
            req.setValue("audio/mp4", forHTTPHeaderField: "Content-Type")
            if let tok = SessionStore.shared.token {
                req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
            }
            req.httpBody = data
            if let (respData, resp) = try? await URLSession.shared.data(for: req),
               let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
               let json = try? JSONSerialization.jsonObject(with: respData) as? [String: Any],
               let id = json["id"] as? String {
                ChatVoiceCache.saveVoice(id, data: data)
                onVoiceSent(id, dur)
            } else {
                vm.say("Could not upload voice note")
            }
            try? FileManager.default.removeItem(at: url)
        }
    }
}

/// Dedicated AVAudioPlayer controller for chat voice notes.
/// Plays one voice note at a time from local cache, pausing background music during playback.
@MainActor
final class VoiceNotePlayer: NSObject, ObservableObject, AVAudioPlayerDelegate {
    @Published private(set) var activeId: String? = nil
    @Published private(set) var isPlaying: Bool = false
    @Published private(set) var loadingId: String? = nil
    @Published private(set) var currentTime: TimeInterval = 0
    @Published private(set) var duration: TimeInterval = 0
    @Published private(set) var expiredIds: Set<String> = []

    private var audioPlayer: AVAudioPlayer? = nil
    private var timer: Timer? = nil
    private var musicWasPlaying = false
    private weak var musicPlayerRef: AudioPlayerService? = nil

    func toggle(voiceId: String, fallbackDurationSec: Int, musicPlayer: AudioPlayerService, onError: @escaping (String) -> Void) {
        guard !voiceId.isEmpty, !expiredIds.contains(voiceId) else { return }
        musicPlayerRef = musicPlayer

        if activeId == voiceId, let ap = audioPlayer {
            if isPlaying {
                ap.pause()
                isPlaying = false
                timer?.invalidate()
                timer = nil
                resumeMusicIfNeeded()
            } else {
                pauseMusicIfPlaying(musicPlayer)
                do {
                    try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default, options: [])
                    try AVAudioSession.sharedInstance().setActive(true)
                } catch {}
                ap.play()
                isPlaying = true
                startTimer()
            }
            return
        }

        stopPlayerOnly()
        loadingId = voiceId
        Task {
            let localURL: URL?
            if ChatVoiceCache.hasVoice(voiceId) {
                localURL = ChatVoiceCache.fileURL(for: voiceId)
            } else {
                localURL = await downloadVoice(voiceId: voiceId, onError: onError)
            }
            if loadingId == voiceId { loadingId = nil }
            guard let localURL else { return }
            startPlayback(voiceId: voiceId, url: localURL, fallbackDurationSec: fallbackDurationSec, musicPlayer: musicPlayer, onError: onError)
        }
    }

    private func downloadVoice(voiceId: String, onError: @escaping (String) -> Void) async -> URL? {
        guard let url = URL(string: "\(APIClient.shared.baseURL)/api/chat-media/voice/\(voiceId)") else { return nil }
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        if let tok = SessionStore.shared.token {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard let http = resp as? HTTPURLResponse else {
                onError("Could not load voice note")
                return nil
            }
            if http.statusCode == 410 || http.statusCode == 404 {
                expiredIds.insert(voiceId)
                return nil
            }
            guard (200...299).contains(http.statusCode), !data.isEmpty else {
                onError("Could not load voice note")
                return nil
            }
            return ChatVoiceCache.saveVoice(voiceId, data: data)
        } catch {
            onError("Could not load voice note")
            return nil
        }
    }

    private func startPlayback(voiceId: String, url: URL, fallbackDurationSec: Int, musicPlayer: AudioPlayerService, onError: @escaping (String) -> Void) {
        stopPlayerOnly()
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default, options: [])
            try AVAudioSession.sharedInstance().setActive(true)
            let ap = try AVAudioPlayer(contentsOf: url)
            ap.delegate = self
            ap.prepareToPlay()
            pauseMusicIfPlaying(musicPlayer)
            audioPlayer = ap
            activeId = voiceId
            duration = ap.duration > 0 ? ap.duration : TimeInterval(max(1, fallbackDurationSec))
            currentTime = 0
            isPlaying = ap.play()
            if isPlaying {
                startTimer()
            } else {
                stopPlayerOnly()
                resumeMusicIfNeeded()
                onError("Could not play voice note")
            }
        } catch {
            stopPlayerOnly()
            resumeMusicIfNeeded()
            onError("Could not play voice note")
        }
    }

    private func startTimer() {
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 0.15, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in
                guard let self, let ap = self.audioPlayer, self.isPlaying else { return }
                self.currentTime = ap.currentTime
            }
        }
    }

    private func pauseMusicIfPlaying(_ musicPlayer: AudioPlayerService) {
        if !musicWasPlaying && musicPlayer.isPlaying {
            musicWasPlaying = true
            musicPlayer.pause()
        }
    }

    private func resumeMusicIfNeeded() {
        if musicWasPlaying {
            musicWasPlaying = false
            musicPlayerRef?.resume()
        }
    }

    private func stopPlayerOnly() {
        timer?.invalidate()
        timer = nil
        audioPlayer?.stop()
        audioPlayer = nil
        activeId = nil
        isPlaying = false
        currentTime = 0
        duration = 0
    }

    func stop() {
        stopPlayerOnly()
        loadingId = nil
        resumeMusicIfNeeded()
    }

    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in
            self.stopPlayerOnly()
            self.resumeMusicIfNeeded()
        }
    }
}

private let iosVoiceWaveBars: [CGFloat] = [0.35, 0.7, 0.5, 0.9, 0.6, 0.4, 0.85, 1.0, 0.65, 0.45, 0.8, 0.55, 0.95, 0.5, 0.7, 0.4]

private func formatVoiceSeconds(_ sec: Int) -> String {
    let s = max(0, sec)
    return String(format: "%d:%02d", s / 60, s % 60)
}

struct VoiceNoteBubbleView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var player: AudioPlayerService
    @EnvironmentObject var theme: ThemeManager

    let voiceId: String
    let durationSec: Int
    let isMine: Bool
    @ObservedObject var voicePlayer: VoiceNotePlayer

    var body: some View {
        let isExpired = voiceId.isEmpty || voicePlayer.expiredIds.contains(voiceId)
        let isActive = voicePlayer.activeId == voiceId
        let isPlaying = isActive && voicePlayer.isPlaying
        let isLoading = voicePlayer.loadingId == voiceId

        let fg = isMine ? theme.onAccent : theme.onSurface
        let mutedFg = isMine ? theme.onAccent.opacity(0.75) : theme.onSurfaceMuted
        let bg = isMine ? theme.accent : theme.surfaceHigh

        if isExpired {
            HStack(spacing: 8) {
                Image(systemName: "mic.slash.fill")
                    .font(.system(size: 14))
                    .foregroundStyle(mutedFg)
                Text("Voice note expired")
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(mutedFg)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(bg, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        } else {
            let totalSec = durationSec > 0 ? durationSec : (isActive && voicePlayer.duration > 0 ? max(1, Int(voicePlayer.duration)) : 0)
            let elapsedSec = isActive ? Int(voicePlayer.currentTime) : 0
            let progress: CGFloat = (isActive && voicePlayer.duration > 0)
                ? min(1, max(0, CGFloat(voicePlayer.currentTime / voicePlayer.duration)))
                : 0

            HStack(spacing: 10) {
                Button {
                    voicePlayer.toggle(voiceId: voiceId, fallbackDurationSec: durationSec, musicPlayer: player) { msg in
                        vm.say(msg)
                    }
                } label: {
                    ZStack {
                        Circle()
                            .fill(isMine ? theme.onAccent.opacity(0.2) : theme.accent)
                            .frame(width: 34, height: 34)
                        if isLoading {
                            ProgressView()
                                .tint(theme.onAccent)
                                .scaleEffect(0.75)
                        } else {
                            Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundStyle(theme.onAccent)
                        }
                    }
                }
                .buttonStyle(.plain)

                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 3) {
                        ForEach(Array(iosVoiceWaveBars.enumerated()), id: \.offset) { idx, amp in
                            let filled = isActive && (CGFloat(idx) / CGFloat(iosVoiceWaveBars.count) <= progress)
                            Capsule()
                                .fill(filled ? fg : fg.opacity(0.32))
                                .frame(maxWidth: .infinity)
                                .frame(height: 5 + amp * 13)
                        }
                    }
                    .frame(height: 18)

                    Text(isActive ? "\(formatVoiceSeconds(elapsedSec)) / \(formatVoiceSeconds(totalSec))" : formatVoiceSeconds(totalSec))
                        .font(.system(size: 11, weight: .medium))
                        .foregroundStyle(mutedFg)
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 8)
            .frame(minWidth: 210, maxWidth: 260)
            .background(bg, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        }
    }
}
