import Foundation

/// Remote YouTube resolver config, anonymous telemetry, 5h URL cache, and instant-intro helper.
actor ResolverConfigService {
    static let shared = ResolverConfigService()

    struct ClientSpec: Codable {
        let name: String
        let version: String
        let enabled: Bool
    }

    private struct CachedURL {
        let url: URL
        let expiresAt: Date
    }

    private var clients: [ClientSpec] = [
        ClientSpec(name: "ANDROID_VR", version: "1.60.19", enabled: true),
        ClientSpec(name: "IOS", version: "20.10.4", enabled: true),
        ClientSpec(name: "WEB_EMBEDDED_PLAYER", version: "1.20250101.01.00", enabled: true),
    ]
    private var urlCache: [String: CachedURL] = [:]
    private let cacheTTL: TimeInterval = 5 * 3600

    /// Settings toggle "Instant start (beta)", default on.
    nonisolated static var instantStartEnabled: Bool {
        get {
            if UserDefaults.standard.object(forKey: "soundly_instant_start_beta") == nil { return true }
            return UserDefaults.standard.bool(forKey: "soundly_instant_start_beta")
        }
        set {
            UserDefaults.standard.set(newValue, forKey: "soundly_instant_start_beta")
        }
    }

    func cachedStreamURL(for videoId: String) -> URL? {
        guard let entry = urlCache[videoId], entry.expiresAt > Date() else {
            urlCache[videoId] = nil
            return nil
        }
        return entry.url
    }

    func cacheStreamURL(_ url: URL, for videoId: String) {
        urlCache[videoId] = CachedURL(url: url, expiresAt: Date().addingTimeInterval(cacheTTL))
    }

    func clientOrder() -> [ClientSpec] {
        clients.filter(\.enabled)
    }

    func refreshConfig(baseURL: String) async {
        guard let url = URL(string: "\(baseURL)/api/config/resolver") else { return }
        guard let (data, resp) = try? await URLSession.shared.data(from: url),
              (resp as? HTTPURLResponse)?.statusCode == 200 else { return }
        struct Resp: Codable { let clients: [ClientSpec] }
        if let parsed = try? JSONDecoder().decode(Resp.self, from: data), !parsed.clients.isEmpty {
            clients = parsed.clients
        }
    }

    func reportResolve(baseURL: String, client: String, ok: Bool, ms: Int) async {
        guard let url = URL(string: "\(baseURL)/api/telemetry/resolve") else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let body: [String: Any] = ["client": client, "platform": "ios", "ok": ok, "ms": ms]
        req.httpBody = try? JSONSerialization.data(withJSONObject: body)
        _ = try? await URLSession.shared.data(for: req)
    }

    nonisolated func introURL(baseURL: String, videoId: String) -> URL? {
        guard Self.instantStartEnabled else { return nil }
        return URL(string: "\(baseURL)/api/intros/\(videoId)")
    }
}
