import Foundation
import WidgetKit
import AVFoundation
import MediaPlayer
import UIKit

/// Separate high-frequency progress object so views that only care about song/play state
/// do NOT re-render every 0.5 seconds.
@MainActor
final class PlaybackProgress: ObservableObject {
    @Published var currentTime: Double = 0
    @Published var duration: Double = 0

    var fraction: Double {
        guard duration > 0 else { return 0 }
        return min(1, max(0, currentTime / duration))
    }
}

/// Ports Android's PlayerController.kt + PlaybackService.kt using AVPlayer, AVAudioSession,
/// MPNowPlayingInfoCenter, MPRemoteCommandCenter, KVO item/timeControlStatus observation,
/// 12s loading timeout, and YouTube multi-candidate -> server/R2 fallback.
@MainActor
final class AudioPlayerService: ObservableObject {
    static let shared = AudioPlayerService()

    let progressState = PlaybackProgress()

    @Published private(set) var currentSong: Song?
    @Published private(set) var queue: [Song] = []
    @Published private(set) var currentIndex: Int = 0
    @Published private(set) var isPlaying: Bool = false
    @Published private(set) var isLoading: Bool = false
    @Published var sourceLabel: String = "Soundly"
    @Published var remoteDeviceName: String? = nil
    @Published var shuffle: Bool = SessionStore.shared.shuffle {
        didSet { SessionStore.shared.shuffle = shuffle }
    }
    /// 0 = off, 1 = all, 2 = one
    @Published var repeatMode: Int = SessionStore.shared.repeatMode {
        didSet { SessionStore.shared.repeatMode = repeatMode }
    }
    @Published private(set) var sleepTimerEnd: Date? = nil
    @Published private(set) var sleepAtEndOfSong: Bool = false
    @Published var lastPlaybackError: String? = nil

    var remoteIntercept: ((String, Double) -> Bool)?
    var onUserAction: ((String, Double) -> Void)?
    var onStateChanged: (() -> Void)?
    var onSongChanged: ((Song) -> Void)?

    private let player = AVPlayer()
    private var timeObserver: Any?
    private var endObserver: NSObjectProtocol?
    private var failEndObserver: NSObjectProtocol?
    private var itemStatusObs: NSKeyValueObservation?
    private var timeControlObs: NSKeyValueObservation?
    private var loadTimeoutTask: Task<Void, Never>?
    private var loadGeneration: Int = 0

    private var sleepTask: Task<Void, Never>?
    private var reportedCurrentSong = false

    /// Active YouTube candidate fallback queue for the current load
    private var pendingYtCandidates: [YouTubeStreamCandidate] = []
    private var activeAttemptSong: Song? = nil

    private init() {
        configureAudioSession()
        configureRemoteCommands()
        observePlayer()
    }

    var currentTime: Double { progressState.currentTime }
    var duration: Double { progressState.duration }

    var upNext: [Song] {
        guard currentIndex + 1 < queue.count else { return [] }
        return Array(queue[(currentIndex + 1)...])
    }

    // MARK: - Audio Session & Interruptions

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            PlaybackLogger.shared.log("AVAudioSession setup error: \(error.localizedDescription)")
        }

        NotificationCenter.default.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            guard let self,
                  let info = note.userInfo,
                  let typeVal = info[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: typeVal) else { return }
            Task { @MainActor in
                if type == .began {
                    self.player.pause()
                } else if type == .ended {
                    let optVal = (info[AVAudioSessionInterruptionOptionKey] as? UInt) ?? 0
                    if AVAudioSession.InterruptionOptions(rawValue: optVal).contains(.shouldResume) {
                        self.player.play()
                    }
                }
            }
        }

        NotificationCenter.default.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] note in
            guard let self,
                  let info = note.userInfo,
                  let reasonVal = info[AVAudioSessionRouteChangeReasonKey] as? UInt,
                  let reason = AVAudioSession.RouteChangeReason(rawValue: reasonVal) else { return }
            if reason == .oldDeviceUnavailable {
                Task { @MainActor in
                    self.player.pause()
                }
            }
        }
    }

    private func configureRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.resume() }
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.togglePlayPause() }
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.next() }
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.previous() }
            return .success
        }
        center.changePlaybackPositionCommand.addTarget { [weak self] event in
            guard let ev = event as? MPChangePlaybackPositionCommandEvent else { return .commandFailed }
            Task { @MainActor in self?.seek(to: ev.positionTime) }
            return .success
        }
    }

    private func observePlayer() {
        let interval = CMTime(seconds: 0.5, preferredTimescale: 600)
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            guard let self else { return }
            Task { @MainActor in
                let sec = time.seconds
                let dur = self.resolvedDuration(for: self.currentSong, item: self.player.currentItem)
                if dur > 0 {
                    self.progressState.duration = dur
                }
                if sec.isFinite && sec >= 0 {
                    self.progressState.currentTime = dur > 0 ? min(sec, dur) : sec
                }
                self.updateNowPlayingElapsed()
                self.checkPlayReport()
            }
        }

        // Keep isPlaying in sync with AVPlayer.timeControlStatus
        timeControlObs = player.observe(\.timeControlStatus, options: [.new]) { [weak self] p, _ in
            Task { @MainActor in
                guard let self else { return }
                switch p.timeControlStatus {
                case .playing:
                    self.isPlaying = true
                    self.isLoading = false
                    self.loadTimeoutTask?.cancel()
                    self.updateNowPlayingPlaybackState()
                    self.onStateChanged?()
                case .paused:
                    self.isPlaying = false
                    self.updateNowPlayingPlaybackState()
                    self.onStateChanged?()
                case .waitingToPlayAtSpecifiedRate:
                    break
                @unknown default:
                    break
                }
            }
        }

        endObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in
                self?.handleTrackEnded()
            }
        }

        failEndObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemFailedToPlayToEndTime, object: nil, queue: .main) { [weak self] note in
            let err = note.userInfo?[AVPlayerItemFailedToPlayToEndTimeErrorKey] as? NSError
            Task { @MainActor in
                self?.handleItemFailure(reason: "FailedToPlayToEndTime: \(self?.describeError(err) ?? "unknown")")
            }
        }
    }

    // MARK: - Playback Controls

    func play(songs: [Song], startIndex: Int = 0, source: String = "Soundly") {
        guard !songs.isEmpty else { return }
        self.queue = songs
        self.currentIndex = min(max(0, startIndex), songs.count - 1)
        self.sourceLabel = source
        loadCurrentTrack()
        onUserAction?("play", 0)
        onStateChanged?()
    }

    func playSingle(_ song: Song, source: String = "Soundly") {
        play(songs: [song], startIndex: 0, source: source)
    }

    func jumpTo(index: Int) {
        guard queue.indices.contains(index) else { return }
        currentIndex = index
        loadCurrentTrack()
        onUserAction?("jump:\(index)", 0)
        onStateChanged?()
    }

    func playNext(_ song: Song) {
        if queue.isEmpty { playSingle(song); return }
        queue.insert(song, at: min(currentIndex + 1, queue.count))
    }

    func addToQueue(_ song: Song) {
        if queue.isEmpty { playSingle(song); return }
        queue.append(song)
    }

    func removeFromQueue(at offset: Int) {
        let target = currentIndex + 1 + offset
        guard queue.indices.contains(target) else { return }
        queue.remove(at: target)
    }

    func moveInQueue(from source: IndexSet, to destination: Int) {
        var nextItems = upNext
        nextItems.move(fromOffsets: source, toOffset: destination)
        queue = Array(queue[...currentIndex]) + nextItems
    }

    func clearUpNext() {
        guard queue.indices.contains(currentIndex) else { return }
        queue = Array(queue[...currentIndex])
    }

    func togglePlayPause() {
        if remoteIntercept?("toggle", 0) == true { return }
        if isPlaying { pause() } else { resume() }
        WidgetCenter.shared.reloadAllTimelines()
    }

    func pause() {
        player.pause()
        isPlaying = false
        updateNowPlayingPlaybackState()
        onUserAction?("pause", progressState.currentTime)
        onStateChanged?()
    }

    func resume() {
        if currentSong == nil, !queue.isEmpty {
            loadCurrentTrack()
            onUserAction?("resume", progressState.currentTime)
            onStateChanged?()
            return
        }
        player.play()
        isPlaying = true
        updateNowPlayingPlaybackState()
        onUserAction?("resume", progressState.currentTime)
        onStateChanged?()
    }

    func setPlayingLocal(_ play: Bool) {
        if play { player.play() } else { player.pause() }
        isPlaying = play
        updateNowPlayingPlaybackState()
    }

    func next() {
        if remoteIntercept?("next", 0) == true { return }
        onUserAction?("next", progressState.currentTime)
        nextLocal()
        WidgetCenter.shared.reloadAllTimelines()
    }

    func nextLocal() {
        guard !queue.isEmpty else { return }
        if repeatMode == 2 {
            seekLocal(to: 0)
            resume()
            return
        }
        if shuffle && queue.count > 1 {
            var nextIdx = Int.random(in: 0..<queue.count)
            if nextIdx == currentIndex { nextIdx = (currentIndex + 1) % queue.count }
            currentIndex = nextIdx
            loadCurrentTrack()
            return
        }
        if currentIndex + 1 < queue.count {
            currentIndex += 1
            loadCurrentTrack()
        } else if repeatMode == 1 {
            currentIndex = 0
            loadCurrentTrack()
        } else {
            pause()
        }
    }

    func previous() {
        if remoteIntercept?("prev", 0) == true { return }
        previousLocal()
    }

    func previousLocal() {
        if progressState.currentTime > 3 {
            seekLocal(to: 0)
            return
        }
        if currentIndex > 0 {
            currentIndex -= 1
            loadCurrentTrack()
        } else {
            seekLocal(to: 0)
        }
    }

    func seek(to seconds: Double) {
        if remoteIntercept?("seek", seconds) == true { return }
        seekLocal(to: seconds)
        onUserAction?("seek", seconds)
    }

    func seekLocal(to seconds: Double) {
        let dur = progressState.duration
        let clamped = max(0, min(seconds, dur > 0 ? dur : seconds))
        player.seek(to: CMTime(seconds: clamped, preferredTimescale: 600))
        progressState.currentTime = clamped
        updateNowPlayingElapsed()
    }

    func setVolume(_ vol: Float) {
        player.volume = max(0, min(1, vol))
    }

    func cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3
    }

    // MARK: - Sleep Timer

    func setSleepTimer(minutes: Int) {
        sleepTask?.cancel()
        sleepAtEndOfSong = false
        sleepTimerEnd = Date().addingTimeInterval(TimeInterval(minutes * 60))
        sleepTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(minutes) * 60 * 1_000_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                self?.pause()
                self?.sleepTimerEnd = nil
            }
        }
    }

    func setSleepAtEndOfSong() {
        sleepTask?.cancel()
        sleepTimerEnd = nil
        sleepAtEndOfSong = true
    }

    func cancelSleepTimer() {
        sleepTask?.cancel()
        sleepTimerEnd = nil
        sleepAtEndOfSong = false
    }

    // MARK: - Track Loading & Candidate Fallback

    private func loadCurrentTrack() {
        guard queue.indices.contains(currentIndex) else { return }
        let song = queue[currentIndex]
        loadGeneration += 1
        let gen = loadGeneration

        itemStatusObs?.invalidate()
        itemStatusObs = nil
        loadTimeoutTask?.cancel()
        pendingYtCandidates = []
        activeAttemptSong = song

        currentSong = song
        progressState.currentTime = 0
        progressState.duration = Double(song.durationSec)
        isLoading = true
        isPlaying = false
        lastPlaybackError = nil
        reportedCurrentSong = false
        ThemeManager.shared.activeSongHue = song.hue
        onSongChanged?(song)

        PlaybackLogger.shared.log("Loading track: \(song.id) '\(song.title)'")

        Task {
            await prepareAndPlay(song: song, generation: gen)
        }
    }

    private func prepareAndPlay(song: Song, generation: Int) async {
        guard generation == loadGeneration else { return }

        // 1. Demo song
        if song.demo {
            isLoading = false
            isPlaying = true
            updateNowPlayingInfo()
            return
        }

        // 2. Offline local file
        if let localURL = OfflineManager.shared.localURL(for: song.id) {
            PlaybackLogger.shared.log("Playing offline file: \(localURL.lastPathComponent)")
            let item = AVPlayerItem(url: localURL)
            attachAndPlay(item: item, generation: generation, label: "Offline(\(localURL.pathExtension))")
            return
        }

        // 3. YouTube song -> multi-candidate resolve
        if song.isYouTube, let vid = song.ytVideoId {
            let quality = SessionStore.shared.dataSaver ? "low" : SessionStore.shared.quality
            let candidates = await YouTubeResolver.shared.resolveCandidates(videoId: vid, quality: quality)
            guard generation == loadGeneration else { return }

            if !candidates.isEmpty {
                pendingYtCandidates = candidates
                tryNextYouTubeCandidate(generation: generation)
                return
            }

            // No YouTube candidates -> try server/R2 library fallback
            if tryServerFallbackForYouTube(song: song, generation: generation) {
                return
            }

            isLoading = false
            isPlaying = false
            lastPlaybackError = "Could not play from YouTube. Tap Request to add it to your library."
            PlaybackLogger.shared.log("YT failed completely for \(vid): 0 candidates and no server copy")
            return
        }

        // 4. Soundly server / R2 stream
        if let streamURL = APIClient.shared.streamURL(songId: song.id) {
            let item = makeAuthenticatedItem(url: streamURL)
            attachAndPlay(item: item, generation: generation, label: "Server(\(song.id))")
        } else {
            isLoading = false
            lastPlaybackError = "Invalid stream URL"
        }
    }

    private func tryNextYouTubeCandidate(generation: Int) {
        guard generation == loadGeneration else { return }
        if !pendingYtCandidates.isEmpty {
            let candidate = pendingYtCandidates.removeFirst()
            PlaybackLogger.shared.log("Trying YT candidate [\(candidate.label)]")
            let asset = AVURLAsset(url: candidate.url, options: [
                "AVURLAssetHTTPHeaderFieldsKey": ["User-Agent": candidate.userAgent]
            ])
            let item = AVPlayerItem(asset: asset)
            attachAndPlay(item: item, generation: generation, label: candidate.label)
            return
        }

        // All YouTube candidates exhausted -> invalidate cache & try server fallback
        if let song = activeAttemptSong, song.isYouTube, let vid = song.ytVideoId {
            Task { await YouTubeResolver.shared.invalidate(videoId: vid) }
            if tryServerFallbackForYouTube(song: song, generation: generation) {
                return
            }
        }

        isLoading = false
        isPlaying = false
        lastPlaybackError = "YouTube playback failed. Tap Request to add this song to your library."
    }

    private func tryServerFallbackForYouTube(song: Song, generation: Int) -> Bool {
        guard let vid = song.ytVideoId else { return false }
        let vm = AppViewModel.shared
        let pool = vm.recent + vm.recentlyAdded + vm.likedSongs + vm.searchSongs
        if let libraryMatch = pool.first(where: { !$0.isYouTube && $0.youtubeId == vid }) {
            PlaybackLogger.shared.log("YT fallback to library song \(libraryMatch.id)")
            if let streamURL = APIClient.shared.streamURL(songId: libraryMatch.id) {
                let item = makeAuthenticatedItem(url: streamURL)
                attachAndPlay(item: item, generation: generation, label: "ServerFallback(\(libraryMatch.id))")
                return true
            }
        }
        return false
    }

    private func attachAndPlay(item: AVPlayerItem, generation: Int, label: String) {
        guard generation == loadGeneration else { return }

        itemStatusObs?.invalidate()
        itemStatusObs = item.observe(\.status, options: [.new]) { [weak self] observedItem, _ in
            Task { @MainActor in
                guard let self, generation == self.loadGeneration else { return }
                switch observedItem.status {
                case .readyToPlay:
                    PlaybackLogger.shared.log("AVPlayerItem readyToPlay [\(label)]")
                    self.isLoading = false
                    self.loadTimeoutTask?.cancel()
                    self.player.play()
                    self.updateNowPlayingInfo()
                case .failed:
                    let msg = self.describeError(observedItem.error as NSError?)
                    self.handleItemFailure(reason: "[\(label)] status=.failed: \(msg)")
                case .unknown:
                    break
                @unknown default:
                    break
                }
            }
        }

        // 12-second timeout while loading so spinner never hangs forever
        loadTimeoutTask?.cancel()
        loadTimeoutTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 12_000_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                guard let self, generation == self.loadGeneration, self.isLoading else { return }
                self.handleItemFailure(reason: "[\(label)] 12s loading timeout")
            }
        }

        player.replaceCurrentItem(with: item)
        player.play()
    }

    private func handleItemFailure(reason: String) {
        PlaybackLogger.shared.log("Playback failure: \(reason)")
        loadTimeoutTask?.cancel()
        itemStatusObs?.invalidate()
        itemStatusObs = nil

        if !pendingYtCandidates.isEmpty {
            tryNextYouTubeCandidate(generation: loadGeneration)
            return
        }

        if let song = activeAttemptSong, song.isYouTube, let vid = song.ytVideoId {
            Task { await YouTubeResolver.shared.invalidate(videoId: vid) }
            if tryServerFallbackForYouTube(song: song, generation: loadGeneration) {
                return
            }
        }

        isLoading = false
        isPlaying = false
        lastPlaybackError = "Playback failed. \(activeAttemptSong?.isYouTube == true ? "Tap Request to add to library." : "Check your connection.")"
    }

    private func describeError(_ err: NSError?) -> String {
        guard let err else { return "unknown error" }
        var parts = ["\(err.domain) (\(err.code)): \(err.localizedDescription)"]
        if let underlying = err.userInfo[NSUnderlyingErrorKey] as? NSError {
            parts.append("underlying=\(underlying.domain) (\(underlying.code)): \(underlying.localizedDescription)")
        }
        return parts.joined(separator: " | ")
    }

    private func makeAuthenticatedItem(url: URL) -> AVPlayerItem {
        var headers: [String: String] = [:]
        if let tok = APIClient.shared.bearerToken, !tok.isEmpty {
            headers["Authorization"] = "Bearer \(tok)"
        }
        let asset = AVURLAsset(url: url, options: ["AVURLAssetHTTPHeaderFieldsKey": headers])
        return AVPlayerItem(asset: asset)
    }

    private func handleTrackEnded() {
        if sleepAtEndOfSong {
            sleepAtEndOfSong = false
            pause()
            return
        }
        nextLocal()
    }

    private func checkPlayReport() {
        guard !reportedCurrentSong, let song = currentSong, !song.demo, !song.isYouTube else { return }
        let t = progressState.currentTime
        let d = progressState.duration
        if t >= 30 || (d > 0 && t >= d * 0.5) {
            reportedCurrentSong = true
            let secs = Int(t)
            let devId = SessionStore.shared.deviceId
            Task {
                await APIClient.shared.reportPlay(songId: song.id, seconds: max(secs, 1), deviceId: devId)
            }
        }
    }

    /// Single source of truth for track duration: prefer server/catalog duration when > 0,
    /// falling back to AVPlayerItem duration only when server duration is absent.
    /// Avoids AVFoundation reporting 2x duration on fragmented/SBR m4a streams.
    private func resolvedDuration(for song: Song?, item: AVPlayerItem?) -> Double {
        if let s = song, s.durationSec > 0 {
            return Double(s.durationSec)
        }
        if let d = item?.duration.seconds, d.isFinite, d > 0 {
            return d
        }
        return progressState.duration > 0 ? progressState.duration : 0
    }

    // MARK: - Lock Screen Now Playing

    private var nowPlayingSongId: String?
    private var cachedNowPlayingArtwork: MPMediaItemArtwork?
    private var nowPlayingArtworkTask: Task<Void, Never>?

    private func updateNowPlayingPlaybackState() {
        guard let song = currentSong else {
            nowPlayingSongId = nil
            cachedNowPlayingArtwork = nil
            nowPlayingArtworkTask?.cancel()
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        if nowPlayingSongId == song.id, MPNowPlayingInfoCenter.default().nowPlayingInfo != nil {
            updateNowPlayingElapsed()
        } else {
            updateNowPlayingInfo()
        }
    }

    private func updateNowPlayingInfo() {
        guard let song = currentSong else {
            nowPlayingSongId = nil
            cachedNowPlayingArtwork = nil
            nowPlayingArtworkTask?.cancel()
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        if nowPlayingSongId == song.id, MPNowPlayingInfoCenter.default().nowPlayingInfo != nil {
            updateNowPlayingElapsed()
            return
        }

        let songId = song.id
        nowPlayingSongId = songId
        cachedNowPlayingArtwork = nil
        nowPlayingArtworkTask?.cancel()

        let dur = resolvedDuration(for: song, item: player.currentItem)
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: song.title,
            MPMediaItemPropertyArtist: song.artist,
            MPMediaItemPropertyAlbumTitle: song.album,
            MPMediaItemPropertyPlaybackDuration: dur,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: dur > 0 ? min(progressState.currentTime, dur) : progressState.currentTime,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0
        ]
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info

        if let thumbURL = APIClient.shared.thumbURL(for: song) {
            nowPlayingArtworkTask = Task { [weak self] in
                guard let image = await ImageDiskCache.shared.loadImage(url: thumbURL, targetSize: CGSize(width: 300, height: 300)) else { return }
                guard !Task.isCancelled else { return }
                await MainActor.run {
                    guard let self, self.nowPlayingSongId == songId else { return }
                    let artwork = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
                    self.cachedNowPlayingArtwork = artwork
                    var current = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? info
                    current[MPMediaItemPropertyArtwork] = artwork
                    MPNowPlayingInfoCenter.default().nowPlayingInfo = current
                }
            }
        }
    }

    private func updateNowPlayingElapsed() {
        guard var info = MPNowPlayingInfoCenter.default().nowPlayingInfo else { return }
        if info[MPMediaItemPropertyArtwork] == nil, let cached = cachedNowPlayingArtwork {
            info[MPMediaItemPropertyArtwork] = cached
        }
        let dur = resolvedDuration(for: currentSong, item: player.currentItem)
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = dur > 0 ? min(progressState.currentTime, dur) : progressState.currentTime
        info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? 1.0 : 0.0
        if dur > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = dur
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
