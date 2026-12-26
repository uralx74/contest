package com.contest.net.network

import com.contest.net.data.HostStatsSnapshot
import com.contest.net.data.OutageEvent
import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Counts all replies, with 0.1 ms resolution and bounded buckets up to the 10 s timeout. */
internal class RttDistribution {
    private val counts = TreeMap<Int, Int>()
    private var size = 0
    private var cached: Double? = null
    fun add(ms: Double) {
        val key = (ms.coerceIn(0.0, 10000.0) * 10).roundToInt()
        counts[key] = (counts[key] ?: 0) + 1
        size++
        cached = null
    }

    fun p95(): Double? {
        cached?.let { return it }
        var remaining = ceil(size * 0.95).toInt()
        for ((key, count) in counts) {
            remaining -= count
            if (remaining <= 0) return (key / 10.0).also { cached = it }
        }
        return null
    }
}

internal class HostAccumulator(
    val host: String,
    private val pingPeriodMs: Long = 1000L
) {
    var sent: Int = 0
        private set
    var received: Int = 0
        private set
    private var rttSum: Double = 0.0
    private val rttSamples = RttDistribution()
    private var prevRtt: Double? = null
    private var jitterDiffSum: Double = 0.0
    private var jitterDiffCount: Int = 0

    var minRtt: Double? = null
        private set
    var maxRtt: Double? = null
        private set
    var lastRtt: Double? = null
        private set
    var lastError: String? = null
        private set

    // Consecutive loss / outage tracking
    var currentConsecutiveLosses: Int = 0
        private set
    private var activeOutageStartMs: Long? = null
    private var completedCount = 0
    private var longestSec = 0
    private var totalSec = 0

    fun record(result: PingProbeResult, timestampMs: Long = System.currentTimeMillis()): OutageEvent? {
        sent += 1
        if (result.success) {
            val closedOutage = closeActiveOutageIfQualified(timestampMs)
            received += 1
            val rtt = result.rttMs
            if (rtt != null) {
                rttSum += rtt
                rttSamples.add(rtt)
                val previous = prevRtt
                if (previous != null) {
                    jitterDiffSum += abs(rtt - previous)
                    jitterDiffCount += 1
                }
                prevRtt = rtt
                minRtt = if (minRtt == null) rtt else minOf(minRtt!!, rtt)
                maxRtt = if (maxRtt == null) rtt else maxOf(maxRtt!!, rtt)
                lastRtt = rtt
            }
            lastError = null
            return closedOutage
        } else {
            currentConsecutiveLosses += 1
            if (activeOutageStartMs == null) {
                activeOutageStartMs = timestampMs
            }
            lastRtt = null
            lastError = result.errorReason ?: "Таймаут"
            return null
        }
    }

    fun finalizeOutages(endTimestampMs: Long = System.currentTimeMillis()): OutageEvent? {
        return closeActiveOutageIfQualified(endTimestampMs)
    }

    private fun closeActiveOutageIfQualified(endTimestampMs: Long): OutageEvent? {
        val start = activeOutageStartMs
        val lostCount = currentConsecutiveLosses
        currentConsecutiveLosses = 0
        activeOutageStartMs = null

        if (start != null && lostCount >= MIN_OUTAGE_PACKETS) {
            val rawSec = ((endTimestampMs - start) / 1000L).toInt()
            val approxSec = ((lostCount * pingPeriodMs) / 1000L).toInt().coerceAtLeast(1)
            val durSec = maxOf(rawSec, approxSec)
            val event = OutageEvent(
                host = host,
                startedAtMillis = start,
                endedAtMillis = endTimestampMs,
                lostPackets = lostCount,
                durationSeconds = durSec
            )
            completedCount++
            totalSec += durSec
            longestSec = maxOf(longestSec, durSec)
            return event
        }
        return null
    }


    fun snapshot(nowMs: Long = System.currentTimeMillis()): HostStatsSnapshot {
        val p95 = rttSamples.p95()
        val jitter = if (jitterDiffCount > 0) jitterDiffSum / jitterDiffCount else null

        // Include ongoing outage in live counters if >= MIN_OUTAGE_PACKETS
        var outageCount = completedCount
        var maxOutageSec = longestSec
        var totalDowntimeSec = totalSec

        val activeStart = activeOutageStartMs
        if (activeStart != null && currentConsecutiveLosses >= MIN_OUTAGE_PACKETS) {
            val ongoingSec = maxOf(
                ((nowMs - activeStart) / 1000L).toInt(),
                ((currentConsecutiveLosses * pingPeriodMs) / 1000L).toInt().coerceAtLeast(1)
            )
            outageCount += 1
            maxOutageSec = maxOf(maxOutageSec, ongoingSec)
            totalDowntimeSec += ongoingSec
        }

        return HostStatsSnapshot(
            host = host,
            sent = sent,
            received = received,
            minRttMs = minRtt,
            avgRttMs = if (received > 0) rttSum / received else null,
            maxRttMs = maxRtt,
            p95RttMs = p95,
            jitterMs = jitter,
            lastRttMs = lastRtt,
            lastError = lastError,
            outageCount = outageCount,
            maxOutageSeconds = maxOutageSec,
            totalDowntimeSeconds = totalDowntimeSec
        )
    }

    companion object {
        private const val MIN_OUTAGE_PACKETS = 2
    }
}
