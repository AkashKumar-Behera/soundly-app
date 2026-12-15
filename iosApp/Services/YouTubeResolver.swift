import Foundation

/// Resolves YouTube audio stream URLs on iOS (matching Android YtEngine.kt's resolve & fallback order).
/// Caches resolved URLs until expiry, supports quality/data-saver selection, and falls back across clients.
actor YouTubeResolver {
    static let shared = YouTubeResolver()

    private struct CachedStream {
        let url: URL
        let expiresAt: Date
    }

    private var cache: [String: CachedStream] = [:]

    func invalidate(videoId: String) {
        cache = cache.filter { !$0.key.hasPrefix("\(videoId):") }
    }

    func resolveAudioURL(videoId: String, quality: String = "auto") async -> URL? {
        let key = "\(videoId):\(quality)"
        if let cached = cache[key], cached.expiresAt > Date() {
            return cached.url
        }

        // 1. Try YouTube Innertube IOS client (returns direct m4a/aac streams compatible with AVPlayer)
        if let url = await resolveViaInnertube(videoId: videoId, quality: quality) {
            cache[key] = CachedStream(url: url, expiresAt: parseExpiry(url))
            return url
        }

        // 2. Fallback to Piped public instances
        let pipedHosts = [
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.yt"
        ]
        for host in pipedHosts {
            if let url = await resolveViaPiped(host: host, videoId: videoId, quality: quality) {
                cache[key] = CachedStream(url: url, expiresAt: parseExpiry(url))
                return url
            }
        }

        return nil
    }

    private func resolveViaInnertube(videoId: String, quality: String) async -> URL? {
        guard let url = URL(string: "https://www.youtube.com/youtubei/v1/player?prettyPrint=false") else { return nil }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X;)", forHTTPHeaderField: "User-Agent")

        let payload: [String: Any] = [
            "videoId": videoId,
            "context": [
                "client": [
                    "clientName": "IOS",
                    "clientVersion": "19.29.1",
                    "deviceMake": "Apple",
                    "deviceModel": "iPhone16,2",
                    "hl": "en",
                    "gl": "US"
                ]
            ]
        ]
        req.httpBody = try? JSONSerialization.data(withJSONObject: payload)

        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let streaming = json["streamingData"] as? [String: Any] else {
            return nil
        }

        let adaptive = (streaming["adaptiveFormats"] as? [[String: Any]]) ?? []
        let audioFormats = adaptive.filter { fmt in
            let mime = (fmt["mimeType"] as? String) ?? ""
            return mime.contains("audio/mp4") && (fmt["url"] as? String) != nil
        }.sorted { (($0["bitrate"] as? Int) ?? 0) < (($1["bitrate"] as? Int) ?? 0) }

        let picked: [String: Any]?
        switch quality {
        case "low":
            picked = audioFormats.first { (($0["bitrate"] as? Int) ?? 0) >= 48_000 } ?? audioFormats.first
        case "normal":
            picked = audioFormats.min { abs((($0["bitrate"] as? Int) ?? 0) - 128_000) < abs((($1["bitrate"] as? Int) ?? 0) - 128_000) }
        default:
            picked = audioFormats.last
        }

        if let str = picked?["url"] as? String, let streamURL = URL(string: str) {
            return streamURL
        }
        return nil
    }

    private func resolveViaPiped(host: String, videoId: String, quality: String) async -> URL? {
        guard let url = URL(string: "\(host)/streams/\(videoId)") else { return nil }
        var req = URLRequest(url: url)
        req.timeoutInterval = 8
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let streams = json["audioStreams"] as? [[String: Any]] else {
            return nil
        }
        let m4a = streams.filter { (($0["mimeType"] as? String) ?? "").contains("mp4") && ($0["url"] as? String) != nil }
            .sorted { (($0["bitrate"] as? Int) ?? 0) < (($1["bitrate"] as? Int) ?? 0) }
        let chosen = (quality == "low" ? m4a.first : m4a.last) ?? streams.first
        if let str = chosen?["url"] as? String, let streamURL = URL(string: str) {
            return streamURL
        }
        return nil
    }

    private func parseExpiry(_ url: URL) -> Date {
        if let comps = URLComponents(url: url, resolvingAgainstBaseURL: false),
           let expStr = comps.queryItems?.first(where: { $0.name == "expire" })?.value,
           let sec = TimeInterval(expStr) {
            let date = Date(timeIntervalSince1970: sec - 300)
            if date > Date().addingTimeInterval(60) { return date }
        }
        return Date().addingTimeInterval(3600 * 3)
    }
}
