import Foundation

/// Ports Android's Jam room WebSocket protocol using URLSessionWebSocketTask
/// with keepalive pings, automatic reconnect with backoff, and clean error reporting.
@MainActor
final class JamService: ObservableObject {
    static let shared = JamService()

    @Published var state: JamState? = nil
    @Published var error: String? = nil
    @Published var chatMessages: [JamChatMessage] = []
    @Published var chatUnread: Int = 0

    private var socket: URLSessionWebSocketTask?
    private var receiveTask: Task<Void, Never>?
    private var pingTask: Task<Void, Never>?
    private var reconnectTask: Task<Void, Never>?
    private var activeCode: String?
    private var reconnectAttempt = 0
    private let maxReconnectAttempts = 4

    private init() {}

    func createAndJoin() async {
        error = nil
        do {
            let code = try await APIClient.shared.newRoomCode()
            guard !code.isEmpty else {
                error = "Could not create Jam room"
                return
            }
            join(code: code)
        } catch {
            self.error = error.localizedDescription
        }
    }

    func join(code: String) {
        let cleaned = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !cleaned.isEmpty else { return }
        leave()
        error = nil
        reconnectAttempt = 0
        activeCode = cleaned
        state = JamState(code: cleaned, members: [], queue: [], index: 0, playing: false, connected: false)
        openSocket(for: cleaned)
    }

    func leave() {
        reconnectTask?.cancel()
        receiveTask?.cancel()
        pingTask?.cancel()
        socket?.cancel(with: .normalClosure, reason: nil)
        socket = nil
        activeCode = nil
        reconnectAttempt = 0
        state = nil
        error = nil
        chatMessages = []
        chatUnread = 0
    }

    private func openSocket(for code: String) {
        receiveTask?.cancel()
        pingTask?.cancel()
        socket?.cancel(with: .goingAway, reason: nil)

        guard let req = APIClient.shared.roomWebSocketRequest(code: code) else {
            error = "Invalid room URL"
            return
        }
        let task = URLSession.shared.webSocketTask(with: req)
        socket = task
        task.resume()

        receiveTask = Task { [weak self] in
            await self?.receiveLoop(task: task, code: code)
        }
        pingTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 20_000_000_000)
                guard !Task.isCancelled else { return }
                self?.socket?.sendPing { err in
                    if let err {
                        PlaybackLogger.shared.log("Jam ping failed: \(err.localizedDescription)")
                    }
                }
            }
        }
    }

    private func scheduleReconnect(for code: String) {
        guard activeCode == code else { return }
        reconnectAttempt += 1
        if reconnectAttempt > maxReconnectAttempts {
            state?.connected = false
            error = "Disconnected from Jam"
            PlaybackLogger.shared.log("Jam \(code) reconnect exhausted after \(maxReconnectAttempts) attempts")
            return
        }
        let delaySec = min(10.0, 1.5 * pow(2.0, Double(reconnectAttempt - 1)))
        PlaybackLogger.shared.log("Jam \(code) reconnecting in \(delaySec)s (attempt \(reconnectAttempt)/\(maxReconnectAttempts))")
        reconnectTask?.cancel()
        reconnectTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(delaySec * 1_000_000_000))
            guard !Task.isCancelled else { return }
            await MainActor.run {
                guard let self, self.activeCode == code else { return }
                self.openSocket(for: code)
            }
        }
    }

    func addTrack(_ song: Song) {
        sendJSON([
            "type": "add",
            "track": [
                "id": song.id,
                "title": song.title,
                "artist": song.artist,
                "album": song.album,
                "duration": song.durationSec,
                "hasThumb": song.hasThumb,
                "hue": song.hue
            ]
        ])
    }

    func jump(to index: Int) {
        sendJSON(["type": "jump", "index": index])
    }

    func sendChat(text: String, song: Song? = nil) {
        var payload: [String: Any] = ["type": "chat", "text": text]
        if let s = song {
            payload["song"] = [
                "id": s.id,
                "title": s.title,
                "artist": s.artist,
                "duration": s.durationSec,
                "hasThumb": s.hasThumb,
                "hue": s.hue
            ]
        }
        sendJSON(payload)
    }

    func markChatRead() {
        chatUnread = 0
    }

    private func sendJSON(_ dict: [String: Any]) {
        guard let data = try? JSONSerialization.data(withJSONObject: dict),
              let text = String(data: data, encoding: .utf8) else { return }
        socket?.send(.string(text)) { _ in }
    }

    private func receiveLoop(task: URLSessionWebSocketTask, code: String) async {
        while !Task.isCancelled {
            do {
                let message = try await task.receive()
                reconnectAttempt = 0
                error = nil
                switch message {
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
                if activeCode == code && !Task.isCancelled {
                    state?.connected = false
                    scheduleReconnect(for: code)
                }
                break
            }
        }
    }

    private func handleMessage(_ text: String) {
        guard let data = text.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return }
        let type = (obj["type"] as? String) ?? ""

        switch type {
        case "state", "sync", "room":
            let membersArr = (obj["members"] as? [[String: Any]]) ?? []
            let members = membersArr.compactMap { m -> JamMember? in
                guard let id = m["id"] as? String else { return nil }
                return JamMember(id: id, name: (m["name"] as? String) ?? "Listener", avatarUrl: m["avatarUrl"] as? String)
            }
            let queueArr = (obj["queue"] as? [[String: Any]]) ?? []
            let queue = queueArr.map { APIClient.shared.parseSong($0) }
            let idx = (obj["index"] as? Int) ?? 0
            let playing = (obj["playing"] as? Bool) ?? false
            if let code = activeCode {
                state = JamState(code: code, members: members, queue: queue, index: idx, playing: playing, connected: true)
            }
            if !queue.isEmpty, queue.indices.contains(idx) {
                if AudioPlayerService.shared.currentSong?.id != queue[idx].id {
                    AudioPlayerService.shared.play(songs: queue, startIndex: idx, source: "Jam")
                }
                AudioPlayerService.shared.setPlayingLocal(playing)
            }

        case "chat":
            let id = (obj["id"] as? String) ?? UUID().uuidString
            let userId = (obj["userId"] as? String) ?? ""
            let userName = (obj["userName"] as? String) ?? (obj["name"] as? String) ?? "Listener"
            let avatar = obj["avatarUrl"] as? String
            let msgText = (obj["text"] as? String) ?? ""
            var taggedSong: Song? = nil
            if let sObj = obj["song"] as? [String: Any] {
                taggedSong = APIClient.shared.parseSong(sObj)
            }
            let msg = JamChatMessage(id: id, userId: userId, userName: userName, avatarUrl: avatar, text: msgText, song: taggedSong, at: Date())
            chatMessages.append(msg)
            chatUnread += 1

        case "error":
            error = (obj["message"] as? String) ?? (obj["error"] as? String) ?? "Jam error"

        default:
            state?.connected = true
        }
    }
}
