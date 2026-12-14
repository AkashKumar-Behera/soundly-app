import Foundation
import AVFoundation
import MediaPlayer

/// Native iOS playback engine using AVPlayer + MPNowPlayingInfoCenter + MPRemoteCommandCenter.
final class SoundlyAudioPlayer: ObservableObject {
    private let player = AVPlayer()
    @Published var isPlaying: Bool = false
    @Published var currentTitle: String?
    @Published var currentArtist: String?

    init() {
        configureAudioSession()
        configureRemoteCommands()
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .default)
        try? session.setActive(true)
    }

    private func configureRemoteCommands() {
        let cc = MPRemoteCommandCenter.shared()
        cc.playCommand.addTarget { [weak self] _ in
            self?.player.play()
            self?.isPlaying = true
            self?.updateNowPlaying()
            return .success
        }
        cc.pauseCommand.addTarget { [weak self] _ in
            self?.player.pause()
            self?.isPlaying = false
            self?.updateNowPlaying()
            return .success
        }
        cc.togglePlayPauseCommand.addTarget { [weak self] _ in
            self?.togglePlayPause()
            return .success
        }
    }

    func play(url: URL, title: String, artist: String, durationSec: Double) {
        currentTitle = title
        currentArtist = artist
        let item = AVPlayerItem(url: url)
        player.replaceCurrentItem(with: item)
        player.play()
        isPlaying = true
        updateNowPlaying(durationSec: durationSec)
    }

    func togglePlayPause() {
        if isPlaying {
            player.pause()
            isPlaying = false
        } else {
            player.play()
            isPlaying = true
        }
        updateNowPlaying()
    }

    private func updateNowPlaying(durationSec: Double? = nil) {
        var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
        if let title = currentTitle { info[MPMediaItemPropertyTitle] = title }
        if let artist = currentArtist { info[MPMediaItemPropertyArtist] = artist }
        if let d = durationSec { info[MPMediaItemPropertyPlaybackDuration] = d }
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = player.currentTime().seconds
        info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? 1.0 : 0.0
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
