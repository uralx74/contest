package com.contest.net

import com.contest.net.data.AggregateStats
import com.contest.net.data.HostStatsSnapshot
import com.contest.net.data.QualityVerdict
import com.contest.net.data.TimelinePoint
import com.contest.net.network.HostAccumulator
import com.contest.net.network.PingProbeResult
import com.contest.net.network.PingSessionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PingStatisticsTest {

    @Test
    fun computesExactCountsPercentagesRttJitterAndP95() {
        val acc = HostAccumulator("ya.ru", pingPeriodMs = 1000L)
        acc.record(PingProbeResult("ya.ru", success = true, rttMs = 10.0), timestampMs = 1000L)
        acc.record(PingProbeResult("ya.ru", success = true, rttMs = 20.0), timestampMs = 2000L)
        acc.record(PingProbeResult("ya.ru", success = true, rttMs = 30.0), timestampMs = 3000L)
        acc.record(PingProbeResult("ya.ru", success = false, rttMs = null, errorReason = "Таймаут"), timestampMs = 4000L)

        val snap = acc.snapshot(nowMs = 4000L)
        assertEquals(4, snap.sent)
        assertEquals(3, snap.received)
        assertEquals(1, snap.lost)
        assertEquals(75.0, snap.receivedPercent, 0.001)
        assertEquals(25.0, snap.lossPercent, 0.001)
        assertEquals(10.0, snap.minRttMs!!, 0.001)
        assertEquals(20.0, snap.avgRttMs!!, 0.001)
        assertEquals(30.0, snap.maxRttMs!!, 0.001)
        assertEquals(30.0, snap.p95RttMs!!, 0.001)
        // |20-10| = 10, |30-20| = 10 -> avg jitter = 10.0
        assertEquals(10.0, snap.jitterMs!!, 0.001)
        // Single lost packet is NOT a serial outage
        assertEquals(0, snap.outageCount)
    }

    @Test
    fun detectsSerialOutageEvents() {
        val acc = HostAccumulator("8.8.8.8", pingPeriodMs = 1000L)
        acc.record(PingProbeResult("8.8.8.8", success = true, rttMs = 15.0), timestampMs = 1000L)
        acc.record(PingProbeResult("8.8.8.8", success = false, rttMs = null), timestampMs = 2000L)
        acc.record(PingProbeResult("8.8.8.8", success = false, rttMs = null), timestampMs = 3000L)
        acc.record(PingProbeResult("8.8.8.8", success = false, rttMs = null), timestampMs = 4000L)
        val closed = acc.record(PingProbeResult("8.8.8.8", success = true, rttMs = 18.0), timestampMs = 6000L)

        assertNotNull(closed)
        assertEquals(3, closed!!.lostPackets)
        assertEquals(4, closed.durationSeconds)

        val snap = acc.snapshot(nowMs = 6000L)
        assertEquals(1, snap.outageCount)
        assertEquals(4, snap.maxOutageSeconds)
        assertEquals(4, snap.totalDowntimeSeconds)
    }

    @Test
    fun aggregatesMultipleHostsWithWeightedRtt() {
        val h1 = HostStatsSnapshot(host = "ya.ru", sent = 10, received = 10, minRttMs = 10.0, avgRttMs = 20.0, maxRttMs = 30.0, p95RttMs = 28.0, jitterMs = 2.0)
        val h2 = HostStatsSnapshot(host = "8.8.8.8", sent = 10, received = 5, minRttMs = 40.0, avgRttMs = 50.0, maxRttMs = 60.0, p95RttMs = 58.0, jitterMs = 6.0)

        val agg = AggregateStats.fromHosts(listOf(h1, h2))
        assertEquals(20, agg.sent)
        assertEquals(15, agg.received)
        assertEquals(5, agg.lost)
        assertEquals(75.0, agg.receivedPercent, 0.001)
        assertEquals(25.0, agg.lossPercent, 0.001)
        assertEquals(10.0, agg.minRttMs!!, 0.001)
        assertEquals(30.0, agg.avgRttMs!!, 0.001)
        assertEquals(60.0, agg.maxRttMs!!, 0.001)
        assertEquals(58.0, agg.p95RttMs!!, 0.001)
        assertEquals(4.0, agg.jitterMs!!, 0.001)
        assertEquals(QualityVerdict.CRITICAL, QualityVerdict.evaluate(agg))
    }

    @Test
    fun downsamplesLongTimelinePreservingBounds() {
        val points = (1..500).map { sec ->
            TimelinePoint(second = sec, avgRttMs = 20.0 + (sec % 10), lossPercent = if (sec == 250) 100.0 else 0.0)
        }
        val sampled = PingSessionEngine.downsampleTimeline(points, maxPoints = 100)
        assertEquals(100, sampled.size)
        assertEquals(500, sampled.last().second)
        assertTrue(sampled.any { it.lossPercent == 100.0 })
    }
}
