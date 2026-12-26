package com.contest.net.network

import com.contest.net.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

interface SessionHistory {
    /** Each batch and its matching summary are committed together. */
    suspend fun store(report: TestSessionReport, finished: Boolean)
}

private class Window(hosts: List<String>, period: Long) {
    val byHost = hosts.associateWith { HostAccumulator(it, period) }
    val distribution = RttDistribution()
    fun add(result: PingProbeResult, sentAt: Long): OutageEvent? {
        result.rttMs?.takeIf { result.success }?.let(distribution::add)
        return byHost.getValue(result.host).record(result, sentAt)
    }
    fun snapshots(now: Long) = byHost.values.map { it.snapshot(now) }
    fun aggregate(hosts: List<HostStatsSnapshot>) =
        AggregateStats.fromHosts(hosts, p95Override = distribution.p95())
}

private data class Round(
    val sentMs: Long,
    val label: String,
    val handle: Long?,
    val results: List<Deferred<PingProbeResult>>
)

class PingSessionEngine(
    private val pingRunner: PingRunner,
    private val networkMonitor: SessionNetwork,
    private val historyRepository: SessionHistory,
    private val onLoss: (Int) -> Unit = {},
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private val state = MutableStateFlow(LiveSessionState())
    val sessionState: StateFlow<LiveSessionState> = state.asStateFlow()
    @Volatile private var active = false
    @Volatile private var reason: String? = null
    fun isRunning() = active

    @Synchronized
    fun startSession(profile: TestProfile, onFinished: () -> Unit = {}): Boolean {
        if (active) return false
        val hosts = profile.hosts.map(HostValidator::normalize).distinctBy { it.lowercase() }
        if (hosts.isEmpty() || hosts.any { !HostValidator.isValid(it) }) {
            state.value = LiveSessionState(status = SessionStatus.STOPPED, error = "Проверьте адреса профиля")
            return false
        }
        val p = ProfileLimits.normalize(profile.copy(hosts = hosts))
        val selected = networkMonitor.state.value.selectedNetworkHandle
        active = true
        reason = null
        state.value = LiveSessionState(
            status = SessionStatus.RUNNING, activeProfile = p,
            plannedDurationSeconds = if (p.unlimitedDuration) 0 else p.durationSeconds,
            unlimitedDuration = p.unlimitedDuration, nextSnapshotInSeconds = p.intervalSeconds,
            perHostLive = hosts.map { HostStatsSnapshot(it) }
        )
        scope.launch {
            try {
                runSession(p, selected)
            } catch (e: CancellationException) {
                state.value = state.value.copy(status = SessionStatus.STOPPED)
                throw e
            } catch (e: Exception) {
                state.value = state.value.copy(status = SessionStatus.STOPPED,
                    error = "Ошибка замера: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                try {
                    networkMonitor.clearProcessBinding()
                } finally {
                    synchronized(this@PingSessionEngine) { active = false }
                    onFinished()
                }
            }
        }
        return true
    }

    @Synchronized
    fun stopSession(cause: String = "Остановлен вручную") {
        if (active && reason == null) reason = cause
    }

    @Synchronized
    fun resetToIdle() {
        if (!active) state.value = LiveSessionState(networkLabel = networkMonitor.state.value.displayLabel)
    }

    private suspend fun runSession(p: TestProfile, selected: Long?) = coroutineScope {
        networkMonitor.refreshTelemetry()
        val initial = networkMonitor.state.value
        val id = UUID.randomUUID().toString()
        val startedAt = System.currentTimeMillis()
        val start = clock()
        val duration = if (p.unlimitedDuration) Long.MAX_VALUE else p.durationSeconds * 1000L
        val total = Window(p.hosts, p.pingPeriodMs)
        var interval = Window(p.hosts, p.pingPeriodMs)
        val recent = p.hosts.associateWith { ArrayDeque<Double?>() }
        val pending = ArrayDeque<Round>()
        val chart = mutableListOf<TimelinePoint>()
        val visible = ArrayDeque<IntermediateIntervalReport>()
        val unsaved = mutableListOf<IntermediateIntervalReport>()
        val outages = mutableListOf<OutageEvent>()
        val networks = mutableListOf(initial.detailedLabel)
        var lastNetwork = initial.activeInterface?.networkHandle
        var lastLabel = initial.displayLabel
        var changedFrom: String? = null
        var from = 0
        var intervalNo = 0
        var cancelled = 0
        var nextProbe = 0L
        var nextTelemetry = 3000L
        var nextCheckpoint = 15000L
        var nextPublish = 0L
        var lastSecond = 0
        var sent = 0
        var received = 0
        var rttSum = 0.0
        val pinned = initial.activeInterface?.takeIf { selected != null && it.networkHandle == selected }
        if (selected != null && (pinned?.interfaceName == null || !networkMonitor.bind(selected))) {
            stopSession("Не удалось привязаться к выбранной сети")
        }

        fun flushPoint() {
            if (sent == 0) return
            chart.add(TimelinePoint(lastSecond, if (received == 0) null else rttSum / received,
                (sent - received) * 100.0 / sent, received))
            if (chart.size >= MAX_POINTS * 2) {
                val compact = downsampleTimeline(chart, MAX_POINTS)
                chart.clear()
                chart.addAll(compact)
            }
            sent = 0
            received = 0
            rttSum = 0.0
        }

        fun intervalSnapshot(end: Int): IntermediateIntervalReport? {
            if (interval.byHost.values.none { it.sent > 0 }) return null
            val hosts = interval.snapshots(startedAt + end * 1000L)
            return IntermediateIntervalReport(intervalNo + 1, from, end,
                startedAt + end * 1000L, lastLabel, changedFrom, interval.aggregate(hosts), hosts)
        }

        fun closeInterval(end: Int) {
            intervalSnapshot(end)?.let { item ->
                intervalNo++
                unsaved.add(item)
                visible.addFirst(item)
                if (visible.size > 100) visible.removeLast()
                changedFrom = null
                interval = Window(p.hosts, p.pingPeriodMs)
            }
            from = end
        }

        fun applyRound(round: Round, results: List<PingProbeResult>) {
            val sec = (round.sentMs / 1000).toInt()
            if (lastSecond != sec + 1) flushPoint()
            lastSecond = sec + 1
            if (sec >= from + p.intervalSeconds) {
                closeInterval(from + p.intervalSeconds)
                from = sec / p.intervalSeconds * p.intervalSeconds
            }
            if (round.handle != lastNetwork) {
                changedFrom = changedFrom ?: lastLabel
                lastNetwork = round.handle
                networks.add(round.label)
                if (networks.size > 40) networks.removeAt(1)
            }
            lastLabel = round.label
            for (r in results) {
                if (r.bindingFailed) {
                    stopSession(r.errorReason ?: "Ошибка привязки к сети")
                    cancelled++
                    continue
                }
                val at = startedAt + round.sentMs
                total.add(r, at)?.let(outages::add)
                interval.add(r, at)
                sent++
                if (r.success) {
                    received++
                    rttSum += r.rttMs ?: 0.0
                } else onLoss(total.byHost.getValue(r.host).currentConsecutiveLosses)
                val deque = recent.getValue(r.host)
                if (deque.size == 32) deque.removeFirst()
                deque.addLast(r.rttMs)
            }
        }

        suspend fun publish(ms: Long, final: Boolean) {
            val seconds = (ms / 1000).toInt()
            val now = startedAt + ms
            val hosts = total.snapshots(now)
            val stats = total.aggregate(hosts)
            val livePoints = if (sent == 0) chart else chart + TimelinePoint(lastSecond,
                if (received == 0) null else rttSum / received, (sent - received) * 100.0 / sent, received)
            val points = downsampleTimeline(livePoints, MAX_POINTS)
            val stop = reason
            val report = if (final || ms >= nextCheckpoint) {
                // Upsert the current partial interval under its eventual index, without resetting it.
                val partial = if (final) null else intervalSnapshot(maxOf(lastSecond, seconds))
                val r = TestSessionReport(
                    id = id, profileId = p.id, profileName = p.name, hosts = p.hosts,
                    plannedDurationSeconds = if (p.unlimitedDuration) seconds else p.durationSeconds,
                    unlimitedDuration = p.unlimitedDuration, actualDurationSeconds = seconds,
                    intervalSeconds = p.intervalSeconds, packetSizeBytes = p.packetSizeBytes,
                    startedAtMillis = startedAt, finishedAtMillis = now, wasStoppedEarly = stop != null || !final,
                    networkSummary = networks.joinToString(" → "), overall = stats,
                    perHostFinal = hosts, intervals = if (partial == null) unsaved.toList() else unsaved + partial,
                    outages = outages.toList(),
                    timeline = points, stopReason = if (final) stop else "Прерван · восстановлено из сохранения",
                    cancelledProbes = cancelled, intervalCount = partial?.index ?: intervalNo,
                    outageTotal = stats.outageCount, pooledP95 = true
                )
                if (stats.sent > 0 || intervalNo > 0) {
                    historyRepository.store(r, final)
                    unsaved.clear()
                    outages.clear()
                }
                nextCheckpoint = ms + 15000
                r.copy(intervals = emptyList(), outages = emptyList())
            } else null
            val remaining = p.intervalSeconds - seconds % p.intervalSeconds
            state.value = state.value.copy(
                status = if (!final) SessionStatus.RUNNING else if (stop != null) SessionStatus.STOPPED
                    else SessionStatus.COMPLETED,
                elapsedSeconds = seconds,
                nextSnapshotInSeconds = if (final) 0 else if (p.unlimitedDuration) remaining
                    else minOf(remaining, p.durationSeconds - seconds),
                networkLabel = networkMonitor.state.value.displayLabel,
                overallLive = stats, perHostLive = hosts, timelineLive = points,
                recentRttHistory = recent.mapValues { it.value.toList() },
                intervals = visible.toList(), intervalCount = intervalNo,
                pendingProbes = pending.size * p.hosts.size,
                finalReport = if (final) report else null
            )
        }

        // Only this loop updates statistics. Concurrent probes are consumed in send order.
        while (isActive) {
            val ms = (clock() - start).coerceAtLeast(0)
            if (ms >= nextTelemetry) {
                networkMonitor.refreshTelemetry()
                nextTelemetry = ms + 3000
            }
            val net = networkMonitor.state.value
            if (selected != null && (net.selectedNetworkHandle != selected ||
                    net.activeInterface?.interfaceName != pinned?.interfaceName)) {
                stopSession("Выбранная сеть отключена")
            }
            if (ms < duration && reason == null && ms >= nextProbe) {
                val iface = pinned?.interfaceName ?: if (net.defaultNetworkHandle == null)
                    net.activeInterface?.interfaceName else null
                pending.addLast(Round(ms, net.displayLabel, net.activeInterface?.networkHandle,
                    p.hosts.map { host ->
                        async {
                            withTimeoutOrNull(p.pingTimeoutSeconds * 1000L) {
                                pingRunner.pingOnce(host, p.pingTimeoutSeconds, iface, p.packetSizeBytes)
                            } ?: PingProbeResult(host, false, null, "Таймаут")
                        }
                    }))
                nextProbe = (ms / p.pingPeriodMs + 1) * p.pingPeriodMs
            }
            var updated = false
            while (pending.isNotEmpty()) {
                val round = pending.first()
                if (reason == null && round.results.any { !it.isCompleted }) break
                pending.removeFirst()
                val results = round.results.mapNotNull {
                    if (it.isCompleted) it.await()
                    else { it.cancel(); cancelled++; null }
                }
                applyRound(round, results)
                updated = true
            }
            if (reason != null || (ms >= duration && pending.isEmpty())) break
            if (updated || ms >= nextPublish) {
                publish(minOf(ms, duration), false)
                nextPublish = ms + 500
            }
            delay(minOf(100L, (nextProbe - ms).takeIf { it > 0 } ?: 100L))
        }
        val elapsed = (clock() - start).coerceIn(0, duration)
        flushPoint()
        closeInterval(maxOf(lastSecond, ((elapsed + 999) / 1000).toInt()))
        total.byHost.values.forEach { it.finalizeOutages(startedAt + elapsed)?.let(outages::add) }
        publish(elapsed, true)
    }

    companion object {
        private const val MAX_POINTS = 180

        internal fun downsampleTimeline(points: List<TimelinePoint>, maxPoints: Int): List<TimelinePoint> {
            require(maxPoints > 0)
            if (points.size <= maxPoints) return points.toList()
            return List(maxPoints) { i ->
                val slice = points.subList(i * points.size / maxPoints, (i + 1) * points.size / maxPoints)
                val count = slice.sumOf { it.samples }
                TimelinePoint(slice.last().second,
                    if (count == 0) null else slice.sumOf { (it.avgRttMs ?: 0.0) * it.samples } / count,
                    slice.maxOf { it.lossPercent }, count)
            }
        }
    }
}
