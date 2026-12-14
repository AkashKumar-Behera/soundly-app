import Foundation
import SwiftUI

@MainActor
final class AppViewModel: ObservableObject {
    let player = AudioPlayerService()
    let authService = GoogleAuthService()

    @Published var token: String? = UserDefaults.standard.string(forKey: "soundly_token")
    @Published var user: UserInfo?
    @Published var songs: [Song] = []
    @Published var playlists: [Playlist] = []
    @Published var requests: [RequestJob] = []
    @Published var searchQuery: String = ""
    @Published var searchResults: [Song] = []
    @Published var friendQuery: String = ""
    @Published var friends: [FriendUser] = []
    @Published var lyricsText: String?
    @Published var jamMembers: [JamMember] = []
    @Published var jamChat: [JamChatMessage] = []
    @Published var watchCode: String?
    @Published var inviteCode: String = ""
    @Published var inviteValid: Bool?
    @Published var toastMessage: String?

    @AppStorage("showRequestButton") var showRequestButton: Bool = false
    @AppStorage("appTheme") var appTheme: String = AppTheme.dynamic.rawValue
    @AppStorage("dynamicStyle") var dynamicStyle: String = DynamicStyle.gradient.rawValue

    init() {
        APIClient.shared.bearerToken = token
        if token != nil {
            Task { await refreshAll() }
        }
    }

    func refreshAll() async {
        APIClient.shared.bearerToken = token
        async let meTask = try? APIClient.shared.fetchMe()
        async let songsTask = try? APIClient.shared.fetchSongs(limit: 40)
        async let plTask = try? APIClient.shared.fetchPlaylists()
        async let reqTask = try? APIClient.shared.fetchRequests()

        user = await meTask
        songs = (await songsTask) ?? []
        playlists = (await plTask) ?? []
        requests = (await reqTask) ?? []
        if let u = user, jamMembers.isEmpty {
            jamMembers = [JamMember(id: u.id, name: u.name, avatarUrl: u.avatarUrl, isPro: u.hasPro)]
        }
    }

    func performSearch() async {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { searchResults = []; return }
        async let lib = (try? APIClient.shared.fetchSongs(query: q, limit: 20)) ?? []
        async let yt = (try? APIClient.shared.searchYouTube(query: q)) ?? []
        searchResults = await lib + yt
    }

    func searchFriends() async {
        let q = friendQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        guard q.count >= 2 else { friends = []; return }
        friends = (try? await APIClient.shared.searchFriends(query: q)) ?? []
    }

    func toggleFollow(_ friend: FriendUser) {
        let next = !friend.isFollowing
        friends = friends.map { var copy = $0; if copy.id == friend.id { copy.isFollowing = next }; return copy }
        Task { await APIClient.shared.setFollow(userId: friend.id, follow: next) }
    }

    func loadLyricsForCurrent() async {
        guard let song = player.currentSong else { lyricsText = nil; return }
        lyricsText = await APIClient.shared.fetchLyrics(songId: song.id)
    }

    func requestSong(_ song: Song) {
        Task {
            let ok = await APIClient.shared.requestSong(song)
            toastMessage = ok ? "Requested \(song.title)" : "Could not request song"
        }
    }

    func sendJamChat(_ text: String) {
        guard user?.hasPro == true else {
            toastMessage = "Jam chat is for Pro members only"
            return
        }
        let clean = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        let msg = JamChatMessage(id: UUID().uuidString, userId: user?.id ?? "me", name: user?.name ?? "You", text: clean, at: Date())
        jamChat.append(msg)
    }

    func startGoogleLogin() {
        authService.signIn(inviteCode: inviteCode) { [weak self] newToken in
            guard let self, let newToken, !newToken.isEmpty else { return }
            Task { @MainActor in
                self.token = newToken
                UserDefaults.standard.set(newToken, forKey: "soundly_token")
                await self.refreshAll()
            }
        }
    }

    func startWatchCode() {
        Task {
            if let pair = await APIClient.shared.startWatchPairing() {
                watchCode = pair.code
            }
        }
    }

    func validateInvite() {
        Task { inviteValid = await APIClient.shared.checkInvite(code: inviteCode) }
    }

    func signOut() {
        token = nil
        user = nil
        UserDefaults.standard.removeObject(forKey: "soundly_token")
        APIClient.shared.bearerToken = nil
    }
}
