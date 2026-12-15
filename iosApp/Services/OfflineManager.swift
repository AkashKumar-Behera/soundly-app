import Foundation

/// Ports Android's Offline.kt: downloads songs with real audio file extensions (.m4a/.mp3/.aac/.webm),
/// validates HTTP 200/206 + audio/* MIME type, migrates legacy .audio files, and serves local URLs.
@MainActor
final class OfflineManager: ObservableObject {
    static let shared = OfflineManager()

    private struct OfflineEntry: Codable {
        let song: Song
        var ext: String
    }

    @Published private(set) var savedSongs: [Song] = []
    @Published private(set) var downloadingProgress: [String: Double] = [:]
    @Published private(set) var usedBytes: Int64 = 0
    @Published var lastError: String? = nil

    private var extensionsById: [String: String] = [:]
    private let dir: URL
    private let metaURL: URL

    private init() {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        dir = docs.appendingPathComponent("offline_songs", isDirectory: true)
        metaURL = dir.appendingPathComponent("index.json")
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        loadIndex()
        migrateLegacyAudioFiles()
        recalcBytes()
    }

    private func safeBaseName(for songId: String) -> String {
        songId.replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: ":", with: "_")
    }

    func fileURL(for songId: String) -> URL {
        let ext = extensionsById[songId] ?? "m4a"
        return dir.appendingPathComponent("\(safeBaseName(for: songId)).\(ext)")
    }

    func isSaved(_ songId: String) -> Bool {
        savedSongs.contains { $0.id == songId } && FileManager.default.fileExists(atPath: fileURL(for: songId).path)
    }

    func localURL(for songId: String) -> URL? {
        let url = fileURL(for: songId)
        if FileManager.default.fileExists(atPath: url.path) {
            return url
        }
        // Fallback check common extensions if index missed it
        for ext in ["m4a", "mp3", "aac", "webm"] {
            let candidate = dir.appendingPathComponent("\(safeBaseName(for: songId)).\(ext)")
            if FileManager.default.fileExists(atPath: candidate.path) {
                extensionsById[songId] = ext
                return candidate
            }
        }
        return nil
    }

    func fileSize(for songId: String) -> Int64 {
        guard let url = localURL(for: songId) else { return 0 }
        let attrs = try? FileManager.default.attributesOfItem(atPath: url.path)
        return (attrs?[.size] as? Int64) ?? 0
    }

    var freeDiskBytes: Int64 {
        let attrs = try? FileManager.default.attributesOfFileSystem(forPath: dir.path)
        return (attrs?[.systemFreeSize] as? Int64) ?? 0
    }

    func download(_ song: Song) async {
        guard !song.demo, !song.isYouTube else { return }
        guard !isSaved(song.id), downloadingProgress[song.id] == nil else { return }
        guard let url = APIClient.shared.streamURL(songId: song.id) else { return }

        lastError = nil
        downloadingProgress[song.id] = 0.05
        var req = URLRequest(url: url)
        if let tok = APIClient.shared.bearerToken, !tok.isEmpty {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }

        do {
            let (tempURL, resp) = try await URLSession.shared.download(for: req)
            guard let http = resp as? HTTPURLResponse, (http.statusCode == 200 || http.statusCode == 206) else {
                try? FileManager.default.removeItem(at: tempURL)
                downloadingProgress.removeValue(forKey: song.id)
                let code = (resp as? HTTPURLResponse)?.statusCode ?? -1
                lastError = "Download failed (HTTP \(code))"
                PlaybackLogger.shared.log("Offline download failed for \(song.id): HTTP \(code)")
                return
            }

            let contentType = (http.value(forHTTPHeaderField: "Content-Type") ?? "").lowercased()
            guard contentType.hasPrefix("audio/") || contentType.isEmpty else {
                try? FileManager.default.removeItem(at: tempURL)
                downloadingProgress.removeValue(forKey: song.id)
                lastError = "Download failed: server returned \(contentType)"
                PlaybackLogger.shared.log("Offline download rejected non-audio Content-Type=\(contentType) for \(song.id)")
                return
            }

            let ext = extensionForMime(contentType, url: resp.url) ?? detectExtensionFromHeader(url: tempURL)
            extensionsById[song.id] = ext
            let dest = dir.appendingPathComponent("\(safeBaseName(for: song.id)).\(ext)")
            if FileManager.default.fileExists(atPath: dest.path) {
                try? FileManager.default.removeItem(at: dest)
            }
            try FileManager.default.moveItem(at: tempURL, to: dest)
            downloadingProgress.removeValue(forKey: song.id)
            if !savedSongs.contains(where: { $0.id == song.id }) {
                savedSongs.insert(song, at: 0)
            }
            saveIndex()
            recalcBytes()
            PlaybackLogger.shared.log("Offline saved \(song.id) as .\(ext) (\(formatBytes(fileSize(for: song.id))))")
        } catch {
            downloadingProgress.removeValue(forKey: song.id)
            lastError = "Download failed: \(error.localizedDescription)"
            PlaybackLogger.shared.log("Offline download error for \(song.id): \(error.localizedDescription)")
        }
    }

    func remove(_ songId: String) {
        if let url = localURL(for: songId) {
            try? FileManager.default.removeItem(at: url)
        }
        extensionsById.removeValue(forKey: songId)
        savedSongs.removeAll { $0.id == songId }
        saveIndex()
        recalcBytes()
    }

    func removeAll() {
        for s in savedSongs {
            if let url = localURL(for: s.id) {
                try? FileManager.default.removeItem(at: url)
            }
        }
        extensionsById.removeAll()
        savedSongs.removeAll()
        saveIndex()
        recalcBytes()
    }

    func clearImageCache() {
        URLCache.shared.removeAllCachedResponses()
        ImageDiskCache.shared.clearAll()
    }

    // MARK: - MIME & Magic-Byte Detection

    private func extensionForMime(_ mime: String, url: URL?) -> String? {
        if mime.contains("audio/mp4") || mime.contains("audio/x-m4a") || mime.contains("audio/m4a") { return "m4a" }
        if mime.contains("audio/mpeg") || mime.contains("audio/mp3") { return "mp3" }
        if mime.contains("audio/aac") { return "aac" }
        if mime.contains("audio/webm") { return "webm" }
        if let pathExt = url?.pathExtension.lowercased(), ["m4a", "mp3", "aac", "webm"].contains(pathExt) {
            return pathExt
        }
        return nil
    }

    private func detectExtensionFromHeader(url: URL) -> String {
        guard let handle = try? FileHandle(forReadingFrom: url) else { return "m4a" }
        defer { try? handle.close() }
        let header = (try? handle.read(upToCount: 12)) ?? Data()
        let bytes = [UInt8](header)
        if bytes.count >= 8 && bytes[4] == 0x66 && bytes[5] == 0x74 && bytes[6] == 0x79 && bytes[7] == 0x70 {
            return "m4a" // "ftyp"
        }
        if bytes.count >= 3 && bytes[0] == 0x49 && bytes[1] == 0x44 && bytes[2] == 0x33 {
            return "mp3" // "ID3"
        }
        if bytes.count >= 2 && bytes[0] == 0xFF && (bytes[1] == 0xFB || bytes[1] == 0xF3 || bytes[1] == 0xF2) {
            return "mp3"
        }
        return "m4a"
    }

    private func migrateLegacyAudioFiles() {
        let files = (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
        var migrated = false
        for f in files where f.pathExtension.lowercased() == "audio" {
            let ext = detectExtensionFromHeader(url: f)
            let base = f.deletingPathExtension().lastPathComponent
            let newURL = dir.appendingPathComponent("\(base).\(ext)")
            do {
                if FileManager.default.fileExists(atPath: newURL.path) {
                    try? FileManager.default.removeItem(at: newURL)
                }
                try FileManager.default.moveItem(at: f, to: newURL)
                for s in savedSongs where safeBaseName(for: s.id) == base {
                    extensionsById[s.id] = ext
                }
                migrated = true
                PlaybackLogger.shared.log("Migrated legacy \(f.lastPathComponent) -> \(newURL.lastPathComponent)")
            } catch {
                PlaybackLogger.shared.log("Failed to migrate \(f.lastPathComponent): \(error.localizedDescription)")
            }
        }
        if migrated { saveIndex() }
    }

    private func loadIndex() {
        guard let data = try? Data(contentsOf: metaURL) else {
            savedSongs = []
            return
        }
        if let entries = try? JSONDecoder().decode([OfflineEntry].self, from: data) {
            var map: [String: String] = [:]
            var songs: [Song] = []
            for e in entries {
                map[e.song.id] = e.ext
                songs.append(e.song)
            }
            extensionsById = map
            savedSongs = songs
        } else if let legacySongs = try? JSONDecoder().decode([Song].self, from: data) {
            savedSongs = legacySongs
        }
    }

    private func saveIndex() {
        let entries = savedSongs.map { OfflineEntry(song: $0, ext: extensionsById[$0.id] ?? "m4a") }
        if let data = try? JSONEncoder().encode(entries) {
            try? data.write(to: metaURL, options: .atomic)
        }
    }

    private func recalcBytes() {
        var total: Int64 = 0
        for s in savedSongs {
            total += fileSize(for: s.id)
        }
        usedBytes = total
    }
}
