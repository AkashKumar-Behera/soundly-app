import Foundation
import SwiftUI
import UIKit

@MainActor
final class AppViewModel: ObservableObject {
    static let shared = AppViewModel()

    // MARK: - Navigation & Global UI
    @Published var selectedTab: MainTab = .home
    @Published var navPath: [AppRoute] = []
    @Published var snack: SnackMessage? = nil

    // MARK: - Auth & Session
    @Published var user: UserInfo = .demoUser
    @Published var isDemo: Bool = false
    @Published var showSignIn: Bool = false
    @Published var pairing: PairingSession? = nil
    @Published var inviteCode: String = ""
    @Published var inviteValid: Bool? = nil
    @Published var signInError: String? = nil
    @Published var authBusy: Bool = false

    // MARK: - Library & Feed Data
    @Published var isLoadingHome: Bool = false
    @Published var recent: [Song] = []
    @Published var recentlyAdded: [Song] = []
    @Published var likedSongs: [Song] = []
    @Published var playlists: [Playlist] = []
    @Published var artists: [ArtistInfo] = []
    @Published var categories: [CategoryInfo] = []
    @Published var requests: [RequestJob] = []
    @Published var history: [HistoryItem] = []
    @Published var similarA: (seed: Song, songs: [Song])? = nil
    @Published var similarB: (seed: Song, songs: [Song])? = nil
    @Published var moodMixes: [MoodMix] = []

    // MARK: - Search State
    @Published var searchQuery: String = ""
    @Published var searchSongs: [Song] = []
    @Published var ytResults: [YtResult] = []
    @Published var ytLoading: Bool = false
    @Published var ytError: String? = nil
    @Published var suggestions: [String] = []

    // MARK: - Player Overlays & Lyrics / Karaoke
    @Published var showPlayer: Bool = false
    @Published var showLyrics: Bool = false
    @Published var showQueue: Bool = false
    @Published var lyrics: LyricsData = .empty
    @Published var lyricsLoading: Bool = false
    @Published var karaoke: KaraokeState = KaraokeState()

    // MARK: - Global Sheets & Overlays
    @Published var songOptionsTarget: Song? = nil
    @Published var optionsFromPlayer: Bool = false
    @Published var songInfoTarget: Song? = nil
    @Published var addToPlaylistTarget: Song? = nil
    @Published var showCreatePlaylist: Bool = false
    @Published var showImportYT: Bool = false
    @Published var showImportSpotify: Bool = false
    @Published var showPlaybackSheet: Bool = false
    @Published var showSleepSheet: Bool = false
    @Published var showAlarmSheet: Bool = false
    @Published var showDevicesSheet: Bool = false
    @Published var showFriendsSheet: Bool = false
    @Published var showJamChatSheet: Bool = false
    @Published var showInviteSheet: Bool = false
    @Published var showAddTrackSheet: Bool = false
    @Published var showMiniPlayerMenu: Bool = false
    @Published var showProUpsell: Bool = false
    @Published var proUpsellFeature: String = "Soundly Pro"
    @Published var alarmRinging: Bool = false
    @Published var updateInfo: UpdateInfo? = nil
    @Published var checkingUpdate: Bool = false
    @Published var activeActionSheet: GlassActionSheetConfig? = nil

    func presentActionSheet(_ config: GlassActionSheetConfig) {
        Haptics.light()
        withAnimation(.spring(response: 0.34, dampingFraction: 0.84)) {
            activeActionSheet = config
        }
    }

    func dismissActionSheet() {
        withAnimation(.spring(response: 0.28, dampingFraction: 0.86)) {
            activeActionSheet = nil
        }
    }

    private var pairingTask: Task<Void, Never>?
    private var searchTask: Task<Void, Never>?
    private var snackTask: Task<Void, Never>?

    var isLive: Bool { !isDemo && SessionStore.shared.token != nil }

    var wrappedYear: Int? {
        if user.isAdmin { return Calendar.current.component(.year, from: Date()) }
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: Date())
        if comps.month == 12 && (comps.day ?? 0) >= 25 {
            return comps.year
        }
        return nil
    }

    var greeting: String {
        let hour = Calendar.current.component(.hour, from: Date())
        if hour < 12 { return "Good morning" }
        if hour < 17 { return "Good afternoon" }
        return "Good evening"
    }

    private init() {
        AudioPlayerService.shared.onSongChanged = { [weak self] song in
            Task { @MainActor in
                self?.onSongChanged(song)
            }
        }
    }

    // MARK: - Bootstrap & Deep Links

    func bootstrap() async {
        CrashReporter.shared.install()
        if let tok = SessionStore.shared.token, !tok.isEmpty {
            showSignIn = false
            await refreshAll()
            DeviceLinkService.shared.start()
            _ = await CrashReporter.shared.uploadPending(api: APIClient.shared)
        } else {
            showSignIn = true
        }
        if let upd = await UpdaterService.shared.checkForUpdate(baseURL: APIClient.shared.baseURL) {
            updateInfo = upd
        }
    }

    func handleDeepLink(_ url: URL) {
        let path = url.path.lowercased()
        let host = (url.host ?? "").lowercased()
        if host == "room" || path.contains("/room/") {
            let code = url.lastPathComponent
            if !code.isEmpty {
                selectedTab = .jam
                JamService.shared.join(code: code)
            }
        } else if host == "invite" || path.contains("/invite/") {
            let code = url.lastPathComponent
            if !code.isEmpty {
                inviteCode = code
                showSignIn = true
                Task { await validateInvite() }
            }
        }
    }

    // MARK: - Snackbar

    func toast(_ text: String, action: String? = nil, route: AppRoute? = nil) {
        snackTask?.cancel()
        snack = SnackMessage(text: text, action: action, route: route)
        snackTask = Task {
            try? await Task.sleep(nanoseconds: 3_200_000_000)
            guard !Task.isCancelled else { return }
            snack = nil
        }
    }

    func checkForUpdateManual() async {
        guard !checkingUpdate else { return }
        checkingUpdate = true
        defer { checkingUpdate = false }
        guard let info = await UpdaterService.shared.fetchLatestInfo(baseURL: APIClient.shared.baseURL) else {
            toast("Could not check for updates. Check your connection.")
            return
        }
        if info.isAvailable(current: UpdaterService.shared.currentBuildCode) {
            updateInfo = info
        } else {
            toast("You're on the latest version (\(UpdaterService.shared.currentVersionName))")
        }
    }

    func say(_ text: String) {
        toast(text)
    }

    func navigate(to route: AppRoute) {
        navPath.append(route)
    }

    func pop() {
        if !navPath.isEmpty {
            navPath.removeLast()
        }
    }

    // MARK: - Auth Actions

    func validateInvite() async {
        let trimmed = inviteCode.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            inviteValid = nil
            return
        }
        inviteValid = await APIClient.shared.checkInvite(code: trimmed)
    }

    func startWatchPairing() async {
        signInError = nil
        authBusy = true
        defer { authBusy = false }
        do {
            let p = try await APIClient.shared.pairStart(deviceName: UIDevice.current.name)
            pairing = p
            startPairingPoll(p)
        } catch {
            signInError = error.localizedDescription
        }
    }

    private func startPairingPoll(_ p: PairingSession) {
        pairingTask?.cancel()
        pairingTask = Task {
            let deadline = Date().addingTimeInterval(TimeInterval(p.expiresIn))
            while !Task.isCancelled && Date() < deadline {
                try? await Task.sleep(nanoseconds: 2_500_000_000)
                guard !Task.isCancelled else { return }
                if let token = try? await APIClient.shared.pairPoll(p), !token.isEmpty {
                    SessionStore.shared.saveToken(token)
                    isDemo = false
                    pairing = nil
                    showSignIn = false
                    await refreshAll()
                    DeviceLinkService.shared.start()
                    toast("Signed in!")
                    return
                }
            }
            if !Task.isCancelled {
                pairing = nil
                signInError = "Code expired. Please try again."
            }
        }
    }

    func cancelPairing() {
        pairingTask?.cancel()
        pairing = nil
    }

    func signInWithGoogle() async {
        signInError = nil
        authBusy = true
        defer { authBusy = false }
        do {
            let idToken = try await GoogleAuthService.shared.signIn()
            let inv = inviteCode.trimmingCharacters(in: .whitespacesAndNewlines)
            let token = try await APIClient.shared.googleAuth(idToken: idToken, inviteCode: inv.isEmpty ? nil : inv)
            SessionStore.shared.saveToken(token)
            isDemo = false
            showSignIn = false
            await refreshAll()
            DeviceLinkService.shared.start()
        } catch {
            signInError = error.localizedDescription
        }
    }

    func signInAsGuest() async {
        signInError = nil
        authBusy = true
        defer { authBusy = false }
        do {
            let token = try await APIClient.shared.guestToken()
            SessionStore.shared.saveToken(token)
            isDemo = false
            showSignIn = false
            await refreshAll()
            toast("Browsing as guest (read-only)")
        } catch {
            signInError = error.localizedDescription
        }
    }

    func continueWithDemo() {
        isDemo = true
        user = .demoUser
        showSignIn = false
        recent = DemoCatalog.songs
        recentlyAdded = DemoCatalog.songs.reversed()
        likedSongs = DemoCatalog.songs.filter { $0.liked }
        playlists = DemoCatalog.playlists
        categories = DemoCatalog.categories
        buildMoodMixes()
        toast("Demo mode active")
    }

    func logout() async {
        if isLive {
            await APIClient.shared.logout()
        }
        DeviceLinkService.shared.stop()
        JamService.shared.leave()
        SessionStore.shared.clearToken()
        isDemo = false
        user = .demoUser
        recent = []
        recentlyAdded = []
        likedSongs = []
        playlists = []
        requests = []
        navPath = []
        showSignIn = true
    }

    // MARK: - Data Refresh

    func refreshPlaylists() async {
        guard isLive else { return }
        if let list = try? await APIClient.shared.playlists() { playlists = list }
    }

    func refreshAll() async {
        guard isLive else { return }
        isLoadingHome = true
        defer { isLoadingHome = false }

        do {
            user = try await APIClient.shared.me()
        } catch {
            if let apiErr = error as? APIError, apiErr.code == 401 {
                SessionStore.shared.clearToken()
                showSignIn = true
                return
            }
        }

        async let recTask = APIClient.shared.recent()
        async let newTask = APIClient.shared.newest(limit: 30)
        async let likeTask = APIClient.shared.likes()
        async let plTask = APIClient.shared.playlists()
        async let catTask = APIClient.shared.categoriesFull()
        async let artTask = APIClient.shared.artists()
        async let reqTask = APIClient.shared.requests()
        async let histTask = APIClient.shared.historyPage(limit: 20, offset: 0)

        recent = (try? await recTask) ?? []
        recentlyAdded = (try? await newTask) ?? []
        likedSongs = (try? await likeTask) ?? []
        playlists = (try? await plTask) ?? []
        categories = (try? await catTask) ?? []
        artists = (try? await artTask) ?? []
        requests = (try? await reqTask) ?? []
        history = (try? await histTask) ?? []

        buildMoodMixes()

        if let first = recent.first {
            if let rad = try? await APIClient.shared.radio(songId: first.id), !rad.isEmpty {
                similarA = (first, rad)
            }
        }
        if recent.count > 2 {
            let second = recent[2]
            if let rad = try? await APIClient.shared.radio(songId: second.id), !rad.isEmpty {
                similarB = (second, rad)
            }
        }
    }

    private func buildMoodMixes() {
        let pool = Array(Set(recent + recentlyAdded + likedSongs))
        guard !pool.isEmpty else { moodMixes = []; return }
        let titles = [
            ("Late Night Mix", "Warm & mellow", 14),
            ("Energy Boost", "Upbeat favorites", 38),
            ("Focus & Flow", "Instrumental & calm", 205),
            ("Throwback Vibes", "Most replayed", 310)
        ]
        moodMixes = titles.enumerated().map { idx, item in
            let subset = pool.enumerated().filter { $0.offset % 2 == idx % 2 }.map(\.element)
            return MoodMix(id: "mood-\(idx)", title: item.0, subtitle: item.1, hue: item.2, songs: subset.isEmpty ? pool : subset)
        }
    }

    // MARK: - Song Actions

    func isLiked(_ song: Song) -> Bool {
        likedSongs.contains { $0.id == song.id } || song.liked
    }

    func toggleLike(_ song: Song) {
        Haptics.light()
        let currentlyLiked = isLiked(song)
        if currentlyLiked {
            likedSongs.removeAll { $0.id == song.id }
        } else {
            var copy = song
            copy.liked = true
            likedSongs.insert(copy, at: 0)
        }
        guard isLive, !user.guest, !song.isYouTube else { return }
        Task {
            try? await APIClient.shared.setLike(songId: song.id, on: !currentlyLiked)
        }
    }

    func requestYouTubeSong(_ yt: YtResult) {
        guard isLive, !user.guest else {
            toast("Sign in to request songs")
            return
        }
        Task {
            do {
                try await APIClient.shared.requestSong(yt)
                toast("Requested \"\(yt.title)\"", action: "View", route: .requests)
                requests = (try? await APIClient.shared.requests()) ?? requests
            } catch {
                toast(error.localizedDescription)
            }
        }
    }

    func playSimilar(to song: Song) {
        guard isLive, !song.isYouTube else {
            AudioPlayerService.shared.play(songs: recent.isEmpty ? DemoCatalog.songs : recent, startIndex: 0, source: "Similar")
            return
        }
        Task {
            if let list = try? await APIClient.shared.radio(songId: song.id), !list.isEmpty {
                AudioPlayerService.shared.play(songs: list, startIndex: 0, source: "Similar to \(song.title)")
            } else {
                toast("No similar songs found")
            }
        }
    }

    // MARK: - Search

    func updateSearch(_ query: String) {
        searchQuery = query
        searchTask?.cancel()
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            searchSongs = []
            ytResults = []
            suggestions = []
            ytError = nil
            return
        }

        searchTask = Task {
            try? await Task.sleep(nanoseconds: 250_000_000)
            guard !Task.isCancelled else { return }

            if isDemo {
                searchSongs = DemoCatalog.songs.filter {
                    $0.title.localizedCaseInsensitiveContains(trimmed) || $0.artist.localizedCaseInsensitiveContains(trimmed)
                }
                return
            }

            async let sug = APIClient.shared.suggest(q: trimmed)
            async let lib = APIClient.shared.search(q: trimmed)
            suggestions = (try? await sug) ?? []
            searchSongs = (try? await lib) ?? []

            ytLoading = true
            ytError = nil
            do {
                ytResults = try await APIClient.shared.ytSearch(q: trimmed)
            } catch {
                ytError = error.localizedDescription
            }
            ytLoading = false
        }
    }

    func recordSearchHistory(_ query: String) {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        var hist = SessionStore.shared.searchHistory
        hist.removeAll { $0.caseInsensitiveCompare(trimmed) == .orderedSame }
        hist.insert(trimmed, at: 0)
        SessionStore.shared.searchHistory = hist
    }

    // MARK: - Lyrics & Karaoke on Song Change

    private func onSongChanged(_ song: Song) {
        lyrics = .empty
        karaoke = KaraokeState(status: "none", on: false, loading: false, mix: 0, canRequest: isLive && !user.guest && !song.isYouTube)
        guard isLive, !song.isYouTube else { return }

        lyricsLoading = true
        Task {
            let fetched = (try? await APIClient.shared.lyrics(songId: song.id)) ?? .empty
            if AudioPlayerService.shared.currentSong?.id == song.id {
                lyrics = fetched
                lyricsLoading = false
            }
            let kStatus = await APIClient.shared.karaokeStatus(songId: song.id)
            if AudioPlayerService.shared.currentSong?.id == song.id {
                karaoke.status = kStatus
            }
        }
    }

    func toggleKaraoke() {
        guard let song = AudioPlayerService.shared.currentSong else { return }
        if karaoke.status == "done" {
            karaoke.on.toggle()
        } else if karaoke.canRequest {
            karaoke.loading = true
            Task {
                let st = await APIClient.shared.karaokeRequest(songId: song.id)
                karaoke.status = st
                karaoke.loading = false
                toast("Karaoke requested (\(st))")
            }
        }
    }

    // MARK: - Open Song Options

    func openOptions(for song: Song, fromPlayer: Bool = false) {
        optionsFromPlayer = fromPlayer
        songOptionsTarget = song
    }
}
