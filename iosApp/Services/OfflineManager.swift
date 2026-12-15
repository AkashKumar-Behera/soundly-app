import Foundation

/// Ports Android's Offline.kt: downloads songs to app storage with Bearer auth,
/// tracks progress, serves local playback URLs, and manages storage/caches.
@MainActor
final class OfflineManager: ObservableObject {
    static let shared = OfflineManager()

    @Published private(set) var savedSongs: [Song] = []
    @Published private(set) var downloadingProgress: [String: Double] = [:]
    @Published private(set) var usedBytes: Int64 = 0

    private let dir: URL
    private let metaURL: URL

    private init() {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        dir = docs.appendingPathComponent("offline_songs", isDirectory: true)
        metaURL = dir.appendingPathComponent("index.json")
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        loadIndex()
        recalcBytes()
    }

    func fileURL(for songId: String) -> URL {
        let safe = songId.replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: ":", with: "_")
        return dir.appendingPathComponent("\(safe).audio")
    }

    func isSaved(_ songId: String) -> Bool {
        savedSongs.contains { $0.id == songId } && FileManager.default.fileExists(atPath: fileURL(for: songId).path)
    }

    func localURL(for songId: String) -> URL? {
        let url = fileURL(for: songId)
        return FileManager.default.fileExists(atPath: url.path) ? url : nil
    }

    func fileSize(for songId: String) -> Int64 {
        let url = fileURL(for: songId)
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

        downloadingProgress[song.id] = 0.05
        var req = URLRequest(url: url)
        if let tok = APIClient.shared.bearerToken, !tok.isEmpty {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }

        do {
            let (tempURL, resp) = try await URLSession.shared.download(for: req)
            guard let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                downloadingProgress.removeValue(forKey: song.id)
                return
            }
            let dest = fileURL(for: song.id)
            if FileManager.default.fileExists(atPath: dest.path) {
                try? FileManager.default.removeItem(at: dest)
            }
            try FileManager.default.moveItem(at: tempURL, to: dest)
            downloadingProgress.removeValue(forKey: song.id)
            if !savedSongs.contains(where: { $0.id == song.id }) {
                savedSongs.insert(song, at: 0)
                saveIndex()
            }
            recalcBytes()
        } catch {
            downloadingProgress.removeValue(forKey: song.id)
        }
    }

    func remove(_ songId: String) {
        try? FileManager.default.removeItem(at: fileURL(for: songId))
        savedSongs.removeAll { $0.id == songId }
        saveIndex()
        recalcBytes()
    }

    func removeAll() {
        for s in savedSongs {
            try? FileManager.default.removeItem(at: fileURL(for: s.id))
        }
        savedSongs.removeAll()
        saveIndex()
        recalcBytes()
    }

    func clearImageCache() {
        URLCache.shared.removeAllCachedResponses()
    }

    private func loadIndex() {
        guard let data = try? Data(contentsOf: metaURL),
              let decoded = try? JSONDecoder().decode([Song].self, from: data) else {
            savedSongs = []
            return
        }
        savedSongs = decoded.filter { FileManager.default.fileExists(atPath: fileURL(for: $0.id).path) }
    }

    private func saveIndex() {
        if let data = try? JSONEncoder().encode(savedSongs) {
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
