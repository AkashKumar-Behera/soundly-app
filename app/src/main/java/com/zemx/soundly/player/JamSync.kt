package com.zemx.soundly.player

import android.os.Handler
import android.os.Looper
import kotlin.math.abs

/**
 * Clock synchronization and drift correction for Soundly Jam rooms.
 * Matches docs/JAM_PROTOCOL.md:
 * - Initial burst of 6 pings (lowest RTT offset), then 1 ping every 3s (median of fastest 5 of last 20 + linear skew fit).
 * - Scheduled start via Handler at serverStartTime.
 * - 1s drift correction: 50-800ms -> playback speed 0.97..1.03x until within 20ms; >800ms -> seek.
 */
class JamSyncEngine {
    data class PingSample(val tClient: Long, val rtt: Long, val offset: Double)

    private val samples = ArrayDeque<PingSample>(20)
    private var offsetMs: Double = 0.0
    private var skew: Double = 0.0
    private var refLocalMs: Long = System.currentTimeMillis()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingStart: Runnable? = null

    /** User Bluetooth/earbud offset in ms (-300..+300). */
    var userSyncAdjustMs: Int = 0

    fun reset() {
        samples.clear()
        offsetMs = 0.0
        skew = 0.0
        refLocalMs = System.currentTimeMillis()
        cancelScheduledStart()
    }

    fun cancelScheduledStart() {
        pendingStart?.let { mainHandler.removeCallbacks(it) }
        pendingStart = null
    }

    fun onPong(tClient: Long, serverNow: Long, localNow: Long = System.currentTimeMillis()) {
        val rtt = (localNow - tClient).coerceAtLeast(0L)
        val off = serverNow.toDouble() - (tClient.toDouble() + rtt.toDouble() / 2.0)
        if (samples.size >= 20) samples.removeFirst()
        samples.addLast(PingSample(tClient, rtt, off))

        if (samples.size <= 6) {
            val best = samples.minByOrNull { it.rtt } ?: return
            offsetMs = best.offset
            refLocalMs = best.tClient
            skew = 0.0
            return
        }

        val fastest5 = samples.sortedBy { it.rtt }.take(5)
        val sortedOffsets = fastest5.map { it.offset }.sorted()
        offsetMs = sortedOffsets[sortedOffsets.size / 2]

        // Linear fit for clock-rate skew over the window
        val n = samples.size.toDouble()
        val meanX = samples.sumOf { (it.tClient - refLocalMs).toDouble() } / n
        val meanY = samples.sumOf { it.offset } / n
        var num = 0.0
        var den = 0.0
        for (s in samples) {
            val dx = (s.tClient - refLocalMs).toDouble() - meanX
            val dy = s.offset - meanY
            num += dx * dy
            den += dx * dx
        }
        skew = if (den > 1.0) (num / den).coerceIn(-0.002, 0.002) else 0.0
    }

    fun serverNowMs(localNow: Long = System.currentTimeMillis()): Double =
        localNow.toDouble() + offsetMs + skew * (localNow - refLocalMs).toDouble()

    /**
     * Compute expected track position in ms for a playing room state.
     */
    fun expectedPositionMs(posSec: Double, serverStartTimeMs: Double, outputLatencyMs: Double = 0.0): Long {
        val now = serverNowMs()
        return (posSec * 1000.0 + (now - serverStartTimeMs) - outputLatencyMs + userSyncAdjustMs.toDouble())
            .toLong()
            .coerceAtLeast(0L)
    }

    /**
     * Schedule a future start if serverStartTimeMs is ahead of serverNowMs.
     * Returns true if scheduled in the future, false if it should start immediately.
     */
    fun scheduleStartIfFuture(
        serverStartTimeMs: Double,
        outputLatencyMs: Double = 0.0,
        onStartNow: () -> Unit,
    ): Boolean {
        cancelScheduledStart()
        val delayMs = (serverStartTimeMs - serverNowMs() - outputLatencyMs + userSyncAdjustMs.toDouble()).toLong()
        if (delayMs > 40L && delayMs < 10_000L) {
            val r = Runnable {
                pendingStart = null
                onStartNow()
            }
            pendingStart = r
            mainHandler.postDelayed(r, delayMs)
            return true
        }
        return false
    }

    sealed class DriftAction {
        data object Normal : DriftAction()
        data class SetSpeed(val speed: Float) : DriftAction()
        data class Seek(val targetMs: Long) : DriftAction()
    }

    /**
     * Evaluate drift every 1s:
     * - |drift| <= 20ms -> Normal (1.0x)
     * - 50..800ms -> SetSpeed (0.97..1.03x)
     * - >800ms -> Seek
     */
    fun evaluateDrift(actualMs: Long, expectedMs: Long, currentSpeed: Float): DriftAction {
        val drift = actualMs - expectedMs
        val absDrift = abs(drift)
        return when {
            absDrift > 800L -> DriftAction.Seek(expectedMs)
            absDrift >= 50L -> {
                val factor = (absDrift.toFloat() / 800f).coerceIn(0.25f, 1f) * 0.03f
                val speed = if (drift > 0) 1.0f - factor else 1.0f + factor
                DriftAction.SetSpeed(speed.coerceIn(0.97f, 1.03f))
            }
            absDrift <= 20L && abs(currentSpeed - 1.0f) > 0.002f -> DriftAction.Normal
            else -> DriftAction.Normal
        }
    }
}
