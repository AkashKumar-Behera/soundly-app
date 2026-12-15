import Foundation
import os

/// Lightweight playback logger using os.Logger + an in-memory ring buffer (last 200 lines)
/// so the user can view/copy playback diagnostics in Settings > About > Playback log.
final class PlaybackLogger {
    static let shared = PlaybackLogger()

    private let logger = Logger(subsystem: "com.zemx.soundly", category: "playback")
    private let lock = NSLock()
    private var lines: [String] = []
    private let maxLines = 200
    private let formatter: DateFormatter = {
        let df = DateFormatter()
        df.dateFormat = "HH:mm:ss.SSS"
        return df
    }()

    private init() {}

    func log(_ message: String) {
        let ts = formatter.string(from: Date())
        let line = "[\(ts)] \(message)"
        logger.info("\(line, privacy: .public)")
        lock.lock()
        lines.append(line)
        if lines.count > maxLines {
            lines.removeFirst(lines.count - maxLines)
        }
        lock.unlock()
    }

    func allLogs() -> String {
        lock.lock()
        let copy = lines
        lock.unlock()
        return copy.isEmpty ? "No playback logs yet." : copy.joined(separator: "\n")
    }

    func clear() {
        lock.lock()
        lines.removeAll()
        lock.unlock()
    }
}
