import Foundation

final class APIClient {
    static let shared = APIClient()
    let baseURL = "https://soundly.zemx.in"
    var bearerToken: String?

    private let decoder = JSONDecoder()

    private func makeRequest(_ path: String, method: String = "GET", body: Data? = nil) throws -> URLRequest {
        guard let url = URL(string: "\(baseURL)\(path)") else { throw URLError(.badURL) }
        var req = URLRequest(url: url)
        req.httpMethod = method
        if let tok = bearerToken, !tok.isEmpty {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        if let body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = body
        }
        return req
    }

    func thumbURL(for song: Song) -> URL? {
        if let vid = song.youtubeVideoId {
            return URL(string: "https://i.ytimg.com/vi/\(vid)/hqdefault.jpg")
        }
        guard song.hasThumb else { return nil }
        return URL(string: "\(baseURL)/api/thumb/\(song.id)")
    }

    func streamURL(for songId: String) -> URL? {
        URL(string: "\(baseURL)/api/stream/\(songId)")
    }

    func fetchMe() async throws -> UserInfo {
        let req = try makeRequest("/api/me")
        let (data, _) = try await URLSession.shared.data(for: req)
        return try decoder.decode(UserInfo.self, from: data)
    }

    func fetchSongs(query: String = "", limit: Int = 30) async throws -> [Song] {
        struct Res: Codable { let songs: [Song] }
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let path = q.isEmpty
            ? "/api/songs?limit=\(limit)"
            : "/api/songs?limit=\(limit)&q=\(q.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "")"
        let req = try makeRequest(path)
        let (data, _) = try await URLSession.shared.data(for: req)
        return (try? decoder.decode(Res.self, from: data).songs) ?? []
    }

    func searchYouTube(query: String) async throws -> [Song] {
        struct YtItem: Codable {
            let youtubeId: String
            let title: String
            let channel: String?
            let duration: Int?
        }
        struct Res: Codable { let results: [YtItem] }
        let enc = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        let req = try makeRequest("/api/youtube/search?q=\(enc)")
        let (data, _) = try await URLSession.shared.data(for: req)
        let items = (try? decoder.decode(Res.self, from: data).results) ?? []
        return items.map { Song(id: "yt-\($0.youtubeId)", title: $0.title, artist: $0.channel ?? "YouTube", duration: $0.duration ?? 0, hasThumb: true) }
    }

    func fetchPlaylists() async throws -> [Playlist] {
        struct Res: Codable { let playlists: [Playlist] }
        let req = try makeRequest("/api/playlists")
        let (data, _) = try await URLSession.shared.data(for: req)
        return (try? decoder.decode(Res.self, from: data).playlists) ?? []
    }

    func fetchRequests() async throws -> [RequestJob] {
        struct Res: Codable { let requests: [RequestJob] }
        let req = try makeRequest("/api/requests")
        let (data, _) = try await URLSession.shared.data(for: req)
        return (try? decoder.decode(Res.self, from: data).requests) ?? []
    }

    func requestSong(_ song: Song) async -> Bool {
        guard let vid = song.youtubeVideoId else { return false }
        let payload: [String: Any] = ["youtubeId": vid, "title": song.title, "channel": song.artist, "duration": song.duration]
        guard let body = try? JSONSerialization.data(withJSONObject: payload),
              let req = try? makeRequest("/api/requests", method: "POST", body: body),
              let (_, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse else { return false }
        return (200...299).contains(http.statusCode)
    }

    func searchFriends(query: String) async throws -> [FriendUser] {
        struct Res: Codable { let users: [FriendUser] }
        let enc = query.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        let req = try makeRequest("/api/friends/search?q=\(enc)")
        let (data, _) = try await URLSession.shared.data(for: req)
        return (try? decoder.decode(Res.self, from: data).users) ?? []
    }

    func setFollow(userId: String, follow: Bool) async {
        guard let req = try? makeRequest("/api/friends/\(userId)", method: follow ? "POST" : "DELETE") else { return }
        _ = try? await URLSession.shared.data(for: req)
    }

    func fetchLyrics(songId: String) async -> String? {
        struct Res: Codable { let synced: String?; let plain: String? }
        guard let req = try? makeRequest("/api/lyrics/\(songId)"),
              let (data, _) = try? await URLSession.shared.data(for: req),
              let res = try? decoder.decode(Res.self, from: data) else { return nil }
        return res.plain ?? res.synced
    }

    func checkInvite(code: String) async -> Bool {
        struct Res: Codable { let valid: Bool }
        let clean = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard clean.count >= 4,
              let req = try? makeRequest("/api/auth/invite/\(clean)"),
              let (data, _) = try? await URLSession.shared.data(for: req),
              let res = try? decoder.decode(Res.self, from: data) else { return false }
        return res.valid
    }

    func startWatchPairing() async -> (code: String, secret: String)? {
        struct Res: Codable { let code: String; let secret: String }
        guard let req = try? makeRequest("/api/watch/start", method: "POST"),
              let (data, _) = try? await URLSession.shared.data(for: req),
              let res = try? decoder.decode(Res.self, from: data) else { return nil }
        return (res.code, res.secret)
    }
}
