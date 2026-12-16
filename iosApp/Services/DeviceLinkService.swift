import Foundation
import UIKit

/// Ports Android's DeviceLink.kt: connects to `/api/live` over WebSocket for
/// multi-device playback control, friends' live listening updates, and real-time DM/follow events.
@MainActor
final class DeviceLinkService: ObservableObject {
    static let shared = DeviceLinkService()

    @Published private(set) var devices: [LinkedDevice] = []
    @Published var remoteId: String? = nil
    @Published private(set) var friendsNow: [FriendActivity] = []

    /// Real-time event hooks routed from `/api/live` (dm, dm_read, followed).
    var onDirectMessage: (([String: Any], [String: Any]?) -> Void)?
    var onDirectMessageRead: ((String, Int64) -> Void)?
    var onDirectMessageEdit: ((String, String, Int64) -> Void)?
    var onDirectMessageDelete: ((String) -> Void)?
    var onDirectMessageReact: ((String, [[String: Any]]) -> Void)?
    var onFollowed: ((String, String, String?) -> Void)?

    var remoteDevice: LinkedDevice? {
        devices.first { $0.id == remoteId }
    }

    private var socket: URLSessionWebSocketTask?
    private var receiveTask: Task<Void, Never>?
    private var beatTask: Task<Void, Never>?
    private var reconnectTask: Task<Void, Never>?
    private var publishDebounceTask: Task<Void, Never>?
    private var lastPublishKey: String = ""
    private var wanted = false
    private var attempts = 0
    private let myName: String = String(UIDevice.current.name.prefix(40))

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
        AudioPlayerService.shared.onStateChanged = { [weak self] in
            self?.publishSoon()
        }
    }

    func start() {
        guard APIClient.shared.bearerToken != nil else { return }
        if wanted, let s = socket, s.state == .running { return }
        wanted = true
        openSocket()
    }

    func ensureConnected() {
        guard APIClient.shared.bearerToken != nil else { return }
        if !wanted || socket == nil || socket?.state != .running {
            wanted = true
            attempts = 0
            openSocket()
        } else {
            sendHello()
        }
    }

    func stop() {
        wanted = false
        attempts = 0
        reconnectTask?.cancel()
        beatTask?.cancel()
        receiveTask?.cancel()
        publishDebounceTask?.cancel()
        socket?.cancel(with: .normalClosure, reason: nil)
        socket = nil
        devices = []
        remoteId = nil
        AudioPlayerService.shared.remoteDeviceName = nil
    }

    private func openSocket() {
        guard wanted, let req = APIClient.shared.liveWebSocketRequest() else { return }
        receiveTask?.cancel()
        beatTask?.cancel()
        socket?.cancel(with: .goingAway, reason: nil)

        let task = URLSession.shared.webSocketTask(with: req)
        socket = task
        task.resume()
        PlaybackLogger.shared.log("DeviceLink connecting /api/live as '\(myName)'")
        sendHello()
        startBeat()

        // Re-send hello shortly after handshake in case the initial queued frame was missed
        Task { [weak self] in
            try? await Task.sleep(nanoseconds: 1_500_000_000)
            await MainActor.run {
                guard let self, self.socket === task, task.state == .running else { return }
                self.sendHello()
            }
        }

        receiveTask = Task { [weak self] in
            await self?.receiveLoop(task: task)
        }
    }

    private func scheduleReconnect(for task: URLSessionWebSocketTask) {
        guard socket === task, wanted else { return }
        socket = nil
        beatTask?.cancel()
        attempts += 1
        let delaySec = min(30.0, 2.0 * Double(attempts))
        reconnectTask?.cancel()
        reconnectTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(delaySec * 1_000_000_000))
            guard !Task.isCancelled else { return }
            await MainActor.run {
                self?.openSocket()
            }
        }
    }

    private func startBeat() {
        beatTask?.cancel()
        beatTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 10_000_000_000)
                guard !Task.isCancelled else { return }
                await MainActor.run {
                    guard let self else { return }
                    if AudioPlayerService.shared.isPlaying && self.remoteId == nil {
                        self.publishState()
                    }
                }
            }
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

    private func publishSoon() {
        let player = AudioPlayerService.shared
        let key = "\(player.currentSong?.id ?? "")|\(player.isPlaying)|\(remoteId ?? "")"
        if key == lastPublishKey { return }
        lastPublishKey = key
        publishDebounceTask?.cancel()
        publishDebounceTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 250_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                self?.publishState()
            }
        }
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

    private func wireSong(_ s: Song) -> [String: Any] {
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
        if s.hasThumb, let u = APIClient.shared.thumbURL(for: s) {
            d["thumbUrl"] = u.absoluteString
        }
        return d
    }

    func playOn(deviceId: String) {
        let player = AudioPlayerService.shared
        let nonDemo = player.queue.filter { !$0.demo }
        guard !nonDemo.isEmpty else { return }
        let curId = player.currentSong?.id
        let curIdxInReal = nonDemo.firstIndex(where: { $0.id == curId }) ?? min(player.currentIndex, nonDemo.count - 1)
        let from = max(0, curIdxInReal - 1)
        let slice = Array(nonDemo.dropFirst(from).prefix(40))
        let wired = slice.map(wireSong)
        let targetIdx = min(max(0, curIdxInReal - from), max(0, slice.count - 1))

        control(id: deviceId, cmd: "play", payload: [
            "songs": wired,
            "index": targetIdx,
            "position": player.currentTime,
            "playing": true
        ])
        if player.isPlaying { player.setPlayingLocal(false) }
        remoteId = deviceId
        AudioPlayerService.shared.remoteDeviceName = remoteDevice?.name
        publishState()
    }

    private func playOnRaw(to deviceId: String) {
        let player = AudioPlayerService.shared
        let nonDemo = player.queue.filter { !$0.demo }
        guard !nonDemo.isEmpty else { return }
        let curId = player.currentSong?.id
        let curIdxInReal = nonDemo.firstIndex(where: { $0.id == curId }) ?? min(player.currentIndex, nonDemo.count - 1)
        let from = max(0, curIdxInReal - 1)
        let slice = Array(nonDemo.dropFirst(from).prefix(40))
        let wired = slice.map(wireSong)
        let targetIdx = min(max(0, curIdxInReal - from), max(0, slice.count - 1))

        control(id: deviceId, cmd: "play", payload: [
            "songs": wired,
            "index": targetIdx,
            "position": player.currentTime,
            "playing": true
        ])
        player.setPlayingLocal(false)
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
                guard socket === task else { break }
                attempts = 0
                switch msg {
                case .string(let text):
                    handleMessage(text)
                case .data(let data):
                    if let text = String(data: data, encoding: .utf8) {
                        handleMessage(text)
                    }
                @unknown default:
                    break
                }
            } catch {
                scheduleReconnect(for: task)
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
                        position: (s["position"] as? Double) ?? (s["position"] as? Int).map(Double.init) ?? 0,
                        duration: (s["duration"] as? Double) ?? (s["duration"] as? Int).map(Double.init) ?? 0,
                        at: Int64((s["at"] as? Double) ?? (s["at"] as? Int).map(Double.init) ?? 0),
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
            let from = (o["from"] as? String) ?? ""
            let p = o["payload"] as? [String: Any]
            handleCommand(from: from, cmd: cmd, payload: p)

        case "dm":
            if let msg = o["message"] as? [String: Any] {
                onDirectMessage?(msg, o["from"] as? [String: Any])
            }

        case "dm_read":
            if let by = o["by"] as? String {
                let at = Int64((o["at"] as? Double) ?? (o["at"] as? Int).map(Double.init) ?? (Date().timeIntervalSince1970 * 1000))
                onDirectMessageRead?(by, at)
            }
        case "dm_edit":
            if let id = o["messageId"] as? String, let text = o["text"] as? String {
                let editedAt = Int64((o["editedAt"] as? Double) ?? (o["editedAt"] as? Int).map(Double.init) ?? (Date().timeIntervalSince1970 * 1000))
                onDirectMessageEdit?(id, text, editedAt)
            }
        case "dm_delete":
            if let id = o["messageId"] as? String {
                onDirectMessageDelete?(id)
            }
        case "dm_react":
            if let id = o["messageId"] as? String, let arr = o["reactions"] as? [[String: Any]] {
                onDirectMessageReact?(id, arr)
            }

        case "followed":
            if let by = o["by"] as? [String: Any], let id = by["id"] as? String {
                let name = (by["name"] as? String) ?? "Someone"
                let avatar = by["avatarUrl"] as? String
                onFollowed?(id, name, avatar)
            }

        default:
            break
        }
    }

    private func handleCommand(from: String, cmd: String, payload p: [String: Any]?) {
        let player = AudioPlayerService.shared
        switch cmd {
        case "play":
            let songs = ((p?["songs"] as? [[String: Any]]) ?? []).map { APIClient.shared.parseSong($0) }
            guard !songs.isEmpty else { return }
            remoteId = nil
            AudioPlayerService.shared.remoteDeviceName = nil
            let idx = min(max(0, (p?["index"] as? Int) ?? Int((p?["index"] as? Double) ?? 0)), songs.count - 1)
            let pos = (p?["position"] as? Double) ?? (p?["position"] as? Int).map(Double.init) ?? 0
            let playing = (p?["playing"] as? Bool) ?? true
            if player.currentSong?.id == songs[idx].id {
                player.seekLocal(to: pos)
                player.setPlayingLocal(playing)
            } else {
                player.play(songs: songs, startIndex: idx, source: "Another device")
                if pos > 1 {
                    Task {
                        try? await Task.sleep(nanoseconds: 600_000_000)
                        player.seekLocal(to: pos)
                    }
                }
                if !playing {
                    Task {
                        try? await Task.sleep(nanoseconds: 900_000_000)
                        player.setPlayingLocal(false)
                    }
                }
            }
        case "toggle":
            player.setPlayingLocal(!player.isPlaying)
        case "setPlaying":
            let playing = (p?["playing"] as? Bool) ?? true
            player.setPlayingLocal(playing)
        case "next":
            player.nextLocal()
        case "prev":
            player.previousLocal()
        case "seek":
            if let pos = (p?["position"] as? Double) ?? (p?["position"] as? Int).map(Double.init) {
                player.seekLocal(to: pos)
            }
        case "volume":
            if let vol = (p?["volume"] as? Double) ?? (p?["volume"] as? Int).map(Double.init) {
                player.setVolume(Float(vol))
            }
        case "handoff":
            if !player.queue.isEmpty && !from.isEmpty {
                playOnRaw(to: from)
            }
        default:
            break
        }
        Task { [weak self] in
            try? await Task.sleep(nanoseconds: 400_000_000)
            self?.publishState()
        }
    }
}
