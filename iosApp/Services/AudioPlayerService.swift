import Foundation
import AVFoundation
import MediaPlayer

@MainActor
final class AudioPlayerService: ObservableObject {
    private let player = AVPlayer()
    private let resolver = YouTubeResolver()
    private var timeObserver: Any?

    @Published var queue: [Song] = []
    @Published var currentIndex: Int = 0
    @Published var isPlaying: Bool = false
    @Published var isLoading: Bool = false
    @Published var positionSec: Double = 0
    @Published var durationSec: Double = 0

    var currentSong: Song? {
        queue.indices.contains(currentIndex) ? queue[currentIndex] : nil
    }

    init() {
        configureSession()
        configureRemoteCommands()
        observeTime()
    }

    private func configureSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .default)
        try? session.setActive(true)
    }

    private func configureRemoteCommands() {
        let cc = MPRemoteCommandCenter.shared()
        cc.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.resume() }
            return .success
        }
        cc.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }
        cc.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.togglePlayPause() }
            return .success
        }
        cc.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.next() }
            return .success
        }
        cc.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.previous() }
            return .success
        }
    }

    private func observeTime() {
        timeObserver = player.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { [weak self] time in
            guard let self else { return }
            let sec = time.seconds
            if sec.isFinite && sec >= 0 { self.positionSec = sec }
            if let d = self.player.currentItem?.duration.seconds, d.isFinite && d > 0 {
                self.durationSec = d
            }
        }
    }

    func play(songs: [Song], startIndex: Int) {
        guard !songs.isEmpty else { return }
        queue = songs
        currentIndex = max(0, min(startIndex, songs.count - 1))
        startCurrent()
    }

    func next() {
        guard currentIndex + 1 < queue.count else { return }
        currentIndex += 1
        startCurrent()
    }

    func previous() {
        guard currentIndex > 0 else { return }
        currentIndex -= 1
        startCurrent()
    }

    func togglePlayPause() {
        if isPlaying { pause() } else { resume() }
    }

    func pause() {
        player.pause()
        isPlaying = false
        updateNowPlaying()
    }

    func resume() {
        player.play()
        isPlaying = true
        updateNowPlaying()
    }

    func seek(to seconds: Double) {
        player.seek(to: CMTime(seconds: seconds, preferredTimescale: 600))
        positionSec = seconds
        updateNowPlaying()
    }

    private func startCurrent() {
        guard let song = currentSong else { return }
        isLoading = true
        positionSec = 0
        durationSec = Double(song.duration)
        Task {
            guard let url = await resolver.resolveStreamURL(for: song) else {
                isLoading = false
                return
            }
            let item = AVPlayerItem(url: url)
            player.replaceCurrentItem(with: item)
            player.play()
            isPlaying = true
            isLoading = false
            updateNowPlaying()
        }
    }

    private func updateNowPlaying() {
        guard let song = currentSong else { return }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: song.title,
            MPMediaItemPropertyArtist: song.artist,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: positionSec,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        if durationSec > 0 { info[MPMediaItemPropertyPlaybackDuration] = durationSec }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
