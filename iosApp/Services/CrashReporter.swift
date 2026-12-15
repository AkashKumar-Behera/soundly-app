import Foundation
import UIKit

/// Ports Android's CrashReporter.kt: catches NSException + POSIX signals, scrubs tokens,
/// persists JSON crash reports to disk, and uploads them to `/api/crash-reports` on next launch.
final class CrashReporter {
    static let shared = CrashReporter()

    var currentScreen: String = "start"
    private let crashDir: URL
    private let installId: String

    private init() {
        let docs = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        crashDir = docs.appendingPathComponent("crashes", isDirectory: true)
        try? FileManager.default.createDirectory(at: crashDir, withIntermediateDirectories: true)

        if let saved = UserDefaults.standard.string(forKey: "crash_install_id") {
            installId = saved
        } else {
            let id = UUID().uuidString
            UserDefaults.standard.set(id, forKey: "crash_install_id")
            installId = id
        }
    }

    func install() {
        NSSetUncaughtExceptionHandler { exception in
            let stack = exception.callStackSymbols.joined(separator: "\n")
            let msg = "\(exception.name.rawValue): \(exception.reason ?? "")\n\(stack)"
            CrashReporter.shared.writeReport(stackTrace: msg, thread: Thread.isMainThread ? "main" : "background")
        }

        let signals: [Int32] = [SIGABRT, SIGILL, SIGSEGV, SIGFPE, SIGBUS, SIGPIPE]
        for sig in signals {
            signal(sig) { sigNum in
                let symbols = Thread.callStackSymbols.joined(separator: "\n")
                CrashReporter.shared.writeReport(stackTrace: "Signal \(sigNum)\n\(symbols)", thread: "signal")
                signal(sigNum, SIG_DFL)
                raise(sigNum)
            }
        }
    }

    /// Removes anything that looks like a Bearer token or secret while preserving UUIDs.
    func scrub(_ text: String) -> String {
        var result = text
        let patterns: [(String, String)] = [
            ("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+", "Bearer [removed]"),
            ("(?i)(token|secret|password|cookie|authorization)=[^&\\s]+", "$1=[removed]")
        ]
        for (pattern, replacement) in patterns {
            if let regex = try? NSRegularExpression(pattern: pattern) {
                let range = NSRange(result.startIndex..., in: result)
                result = regex.stringByReplacingMatches(in: result, range: range, withTemplate: replacement)
            }
        }
        return result
    }

    func writeReport(stackTrace: String, thread: String) {
        let iso = ISO8601DateFormatter().string(from: Date())
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.4"
        let buildStr = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "5"
        let buildCode = Int(buildStr) ?? 5

        let payload: [String: Any] = [
            "installId": installId,
            "appVersion": version,
            "versionCode": buildCode,
            "androidVersion": "iOS \(UIDevice.current.systemVersion)",
            "androidApi": 0,
            "deviceModel": UIDevice.current.model,
            "screen": scrub(currentScreen),
            "thread": scrub(thread),
            "occurredAt": iso,
            "stackTrace": String(scrub(stackTrace).prefix(24_000))
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: payload) else { return }
        let file = crashDir.appendingPathComponent("crash-\(Int(Date().timeIntervalSince1970 * 1000)).json")
        try? data.write(to: file, options: .atomic)
    }

    func pendingFiles() -> [URL] {
        let files = (try? FileManager.default.contentsOfDirectory(at: crashDir, includingPropertiesForKeys: nil)) ?? []
        return files.filter { $0.lastPathComponent.hasPrefix("crash-") }.sorted { $0.lastPathComponent > $1.lastPathComponent }
    }

    func clearAll() {
        for f in pendingFiles() {
            try? FileManager.default.removeItem(at: f)
        }
    }

    func uploadPending(api: APIClient) async -> Int {
        let files = pendingFiles()
        guard !files.isEmpty else { return 0 }
        var sent = 0
        for file in files {
            guard let data = try? Data(contentsOf: file), !data.isEmpty else {
                try? FileManager.default.removeItem(at: file)
                continue
            }
            let ok = await api.uploadCrashReport(jsonData: data)
            if ok {
                try? FileManager.default.removeItem(at: file)
                sent += 1
            }
        }
        return sent
    }
}
