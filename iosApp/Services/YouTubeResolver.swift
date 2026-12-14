import Foundation

/// Resolves YouTube audio streams on-device via InnerTube IOS client,
/// falling back to Soundly's R2 /api/stream/<id> cache if direct extraction fails.
actor YouTubeResolver {
    func resolveStreamURL(for song: Song) async -> URL? {
        if let vid = song.youtubeVideoId {
            if let direct = await extractViaInnerTube(videoId: vid) {
                return direct
            }
        }
        return APIClient.shared.streamURL(for: song.id)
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
            ((f["mimeType"] as? String) ?? "").hasPrefix("audio/mp4") && f["url"] != nil
        } ?? formats.first { f in
            ((f["mimeType"] as? String) ?? "").hasPrefix("audio/") && f["url"] != nil
        }
        guard let urlStr = audio?["url"] as? String else { return nil }
        return URL(string: urlStr)
    }
}
