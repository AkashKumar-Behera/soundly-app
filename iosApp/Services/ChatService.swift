import Foundation

/// Real-time direct chat + friend profile service for iOS, wired to DeviceLinkService (`/api/live`).
@MainActor
final class ChatService: ObservableObject {
    static let shared = ChatService()

    @Published private(set) var unreadCount: Int = 0
    @Published private(set) var threads: [ChatThread] = []
    @Published var activePeerId: String? = nil
    @Published var banner: SocialBanner? = nil
    @Published var messagesByPeer: [String: [DirectMessage]] = [:]

    private var bannerDismissTask: Task<Void, Never>?

    private init() {
        DeviceLinkService.shared.onDirectMessage = { [weak self] msgObj, fromObj in
            self?.handleIncomingDm(msgObj: msgObj, fromObj: fromObj)
        }
        DeviceLinkService.shared.onDirectMessageRead = { [weak self] byUserId, atMs in
            self?.handleIncomingRead(byUserId: byUserId, atMs: atMs)
        }
        DeviceLinkService.shared.onFollowed = { [weak self] id, name, avatar in
            self?.showBanner(.followed(userId: id, name: name, avatarUrl: avatar))
        }
    }

    func refreshUnread() async {
        if let count = try? await APIClient.shared.chatsUnread() {
            unreadCount = count
        }
    }

    func refreshThreads() async {
        if let list = try? await APIClient.shared.chatsList() {
            threads = list
            unreadCount = list.reduce(0) { $0 + $1.unread }
        }
    }

    @discardableResult
    func loadMessages(peerId: String, before: Int64? = nil) async -> [DirectMessage] {
        guard let loaded = try? await APIClient.shared.chatMessages(userId: peerId, before: before) else {
            return []
        }
        let existing = messagesByPeer[peerId] ?? []
        if before != nil {
            var seen = Set<String>()
            let merged = (loaded + existing).filter { seen.insert($0.id).inserted }.sorted { $0.at < $1.at }
            messagesByPeer[peerId] = merged
        } else {
            messagesByPeer[peerId] = loaded.sorted { $0.at < $1.at }
            threads = threads.map { t in
                var copy = t
                if copy.userId == peerId { copy.unread = 0 }
                return copy
            }
            unreadCount = threads.reduce(0) { $0 + $1.unread }
        }
        return loaded
    }

    func send(myUserId: String, peerId: String, text: String) async throws -> DirectMessage {
        let tempId = "pending-\(UUID().uuidString)"
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let optimistic = DirectMessage(id: tempId, from: myUserId, to: peerId, text: text, at: nowMs, readAt: nil, pending: true)
        var list = messagesByPeer[peerId] ?? []
        list.append(optimistic)
        messagesByPeer[peerId] = list

        do {
            let confirmed = try await APIClient.shared.sendDirectMessage(userId: peerId, text: text)
            var updated = (messagesByPeer[peerId] ?? []).filter { $0.id != tempId && $0.id != confirmed.id }
            updated.append(confirmed)
            messagesByPeer[peerId] = updated.sorted { $0.at < $1.at }
            return confirmed
        } catch {
            messagesByPeer[peerId] = (messagesByPeer[peerId] ?? []).filter { $0.id != tempId }
            let msg = error.localizedDescription
            if msg.contains("not_allowed") {
                throw APIError(code: 403, message: "Follow them to chat")
            } else if msg.contains("slow_down") {
                throw APIError(code: 429, message: "Too fast, wait a moment")
            }
            throw error
        }
    }

    func markRead(peerId: String) async {
        try? await APIClient.shared.markChatRead(userId: peerId)
        threads = threads.map { t in
            var copy = t
            if copy.userId == peerId { copy.unread = 0 }
            return copy
        }
        unreadCount = threads.reduce(0) { $0 + $1.unread }
    }

    private func handleIncomingDm(msgObj: [String: Any], fromObj: [String: Any]?) {
        guard let msg = APIClient.shared.parseDirectMessage(msgObj) else { return }
        let myId = AppViewModel.shared.user.id
        let peerId = (msg.from == myId) ? msg.to : msg.from
        var list = messagesByPeer[peerId] ?? []
        if !list.contains(where: { $0.id == msg.id }) {
            list.append(msg)
            messagesByPeer[peerId] = list.sorted { $0.at < $1.at }
        }
        if msg.from != myId && activePeerId != peerId {
            unreadCount += 1
            let name = (fromObj?["name"] as? String) ?? "Friend"
            let avatar = fromObj?["avatarUrl"] as? String
            showBanner(.dm(userId: peerId, name: name, avatarUrl: avatar, text: msg.text))
        }
    }

    private func handleIncomingRead(byUserId: String, atMs: Int64) {
        guard var list = messagesByPeer[byUserId] else { return }
        for idx in list.indices {
            if list[idx].to == byUserId && list[idx].readAt == nil {
                list[idx].readAt = atMs
            }
        }
        messagesByPeer[byUserId] = list
    }

    private func showBanner(_ newBanner: SocialBanner) {
        banner = newBanner
        bannerDismissTask?.cancel()
        bannerDismissTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 4_500_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                if self?.banner == newBanner {
                    self?.banner = nil
                }
            }
        }
    }
}
