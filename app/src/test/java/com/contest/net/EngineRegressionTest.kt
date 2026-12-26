package com.contest.net

import com.contest.net.data.*
import com.contest.net.network.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EngineRegressionTest {
    private val profile = TestProfile(name = "One", hosts = listOf("127.0.0.1"),
        durationSeconds = 5, intervalSeconds = 2)

    private class Network : SessionNetwork {
        override val state = MutableStateFlow(NetworkState())
        var cleared = false
        override fun bind(handle: Long) = true
        override fun refreshTelemetry() {}
        override fun clearProcessBinding() { cleared = true }
        fun select(id: Long, name: String, manual: Boolean) {
            val transport = if (id == 1L) NetworkTransportType.WIFI else NetworkTransportType.CELLULAR
            val info = NetworkInterfaceInfo(id, transport, name, null, isDefault = true, isValidated = true)
            state.value = NetworkState(listOf(info), if (manual) id else null, id)
        }
    }

    private class Probes(val probe: suspend (Int, String) -> PingProbeResult) : PingRunner {
        val interfaces = mutableListOf<String?>()
        override suspend fun pingOnce(host: String, timeoutSeconds: Int, interfaceName: String?,
                                      packetSizeBytes: Int): PingProbeResult {
            interfaces.add(interfaceName)
            return probe(interfaces.size, host)
        }
    }

    private class History : SessionHistory {
        val batches = mutableListOf<TestSessionReport>()
        override suspend fun store(report: TestSessionReport, finished: Boolean) { batches.add(report) }
    }

    private val network = Network()
    private val history = History()
    private val alerts = mutableListOf<Int>()

    private fun TestScope.engine(runner: PingRunner) = PingSessionEngine(
        runner, network, history, { alerts.add(it) }, this, { testScheduler.currentTime })

    @Test fun lastProbeIsDrainedIntoFinalIntervalAndTimeline() = runTest {
        val probes = Probes { i, host ->
            delay(if (i == 5) 1800L else 25L)
            PingProbeResult(host, i != 5, if (i == 5) null else 25.0)
        }
        val engine = engine(probes)
        assertTrue(engine.startSession(profile))
        advanceUntilIdle()
        val result = history.batches.single()
        assertEquals(5, result.overall.sent)
        assertEquals(4, result.overall.received)
        assertEquals(20.0, result.overall.lossPercent, 0.0)
        assertEquals(listOf(2, 2, 1), result.intervals.map { it.aggregate.sent })
        assertEquals(100.0, result.timeline.last().lossPercent, 0.0)
        assertEquals(5, result.actualDurationSeconds)
        assertTrue(network.cleared)
    }

    @Test fun outOfOrderRepliesDoNotCreateAnOutage() = runTest {
        val probes = Probes { i, host ->
            val delayMs = listOf(1800L, 25L, 1800L, 1100L, 25L)[i-1]
            delay(delayMs)
            val lost = i == 1 || i == 3
            PingProbeResult(host, !lost, if (lost) null else delayMs.toDouble())
        }
        engine(probes).startSession(profile)
        advanceUntilIdle()
        val result = history.batches.single()
        assertEquals(2, result.overall.lost)
        assertEquals(0, result.overall.outageCount)
        assertEquals(listOf(1, 1), alerts)
    }

    @Test fun realConsecutiveLossesRaiseAlertAndTimeoutIsBounded() = runTest {
        val probes = Probes { i, host ->
            if (i in 2..3) awaitCancellation()
            PingProbeResult(host, true, 12.0)
        }
        engine(probes).startSession(profile)
        advanceUntilIdle()
        assertEquals(listOf(1, 2), alerts)
        assertEquals(2, history.batches.single().outages.single().lostPackets)
    }

    @Test fun doubleStartAndInvalidProfileDoNotLeakResources() = runTest {
        val probes = Probes { _, host -> PingProbeResult(host, true, 5.0) }
        var callbacks = 0
        val engine = engine(probes)
        assertFalse(engine.startSession(profile.copy(hosts = listOf(":"))))
        assertTrue(engine.startSession(profile) { callbacks++ })
        assertFalse(engine.startSession(profile) { callbacks++ })
        advanceUntilIdle()
        assertEquals(1, callbacks)
        assertEquals(5, probes.interfaces.size)
        assertFalse(engine.isRunning())
    }

    @Test fun losingManualInterfaceStopsInsteadOfUsingAnOldName() = runTest {
        network.select(1, "wlan0", true)
        val probes = Probes { _, host -> PingProbeResult(host, true, 5.0) }
        engine(probes).startSession(profile)
        advanceTimeBy(450)
        network.select(2, "rmnet0", false)
        advanceUntilIdle()
        assertEquals(listOf("wlan0"), probes.interfaces)
        assertEquals("Выбранная сеть отключена", history.batches.single().stopReason)
        assertTrue(network.cleared)
    }

    @Test fun automaticSwitchUsesCurrentRouteAndMarksInterval() = runTest {
        network.select(1, "wlan0", false)
        val probes = Probes { _, host -> PingProbeResult(host, true, 5.0) }
        engine(probes).startSession(profile)
        advanceTimeBy(400)
        network.select(2, "rmnet0", false)
        advanceUntilIdle()
        assertTrue(probes.interfaces.all { it == null })
        assertNotNull(history.batches.single().intervals.first().networkChangedFrom)
    }

    @Test fun manualCancellationIsSeparateFromTimeout() = runTest {
        val probes = Probes { i, host ->
            if (i == 2) awaitCancellation()
            PingProbeResult(host, true, 1.0)
        }
        val engine = engine(probes)
        engine.startSession(profile.copy(unlimitedDuration = true))
        advanceTimeBy(1300)
        engine.stopSession()
        advanceUntilIdle()
        val report = history.batches.single()
        assertTrue(report.wasStoppedEarly)
        assertEquals(1, report.cancelledProbes)
        assertEquals(0, report.overall.lost)
    }

    @Test fun longRunCheckpointsBoundUiAndKeepEveryInterval() = runTest {
        val engine = engine(Probes { _, host -> PingProbeResult(host, true, 1.0) })
        engine.startSession(profile.copy(durationSeconds = 800))
        advanceUntilIdle()
        val ui = engine.sessionState.value
        assertEquals(800, ui.overallLive.sent)
        assertTrue(history.batches.size > 1)
        val stored = linkedMapOf<Int, IntermediateIntervalReport>()
        history.batches.forEach { report ->
            report.intervals.forEach { stored[it.index] = it }
            assertEquals(report.overall.sent, stored.values.sumOf { it.aggregate.sent })
        }
        assertEquals((1..400).toList(), stored.keys.toList())
        assertEquals(100, ui.intervals.size)
        assertTrue(ui.timelineLive.size <= 180)
        assertEquals(800, ui.timelineLive.last().second)
    }

    @Test fun p95MergesActualRepliesAndKeepsOlderSamples() = runTest {
        val dist = RttDistribution()
        repeat(1000) { dist.add(600.0) }
        repeat(4096) { dist.add(10.0) }
        assertEquals(600.0, dist.p95()!!, 0.0)
        val engine = engine(Probes { i, host ->
            val ok = host == "a.net" || i == 2
            PingProbeResult(host, ok, if (host == "a.net") 10.0 else if (ok) 500.0 else null)
        })
        engine.startSession(profile.copy(hosts = listOf("a.net", "b.net"), durationSeconds = 99))
        advanceUntilIdle()
        assertEquals(10.0, engine.sessionState.value.overallLive.p95RttMs!!, 0.0)
    }
}
