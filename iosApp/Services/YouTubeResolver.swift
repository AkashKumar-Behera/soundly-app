import Foundation
import YouTubeKit

struct YouTubeStreamCandidate: Hashable {
    let url: URL
    let userAgent: String
    let label: String
}

/// Resolves YouTube audio stream candidates on iOS using Innertube IOS (20.10.4) and ANDROID (20.10.38).
/// Order: IOS direct audio/mp4 -> IOS hlsManifestUrl -> ANDROID direct audio/mp4.
actor YouTubeResolver {
    static let shared = YouTubeResolver()

    private struct CachedCandidates {
        let candidates: [YouTubeStreamCandidate]
        let expiresAt: Date
    }

    private var cache: [String: CachedCandidates] = [:]

    private let androidVrUA = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    private let iosUA = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    private let androidUA = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"

    func invalidate(videoId: String) {
        cache = cache.filter { !$0.key.hasPrefix("\(videoId):") }
        PlaybackLogger.shared.log("YT cache invalidated for \(videoId)")
    }

    func resolveCandidates(videoId: String, quality: String = "auto") async -> [YouTubeStreamCandidate] {
        let key = "\(videoId):\(quality)"
        if let cached = cache[key], cached.expiresAt > Date(), !cached.candidates.isEmpty {
            PlaybackLogger.shared.log("YT cache hit for \(videoId) (\(cached.candidates.count) candidates)")
            return cached.candidates
        }

        var results: [YouTubeStreamCandidate] = []

        // 0. YouTubeKit (on-device JavaScriptCore n-param & signature solver — iOS equivalent of NewPipeExtractor)
        let ytKitCandidates = await resolveViaYouTubeKit(videoId: videoId, quality: quality)
        results.append(contentsOf: ytKitCandidates)

        // 1. Innertube ANDROID_VR client (fallback)
        let vrCandidates = await resolveInnertubeAndroidVR(videoId: videoId, quality: quality)
        results.append(contentsOf: vrCandidates)

        // 2. Innertube IOS client (HLS manifest + direct audio/mp4)
        let iosCandidates = await resolveInnertubeIOS(videoId: videoId, quality: quality)
        results.append(contentsOf: iosCandidates)

        // 3. Innertube ANDROID client (direct audio/mp4)
        let androidCandidates = await resolveInnertubeANDROID(videoId: videoId, quality: quality)
        results.append(contentsOf: androidCandidates)

        if !results.isEmpty {
            let expiry = results.first.map { parseExpiry($0.url) } ?? Date().addingTimeInterval(3600 * 3)
            cache[key] = CachedCandidates(candidates: results, expiresAt: expiry)
        }

        PlaybackLogger.shared.log("YT resolve finished for \(videoId): \(results.count) candidate(s)")
        return results
    }

    private func resolveViaYouTubeKit(videoId: String, quality: String) async -> [YouTubeStreamCandidate] {
        do {
            let yt = YouTube(videoID: videoId, methods: [.local, .remote])
            let streams = try await yt.streams
            let audioOnly = streams
                .filterAudioOnly()
                .filter { $0.isNativelyPlayable }
                .sorted { ($0.bitrate ?? 0) < ($1.bitrate ?? 0) }

            let picked: YouTubeKit.Stream?
            switch quality {
            case "low":
                picked = audioOnly.first
            case "normal":
                picked = audioOnly.min { abs(($0.bitrate ?? 0) - 128_000) < abs(($1.bitrate ?? 0) - 128_000) }
            default:
                picked = audioOnly.last
            }

            var out: [YouTubeStreamCandidate] = []
            if let p = picked {
                out.append(YouTubeStreamCandidate(url: p.url, userAgent: iosUA, label: "YouTubeKit audio"))
            }
            if let alt = audioOnly.last, alt.url != picked?.url {
                out.append(YouTubeStreamCandidate(url: alt.url, userAgent: iosUA, label: "YouTubeKit alt"))
            }
            PlaybackLogger.shared.log("YouTubeKit resolved \(out.count) stream(s) for \(videoId)")
            return out
        } catch {
            PlaybackLogger.shared.log("YouTubeKit error for \(videoId): \(error.localizedDescription)")
            return []
        }
    }

    private func resolveInnertubeAndroidVR(videoId: String, quality: String) async -> [YouTubeStreamCandidate] {
        let client: [String: Any] = [
            "clientName": "ANDROID_VR",
            "clientVersion": "1.61.48",
            "deviceMake": "Oculus",
            "deviceModel": "Quest 3",
            "androidSdkVersion": 32,
            "osName": "Android",
            "osVersion": "12L",
            "hl": "en",
            "gl": "US"
        ]
        guard let streaming = await fetchInnertubePlayer(
            videoId: videoId,
            client: client,
            userAgent: androidVrUA,
            clientNameHeader: "28",
            clientVersionHeader: "1.61.48",
            tag: "ANDROID_VR"
        ) else {
            return []
        }

        if let directURL = pickAudioMP4(from: streaming, quality: quality) {
            return [YouTubeStreamCandidate(url: directURL, userAgent: androidVrUA, label: "ANDROID_VR audio/mp4")]
        }
        return []
    }

    private func resolveInnertubeIOS(videoId: String, quality: String) async -> [YouTubeStreamCandidate] {
        let client: [String: Any] = [
            "clientName": "IOS",
            "clientVersion": "20.10.4",
            "deviceMake": "Apple",
            "deviceModel": "iPhone16,2",
            "osName": "iPhone",
            "osVersion": "18.3.2.22D82",
            "hl": "en",
            "gl": "US"
        ]
        guard let streaming = await fetchInnertubePlayer(
            videoId: videoId,
            client: client,
            userAgent: iosUA,
            clientNameHeader: "5",
            clientVersionHeader: "20.10.4",
            tag: "IOS"
        ) else {
            return []
        }

        var out: [YouTubeStreamCandidate] = []
        if let directURL = pickAudioMP4(from: streaming, quality: quality) {
            out.append(YouTubeStreamCandidate(url: directURL, userAgent: iosUA, label: "IOS audio/mp4"))
        }
        if let hlsStr = streaming["hlsManifestUrl"] as? String, let hlsURL = URL(string: hlsStr) {
            out.append(YouTubeStreamCandidate(url: hlsURL, userAgent: iosUA, label: "IOS HLS"))
        }
        return out
    }

    private func resolveInnertubeANDROID(videoId: String, quality: String) async -> [YouTubeStreamCandidate] {
        let client: [String: Any] = [
            "clientName": "ANDROID",
            "clientVersion": "20.10.38",
            "androidSdkVersion": 34,
            "osName": "Android",
            "osVersion": "14"
        ]
        guard let streaming = await fetchInnertubePlayer(
            videoId: videoId,
            client: client,
            userAgent: androidUA,
            clientNameHeader: "3",
            clientVersionHeader: "20.10.38",
            tag: "ANDROID"
        ) else {
            return []
        }

        if let directURL = pickAudioMP4(from: streaming, quality: quality) {
            return [YouTubeStreamCandidate(url: directURL, userAgent: androidUA, label: "ANDROID audio/mp4")]
        }
        return []
    }

    private func fetchInnertubePlayer(
        videoId: String,
        client: [String: Any],
        userAgent: String,
        clientNameHeader: String,
        clientVersionHeader: String,
        tag: String
    ) async -> [String: Any]? {
        guard let url = URL(string: "https://www.youtube.com/youtubei/v1/player?prettyPrint=false") else { return nil }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.timeoutInterval = 12
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        req.setValue(clientNameHeader, forHTTPHeaderField: "X-YouTube-Client-Name")
        req.setValue(clientVersionHeader, forHTTPHeaderField: "X-YouTube-Client-Version")

        let body: [String: Any] = [
            "videoId": videoId,
            "context": ["client": client],
            "contentCheckOk": true,
            "racyCheckOk": true
        ]
        req.httpBody = try? JSONSerialization.data(withJSONObject: body)

        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            let status = (resp as? HTTPURLResponse)?.statusCode ?? -1
            PlaybackLogger.shared.log("YT \(tag) HTTP \(status) for \(videoId)")
            guard (200...299).contains(status),
                  let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                return nil
            }
            if let playability = json["playabilityStatus"] as? [String: Any],
               let pStatus = playability["status"] as? String,
               pStatus != "OK" {
                let reason = (playability["reason"] as? String) ?? ""
                PlaybackLogger.shared.log("YT \(tag) playability=\(pStatus) reason=\(reason)")
            }
            return json["streamingData"] as? [String: Any]
        } catch {
            PlaybackLogger.shared.log("YT \(tag) request error: \(error.localizedDescription)")
            return nil
        }
    }

    private func pickAudioMP4(from streaming: [String: Any], quality: String) -> URL? {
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
            picked = audioFormats.min {
                abs((($0["bitrate"] as? Int) ?? 0) - 128_000) < abs((($1["bitrate"] as? Int) ?? 0) - 128_000)
            }
        default:
            picked = audioFormats.last
        }

        if let str = picked?["url"] as? String, let url = URL(string: str) {
            return url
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
