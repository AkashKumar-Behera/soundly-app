import Foundation

struct Song: Identifiable, Codable, Hashable {
    let id: String
    let title: String
    let artist: String
    let album: String
    let duration: Int
    let hasThumb: Bool

    var isYouTube: Bool { id.hasPrefix("yt-") }
    var youtubeVideoId: String? { isYouTube ? String(id.dropFirst(3)) : nil }

    enum CodingKeys: String, CodingKey {
        case id, title, artist, album, duration, hasThumb
    }

    init(id: String, title: String, artist: String, album: String = "", duration: Int = 0, hasThumb: Bool = false) {
        self.id = id
        self.title = title
        self.artist = artist
        self.album = album
        self.duration = duration
        self.hasThumb = hasThumb
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        artist = (try? c.decode(String.self, forKey: .artist)) ?? ""
        album = (try? c.decode(String.self, forKey: .album)) ?? ""
        duration = (try? c.decode(Int.self, forKey: .duration)) ?? 0
        hasThumb = (try? c.decode(Bool.self, forKey: .hasThumb)) ?? false
    }
}

struct Playlist: Identifiable, Codable, Hashable {
    let id: String
    let name: String
    let description: String
    let songCount: Int

    enum CodingKeys: String, CodingKey { case id, name, description, songCount }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        name = (try? c.decode(String.self, forKey: .name)) ?? "Playlist"
        description = (try? c.decode(String.self, forKey: .description)) ?? ""
        songCount = (try? c.decode(Int.self, forKey: .songCount)) ?? 0
    }
}

struct UserInfo: Codable {
    let id: String
    let name: String
    let email: String
    let role: String
    let avatarUrl: String?
    let isPro: Bool
    let dailyRequestLimit: Int
    let requestsToday: Int

    var isAdmin: Bool { role == "admin" }
    var hasPro: Bool { isPro || isAdmin }
}

struct FriendUser: Identifiable, Codable {
    let id: String
    let name: String
    let username: String
    let avatarUrl: String?
    var isFollowing: Bool
    let isPro: Bool

    enum CodingKeys: String, CodingKey { case id, name, username, avatarUrl, isFollowing, isPro }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        username = (try? c.decode(String.self, forKey: .username)) ?? ""
        avatarUrl = try? c.decode(String.self, forKey: .avatarUrl)
        isFollowing = (try? c.decode(Bool.self, forKey: .isFollowing)) ?? false
        isPro = (try? c.decode(Bool.self, forKey: .isPro)) ?? false
    }
}

struct RequestJob: Identifiable, Codable {
    let id: String
    let title: String
    let channel: String
    let status: String
}

struct JamMember: Identifiable, Hashable {
    let id: String
    let name: String
    let avatarUrl: String?
    let isPro: Bool
}

struct JamChatMessage: Identifiable, Hashable {
    let id: String
    let userId: String
    let name: String
    let text: String
    let at: Date
}

enum AppTheme: String, CaseIterable, Identifiable {
    case dark = "Dark"
    case dynamic = "Dynamic"
    case amoled = "AMOLED"
    var id: String { rawValue }
}

enum DynamicStyle: String, CaseIterable, Identifiable {
    case classic = "Single colour"
    case gradient = "Gradient"
    case blurred = "Blurred art"
    var id: String { rawValue }
}
