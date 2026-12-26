package com.contest.net

import com.contest.net.data.AggregateStats
import com.contest.net.data.HostStatsSnapshot
import com.contest.net.data.IntermediateIntervalReport
import com.contest.net.data.OutageEvent
import com.contest.net.data.ReportFormatter
import com.contest.net.data.TestSessionReport
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportFormatterTest {

    private fun sampleReport(): TestSessionReport {
        val hostSnap = HostStatsSnapshot(
            host = "ya.ru",
            sent = 10,
            received = 9,
            minRttMs = 12.0,
            avgRttMs = 15.5,
            maxRttMs = 22.0,
            p95RttMs = 21.0,
            jitterMs = 3.2,
            outageCount = 1,
            maxOutageSeconds = 4,
            totalDowntimeSeconds = 4
        )
        val interval = IntermediateIntervalReport(
            index = 1,
            fromSecond = 0,
            toSecond = 10,
            timestampMillis = 1_700_000_000_000L,
            networkLabel = "USB ETH · eth0",
            networkChangedFrom = "WI-FI -62dBm",
            aggregate = AggregateStats.fromHosts(listOf(hostSnap)),
            perHost = listOf(hostSnap)
        )
        return TestSessionReport(
            profileId = "p1",
            profileName = "Тест USB Ethernet",
            hosts = listOf("ya.ru"),
            plannedDurationSeconds = 10,
            actualDurationSeconds = 10,
            intervalSeconds = 10,
            packetSizeBytes = 1400,
            startedAtMillis = 1_700_000_000_000L,
            finishedAtMillis = 1_700_000_010_000L,
            wasStoppedEarly = false,
            networkSummary = "USB Ethernet (eth0, 192.168.1.50)",
            overall = AggregateStats.fromHosts(listOf(hostSnap)),
            perHostFinal = listOf(hostSnap),
            intervals = listOf(interval),
            outages = listOf(
                OutageEvent(
                    host = "ya.ru",
                    startedAtMillis = 1_700_000_002_000L,
                    endedAtMillis = 1_700_000_006_000L,
                    lostPackets = 3,
                    durationSeconds = 4
                )
            )
        )
    }

    @Test
    fun formatsTextReportWithCountsPercentagesJitterOutagesAndNetworkSwitch() {
        val text = ReportFormatter.formatTextReport(sampleReport())
        assertTrue(text.contains("Отправлено: 10 шт"))
        assertTrue(text.contains("Получено: 9 шт (90.0%)"))
        assertTrue(text.contains("Потери: 1 шт (10.0%)"))
        assertTrue(text.contains("P95"))
        assertTrue(text.contains("Jitter"))
        assertTrue(text.contains("пакет 1400 Б"))
        assertTrue(text.contains("СМЕНА СЕТИ: WI-FI -62dBm -> USB ETH · eth0"))
        assertTrue(text.contains("ЗАФИКСИРОВАННЫЕ РАЗРЫВЫ"))
        assertTrue(text.contains("ПРОМЕЖУТОЧНЫЕ ИТОГИ"))
    }

    @Test
    fun streamsSixHoursWithoutCreatingTheWholeCsv() {
        val sample = sampleReport()
        val interval = sample.intervals.single()
        val report = sample.copy(intervals = emptyList(), intervalCount = 10_800)
        var lines = 0
        var longestWrite = 0
        val sink = object : java.io.Writer() {
            override fun write(cbuf: CharArray, off: Int, len: Int) {
                longestWrite = maxOf(longestWrite, len)
                for (idx in off until off + len) if (cbuf[idx] == '\n') lines++
            }
            override fun flush() {}
            override fun close() {}
        }
        val data = (1..10_800).asSequence().map {
            interval.copy(index = it, fromSecond = (it - 1) * 2, toSecond = it * 2)
        }
        ReportFormatter.writeCsv(report, sink, data)
        org.junit.Assert.assertEquals(21_603, lines)
        assertTrue(longestWrite < 1024)
    }

    @Test
    fun formatsCsvReportWithUtf8BomAndAllSections() {
        val csv = ReportFormatter.formatCsvReport(sampleReport())
        assertTrue(csv.startsWith("\uFEFFsection,interval_index"))
        assertTrue(csv.contains("SUMMARY,0,"))
        assertTrue(csv.contains("SUMMARY_HOST,0,"))
        assertTrue(csv.contains("INTERVAL,1,"))
        assertTrue(csv.contains("INTERVAL_HOST,1,"))
        assertTrue(csv.contains("ya.ru,10,9,90.0,1,10.0"))
        assertTrue(csv.contains("WI-FI -62dBm"))
    }
}
