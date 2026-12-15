import Foundation
import AVFoundation
import MediaPlayer
import UIKit

/// Ports Android's PlayerController.kt + PlaybackService.kt using AVPlayer, AVAudioSession,
/// MPNowPlayingInfoCenter, and MPRemoteCommandCenter.
@MainActor
final class AudioPlayerService: ObservableObject {
    static let shared = AudioPlayerService()

    @Published private(set) var currentSong: Song?
    @Published private(set) var queue: [Song] = []
    @Published private(set) var currentIndex: Int = 0
    @Published private(set) var isPlaying: Bool = false
    @Published private(set) var isLoading: Bool = false
    @Published private(set) var currentTime: Double = 0
    @Published private(set) var duration: Double = 0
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

    /// Optional hook for DeviceLink remote control interception
    var remoteIntercept: ((String, Double) -> Bool)?
    /// Callback when a song starts playing
    var onSongChanged: ((Song) -> Void)?

    private let player = AVPlayer()
    private var timeObserver: Any?
    private var endObserver: NSObjectProtocol?
    private var sleepTask: Task<Void, Never>?
    private var playStartTime: Date?
    private var reportedCurrentSong = false

    private init() {
        configureAudioSession()
        configureRemoteCommands()
        observePlayer()
    }

    var upNext: [Song] {
        guard currentIndex + 1 < queue.count else { return [] }
        return Array(queue[(currentIndex + 1)...])
    }

    var progress: Double {
        guard duration > 0 else { return 0 }
        return min(1, max(0, currentTime / duration))
    }

    // MARK: - Audio Session & Interruptions

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            // Non-fatal in simulator
        }

        NotificationCenter.default.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            guard let self,
                  let info = note.userInfo,
                  let typeVal = info[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: typeVal) else { return }
            Task { @MainActor in
                if type == .began {
                    self.player.pause()
                    self.isPlaying = false
                } else if type == .ended {
                    let optVal = (info[AVAudioSessionInterruptionOptionKey] as? UInt) ?? 0
                    if AVAudioSession.InterruptionOptions(rawValue: optVal).contains(.shouldResume) {
                        self.player.play()
                        self.isPlaying = true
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
                    self.isPlaying = false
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
                if sec.isFinite && sec >= 0 {
                    self.currentTime = sec
                }
                if let dur = self.player.currentItem?.duration.seconds, dur.isFinite && dur > 0 {
                    self.duration = dur
                }
                self.updateNowPlayingElapsed()
                self.checkPlayReport()
            }
        }

        endObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in
                self?.handleTrackEnded()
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
    }

    func playSingle(_ song: Song, source: String = "Soundly") {
        play(songs: [song], startIndex: 0, source: source)
    }

    func jumpTo(index: Int) {
        guard queue.indices.contains(index) else { return }
        currentIndex = index
        loadCurrentTrack()
    }

    func playNext(_ song: Song) {
        if queue.isEmpty {
            playSingle(song)
            return
        }
        let insertAt = min(currentIndex + 1, queue.count)
        queue.insert(song, at: insertAt)
    }

    func addToQueue(_ song: Song) {
        if queue.isEmpty {
            playSingle(song)
            return
        }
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
        let prefix = Array(queue[...currentIndex])
        queue = prefix + nextItems
    }

    func clearUpNext() {
        guard queue.indices.contains(currentIndex) else { return }
        queue = Array(queue[...currentIndex])
    }

    func togglePlayPause() {
        if remoteIntercept?("toggle", 0) == true { return }
        if isPlaying { pause() } else { resume() }
    }

    func pause() {
        player.pause()
        isPlaying = false
        updateNowPlayingInfo()
    }

    func resume() {
        if currentSong == nil, !queue.isEmpty {
            loadCurrentTrack()
            return
        }
        player.play()
        isPlaying = true
        updateNowPlayingInfo()
    }

    func setPlayingLocal(_ play: Bool) {
        if play { player.play() } else { player.pause() }
        isPlaying = play
        updateNowPlayingInfo()
    }

    func next() {
        if remoteIntercept?("next", 0) == true { return }
        nextLocal()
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
        if currentTime > 3 {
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
    }

    func seekLocal(to seconds: Double) {
        let clamped = max(0, min(seconds, duration > 0 ? duration : seconds))
        let cm = CMTime(seconds: clamped, preferredTimescale: 600)
        player.seek(to: cm)
        currentTime = clamped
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
        let end = Date().addingTimeInterval(TimeInterval(minutes * 60))
        sleepTimerEnd = end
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

    // MARK: - Loading & Resolving

    private func loadCurrentTrack() {
        guard queue.indices.contains(currentIndex) else { return }
        let song = queue[currentIndex]
        currentSong = song
        currentTime = 0
        duration = Double(song.durationSec)
        isLoading = true
        lastPlaybackError = nil
        reportedCurrentSong = false
        playStartTime = Date()
        ThemeManager.shared.activeSongHue = song.hue
        onSongChanged?(song)

        Task {
            await prepareAndPlay(song: song)
        }
    }

    private func prepareAndPlay(song: Song) async {
        // 1. Demo song: simulate playback state cleanly
        if song.demo {
            isLoading = false
            isPlaying = true
            updateNowPlayingInfo()
            return
        }

        // 2. Offline local file
        if let local = OfflineManager.shared.localURL(for: song.id) {
            let item = AVPlayerItem(url: local)
            startItem(item, for: song)
            return
        }

        // 3. YouTube song -> resolve via YouTubeResolver, fallback to server/R2 if possible
        if song.isYouTube, let vid = song.ytVideoId {
            let quality = SessionStore.shared.dataSaver ? "low" : SessionStore.shared.quality
            if let ytURL = await YouTubeResolver.shared.resolveAudioURL(videoId: vid, quality: quality) {
                let item = AVPlayerItem(url: ytURL)
                startItem(item, for: song)
                return
            }
            // Fallback to server/R2 copy if we know a server songId
            if let streamURL = APIClient.shared.streamURL(songId: song.id) {
                let item = makeAuthenticatedItem(url: streamURL)
                startItem(item, for: song)
                return
            }
            isLoading = false
            isPlaying = false
            lastPlaybackError = "Could not play from YouTube. Try requesting this song to your library."
            return
        }

        // 4. Soundly server / R2 stream with Bearer Authorization header
        if let streamURL = APIClient.shared.streamURL(songId: song.id) {
            let item = makeAuthenticatedItem(url: streamURL)
            startItem(item, for: song)
        } else {
            isLoading = false
            lastPlaybackError = "Invalid stream URL"
        }
    }

    private func makeAuthenticatedItem(url: URL) -> AVPlayerItem {
        var headers: [String: String] = [:]
        if let tok = APIClient.shared.bearerToken, !tok.isEmpty {
            headers["Authorization"] = "Bearer \(tok)"
        }
        let asset = AVURLAsset(url: url, options: ["AVURLAssetHTTPHeaderFieldsKey": headers])
        return AVPlayerItem(asset: asset)
    }

    private func startItem(_ item: AVPlayerItem, for song: Song) {
        guard currentSong?.id == song.id else { return }
        player.replaceCurrentItem(with: item)
        player.play()
        isLoading = false
        isPlaying = true
        updateNowPlayingInfo()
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
        if currentTime >= 30 || (duration > 0 && currentTime >= duration * 0.5) {
            reportedCurrentSong = true
            let secs = Int(currentTime)
            let devId = SessionStore.shared.deviceId
            Task {
                await APIClient.shared.reportPlay(songId: song.id, seconds: max(secs, 1), deviceId: devId)
            }
        }
    }

    // MARK: - Lock Screen Now Playing

    private func updateNowPlayingInfo() {
        guard let song = currentSong else {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: song.title,
            MPMediaItemPropertyArtist: song.artist,
            MPMediaItemPropertyAlbumTitle: song.album,
            MPMediaItemPropertyPlaybackDuration: duration > 0 ? duration : Double(song.durationSec),
            MPNowPlayingInfoPropertyElapsedPlaybackTime: currentTime,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0
        ]
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info

        if let thumbURL = APIClient.shared.thumbURL(for: song) {
            Task {
                var req = URLRequest(url: thumbURL)
                if let tok = APIClient.shared.bearerToken, !tok.isEmpty, thumbURL.host == URL(string: APIClient.shared.baseURL)?.host {
                    req.setValue("Bearer \(tok)", forHTTPHeaderField: "Authorization")
                }
                if let (data, _) = try? await URLSession.shared.data(for: req),
                   let image = UIImage(data: data) {
                    let artwork = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
                    info[MPMediaItemPropertyArtwork] = artwork
                    MPNowPlayingInfoCenter.default().nowPlayingInfo = info
                }
            }
        }
    }

    private func updateNowPlayingElapsed() {
        guard var info = MPNowPlayingInfoCenter.default().nowPlayingInfo else { return }
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = currentTime
        info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? 1.0 : 0.0
        if duration > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = duration
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
