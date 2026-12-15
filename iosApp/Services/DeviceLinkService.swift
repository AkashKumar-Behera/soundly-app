import Foundation
import UIKit

/// Ports Android's DeviceLink.kt: connects to `/api/live` over WebSocket for
/// multi-device playback control and friends' live listening updates.
@MainActor
final class DeviceLinkService: ObservableObject {
    static let shared = DeviceLinkService()

    @Published private(set) var devices: [LinkedDevice] = []
    @Published var remoteId: String? = nil
    @Published private(set) var friendsNow: [FriendActivity] = []

    var remoteDevice: LinkedDevice? {
        devices.first { $0.id == remoteId }
    }

    private var socket: URLSessionWebSocketTask?
    private var receiveTask: Task<Void, Never>?
    private var wanted = false
    private let myName: String = UIDevice.current.name

    private init() {
        AudioPlayerService.shared.remoteIntercept = { [weak self] cmd, arg in
            guard let self, let id = self.remoteId else { return false }
            if cmd == "seek" {
                self.control(id: id, cmd: "seek", payload: ["position": arg])
            } else {
                self.control(id: id, cmd: cmd, payload: nil)
            }
            return true
        }
    }

    func start() {
        guard !wanted, APIClient.shared.bearerToken != nil else { return }
        wanted = true
        openSocket()
    }

    func stop() {
        wanted = false
        receiveTask?.cancel()
        socket?.cancel(with: .normalClosure, reason: nil)
        socket = nil
        devices = []
        remoteId = nil
        AudioPlayerService.shared.remoteDeviceName = nil
    }

    private func openSocket() {
        guard wanted, let req = APIClient.shared.liveWebSocketRequest() else { return }
        let task = URLSession.shared.webSocketTask(with: req)
        socket = task
        task.resume()
        sendHello()
        receiveTask = Task { [weak self] in
            await self?.receiveLoop(task: task)
        }
    }

    private func sendHello() {
        sendJSON([
            "type": "hello",
            "id": SessionStore.shared.deviceId,
            "name": myName,
            "kind": "phone"
        ])
        publishState()
    }

    func publishState() {
        let player = AudioPlayerService.shared
        guard let song = player.currentSong, remoteId == nil, !song.demo else {
            sendJSON(["type": "state", "state": NSNull()])
            return
        }
        var st: [String: Any] = [
            "playing": player.isPlaying,
            "title": song.title,
            "artist": song.artist,
            "songId": song.id,
            "position": Int(player.currentTime),
            "duration": Int(player.duration),
            "at": Int64(Date().timeIntervalSince1970 * 1000)
        ]
        if song.hasThumb, let u = APIClient.shared.thumbURL(for: song) {
            st["thumbUrl"] = u.absoluteString
        }
        sendJSON(["type": "state", "state": st])
    }

    func playOn(deviceId: String) {
        let player = AudioPlayerService.shared
        guard !player.queue.isEmpty else { return }
        let from = max(0, player.currentIndex - 1)
        let slice = Array(player.queue.filter { !$0.demo }.dropFirst(from).prefix(40))
        let wired: [[String: Any]] = slice.map { s in
            var d: [String: Any] = [
                "id": s.id,
                "title": s.title,
                "artist": s.artist,
                "album": s.album.isEmpty ? "Single" : s.album,
                "hue": s.hue,
                "hue2": (s.hue + 55) % 360,
                "src": APIClient.shared.streamURL(songId: s.id)?.absoluteString ?? "",
                "duration": s.durationSec
            ]
            if s.hasThumb, let u = APIClient.shared.thumbURL(for: s) { d["thumbUrl"] = u.absoluteString }
            return d
        }
        control(id: deviceId, cmd: "play", payload: [
            "songs": wired,
            "index": player.currentIndex - from,
            "position": player.currentTime,
            "playing": true
        ])
        if player.isPlaying { player.setPlayingLocal(false) }
        remoteId = deviceId
        AudioPlayerService.shared.remoteDeviceName = remoteDevice?.name
        publishState()
    }

    func playHere(from deviceId: String) {
        control(id: deviceId, cmd: "handoff", payload: nil)
        remoteId = nil
        AudioPlayerService.shared.remoteDeviceName = nil
    }

    func control(id: String, cmd: String, payload: [String: Any]?) {
        let body: [String: Any] = [
            "type": "cmd",
            "to": id,
            "cmd": cmd,
            "payload": payload ?? NSNull()
        ]
        sendJSON(body)
    }

    private func sendJSON(_ dict: [String: Any]) {
        guard let data = try? JSONSerialization.data(withJSONObject: dict),
              let text = String(data: data, encoding: .utf8) else { return }
        socket?.send(.string(text)) { _ in }
    }

    private func receiveLoop(task: URLSessionWebSocketTask) async {
        while !Task.isCancelled {
            do {
                let msg = try await task.receive()
                if case .string(let text) = msg {
                    handleMessage(text)
                }
            } catch {
                break
            }
        }
    }

    private func handleMessage(_ text: String) {
        guard let data = text.data(using: .utf8),
              let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return }
        let type = (o["type"] as? String) ?? ""
        let myId = SessionStore.shared.deviceId

        switch type {
        case "devices":
            let arr = (o["devices"] as? [[String: Any]]) ?? []
            devices = arr.compactMap { x in
                guard let id = x["id"] as? String, id != myId else { return nil }
                var st: RemotePlaybackState? = nil
                if let s = x["state"] as? [String: Any] {
                    st = RemotePlaybackState(
                        playing: (s["playing"] as? Bool) ?? false,
                        title: (s["title"] as? String) ?? "",
                        artist: (s["artist"] as? String) ?? "",
                        songId: (s["songId"] as? String) ?? "",
                        position: (s["position"] as? Double) ?? 0,
                        duration: (s["duration"] as? Double) ?? 0,
                        at: Int64((s["at"] as? Double) ?? 0),
                        thumbUrl: s["thumbUrl"] as? String
                    )
                }
                return LinkedDevice(
                    id: id,
                    name: (x["name"] as? String) ?? "Device",
                    kind: (x["kind"] as? String) ?? "web",
                    state: st,
                    away: (x["away"] as? Bool) ?? false
                )
            }

        case "friend":
            guard let uid = o["userId"] as? String else { return }
            let name = (o["name"] as? String) ?? "Friend"
            let avatar = o["avatarUrl"] as? String
            let st = o["state"] as? [String: Any]
            let activity = FriendActivity(
                userId: uid,
                name: name,
                avatarUrl: avatar,
                playing: (st?["playing"] as? Bool) ?? false,
                songTitle: st?["title"] as? String,
                songArtist: st?["artist"] as? String,
                songId: st?["songId"] as? String,
                updatedAt: Date()
            )
            friendsNow.removeAll { $0.userId == uid }
            friendsNow.insert(activity, at: 0)

        case "cmd":
            guard let cmd = o["cmd"] as? String else { return }
            let p = o["payload"] as? [String: Any]
            handleCommand(cmd, payload: p)

        default:
            break
        }
    }

    private func handleCommand(_ cmd: String, payload p: [String: Any]?) {
        let player = AudioPlayerService.shared
        switch cmd {
        case "play":
            let songs = ((p?["songs"] as? [[String: Any]]) ?? []).map { APIClient.shared.parseSong($0) }
            guard !songs.isEmpty else { return }
            remoteId = nil
            AudioPlayerService.shared.remoteDeviceName = nil
            let idx = min(max(0, (p?["index"] as? Int) ?? 0), songs.count - 1)
            let pos = (p?["position"] as? Double) ?? 0
            let playing = (p?["playing"] as? Bool) ?? true
            player.play(songs: songs, startIndex: idx, source: "Another device")
            if pos > 1 { player.seekLocal(to: pos) }
            if !playing { player.setPlayingLocal(false) }
        case "toggle":
            player.setPlayingLocal(!player.isPlaying)
        case "next":
            player.nextLocal()
        case "prev":
            player.previousLocal()
        case "seek":
            if let pos = p?["position"] as? Double { player.seekLocal(to: pos) }
        case "volume":
            if let vol = p?["volume"] as? Double { player.setVolume(Float(vol)) }
        default:
            break
        }
    }
}
