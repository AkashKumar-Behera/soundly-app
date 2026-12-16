import Foundation
import AVFoundation
import CoreMedia

/// Clock synchronization and drift correction for Soundly Jam rooms.
/// Matches docs/JAM_PROTOCOL.md:
/// - Initial burst of 6 pings (lowest RTT offset), then 1 ping every 3s (median of fastest 5 of last 20 + linear skew fit).
/// - Scheduled start via AVPlayer.setRate(1, time:atHostTime:) using CMClock host time.
/// - 1s drift correction: 50-800ms -> playback speed 0.97..1.03x until within 20ms; >800ms -> seek.
final class JamSyncEngine {
    struct PingSample {
        let tClient: Double
        let rtt: Double
        let offset: Double
    }

    private var samples: [PingSample] = []
    private var offsetMs: Double = 0
    private var skew: Double = 0
    private var refLocalMs: Double = Date().timeIntervalSince1970 * 1000.0

    /// User Bluetooth/earbud offset in ms (-300..+300), persisted in UserDefaults.
    var userSyncAdjustMs: Double {
        get { UserDefaults.standard.double(forKey: "soundly_jam_sync_adjust_ms") }
        set { UserDefaults.standard.set(min(300, max(-300, newValue)), forKey: "soundly_jam_sync_adjust_ms") }
    }

    func reset() {
        samples.removeAll()
        offsetMs = 0
        skew = 0
        refLocalMs = Date().timeIntervalSince1970 * 1000.0
    }

    func onPong(tClient: Double, serverNow: Double, localNow: Double = Date().timeIntervalSince1970 * 1000.0) {
        let rtt = max(0, localNow - tClient)
        let off = serverNow - (tClient + rtt / 2.0)
        if samples.count >= 20 { samples.removeFirst() }
        samples.append(PingSample(tClient: tClient, rtt: rtt, offset: off))

        if samples.count <= 6 {
            if let best = samples.min(by: { $0.rtt < $1.rtt }) {
                offsetMs = best.offset
                refLocalMs = best.tClient
                skew = 0
            }
            return
        }

        let fastest5 = samples.sorted(by: { $0.rtt < $1.rtt }).prefix(5)
        let sortedOffsets = fastest5.map(\.offset).sorted()
        offsetMs = sortedOffsets[sortedOffsets.count / 2]

        let n = Double(samples.count)
        let meanX = samples.reduce(0.0) { $0 + ($1.tClient - refLocalMs) } / n
        let meanY = samples.reduce(0.0) { $0 + $1.offset } / n
        var num = 0.0
        var den = 0.0
        for s in samples {
            let dx = (s.tClient - refLocalMs) - meanX
            let dy = s.offset - meanY
            num += dx * dy
            den += dx * dx
        }
        skew = den > 1.0 ? min(0.002, max(-0.002, num / den)) : 0.0
    }

    func serverNowMs(localNow: Double = Date().timeIntervalSince1970 * 1000.0) -> Double {
        localNow + offsetMs + skew * (localNow - refLocalMs)
    }

    func outputLatencyMs() -> Double {
        let session = AVAudioSession.sharedInstance()
        return (session.outputLatency + session.ioBufferDuration) * 1000.0
    }

    func expectedPositionSec(posSec: Double, serverStartTimeMs: Double) -> Double {
        let now = serverNowMs()
        let lat = outputLatencyMs()
        let ms = posSec * 1000.0 + (now - serverStartTimeMs) - lat + userSyncAdjustMs
        return max(0, ms / 1000.0)
    }

    /// Schedule AVPlayer to start at exact CMClock host time when serverStartTimeMs is in the future.
    /// Returns true if scheduled in the future.
    func scheduleStart(player: AVPlayer, posSec: Double, serverStartTimeMs: Double) -> Bool {
        let delayMs = serverStartTimeMs - serverNowMs() - outputLatencyMs() + userSyncAdjustMs
        guard delayMs > 40, delayMs < 10_000 else { return false }
        let hostNow = CMClockGetTime(CMClockGetHostTimeClock())
        let targetHost = CMTimeAdd(hostNow, CMTime(seconds: delayMs / 1000.0, preferredTimescale: 600))
        let targetItemTime = CMTime(seconds: max(0, posSec), preferredTimescale: 600)
        player.automaticallyWaitsToMinimizeStalling = false
        player.setRate(1.0, time: targetItemTime, atHostTime: targetHost)
        return true
    }

    enum DriftAction {
        case normal
        case setRate(Float)
        case seek(Double)
    }

    func evaluateDrift(actualSec: Double, expectedSec: Double, currentRate: Float) -> DriftAction {
        let driftMs = (actualSec - expectedSec) * 1000.0
        let absDrift = abs(driftMs)
        if absDrift > 800 {
            return .seek(expectedSec)
        } else if absDrift >= 50 {
            let factor = Float(min(1.0, max(0.25, absDrift / 800.0))) * 0.03
            let rate: Float = driftMs > 0 ? (1.0 - factor) : (1.0 + factor)
            return .setRate(min(1.03, max(0.97, rate)))
        } else if absDrift <= 20, abs(currentRate - 1.0) > 0.002 {
            return .normal
        }
        return .normal
    }
}
