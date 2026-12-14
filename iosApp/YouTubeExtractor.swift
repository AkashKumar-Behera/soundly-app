import Foundation

/// On-device iOS YouTube audio stream resolver (InnerTube IOS client),
/// falling back to Soundly's R2 /api/stream/<id> cache if direct extraction fails.
actor YouTubeExtractor {
    private let apiBase = "https://soundly.zemx.in"

    func resolveStreamURL(videoId: String, fallbackSongId: String? = nil, bearerToken: String? = nil) async -> URL? {
        if let direct = await extractViaInnerTube(videoId: videoId) {
            return direct
        }
        if let songId = fallbackSongId, let url = URL(string: "\(apiBase)/api/stream/\(songId)") {
            return url
        }
        return nil
    }

    private func extractViaInnerTube(videoId: String) async -> URL? {
        guard let endpoint = URL(string: "https://www.youtube.com/youtubei/v1/player?prettyPrint=false") else { return nil }
        var req = URLRequest(url: endpoint)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let payload: [String: Any] = [
            "videoId": videoId,
            "context": [
                "client": [
                    "clientName": "IOS",
                    "clientVersion": "19.29.1",
                    "hl": "en",
                    "gl": "IN",
                ]
            ]
        ]
        req.httpBody = try? JSONSerialization.data(withJSONObject: payload)
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let streaming = root["streamingData"] as? [String: Any],
              let formats = streaming["adaptiveFormats"] as? [[String: Any]] else {
            return nil
        }
        let audio = formats.first { f in
            let mime = (f["mimeType"] as? String) ?? ""
            return mime.hasPrefix("audio/mp4") && (f["url"] as? String) != nil
        } ?? formats.first { f in
            let mime = (f["mimeType"] as? String) ?? ""
            return mime.hasPrefix("audio/") && (f["url"] as? String) != nil
        }
        guard let urlStr = audio?["url"] as? String else { return nil }
        return URL(string: urlStr)
    }
}
