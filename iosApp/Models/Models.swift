import Foundation

// MARK: - Core Music Models

struct Song: Identifiable, Hashable, Codable {
    let id: String
    let title: String
    let artist: String
    var album: String = ""
    var durationSec: Int = 0
    var hasThumb: Bool = false
    var youtubeId: String? = nil
    var liked: Bool = false
    var hue: Int = 200
    var demo: Bool = false
    var plays: String = ""
    var aac: BooleanLiteralType = false

    var isYouTube: Bool { id.hasPrefix("yt:") }
    var ytVideoId: String? {
        if id.hasPrefix("yt:") { return String(id.dropFirst(3)) }
        return youtubeId
    }
}

struct Playlist: Identifiable, Hashable, Codable {
    let id: String
    var title: String
    var songCount: Int
    var coverSongId: String? = nil
    var hue: Int = 200
    var isOwner: Bool = true
    var owner: String = ""
    var demo: Bool = false
    var covers: [String] = []
    var description: String = ""
    var isPublic: Bool = false
}

struct YtResult: Identifiable, Hashable, Codable {
    var id: String { youtubeId }
    let youtubeId: String
    let title: String
    let channel: String
    let durationSec: Int
    let thumbnail: String
    let songId: String?
    let requestStatus: String?

    func toSong() -> Song {
        Song(
            id: "yt:\(youtubeId)",
            title: title,
            artist: channel.isEmpty ? "YouTube" : channel,
            album: "",
            durationSec: durationSec,
            hasThumb: true,
            youtubeId: youtubeId,
            liked: false,
            hue: abs(title.hashValue) % 360,
            demo: false,
            plays: "",
            aac: false
        )
    }
}

struct RequestJob: Identifiable, Hashable, Codable {
    let id: String
    let title: String
    let channel: String
    let status: String
    let progress: Int?
    let etaSec: Int?
    let ahead: Int?
    let songId: String?
    let youtubeId: String?
    let createdAt: String
    var userName: String = ""
    var rejectReason: String = ""
    var stage: String = ""
    var speedBps: Int64 = 0
}

struct SnackMessage: Identifiable, Equatable {
    let id = UUID()
    let text: String
    var action: String? = nil
    var route: AppRoute? = nil
}

struct LyricWord: Identifiable, Hashable {
    let id = UUID()
    let timeSec: Double
    let durationSec: Double
    let text: String
}

struct LyricLine: Identifiable, Hashable {
    let id = UUID()
    let timeSec: Double?
    let text: String
    var words: [LyricWord] = []
}

struct LyricsData: Hashable {
    let lines: [LyricLine]
    let synced: Bool
    let found: Bool
    var enhanced: Bool = false

    static let empty = LyricsData(lines: [], synced: false, found: false, enhanced: false)
}

struct UserInfo: Identifiable, Hashable, Codable {
    let id: String
    var name: String
    var email: String
    var role: String
    var avatarUrl: String?
    var guest: Bool
    var canRequestDirect: Bool = false
    var dailyLimit: Int = 0
    var requestsToday: Int = 0
    var isPro: Bool = false
    var proUntil: String? = nil

    var isAdmin: Bool { role == "admin" }
    var firstName: String {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.split(separator: " ").first.map(String.init) ?? (trimmed.isEmpty ? "Listener" : trimmed)
    }
    var handle: String {
        if !email.isEmpty, let at = email.firstIndex(of: "@") {
            return String(email[..<at])
        }
        return name.lowercased().replacingOccurrences(of: " ", with: "")
    }

    static let demoUser = UserInfo(
        id: "demo",
        name: "Demo Listener",
        email: "demo@soundly.local",
        role: "member",
        avatarUrl: nil,
        guest: true,
        canRequestDirect: false,
        dailyLimit: 5,
        requestsToday: 0,
        isPro: false,
        proUntil: nil
    )
}

// MARK: - Jam Models

struct JamMember: Identifiable, Hashable, Codable {
    let id: String
    let name: String
    var avatarUrl: String? = nil
    var isPro: Bool = false
}

struct JamChatMessage: Identifiable, Hashable {
    let id: String
    let userId: String
    let userName: String
    let avatarUrl: String?
    let text: String
    let song: Song?
    let at: Date
    var isSystem: Bool = false
}

struct JamState: Equatable {
    let code: String
    var members: [JamMember]
    var queue: [Song]
    var index: Int
    var playing: Bool
    var connected: Bool
    var hostId: String? = nil
    var locked: Bool = false
    var hostOnlySkip: Bool = false
    var maxMembers: Int = 5
}

// MARK: - History, Artists, Categories, Wrapped, Health

struct HistoryItem: Identifiable, Hashable {
    let id = UUID()
    let song: Song
    let whenText: String
}

struct ArtistInfo: Identifiable, Hashable, Codable {
    var id: String { name }
    let name: String
    let imageUrl: String?
    let songCount: Int
    let browseId: String?
}

struct CategoryInfo: Identifiable, Hashable, Codable {
    var id: String { label }
    let label: String
    let count: Int
    let hue: Int
}

struct MoodMix: Identifiable, Hashable {
    let id: String
    let title: String
    let subtitle: String
    let hue: Int
    let songs: [Song]
}

struct SongStats: Hashable {
    let plays: Int
    let likes: Int
    let sizeBytes: Int64
    let addedAt: String
    let addedBy: String
}

struct WrappedSong: Identifiable, Hashable {
    var id: String { song.id }
    let song: Song
    let plays: Int
    let minutes: Int
}

struct WrappedArtist: Identifiable, Hashable {
    var id: String { name }
    let name: String
    let plays: Int
    let minutes: Int
}

struct WrappedData: Hashable {
    let empty: Bool
    let range: String
    let plays: Int
    let minutes: Int
    let uniqueSongs: Int
    let activeDays: Int
    let topSongs: [WrappedSong]
    let topArtists: [WrappedArtist]
    let byHour: [Int]
    let byWeekday: [Int]
    let peakHour: Int
    let bestDay: String?
    let bestDayMinutes: Int
    let streakLongest: Int
    let streakCurrent: Int
    let personaTitle: String
    let personaBlurb: String
}

struct PlaylistPreview: Hashable {
    let listId: String
    let title: String
    let channel: String
    let total: Int
    let items: [YtResult]
}

struct HealthStatus: Hashable {
    let ok: Bool
    let service: String
    let build: String
    let ms: Int64
}

// MARK: - Friends & Devices

struct FriendUser: Identifiable, Hashable, Codable {
    let id: String
    let name: String
    let username: String
    let avatarUrl: String?
    var following: Bool
    var mutual: Bool = false
}

struct FriendActivity: Identifiable, Hashable {
    var id: String { userId }
    let userId: String
    let name: String
    let avatarUrl: String?
    let playing: Bool
    let songTitle: String?
    let songArtist: String?
    let songId: String?
    let updatedAt: Date
}

struct RemotePlaybackState: Hashable {
    let playing: Bool
    let title: String
    let artist: String
    let songId: String
    let position: Double
    let duration: Double
    let at: Int64
    let thumbUrl: String?
}

struct LinkedDevice: Identifiable, Hashable {
    let id: String
    let name: String
    let kind: String
    let state: RemotePlaybackState?
    let away: Bool
}

struct FriendPlaylist: Identifiable, Hashable {
    let id: String
    let name: String
    let coverUrl: String?
    let songCount: Int
}

struct FriendProfile: Hashable {
    let id: String
    let name: String
    let avatarUrl: String?
    let isPro: Bool
    var followers: Int
    var following: Int
    var isFollowing: Bool
    let followsYou: Bool
    var canChat: Bool
    let playlists: [FriendPlaylist]
    let topSongs: [Song]
    let nowPlaying: FriendActivity?
}

struct MessageReaction: Hashable {
    let userId: String
    let emoji: String
}

struct ReplyPreview: Hashable {
    let id: String
    let from: String
    let text: String
    let kind: String
}

struct LinkPreviewData: Hashable {
    let url: String
    let title: String?
    let description: String?
    let image: String?
    let siteName: String?
}

struct DirectMessage: Identifiable, Hashable {
    let id: String
    let from: String
    let to: String
    var text: String
    let at: Int64
    var readAt: Int64?
    var pending: Bool = false
    var kind: String = "text"
    var payload: [String: String]? = nil
    var replyTo: String? = nil
    var replyPreview: ReplyPreview? = nil
    var editedAt: Int64? = nil
    var reactions: [MessageReaction] = []
}

struct ChatThread: Identifiable, Hashable {
    var id: String { userId }
    let userId: String
    let userName: String
    let avatarUrl: String?
    let lastText: String
    let lastAt: Int64
    let lastFromMe: Bool
    var unread: Int
}

enum SocialBanner: Equatable {
    case dm(userId: String, name: String, avatarUrl: String?, text: String)
    case followed(userId: String, name: String, avatarUrl: String?)
}

// MARK: - Karaoke & Auth Pairing

struct KaraokeState: Equatable {
    var status: String = "none" // none, pending, processing, done
    var on: Bool = false
    var loading: Bool = false
    var mix: Double = 0.0 // -1 (music) .. +1 (vocals)
    var canRequest: Bool = false
}

struct PairingSession: Equatable {
    let code: String
    let secret: String
    let expiresIn: Int
}

struct UpdateInfo: Equatable {
    let versionCode: Int
    let versionName: String
    let minVersionCode: Int
    let apkUrl: String
    let sha256: String
    let notes: String
    let changes: [String]

    func isRequired(current: Int) -> Bool { current < minVersionCode }
    func isAvailable(current: Int) -> Bool { current < versionCode }
}

// MARK: - Spotify Import Models

struct SpotifyTrackMatch: Identifiable, Hashable {
    let id = UUID()
    let spotifyTitle: String
    let spotifyArtist: String
    let matchedSong: Song?
    let confidence: String // "high", "medium", "none"
    var confirmed: Bool
    var requestYt: Bool
}

// MARK: - Navigation Routes

enum MainTab: String, CaseIterable, Identifiable {
    case home, search, library, jam
    var id: String { rawValue }
    var title: String {
        switch self {
        case .home: return "Home"
        case .search: return "Search"
        case .library: return "Library"
        case .jam: return "Jam"
        }
    }
    var icon: String {
        switch self {
        case .home: return "house.fill"
        case .search: return "magnifyingglass"
        case .library: return "music.note.list"
        case .jam: return "person.2.wave.2.fill"
        }
    }
}

enum AppRoute: Hashable {
    case profile
    case settings
    case themes
    case customThemeBuilder
    case storage
    case requests
    case artists
    case artist(name: String)
    case album(album: String, artist: String)
    case playlist(id: String)
    case category(label: String, hue: Int)
    case history
    case wrapped
    case notifications
    case about
    case pro
    case admin
    case friendProfile(String)
    case chats
    case chat(userId: String, name: String, avatarUrl: String?)
}

// MARK: - Helpers

func formatTime(_ seconds: Int) -> String {
    let s = max(0, seconds)
    return String(format: "%d:%02d", s / 60, s % 60)
}

func formatBytes(_ bytes: Int64) -> String {
    let formatter = ByteCountFormatter()
    formatter.countStyle = .file
    return formatter.string(fromByteCount: bytes)
}

func stableHue(for text: String) -> Int {
    var acc = 7
    for u in text.unicodeScalars {
        acc = (acc &* 31 &+ Int(u.value)) & 0x7fffffff
    }
    return acc % 360
}

// MARK: - Demo Data

enum DemoCatalog {
    static let songs: [Song] = [
        Song(id: "demo-1", title: "Midnight Charcoal", artist: "Aarav Sen", album: "Late Nights", durationSec: 214, hasThumb: false, liked: true, hue: 14, demo: true, plays: "1.2K"),
        Song(id: "demo-2", title: "Coral Horizon", artist: "Mira Kapoor", album: "Warmth", durationSec: 198, hasThumb: false, liked: true, hue: 28, demo: true, plays: "890"),
        Song(id: "demo-3", title: "Rain on Glass", artist: "Kabir Rao", album: "Monsoon", durationSec: 242, hasThumb: false, liked: false, hue: 210, demo: true, plays: "640"),
        Song(id: "demo-4", title: "Velvet Echoes", artist: "Naina Verma", album: "Afterglow", durationSec: 186, hasThumb: false, liked: true, hue: 330, demo: true, plays: "2.1K"),
        Song(id: "demo-5", title: "City Lights 2AM", artist: "Aarav Sen", album: "Late Nights", durationSec: 229, hasThumb: false, liked: false, hue: 45, demo: true, plays: "510"),
        Song(id: "demo-6", title: "Static & Silk", artist: "Rohan Dev", album: "Frequencies", durationSec: 205, hasThumb: false, liked: false, hue: 165, demo: true, plays: "430"),
    ]

    static let playlists: [Playlist] = [
        Playlist(id: "demo-pl-1", title: "Late Night Drive", songCount: 4, hue: 14, isOwner: true, owner: "Demo Listener", demo: true, description: "Warm beats for midnight highways"),
        Playlist(id: "demo-pl-2", title: "Focus Flow", songCount: 3, hue: 210, isOwner: true, owner: "Demo Listener", demo: true, description: "Minimal ambient textures"),
    ]

    static let categories: [CategoryInfo] = [
        CategoryInfo(label: "Chill", count: 24, hue: 200),
        CategoryInfo(label: "Indie", count: 18, hue: 14),
        CategoryInfo(label: "Bollywood", count: 42, hue: 340),
        CategoryInfo(label: "Lo-Fi", count: 31, hue: 260),
        CategoryInfo(label: "Electronic", count: 15, hue: 170),
        CategoryInfo(label: "Acoustic", count: 12, hue: 38),
    ]
}
