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

/// Hold-to-record voice note button for iOS chat composer (slide left to cancel, max 2 min AAC m4a).
struct VoiceRecordButtonView: View {
    @EnvironmentObject var vm: AppViewModel
    @EnvironmentObject var theme: ThemeManager
    let peerId: String
    let onVoiceSent: (String, Int) -> Void

    @State private var recording = false
    @State private var cancelled = false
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
                            if !recording { startRecording() }
                            if val.translation.width < -50 { cancelled = true }
                        }
                        .onEnded { _ in
                            if recording { stopRecording(send: !cancelled) }
                        }
                )
        }
    }

    private func startRecording() {
        guard vm.user.isPro else {
            vm.say("Voice notes are a Pro feature")
            return
        }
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
            try AVAudioSession.sharedInstance().setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker])
            try AVAudioSession.sharedInstance().setActive(true)
            let rec = try AVAudioRecorder(url: url, settings: settings)
            rec.record(forDuration: 120)
            recorder = rec
            fileURL = url
            recording = true
            timer?.invalidate()
            timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { _ in
                elapsed += 1
                if elapsed >= 120 { stopRecording(send: true) }
            }
        } catch {
            vm.say("Microphone permission required")
        }
    }

    private func stopRecording(send: Bool) {
        timer?.invalidate()
        timer = nil
        recorder?.stop()
        recorder = nil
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
                onVoiceSent(id, dur)
            } else {
                vm.say("Could not upload voice note")
            }
            try? FileManager.default.removeItem(at: url)
        }
    }
}
