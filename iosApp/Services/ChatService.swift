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
    @Published var linkPreviews: [String: LinkPreviewData] = [:]
    private var linkPreviewTried = Set<String>()

    private var bannerDismissTask: Task<Void, Never>?

    private init() {
        DeviceLinkService.shared.onDirectMessage = { [weak self] msgObj, fromObj in
            self?.handleIncomingDm(msgObj: msgObj, fromObj: fromObj)
        }
        DeviceLinkService.shared.onDirectMessageRead = { [weak self] byUserId, atMs in
            self?.handleIncomingRead(byUserId: byUserId, atMs: atMs)
        }
        DeviceLinkService.shared.onDirectMessageEdit = { [weak self] msgId, text, editedAt in
            self?.handleIncomingEdit(messageId: msgId, text: text, editedAt: editedAt)
        }
        DeviceLinkService.shared.onDirectMessageDelete = { [weak self] msgId in
            self?.handleIncomingDelete(messageId: msgId)
        }
        DeviceLinkService.shared.onDirectMessageReact = { [weak self] msgId, arr in
            let list: [MessageReaction] = arr.compactMap { r in
                guard let uid = r["userId"] as? String, let em = r["emoji"] as? String else { return nil }
                return MessageReaction(userId: uid, emoji: em)
            }
            self?.handleIncomingReact(messageId: msgId, reactions: list)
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

    func send(myUserId: String, peerId: String, text: String, replyTo: String? = nil, replyPreview: ReplyPreview? = nil) async throws -> DirectMessage {
        let tempId = "pending-\(UUID().uuidString)"
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let optimistic = DirectMessage(id: tempId, from: myUserId, to: peerId, text: text, at: nowMs, readAt: nil, pending: true, replyTo: replyTo, replyPreview: replyPreview)
        var list = messagesByPeer[peerId] ?? []
        list.append(optimistic)
        messagesByPeer[peerId] = list

        do {
            let confirmed = try await APIClient.shared.sendDirectMessage(userId: peerId, text: text, replyTo: replyTo)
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

    @discardableResult
    func sendRich(myUserId: String, peerId: String, kind: String, text: String, payload: [String: String]? = nil, replyTo: String? = nil, replyPreview: ReplyPreview? = nil) async throws -> DirectMessage {
        let tempId = "pending-\(UUID().uuidString)"
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let optimistic = DirectMessage(id: tempId, from: myUserId, to: peerId, text: text, at: nowMs, readAt: nil, pending: true, kind: kind, payload: payload, replyTo: replyTo, replyPreview: replyPreview)
        var list = messagesByPeer[peerId] ?? []
        list.append(optimistic)
        messagesByPeer[peerId] = list
        do {
            let confirmed = try await APIClient.shared.sendDirectMessage(userId: peerId, text: text, kind: kind, payload: payload, replyTo: replyTo)
            var updated = (messagesByPeer[peerId] ?? []).filter { $0.id != tempId && $0.id != confirmed.id }
            updated.append(confirmed)
            messagesByPeer[peerId] = updated.sorted { $0.at < $1.at }
            return confirmed
        } catch {
            messagesByPeer[peerId] = (messagesByPeer[peerId] ?? []).filter { $0.id != tempId }
            throw error
        }
    }

    func react(messageId: String, emoji: String) async {
        if let updated = try? await APIClient.shared.reactDirectMessage(messageId: messageId, emoji: emoji) {
            handleIncomingReact(messageId: messageId, reactions: updated)
        }
    }

    func editMessage(messageId: String, newText: String) async {
        if let editedAt = try? await APIClient.shared.editDirectMessage(messageId: messageId, text: newText) {
            handleIncomingEdit(messageId: messageId, text: newText, editedAt: editedAt)
        }
    }

    func deleteMessage(messageId: String, forEveryone: Bool) async {
        if (try? await APIClient.shared.deleteDirectMessage(messageId: messageId, forEveryone: forEveryone)) != nil {
            handleIncomingDelete(messageId: messageId)
        }
    }

    func loadLinkPreview(url: String) async {
        guard !linkPreviewTried.contains(url) else { return }
        linkPreviewTried.insert(url)
        if let data = await APIClient.shared.fetchLinkPreview(url: url) {
            linkPreviews[url] = data
        }
    }

    private func handleIncomingEdit(messageId: String, text: String, editedAt: Int64) {
        for peer in messagesByPeer.keys {
            guard var list = messagesByPeer[peer], let idx = list.firstIndex(where: { $0.id == messageId }) else { continue }
            list[idx].text = text
            list[idx].editedAt = editedAt
            messagesByPeer[peer] = list
        }
    }

    private func handleIncomingDelete(messageId: String) {
        for peer in messagesByPeer.keys {
            guard let list = messagesByPeer[peer], list.contains(where: { $0.id == messageId }) else { continue }
            messagesByPeer[peer] = list.filter { $0.id != messageId }
        }
    }

    private func handleIncomingReact(messageId: String, reactions: [MessageReaction]) {
        for peer in messagesByPeer.keys {
            guard var list = messagesByPeer[peer], let idx = list.firstIndex(where: { $0.id == messageId }) else { continue }
            list[idx].reactions = reactions
            messagesByPeer[peer] = list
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
