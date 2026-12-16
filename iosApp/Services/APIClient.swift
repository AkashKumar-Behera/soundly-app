import Foundation

struct APIError: LocalizedError {
    let code: Int
    let message: String
    var errorDescription: String? { message }
}

/// Complete port of Android Api.kt + ApiMore.kt + Friends.kt + Admin + Auth endpoints.
final class APIClient {
    static let shared = APIClient()

    let baseURL = "https://soundly.zemx.in"
    /// Leave empty by default; Google native sign-in button is only shown when configured.
    let googleIOSClientId = ""

    private let session: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 30
        cfg.timeoutIntervalForResource = 60
        return URLSession(configuration: cfg)
    }()

    var bearerToken: String? {
        KeychainHelper.readToken()
    }

    // MARK: - URL Helpers

    func thumbURL(for song: Song) -> URL? {
        if let vid = song.ytVideoId, song.isYouTube {
            return URL(string: "https://i.ytimg.com/vi/\(vid)/hqdefault.jpg")
        }
        guard song.hasThumb else { return nil }
        return URL(string: "\(baseURL)/api/thumb/\(song.id)")
    }

    func thumbURL(songId: String) -> URL? {
        if songId.hasPrefix("yt:") {
            let vid = String(songId.dropFirst(3))
            return URL(string: "https://i.ytimg.com/vi/\(vid)/hqdefault.jpg")
        }
        return URL(string: "\(baseURL)/api/thumb/\(songId)")
    }

    func streamURL(songId: String) -> URL? {
        URL(string: "\(baseURL)/api/stream/\(songId)")
    }

    func karaokeURL(songId: String, stem: String) -> URL? {
        URL(string: "\(baseURL)/api/karaoke/\(songId)/\(stem)")
    }

    func roomWebSocketRequest(code: String) -> URLRequest? {
        let wsBase = baseURL.replacingOccurrences(of: "https://", with: "wss://")
        guard let url = URL(string: "\(wsBase)/api/rooms/\(code)/ws") else { return nil }
        var req = URLRequest(url: url)
        req.setValue(baseURL, forHTTPHeaderField: "Origin")
        if let tok = bearerToken, !tok.isEmpty {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        return req
    }

    func liveWebSocketRequest() -> URLRequest? {
        let wsBase = baseURL.replacingOccurrences(of: "https://", with: "wss://")
        guard let url = URL(string: "\(wsBase)/api/live") else { return nil }
        var req = URLRequest(url: url)
        req.setValue(baseURL, forHTTPHeaderField: "Origin")
        if let tok = bearerToken, !tok.isEmpty {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        return req
    }

    // MARK: - Core Request Engine

    private func enc(_ value: String) -> String {
        value.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? value
    }

    func callJSON(method: String, path: String, body: [String: Any]? = nil) async throws -> Any {
        guard let url = URL(string: baseURL + path) else { throw APIError(code: -1, message: "Invalid URL") }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.setValue(baseURL, forHTTPHeaderField: "Origin")
        if let tok = bearerToken, !tok.isEmpty {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        if let body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try JSONSerialization.data(withJSONObject: body)
        } else if method != "GET" && method != "HEAD" {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = Data("{}".utf8)
        }

        let (data, resp) = try await session.data(for: req)
        guard let http = resp as? HTTPURLResponse else {
            throw APIError(code: -1, message: "No HTTP response")
        }
        if !(200...299).contains(http.statusCode) {
            let errObj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
            let msg = (errObj?["error"] as? String) ?? "http_\(http.statusCode)"
            throw APIError(code: http.statusCode, message: msg)
        }
        if data.isEmpty { return [String: Any]() }
        return (try? JSONSerialization.jsonObject(with: data)) ?? [String: Any]()
    }

    func callDict(method: String, path: String, body: [String: Any]? = nil) async throws -> [String: Any] {
        (try await callJSON(method: method, path: path, body: body) as? [String: Any]) ?? [:]
    }

    // MARK: - JSON Parsing Helpers

    private func str(_ o: [String: Any], _ k: String) -> String? {
        if let s = o[k] as? String { return s }
        return nil
    }

    private func intVal(_ o: [String: Any], _ k: String) -> Int? {
        if let i = o[k] as? Int { return i }
        if let d = o[k] as? Double { return Int(d) }
        if let s = o[k] as? String { return Int(s) }
        return nil
    }

    private func boolVal(_ o: [String: Any], _ k: String) -> Bool {
        if let b = o[k] as? Bool { return b }
        if let i = o[k] as? Int { return i != 0 }
        if let d = o[k] as? Double { return d != 0 }
        return false
    }

    func parseSong(_ o: [String: Any]) -> Song {
        let id = str(o, "id") ?? str(o, "songId") ?? ""
        let title = str(o, "title") ?? ""
        return Song(
            id: id,
            title: title,
            artist: str(o, "artist") ?? "Unknown Artist",
            album: str(o, "album") ?? "",
            durationSec: intVal(o, "duration") ?? intVal(o, "durationSec") ?? 0,
            hasThumb: boolVal(o, "hasThumb") || boolVal(o, "thumb") || !(str(o, "thumbUrl") ?? "").isEmpty,
            youtubeId: str(o, "youtubeId"),
            liked: boolVal(o, "liked"),
            hue: intVal(o, "hue") ?? stableHue(for: id + title),
            demo: false,
            plays: str(o, "plays") ?? "",
            aac: boolVal(o, "aac")
        )
    }

    private func parseSongs(_ dict: [String: Any], key: String = "songs") -> [Song] {
        let arr = (dict[key] as? [[String: Any]]) ?? []
        return arr.map(parseSong)
    }

    private func parseYtList(_ dict: [String: Any]) -> [YtResult] {
        let arr = (dict["results"] as? [[String: Any]])
            ?? (dict["items"] as? [[String: Any]])
            ?? (dict["songs"] as? [[String: Any]])
            ?? []
        return arr.compactMap { o in
            guard let yid = str(o, "youtubeId") else { return nil }
            return YtResult(
                youtubeId: yid,
                title: str(o, "title") ?? "",
                channel: str(o, "channel") ?? "",
                durationSec: intVal(o, "durationSec") ?? intVal(o, "duration") ?? 0,
                thumbnail: str(o, "thumbnail") ?? "",
                songId: str(o, "songId"),
                requestStatus: str(o, "requestStatus")
            )
        }
    }

    // MARK: - Auth

    func pairStart(deviceName: String) async throws -> PairingSession {
        let o = try await callDict(method: "POST", path: "/api/watch/pair/start", body: ["name": deviceName])
        guard let code = str(o, "code"), let secret = str(o, "secret") else {
            throw APIError(code: 500, message: "Invalid pairing response")
        }
        return PairingSession(code: code, secret: secret, expiresIn: intVal(o, "expiresInSeconds") ?? 600)
    }

    func pairPoll(_ pairing: PairingSession) async throws -> String? {
        let o = try await callDict(method: "POST", path: "/api/watch/pair/poll", body: ["code": pairing.code, "secret": pairing.secret])
        return str(o, "token")
    }

    func checkInvite(code: String) async -> Bool {
        guard !code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return false }
        let trimmed = code.trimmingCharacters(in: .whitespacesAndNewlines)
        if let o = try? await callDict(method: "GET", path: "/api/invites/\(enc(trimmed))") {
            return boolVal(o, "valid") || str(o, "status") == "valid" || o["code"] != nil
        }
        return false
    }

    func googleAuth(idToken: String, inviteCode: String? = nil) async throws -> String {
        var body: [String: Any] = ["idToken": idToken]
        if let inv = inviteCode, !inv.isEmpty { body["inviteCode"] = inv }
        let o = try await callDict(method: "POST", path: "/api/auth/google/token", body: body)
        guard let tok = str(o, "token"), !tok.isEmpty else {
            throw APIError(code: 401, message: str(o, "error") ?? "Google sign-in failed")
        }
        return tok
    }

    func guestToken() async throws -> String {
        guard let url = URL(string: "\(baseURL)/api/auth/guest") else { throw APIError(code: -1, message: "Bad URL") }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(baseURL, forHTTPHeaderField: "Origin")
        req.httpBody = Data("{}".utf8)
        let (data, resp) = try await session.data(for: req)
        guard let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            throw APIError(code: (resp as? HTTPURLResponse)?.statusCode ?? 500, message: "guest_failed")
        }
        if let fields = http.allHeaderFields as? [String: String], let url = resp.url {
            let cookies = HTTPCookie.cookies(withResponseHeaderFields: fields, for: url)
            if let sess = cookies.first(where: { $0.name == "soundly_session" }) {
                return sess.value
            }
        }
        if let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], let tok = o["token"] as? String {
            return tok
        }
        throw APIError(code: 500, message: "no_session")
    }

    func logout() async {
        _ = try? await callDict(method: "POST", path: "/api/auth/logout")
    }

    func me() async throws -> UserInfo {
        let o = try await callDict(method: "GET", path: "/api/me")
        return UserInfo(
            id: str(o, "id") ?? "",
            name: str(o, "name") ?? "",
            email: str(o, "email") ?? "",
            role: str(o, "role") ?? "member",
            avatarUrl: str(o, "avatarUrl"),
            guest: boolVal(o, "guest"),
            canRequestDirect: boolVal(o, "canRequestDirect"),
            dailyLimit: intVal(o, "dailyRequestLimit") ?? 0,
            requestsToday: intVal(o, "requestsToday") ?? 0,
            isPro: boolVal(o, "isPro"),
            proUntil: str(o, "proUntil")
        )
    }

    func resetAvatar() async throws {
        _ = try await callDict(method: "DELETE", path: "/api/me/avatar")
    }

    // MARK: - Library & Discovery

    func recent() async throws -> [Song] { parseSongs(try await callDict(method: "GET", path: "/api/plays/recent")) }
    func newest(limit: Int = 30) async throws -> [Song] { parseSongs(try await callDict(method: "GET", path: "/api/songs?limit=\(limit)")) }
    func search(q: String) async throws -> [Song] { parseSongs(try await callDict(method: "GET", path: "/api/songs?limit=30&q=\(enc(q))")) }
    func likes() async throws -> [Song] { parseSongs(try await callDict(method: "GET", path: "/api/likes")) }
    func setLike(songId: String, on: Bool) async throws { _ = try await callDict(method: on ? "PUT" : "DELETE", path: "/api/likes/\(songId)") }
    func top() async throws -> [Song] { parseSongs(try await callDict(method: "GET", path: "/api/plays/top?limit=20")) }
    func radio(songId: String) async throws -> [Song] { parseSongs(try await callDict(method: "GET", path: "/api/radio/\(songId)")) }
    func songDetail(id: String) async throws -> Song { parseSong(try await callDict(method: "GET", path: "/api/songs/\(id)")) }

    func playlists() async throws -> [Playlist] {
        let o = try await callDict(method: "GET", path: "/api/playlists")
        let arr = (o["playlists"] as? [[String: Any]]) ?? []
        return arr.map { item in
            let title = str(item, "title") ?? ""
            let covers = (item["covers"] as? [String]) ?? []
            return Playlist(
                id: str(item, "id") ?? "",
                title: title,
                songCount: intVal(item, "songCount") ?? 0,
                coverSongId: covers.first,
                hue: intVal(item, "hue") ?? stableHue(for: title),
                isOwner: boolVal(item, "isOwner"),
                owner: str(item, "ownerName") ?? "",
                demo: false,
                covers: covers,
                description: str(item, "description") ?? "",
                isPublic: boolVal(item, "isPublic")
            )
        }
    }

    func playlistDetail(id: String) async throws -> (Playlist, [Song]) {
        let o = try await callDict(method: "GET", path: "/api/playlists/\(id)")
        let title = str(o, "title") ?? ""
        let covers = (o["covers"] as? [String]) ?? []
        let pl = Playlist(
            id: id,
            title: title,
            songCount: intVal(o, "songCount") ?? 0,
            coverSongId: covers.first,
            hue: intVal(o, "hue") ?? stableHue(for: title),
            isOwner: boolVal(o, "isOwner"),
            owner: str(o, "ownerName") ?? "",
            demo: false,
            covers: covers,
            description: str(o, "description") ?? "",
            isPublic: boolVal(o, "isPublic")
        )
        return (pl, parseSongs(o))
    }

    func createPlaylist(title: String) async throws -> String {
        let o = try await callDict(method: "POST", path: "/api/playlists", body: ["title": title])
        return str(o, "id") ?? ""
    }

    func addToPlaylist(playlistId: String, songId: String) async throws {
        _ = try await callDict(method: "POST", path: "/api/playlists/\(playlistId)/songs", body: ["songId": songId])
    }

    func removeFromPlaylist(playlistId: String, songId: String) async throws {
        _ = try await callDict(method: "DELETE", path: "/api/playlists/\(playlistId)/songs/\(songId)")
    }

    func deletePlaylist(id: String) async throws {
        _ = try await callDict(method: "DELETE", path: "/api/playlists/\(id)")
    }

    func renamePlaylist(id: String, title: String) async throws {
        _ = try await callDict(method: "PATCH", path: "/api/playlists/\(id)", body: ["title": title])
    }

    func setPlaylistPublic(id: String, isPublic: Bool) async throws {
        _ = try await callDict(method: "PATCH", path: "/api/playlists/\(id)", body: ["isPublic": isPublic])
    }

    func reorderPlaylist(id: String, songIds: [String]) async throws {
        _ = try await callDict(method: "PUT", path: "/api/playlists/\(id)/order", body: ["songIds": songIds])
    }

    func historyPage(limit: Int = 50, offset: Int = 0) async throws -> [HistoryItem] {
        let o = try await callDict(method: "GET", path: "/api/plays/history?limit=\(limit)&offset=\(offset)")
        let arr = (o["plays"] as? [[String: Any]]) ?? []
        return arr.compactMap { item in
            guard let id = str(item, "songId") ?? str(item, "id") else { return nil }
            let title = str(item, "title") ?? ""
            let s = Song(
                id: id,
                title: title,
                artist: str(item, "artist") ?? "",
                album: str(item, "album") ?? "",
                durationSec: intVal(item, "duration") ?? 0,
                hasThumb: boolVal(item, "hasThumb"),
                hue: stableHue(for: id + title)
            )
            return HistoryItem(song: s, whenText: str(item, "at") ?? str(item, "playedAt") ?? "")
        }
    }

    func reportPlay(songId: String, seconds: Int, deviceId: String) async {
        _ = try? await callDict(method: "POST", path: "/api/plays", body: [
            "songId": songId,
            "seconds": seconds,
            "deviceId": deviceId,
            "deviceName": "Soundly iOS"
        ])
    }

    func artists() async throws -> [ArtistInfo] {
        let o = try await callDict(method: "GET", path: "/api/artists")
        let arr = (o["artists"] as? [[String: Any]]) ?? []
        return arr.compactMap { item in
            guard let name = str(item, "name") else { return nil }
            return ArtistInfo(name: name, imageUrl: str(item, "imageUrl"), songCount: intVal(item, "songCount") ?? 0, browseId: str(item, "browseId"))
        }
    }

    func categoriesFull() async throws -> [CategoryInfo] {
        let o = try await callDict(method: "GET", path: "/api/categories")
        let arr = (o["categories"] as? [[String: Any]]) ?? []
        return arr.compactMap { item in
            guard let label = str(item, "label") else { return nil }
            return CategoryInfo(label: label, count: intVal(item, "count") ?? 0, hue: intVal(item, "hue") ?? stableHue(for: label))
        }
    }

    func categorySongs(label: String) async throws -> [Song] {
        let encoded = enc(label).replacingOccurrences(of: "+", with: "%20")
        return parseSongs(try await callDict(method: "GET", path: "/api/categories/\(encoded)/songs"))
    }

    // MARK: - Lyrics & Karaoke

    func lyrics(songId: String) async throws -> LyricsData {
        let o = try await callDict(method: "GET", path: "/api/lyrics/\(songId)")
        if let synced = o["synced"] as? [[String: Any]], !synced.isEmpty {
            let lines: [LyricLine] = synced.compactMap { l in
                let text = (l["text"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                let t = (l["time"] as? Double) ?? (l["t"] as? Double) ?? (l["start"] as? Double)
                let rawWords = (l["words"] as? [[String: Any]]) ?? []
                let words: [LyricWord] = rawWords.compactMap { w in
                    guard let wt = w["t"] as? Double, let wText = w["w"] as? String else { return nil }
                    let wd = max(0.05, (w["d"] as? Double) ?? 0.25)
                    return LyricWord(timeSec: wt, durationSec: wd, text: wText)
                }
                guard !text.isEmpty || !words.isEmpty else { return nil }
                return LyricLine(timeSec: t, text: text, words: words)
            }
            if !lines.isEmpty {
                let enhanced = (o["enhanced"] as? Bool) ?? lines.contains { !$0.words.isEmpty }
                return LyricsData(lines: lines, synced: lines.contains { $0.timeSec != nil }, found: true, enhanced: enhanced)
            }
        }
        if let plain = str(o, "plain"), !plain.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            let lines = plain.components(separatedBy: .newlines)
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
                .map { LyricLine(timeSec: nil, text: $0) }
            return LyricsData(lines: lines, synced: false, found: true, enhanced: false)
        }
        return .empty
    }

    func karaokeStatus(songId: String) async -> String {
        (try? await callDict(method: "GET", path: "/api/karaoke/\(songId)")["status"] as? String) ?? "none"
    }

    func karaokeRequest(songId: String) async -> String {
        (try? await callDict(method: "POST", path: "/api/karaoke/\(songId)")["status"] as? String) ?? "pending"
    }

    // MARK: - YouTube & Requests

    func suggest(q: String) async throws -> [String] {
        let o = try await callDict(method: "GET", path: "/api/youtube/suggest?q=\(enc(q))")
        return (o["suggestions"] as? [String]) ?? []
    }

    func ytSearch(q: String) async throws -> [YtResult] {
        parseYtList(try await callDict(method: "GET", path: "/api/youtube/search?q=\(enc(q))"))
    }

    func artistYoutubeSongs(browseId: String) async throws -> [YtResult] {
        parseYtList(try await callDict(method: "GET", path: "/api/artists/\(browseId)/songs"))
    }

    func ytPlaylist(listId: String) async throws -> PlaylistPreview {
        let o = try await callDict(method: "GET", path: "/api/youtube/playlist?list=\(enc(listId))")
        return PlaylistPreview(
            listId: listId,
            title: str(o, "title") ?? "Playlist",
            channel: str(o, "channel") ?? "",
            total: intVal(o, "total") ?? 0,
            items: parseYtList(o)
        )
    }

    func importPlaylist(listId: String, ids: [String], title: String) async throws -> String {
        let o = try await callDict(method: "POST", path: "/api/youtube/import", body: [
            "listId": listId, "title": title, "ids": ids
        ])
        return str(o, "playlistId") ?? ""
    }

    func requestArtist(browseId: String, name: String, imageUrl: String?) async throws -> String {
        var body: [String: Any] = ["browseId": browseId, "name": name]
        if let imageUrl { body["imageUrl"] = imageUrl }
        let o = try await callDict(method: "POST", path: "/api/artists/request", body: body)
        return str(o, "status") ?? "queued"
    }

    func requests() async throws -> [RequestJob] {
        let o = try await callDict(method: "GET", path: "/api/requests")
        let arr = (o["requests"] as? [[String: Any]]) ?? []
        return arr.map { item in
            var prog: Int? = nil
            if let d = item["progress"] as? Double {
                prog = d <= 1.0 ? Int(d * 100) : Int(d)
            } else if let i = item["progress"] as? Int {
                prog = i
            }
            return RequestJob(
                id: str(item, "id") ?? "",
                title: str(item, "title") ?? "",
                channel: str(item, "channel") ?? "",
                status: str(item, "status") ?? "",
                progress: prog,
                etaSec: intVal(item, "etaSec"),
                ahead: intVal(item, "ahead"),
                songId: str(item, "songId"),
                youtubeId: str(item, "youtubeId"),
                createdAt: str(item, "createdAt") ?? "",
                userName: str(item, "userName") ?? "",
                rejectReason: str(item, "rejectReason") ?? "",
                stage: str(item, "stage") ?? "",
                speedBps: Int64((item["speedBps"] as? Double) ?? 0)
            )
        }
    }

    func requestSong(_ r: YtResult) async throws {
        _ = try await callDict(method: "POST", path: "/api/requests", body: [
            "youtubeId": r.youtubeId,
            "title": r.title,
            "channel": r.channel,
            "durationSec": r.durationSec
        ])
    }

    // MARK: - Jam, Wrapped, Health, Friends

    func newRoomCode() async throws -> String {
        let o = try await callDict(method: "POST", path: "/api/rooms")
        return str(o, "code") ?? ""
    }

    func health() async -> HealthStatus {
        let start = Date()
        do {
            let o = try await callDict(method: "GET", path: "/api/health")
            let ms = Int64(Date().timeIntervalSince(start) * 1000)
            return HealthStatus(ok: boolVal(o, "ok"), service: str(o, "service") ?? "soundly", build: str(o, "build") ?? "", ms: ms)
        } catch {
            let ms = Int64(Date().timeIntervalSince(start) * 1000)
            return HealthStatus(ok: false, service: "", build: "", ms: ms)
        }
    }

    func wrapped(range: String, tzMinutes: Int) async throws -> WrappedData {
        let o = try await callDict(method: "GET", path: "/api/wrapped?range=\(range)&tz=\(tzMinutes)")
        if boolVal(o, "empty") {
            return WrappedData(empty: true, range: range, plays: 0, minutes: 0, uniqueSongs: 0, activeDays: 0, topSongs: [], topArtists: [], byHour: [], byWeekday: [], peakHour: 0, bestDay: nil, bestDayMinutes: 0, streakLongest: 0, streakCurrent: 0, personaTitle: "", personaBlurb: "")
        }
        let totals = o["totals"] as? [String: Any] ?? [:]
        let streak = o["streak"] as? [String: Any] ?? [:]
        let persona = o["persona"] as? [String: Any] ?? [:]
        let best = o["bestDay"] as? [String: Any] ?? [:]
        let topSongs: [WrappedSong] = ((o["topSongs"] as? [[String: Any]]) ?? []).compactMap { s in
            guard let id = str(s, "id") else { return nil }
            let song = Song(id: id, title: str(s, "title") ?? "", artist: str(s, "artist") ?? "", hasThumb: boolVal(s, "hasThumb"), hue: stableHue(for: id))
            return WrappedSong(song: song, plays: intVal(s, "plays") ?? 0, minutes: intVal(s, "minutes") ?? 0)
        }
        let topArtists: [WrappedArtist] = ((o["topArtists"] as? [[String: Any]]) ?? []).compactMap { a in
            guard let name = str(a, "name") else { return nil }
            return WrappedArtist(name: name, plays: intVal(a, "plays") ?? 0, minutes: intVal(a, "minutes") ?? 0)
        }
        let byHour = ((o["byHour"] as? [Any]) ?? []).map { ($0 as? Int) ?? Int(($0 as? Double) ?? 0) }
        let byWeekday = ((o["byWeekday"] as? [Any]) ?? []).map { ($0 as? Int) ?? Int(($0 as? Double) ?? 0) }
        return WrappedData(
            empty: false,
            range: range,
            plays: intVal(totals, "plays") ?? 0,
            minutes: intVal(totals, "minutes") ?? 0,
            uniqueSongs: intVal(totals, "uniqueSongs") ?? 0,
            activeDays: intVal(totals, "activeDays") ?? 0,
            topSongs: topSongs,
            topArtists: topArtists,
            byHour: byHour,
            byWeekday: byWeekday,
            peakHour: intVal(o, "peakHour") ?? 0,
            bestDay: str(best, "day"),
            bestDayMinutes: intVal(best, "minutes") ?? 0,
            streakLongest: intVal(streak, "longest") ?? 0,
            streakCurrent: intVal(streak, "current") ?? 0,
            personaTitle: str(persona, "title") ?? "",
            personaBlurb: str(persona, "blurb") ?? ""
        )
    }

    func friends() async throws -> [FriendUser] {
        let o = try await callDict(method: "GET", path: "/api/friends")
        let arr = (o["friends"] as? [[String: Any]]) ?? (o["users"] as? [[String: Any]]) ?? []
        return arr.compactMap { u in
            guard let id = str(u, "id") else { return nil }
            return FriendUser(
                id: id,
                name: str(u, "name") ?? "",
                username: str(u, "username") ?? str(u, "handle") ?? "",
                avatarUrl: str(u, "avatarUrl") ?? str(u, "avatar_url"),
                following: boolVal(u, "following") || boolVal(u, "isFollowing"),
                mutual: boolVal(u, "mutual")
            )
        }
    }

    func friendsNow() async throws -> [FriendActivity] {
        let o = try await callDict(method: "GET", path: "/api/friends/now")
        let arr = (o["friends"] as? [[String: Any]]) ?? []
        return arr.compactMap { item in
            guard let uid = str(item, "userId") else { return nil }
            let sObj = item["song"] as? [String: Any]
            let atMs = (item["at"] as? Double) ?? (item["at"] as? Int).map(Double.init)
            return FriendActivity(
                userId: uid,
                name: str(item, "name") ?? "Friend",
                avatarUrl: str(item, "avatarUrl") ?? str(item, "avatar_url"),
                playing: boolVal(item, "playing"),
                songTitle: sObj.flatMap { str($0, "title") },
                songArtist: sObj.flatMap { str($0, "artist") },
                songId: sObj.flatMap { str($0, "id") },
                updatedAt: atMs != nil ? Date(timeIntervalSince1970: atMs! / 1000.0) : Date()
            )
        }
    }

    func searchFriends(q: String) async throws -> [FriendUser] {
        let trimmed = q.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.count < 2 {
            return try await friends()
        }
        let o = try await callDict(method: "GET", path: "/api/friends/search?q=\(enc(trimmed))")
        let arr = (o["users"] as? [[String: Any]]) ?? (o["friends"] as? [[String: Any]]) ?? []
        return arr.compactMap { u in
            guard let id = str(u, "id") else { return nil }
            return FriendUser(
                id: id,
                name: str(u, "name") ?? "",
                username: str(u, "username") ?? str(u, "handle") ?? "",
                avatarUrl: str(u, "avatarUrl") ?? str(u, "avatar_url"),
                following: boolVal(u, "isFollowing") || boolVal(u, "following"),
                mutual: boolVal(u, "mutual")
            )
        }
    }

    func setFollow(userId: String, follow: Bool) async throws {
        _ = try await callDict(method: follow ? "POST" : "DELETE", path: "/api/friends/\(userId)")
    }

    func inviteToJam(code: String, userId: String) async throws -> String {
        let c = code.isEmpty ? "new" : code
        let o = try await callDict(method: "POST", path: "/api/rooms/\(enc(c))/invite", body: ["userId": userId])
        return str(o, "code") ?? c
    }

    func declineJamInvite(code: String, inviterId: String) async {
        _ = try? await callDict(method: "POST", path: "/api/rooms/\(enc(code))/decline", body: ["inviterId": inviterId])
    }

    func createBlendPlaylist(userId: String, playlistId: String? = nil) async throws -> String? {
        var body: [String: Any] = ["userId": userId]
        if let playlistId, !playlistId.isEmpty { body["playlistId"] = playlistId }
        let o = try await callDict(method: "POST", path: "/api/playlists/blend", body: body)
        return str(o, "id")
    }

    func friendProfile(userId: String) async throws -> FriendProfile? {
        let root = try await callDict(method: "GET", path: "/api/friends/\(userId)/profile")
        guard let u = root["user"] as? [String: Any] else { return nil }
        let uid = str(u, "id") ?? userId
        let uname = str(u, "name") ?? "Listener"
        let uavatar = str(u, "avatarUrl") ?? str(u, "avatar_url")
        let playlists: [FriendPlaylist] = ((root["playlists"] as? [[String: Any]]) ?? []).compactMap { p in
            guard let pid = str(p, "id") else { return nil }
            return FriendPlaylist(
                id: pid,
                name: str(p, "name") ?? "Playlist",
                coverUrl: str(p, "coverUrl"),
                songCount: intVal(p, "songCount") ?? 0
            )
        }
        let topSongs = ((root["topSongs"] as? [[String: Any]]) ?? []).map(parseSong)
        var nowPlaying: FriendActivity? = nil
        if let np = root["nowPlaying"] as? [String: Any] {
            let sObj = np["song"] as? [String: Any]
            let atMs = (np["at"] as? Double) ?? (np["at"] as? Int).map(Double.init)
            nowPlaying = FriendActivity(
                userId: uid,
                name: uname,
                avatarUrl: uavatar,
                playing: boolVal(np, "playing"),
                songTitle: sObj.flatMap { str($0, "title") },
                songArtist: sObj.flatMap { str($0, "artist") },
                songId: sObj.flatMap { str($0, "id") },
                updatedAt: atMs != nil ? Date(timeIntervalSince1970: atMs! / 1000.0) : Date()
            )
        }
        return FriendProfile(
            id: uid,
            name: uname,
            avatarUrl: uavatar,
            isPro: boolVal(u, "pro") || boolVal(u, "isPro"),
            followers: intVal(root, "followers") ?? 0,
            following: intVal(root, "following") ?? 0,
            isFollowing: boolVal(root, "isFollowing"),
            followsYou: boolVal(root, "followsYou"),
            canChat: boolVal(root, "canChat"),
            playlists: playlists,
            topSongs: topSongs,
            nowPlaying: nowPlaying
        )
    }

    func friendFollowList(userId: String, kind: String) async throws -> [FriendUser] {
        let root = try await callDict(method: "GET", path: "/api/friends/\(userId)/\(kind)")
        let arr = (root["users"] as? [[String: Any]]) ?? (root["friends"] as? [[String: Any]]) ?? []
        return arr.compactMap { u in
            guard let id = str(u, "id") else { return nil }
            return FriendUser(
                id: id,
                name: str(u, "name") ?? "",
                username: str(u, "username") ?? "",
                avatarUrl: str(u, "avatarUrl") ?? str(u, "avatar_url"),
                following: boolVal(u, "following") || boolVal(u, "isFollowing")
            )
        }
    }

    func parseDirectMessage(_ o: [String: Any]) -> DirectMessage? {
        guard let id = str(o, "id") else { return nil }
        let atMs = Int64((o["at"] as? Double) ?? (o["at"] as? Int).map(Double.init) ?? (Date().timeIntervalSince1970 * 1000))
        let readAtVal: Int64?
        if let d = o["readAt"] as? Double { readAtVal = Int64(d) }
        else if let i = o["readAt"] as? Int { readAtVal = Int64(i) }
        else { readAtVal = nil }
        let kind = str(o, "kind") ?? "text"
        var parsedPayload: [String: String]? = nil
        if let dict = o["payload"] as? [String: Any] {
            var out: [String: String] = [:]
            for (k, v) in dict {
                if let s = v as? String { out[k] = s }
                else if let n = v as? NSNumber { out[k] = n.stringValue }
            }
            if !out.isEmpty { parsedPayload = out }
        } else if let rawStr = o["payload"] as? String,
                  let data = rawStr.data(using: .utf8),
                  let dict = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            var out: [String: String] = [:]
            for (k, v) in dict {
                if let s = v as? String { out[k] = s }
                else if let n = v as? NSNumber { out[k] = n.stringValue }
            }
            if !out.isEmpty { parsedPayload = out }
        }
        let editedAtVal: Int64?
        if let d = o["editedAt"] as? Double { editedAtVal = Int64(d) }
        else if let i = o["editedAt"] as? Int { editedAtVal = Int64(i) }
        else { editedAtVal = nil }
        let replyTo = str(o, "replyTo")
        var replyPreview: ReplyPreview? = nil
        if let rp = o["replyPreview"] as? [String: Any], let rid = str(rp, "id") {
            replyPreview = ReplyPreview(id: rid, from: str(rp, "from") ?? "", text: str(rp, "text") ?? "", kind: str(rp, "kind") ?? "text")
        }
        let reactions: [MessageReaction] = ((o["reactions"] as? [[String: Any]]) ?? []).compactMap { r in
            guard let uid = str(r, "userId"), let em = str(r, "emoji") else { return nil }
            return MessageReaction(userId: uid, emoji: em)
        }
        return DirectMessage(
            id: id,
            from: str(o, "from") ?? "",
            to: str(o, "to") ?? "",
            text: str(o, "text") ?? "",
            at: atMs,
            readAt: readAtVal,
            kind: kind,
            payload: parsedPayload,
            replyTo: replyTo,
            replyPreview: replyPreview,
            editedAt: editedAtVal,
            reactions: reactions
        )
    }

    func chatsList() async throws -> [ChatThread] {
        let root = try await callDict(method: "GET", path: "/api/chats")
        let arr = (root["chats"] as? [[String: Any]]) ?? []
        return arr.compactMap { item in
            guard let u = item["user"] as? [String: Any], let uid = str(u, "id") else { return nil }
            let last = item["last"] as? [String: Any]
            let atMs = Int64((last?["at"] as? Double) ?? (last?["at"] as? Int).map(Double.init) ?? 0)
            return ChatThread(
                userId: uid,
                userName: str(u, "name") ?? "Listener",
                avatarUrl: str(u, "avatarUrl") ?? str(u, "avatar_url"),
                lastText: last.flatMap { str($0, "text") } ?? "",
                lastAt: atMs,
                lastFromMe: last.map { boolVal($0, "fromMe") } ?? false,
                unread: intVal(item, "unread") ?? 0
            )
        }
    }

    func chatsUnread() async throws -> Int {
        let root = try await callDict(method: "GET", path: "/api/chats/unread")
        return intVal(root, "count") ?? 0
    }

    func chatMessages(userId: String, before: Int64? = nil, limit: Int = 50) async throws -> [DirectMessage] {
        var path = "/api/chats/\(userId)?limit=\(limit)"
        if let before { path += "&before=\(before)" }
        let root = try await callDict(method: "GET", path: path)
        return ((root["messages"] as? [[String: Any]]) ?? []).compactMap(parseDirectMessage)
    }

    func sendDirectMessage(userId: String, text: String, kind: String = "text", payload: [String: Any]? = nil, replyTo: String? = nil) async throws -> DirectMessage {
        var body: [String: Any] = ["text": text, "kind": kind]
        if let payload { body["payload"] = payload }
        if let replyTo { body["replyTo"] = replyTo }
        let root = try await callDict(method: "POST", path: "/api/chats/\(userId)", body: body)
        guard let msgObj = root["message"] as? [String: Any], let msg = parseDirectMessage(msgObj) else {
            throw APIError(code: -1, message: "Invalid message response")
        }
        return msg
    }

    func reactDirectMessage(messageId: String, emoji: String) async throws -> [MessageReaction] {
        let root = try await callDict(method: "POST", path: "/api/chats/messages/\(messageId)/react", body: ["emoji": emoji])
        return ((root["reactions"] as? [[String: Any]]) ?? []).compactMap { r in
            guard let uid = str(r, "userId"), let em = str(r, "emoji") else { return nil }
            return MessageReaction(userId: uid, emoji: em)
        }
    }

    func editDirectMessage(messageId: String, text: String) async throws -> Int64 {
        let root = try await callDict(method: "PATCH", path: "/api/chats/messages/\(messageId)", body: ["text": text])
        return Int64((root["editedAt"] as? Double) ?? (root["editedAt"] as? Int).map(Double.init) ?? (Date().timeIntervalSince1970 * 1000))
    }

    func deleteDirectMessage(messageId: String, forEveryone: Bool) async throws {
        let scope = forEveryone ? "everyone" : "me"
        _ = try await callDict(method: "DELETE", path: "/api/chats/messages/\(messageId)?scope=\(scope)")
    }

    func fetchLinkPreview(url: String) async -> LinkPreviewData? {
        guard let enc = url.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let root = try? await callDict(method: "GET", path: "/api/link-preview?url=\(enc)") else {
            return nil
        }
        let title = str(root, "title")
        let desc = str(root, "description")
        let img = str(root, "image")
        let site = str(root, "siteName")
        if (title ?? "").isEmpty && (desc ?? "").isEmpty && (img ?? "").isEmpty { return nil }
        return LinkPreviewData(url: str(root, "url") ?? url, title: title, description: desc, image: img, siteName: site)
    }

    func markChatRead(userId: String) async throws {
        _ = try await callDict(method: "POST", path: "/api/chats/\(userId)/read")
    }

    // MARK: - Admin & Crash Reports

    func adminCall(method: String, path: String, body: [String: Any]? = nil) async throws -> [String: Any] {
        try await callDict(method: method, path: "/api/admin\(path)", body: body)
    }

    func lyricsAdmin(path: String, post: Bool = false) async throws -> [String: Any] {
        try await callDict(method: post ? "POST" : "GET", path: "/api/lyrics\(path)")
    }

    func uploadCrashReport(jsonData: Data) async -> Bool {
        guard let url = URL(string: "\(baseURL)/api/crash-reports") else { return false }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        req.setValue(baseURL, forHTTPHeaderField: "Origin")
        if let tok = bearerToken, !tok.isEmpty {
            req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
        }
        req.httpBody = jsonData
        guard let (_, resp) = try? await session.data(for: req),
              let http = resp as? HTTPURLResponse else { return false }
        return (200...299).contains(http.statusCode)
    }
}
