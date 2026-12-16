import Foundation

/// Ports Android's Jam room WebSocket protocol (AppVm.kt + server src/do/room.ts)
/// with exact JSON message parity, clock sync via ping/pong, drift correction,
/// host controls, chat history, and automatic reconnect with backoff.
@MainActor
final class JamService: ObservableObject {
    static let shared = JamService()

    @Published var state: JamState? = nil
    @Published var error: String? = nil
    @Published var chatMessages: [JamChatMessage] = []
    @Published var chatUnread: Int = 0
    @Published var chatOpen: Bool = false

    private var socket: URLSessionWebSocketTask?
    private var receiveTask: Task<Void, Never>?
    private var pingTask: Task<Void, Never>?
    private var reconnectTask: Task<Void, Never>?
    private var activeCode: String?
    private var reconnectAttempt = 0
    private let maxReconnectAttempts = 6
    private var intentionalLeave = false
    private var shouldSeed = false
    private var applyingJam = false
    private var clockOffsetMs: Double = 0

    private init() {}

    func createAndJoin() async {
        error = nil
        do {
            let code = try await APIClient.shared.newRoomCode()
            guard !code.isEmpty else {
                error = "Could not create Jam room"
                return
            }
            join(code: code, seedLocalQueue: true)
        } catch {
            self.error = error.localizedDescription
        }
    }

    func join(code: String, seedLocalQueue: Bool = false) {
        let cleaned = code
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .uppercased()
            .replacingOccurrences(of: "SND-", with: "")
            .replacingOccurrences(of: "-", with: "")
        guard !cleaned.isEmpty else { return }
        if state?.code == cleaned && socket != nil { return }
        leave()
        error = nil
        intentionalLeave = false
        shouldSeed = seedLocalQueue
        reconnectAttempt = 0
        clockOffsetMs = 0
        activeCode = cleaned
        state = JamState(code: cleaned, members: [], queue: [], index: -1, playing: false, connected: false)
        AudioPlayerService.shared.onUserAction = { [weak self] action, posSec in
            self?.handleLocalUserAction(action: action, posSec: posSec)
        }
        openSocket(for: cleaned)
    }

    func leave() {
        intentionalLeave = true
        shouldSeed = false
        reconnectTask?.cancel()
        receiveTask?.cancel()
        pingTask?.cancel()
        socket?.cancel(with: .normalClosure, reason: "bye".data(using: .utf8))
        socket = nil
        activeCode = nil
        reconnectAttempt = 0
        AudioPlayerService.shared.onUserAction = nil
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

        // Send 4 initial JSON clock-sync pings (matches Android AppVm.kt)
        pingTask = Task { [weak self] in
            for _ in 0..<4 {
                guard !Task.isCancelled else { return }
                let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
                self?.sendJSON(["type": "ping", "t": nowMs])
                try? await Task.sleep(nanoseconds: 400_000_000)
            }
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 25_000_000_000)
                guard !Task.isCancelled else { return }
                let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
                self?.sendJSON(["type": "ping", "t": nowMs])
            }
        }

        receiveTask = Task { [weak self] in
            await self?.receiveLoop(task: task, code: code)
        }
    }

    private func scheduleReconnect(for code: String) {
        guard !intentionalLeave, activeCode == code else { return }
        state?.connected = false
        reconnectAttempt += 1
        if reconnectAttempt > maxReconnectAttempts {
            error = "Lost connection to the Jam"
            PlaybackLogger.shared.log("Jam \(code) reconnect exhausted after \(maxReconnectAttempts) attempts")
            leave()
            return
        }
        let delaySec = min(5.0, Double(reconnectAttempt))
        PlaybackLogger.shared.log("Jam \(code) reconnecting in \(delaySec)s (attempt \(reconnectAttempt)/\(maxReconnectAttempts))")
        reconnectTask?.cancel()
        reconnectTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(delaySec * 1_000_000_000))
            guard !Task.isCancelled else { return }
            await MainActor.run {
                guard let self, !self.intentionalLeave, self.activeCode == code else { return }
                self.openSocket(for: code)
            }
        }
    }

    // MARK: - Outbound Protocol (matches server src/do/room.ts & Android AppVm.kt)

    private func trackJSON(_ s: Song) -> [String: Any] {
        [
            "id": s.id,
            "title": s.title,
            "artist": s.artist,
            "album": s.album,
            "duration": s.durationSec,
            "hue": s.hue,
            "hue2": (s.hue + 40) % 360,
            "thumb": s.hasThumb
        ]
    }

    func addTrack(_ song: Song) {
        if song.isYouTube {
            AppViewModel.shared.say("YouTube songs can't be added to Jam yet — request it to add to the library")
            return
        }
        guard !song.demo else { return }
        sendJSON([
            "type": "enqueue",
            "track": trackJSON(song)
        ])
    }

    func sendPlay(queue: [Song], index: Int, position: Double = 0) {
        let real = queue.filter { !$0.demo }
        guard !real.isEmpty, queue.indices.contains(index) else { return }
        let targetId = queue[index].id
        let realIdx = real.firstIndex(where: { $0.id == targetId }) ?? 0
        var payload: [String: Any] = [
            "type": "play",
            "index": realIdx,
            "queue": Array(real.prefix(300)).map(trackJSON)
        ]
        if position > 0 {
            payload["position"] = position
        }
        sendJSON(payload)
    }

    func jump(to index: Int) {
        sendJSON(["type": "jump", "index": index])
    }

    func sendChat(text: String, song: Song? = nil) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        var payload: [String: Any] = ["type": "chat", "text": trimmed]
        if let s = song {
            payload["track"] = trackJSON(s)
        }
        sendJSON(payload)
    }

    func setHostLock(_ locked: Bool) {
        sendJSON(["type": "host_lock", "locked": locked])
    }

    func setHostOnlySkip(_ enabled: Bool) {
        sendJSON(["type": "host_only_skip", "enabled": enabled])
    }

    func kickMember(userId: String) {
        sendJSON(["type": "host_kick", "userId": userId])
    }

    func markChatRead() {
        chatUnread = 0
    }

    private func handleLocalUserAction(action: String, posSec: Double) {
        guard !applyingJam, let j = state else { return }
        switch action {
        case "pause":
            sendJSON(["type": "toggle", "playing": false, "position": posSec])
        case "resume":
            sendJSON(["type": "toggle", "playing": true, "position": posSec])
        case "seek":
            sendJSON(["type": "seek", "position": posSec])
        case "play":
            let player = AudioPlayerService.shared
            sendPlay(queue: player.queue, index: player.currentIndex)
        case "next", "ended":
            sendJSON(["type": "next", "from": j.index])
        default:
            if action.hasPrefix("jump:"), let idx = Int(action.dropFirst(5)) {
                sendJSON(["type": "jump", "index": idx])
            }
        }
    }

    private func sendJSON(_ dict: [String: Any]) {
        guard let data = try? JSONSerialization.data(withJSONObject: dict),
              let text = String(data: data, encoding: .utf8) else { return }
        socket?.send(.string(text)) { _ in }
    }

    // MARK: - Inbound Protocol

    private func receiveLoop(task: URLSessionWebSocketTask, code: String) async {
        while !Task.isCancelled {
            do {
                let message = try await task.receive()
                guard socket === task else { break }
                reconnectAttempt = 0
                error = nil
                state?.connected = true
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
                if socket === task && activeCode == code && !Task.isCancelled && !intentionalLeave {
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
        case "pong":
            if let serverNow = (obj["serverNow"] as? Double) ?? (obj["serverNow"] as? Int).map(Double.init) {
                let nowMs = Date().timeIntervalSince1970 * 1000.0
                clockOffsetMs = serverNow - nowMs
            }

        case "room_meta":
            state?.hostId = obj["hostId"] as? String
            state?.locked = (obj["locked"] as? Bool) ?? false
            state?.hostOnlySkip = (obj["hostOnlySkip"] as? Bool) ?? false
            state?.maxMembers = (obj["maxMembers"] as? Int) ?? 5
            state?.connected = true

        case "members":
            let membersArr = (obj["members"] as? [[String: Any]]) ?? []
            let nextMembers = membersArr.compactMap { m -> JamMember? in
                guard let id = m["id"] as? String else { return nil }
                return JamMember(
                    id: id,
                    name: (m["name"] as? String) ?? "Listener",
                    avatarUrl: m["avatarUrl"] as? String,
                    isPro: (m["isPro"] as? Bool) ?? false
                )
            }
            let prevMembers = state?.members ?? []
            state?.members = nextMembers
            state?.connected = true

            if !prevMembers.isEmpty {
                let joined = nextMembers.filter { n in !prevMembers.contains(where: { $0.id == n.id }) }
                let left = prevMembers.filter { p in !nextMembers.contains(where: { $0.id == p.id }) }
                for m in joined {
                    chatMessages.append(JamChatMessage(
                        id: "sys-join-\(m.id)-\(Date().timeIntervalSince1970)",
                        userId: "system",
                        userName: "System",
                        avatarUrl: nil,
                        text: "\(m.name) joined the Jam",
                        song: nil,
                        at: Date(),
                        isSystem: true
                    ))
                }
                for m in left {
                    chatMessages.append(JamChatMessage(
                        id: "sys-leave-\(m.id)-\(Date().timeIntervalSince1970)",
                        userId: "system",
                        userName: "System",
                        avatarUrl: nil,
                        text: "\(m.name) left the Jam",
                        song: nil,
                        at: Date(),
                        isSystem: true
                    ))
                }
            }

        case "state":
            guard let st = obj["state"] as? [String: Any] else { return }
            if let serverNow = (obj["serverNow"] as? Double) ?? (obj["serverNow"] as? Int).map(Double.init) {
                let nowMs = Date().timeIntervalSince1970 * 1000.0
                clockOffsetMs = serverNow - nowMs
            }
            let queueArr = (st["queue"] as? [[String: Any]]) ?? []
            let queue = queueArr.map { APIClient.shared.parseSong($0) }
            let idx = (st["index"] as? Int) ?? -1
            let playing = (st["playing"] as? Bool) ?? false
            let pos = (st["pos"] as? Double) ?? (st["pos"] as? Int).map(Double.init) ?? 0
            let at = (st["at"] as? Double) ?? (st["at"] as? Int).map(Double.init) ?? 0

            // If we just created this room and it's empty, seed it with our local queue
            if shouldSeed && queue.isEmpty {
                shouldSeed = false
                let player = AudioPlayerService.shared
                if !player.queue.isEmpty, player.currentSong?.demo != true {
                    sendPlay(queue: player.queue, index: player.currentIndex, position: player.currentTime)
                    return
                }
            }
            shouldSeed = false

            state?.queue = queue
            state?.index = idx
            state?.playing = playing
            state?.connected = true

            applyJamToPlayer(queue: queue, index: idx, playing: playing, pos: pos, at: at)

        case "chat_history":
            let arr = (obj["messages"] as? [[String: Any]]) ?? []
            chatMessages = arr.map { parseChatEntry($0) }

        case "chat":
            let entry = (obj["message"] as? [String: Any]) ?? obj
            let msg = parseChatEntry(entry)
            chatMessages.append(msg)
            if chatMessages.count > 200 {
                chatMessages.removeFirst(chatMessages.count - 200)
            }
            if !chatOpen {
                chatUnread += 1
            }

        case "error":
            let errCode = (obj["error"] as? String) ?? (obj["message"] as? String) ?? "Jam error"
            switch errCode {
            case "pro_required":
                error = "Pro membership required for this action"
            case "host_only_skip":
                error = "Only the host can skip tracks"
            case "kicked":
                error = "You were removed from the Jam by the host"
                leave()
            default:
                error = errCode
            }

        default:
            state?.connected = true
        }
    }

    private func parseChatEntry(_ m: [String: Any]) -> JamChatMessage {
        let id = (m["id"] as? String) ?? UUID().uuidString
        let fromObj = m["from"] as? [String: Any]
        let userId = (m["userId"] as? String) ?? (fromObj?["id"] as? String) ?? ""
        let userName = (m["name"] as? String) ?? (fromObj?["name"] as? String) ?? (m["userName"] as? String) ?? "Listener"
        let avatar = (m["avatarUrl"] as? String) ?? (fromObj?["avatarUrl"] as? String)
        let msgText = (m["text"] as? String) ?? ""
        var taggedSong: Song? = nil
        if let sObj = (m["track"] as? [String: Any]) ?? (m["song"] as? [String: Any]) {
            taggedSong = APIClient.shared.parseSong(sObj)
        }
        let atMs = (m["at"] as? Double) ?? (m["at"] as? Int).map(Double.init)
        let date = atMs != nil ? Date(timeIntervalSince1970: atMs! / 1000.0) : Date()
        return JamChatMessage(id: id, userId: userId, userName: userName, avatarUrl: avatar, text: msgText, song: taggedSong, at: date)
    }

    private func applyJamToPlayer(queue: [Song], index: Int, playing: Bool, pos: Double, at: Double) {
        guard !queue.isEmpty, queue.indices.contains(index) else { return }
        applyingJam = true
        defer { applyingJam = false }

        let player = AudioPlayerService.shared
        let serverNowMs = Date().timeIntervalSince1970 * 1000.0 + clockOffsetMs
        let targetSec = max(0, pos + (playing ? (serverNowMs - at) / 1000.0 : 0))

        if player.currentSong?.id != queue[index].id || player.queue.count != queue.count {
            player.play(songs: queue, startIndex: index, source: "Jam")
            if targetSec > 1.5 {
                player.seekLocal(to: targetSec)
            }
            if !playing {
                player.setPlayingLocal(false)
            }
        } else {
            if player.isPlaying != playing {
                player.setPlayingLocal(playing)
            }
            if abs(player.currentTime - targetSec) > 2.5 {
                player.seekLocal(to: targetSec)
            }
        }
    }
}
