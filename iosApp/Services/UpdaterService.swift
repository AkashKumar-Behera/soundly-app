import Foundation

/// Ports Android's Updater.kt: checks version.json for updates, parses "Kya naya hai" points,
/// and provides the `/apps` download URL for iOS IPA updates.
final class UpdaterService {
    static let shared = UpdaterService()
    private init() {}

    var currentBuildCode: Int {
        Int(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "5") ?? 5
    }

    var currentVersionName: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.4"
    }

    func appsPageURL(baseURL: String) -> URL? {
        URL(string: "\(baseURL)/apps")
    }

    func fetchLatestInfo(baseURL: String) async -> UpdateInfo? {
        guard let url = URL(string: "\(baseURL)/apps/version.json") else { return nil }
        var req = URLRequest(url: url)
        req.cachePolicy = .reloadIgnoringLocalCacheData
        req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }

        let versionCode = (obj["versionCode"] as? Int) ?? (obj["iosVersionCode"] as? Int) ?? 0
        let versionName = (obj["versionName"] as? String) ?? (obj["iosVersionName"] as? String) ?? ""
        let minVersionCode = (obj["minVersionCode"] as? Int) ?? 0
        let apkUrl = (obj["ipaUrl"] as? String) ?? (obj["apkUrl"] as? String) ?? "\(baseURL)/apps"
        let sha256 = (obj["sha256"] as? String)?.lowercased() ?? ""
        let notes = (obj["notes"] as? String) ?? ""
        let changes = (obj["changes"] as? [String])?.filter { !$0.isEmpty } ?? []

        return UpdateInfo(
            versionCode: versionCode,
            versionName: versionName,
            minVersionCode: minVersionCode,
            apkUrl: apkUrl,
            sha256: sha256,
            notes: notes,
            changes: changes
        )
    }

    func checkForUpdate(baseURL: String) async -> UpdateInfo? {
        guard let info = await fetchLatestInfo(baseURL: baseURL) else { return nil }
        return info.isAvailable(current: currentBuildCode) ? info : nil
    }
}
