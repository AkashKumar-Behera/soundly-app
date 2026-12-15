import Foundation

@MainActor
final class SessionStore: ObservableObject {
    static let shared = SessionStore()
    private let d = UserDefaults.standard

    @Published private(set) var token: String?

    private init() {
        self.token = KeychainHelper.readToken()
    }

    func saveToken(_ newToken: String) {
        KeychainHelper.saveToken(newToken)
        token = newToken
    }

    func clearToken() {
        KeychainHelper.deleteToken()
        token = nil
    }

    var deviceId: String {
        if let existing = d.string(forKey: "soundly_device_id"), !existing.isEmpty {
            return existing
        }
        let id = UUID().uuidString
        d.set(id, forKey: "soundly_device_id")
        return id
    }

    var wifiOnly: Bool {
        get { d.object(forKey: "wifi_only") == nil ? true : d.bool(forKey: "wifi_only") }
        set { d.set(newValue, forKey: "wifi_only"); objectWillChange.send() }
    }

    var offlineMode: Bool {
        get { d.bool(forKey: "offline_mode") }
        set { d.set(newValue, forKey: "offline_mode"); objectWillChange.send() }
    }

    var autoplay: Bool {
        get { d.object(forKey: "autoplay") == nil ? true : d.bool(forKey: "autoplay") }
        set { d.set(newValue, forKey: "autoplay"); objectWillChange.send() }
    }

    var shareActivity: Bool {
        get { d.bool(forKey: "share_activity") }
        set { d.set(newValue, forKey: "share_activity"); objectWillChange.send() }
    }

    var showRequestButton: Bool {
        get { d.object(forKey: "show_request_button") == nil ? true : d.bool(forKey: "show_request_button") }
        set { d.set(newValue, forKey: "show_request_button"); objectWillChange.send() }
    }

    var libGrid: Bool {
        get { d.object(forKey: "lib_grid") == nil ? true : d.bool(forKey: "lib_grid") }
        set { d.set(newValue, forKey: "lib_grid"); objectWillChange.send() }
    }

    var libSort: String {
        get { d.string(forKey: "lib_sort") ?? "recent" }
        set { d.set(newValue, forKey: "lib_sort"); objectWillChange.send() }
    }

    var shuffle: Bool {
        get { d.bool(forKey: "shuffle") }
        set { d.set(newValue, forKey: "shuffle"); objectWillChange.send() }
    }

    /// 0 = off, 1 = all, 2 = one
    var repeatMode: Int {
        get { d.integer(forKey: "repeat_mode") }
        set { d.set(newValue, forKey: "repeat_mode"); objectWillChange.send() }
    }

    var fadeSec: Int {
        get { d.integer(forKey: "fade_sec") }
        set { d.set(min(12, max(0, newValue)), forKey: "fade_sec"); objectWillChange.send() }
    }

    var eqPreset: String {
        get { d.string(forKey: "eq_preset") ?? "off" }
        set { d.set(newValue, forKey: "eq_preset"); objectWillChange.send() }
    }

    var eqBands: [Double] {
        get {
            if let arr = d.array(forKey: "eq_bands") as? [Double], arr.count == 5 { return arr }
            return [0, 0, 0, 0, 0]
        }
        set { d.set(newValue, forKey: "eq_bands"); objectWillChange.send() }
    }

    var eqBass: Double {
        get { d.double(forKey: "eq_bass") }
        set { d.set(newValue, forKey: "eq_bass"); objectWillChange.send() }
    }

    var eqLoud: Double {
        get { d.double(forKey: "eq_loud") }
        set { d.set(newValue, forKey: "eq_loud"); objectWillChange.send() }
    }

    var quality: String {
        get { d.string(forKey: "quality") ?? "auto" }
        set { d.set(newValue, forKey: "quality"); objectWillChange.send() }
    }

    var streamWifiOnly: Bool {
        get { d.bool(forKey: "stream_wifi_only") }
        set { d.set(newValue, forKey: "stream_wifi_only"); objectWillChange.send() }
    }

    var dataSaver: Bool {
        get { d.bool(forKey: "data_saver") }
        set { d.set(newValue, forKey: "data_saver"); objectWillChange.send() }
    }

    var visualMode: String {
        get { d.string(forKey: "visual_mode") ?? "animated" }
        set { d.set(newValue, forKey: "visual_mode"); objectWillChange.send() }
    }

    var imageCacheMb: Int {
        get {
            let v = d.integer(forKey: "image_cache_mb")
            return v == 0 ? 150 : v
        }
        set { d.set(newValue, forKey: "image_cache_mb"); objectWillChange.send() }
    }

    var songCacheMb: Int {
        get {
            let v = d.integer(forKey: "song_cache_mb")
            return v == 0 ? 500 : v
        }
        set { d.set(newValue, forKey: "song_cache_mb"); objectWillChange.send() }
    }

    // Alarm
    var alarmOn: Bool {
        get { d.bool(forKey: "alarm_on") }
        set { d.set(newValue, forKey: "alarm_on"); objectWillChange.send() }
    }

    var alarmMinutes: Int {
        get { d.object(forKey: "alarm_min") == nil ? 7 * 60 : d.integer(forKey: "alarm_min") }
        set { d.set(newValue, forKey: "alarm_min"); objectWillChange.send() }
    }

    var alarmDays: Int {
        get { d.object(forKey: "alarm_days") == nil ? 0b0011111 : d.integer(forKey: "alarm_days") }
        set { d.set(newValue, forKey: "alarm_days"); objectWillChange.send() }
    }

    var alarmSource: String {
        get { d.string(forKey: "alarm_source") ?? "liked" }
        set { d.set(newValue, forKey: "alarm_source"); objectWillChange.send() }
    }

    var alarmRampSec: Int {
        get { d.object(forKey: "alarm_ramp") == nil ? 30 : d.integer(forKey: "alarm_ramp") }
        set { d.set(newValue, forKey: "alarm_ramp"); objectWillChange.send() }
    }

    var alarmSnooze: Int {
        get { d.object(forKey: "alarm_snooze") == nil ? 9 : d.integer(forKey: "alarm_snooze") }
        set { d.set(newValue, forKey: "alarm_snooze"); objectWillChange.send() }
    }

    var searchHistory: [String] {
        get { d.stringArray(forKey: "search_history") ?? [] }
        set { d.set(Array(newValue.prefix(12)), forKey: "search_history"); objectWillChange.send() }
    }

    func notifFlag(_ key: String, defaultValue: Bool = true) -> Bool {
        let fullKey = "n_\(key)"
        return d.object(forKey: fullKey) == nil ? defaultValue : d.bool(forKey: fullKey)
    }

    func setNotifFlag(_ key: String, _ value: Bool) {
        d.set(value, forKey: "n_\(key)")
        objectWillChange.send()
    }
}
