package com.contest.net.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class TestProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val hosts: List<String>,
    val durationSeconds: Int = 60,
    val unlimitedDuration: Boolean = false,
    val intervalSeconds: Int = 10,
    val pingPeriodMs: Long = 1000L,
    val pingTimeoutSeconds: Int = 2,
    val packetSizeBytes: Int = 56,
    val createdAtMillis: Long = System.currentTimeMillis()
)

object ProfileLimits {
    fun intervalRange(unlimited: Boolean, duration: Int) =
        2..(if (unlimited) 3600 else duration.coerceIn(5, 86400))

    fun normalize(p: TestProfile): TestProfile = p.copy(
        durationSeconds = p.durationSeconds.coerceIn(5, 86400),
        intervalSeconds = p.intervalSeconds.coerceIn(intervalRange(p.unlimitedDuration, p.durationSeconds)),
        pingPeriodMs = p.pingPeriodMs.coerceIn(500L, 10_000L),
        pingTimeoutSeconds = p.pingTimeoutSeconds.coerceIn(1, 10),
        packetSizeBytes = p.packetSizeBytes.coerceIn(8, 8192)
    )
}

@Serializable
data class AppSettings(
    val keepScreenOn: Boolean = true,
    val vibrateOnLoss: Boolean = false,
    val soundOnLoss: Boolean = false,
    val alertConsecutiveLosses: Int = 2
)

@Serializable
enum class NetworkTransportType(val displayName: String, val shortCode: String) {
    ETHERNET("USB Ethernet", "USB ETH"),
    WIFI("Wi-Fi", "WI-FI"),
    CELLULAR("Мобильная сеть", "МОБ"),
    VPN("VPN", "VPN"),
    OTHER("Сеть", "NET"),
    NONE("Нет сети", "OFFLINE")
}

data class NetworkInterfaceInfo(
    val networkHandle: Long,
    val transport: NetworkTransportType,
    val interfaceName: String?,
    val ipAddress: String?,
    val cidrPrefix: Int? = null,
    val gateway: String? = null,
    val dnsServers: List<String> = emptyList(),
    val signalDbm: Int? = null,
    val linkSpeedMbps: Int? = null,
    val frequencyBand: String? = null,
    val cellularTech: String? = null,
    val isDefault: Boolean,
    val isValidated: Boolean
) {
    val compactLabel: String
        get() = buildString {
            append(
                if (transport == NetworkTransportType.CELLULAR && !cellularTech.isNullOrBlank()) {
                    cellularTech
                } else {
                    transport.shortCode
                }
            )
            if (signalDbm != null) {
                append(" ")
                append(signalDbm)
                append("dBm")
            } else if (!interfaceName.isNullOrBlank()) {
                append(" · ")
                append(interfaceName)
            }
        }

    val telemetrySummary: String
        get() = buildList {
            if (transport == NetworkTransportType.WIFI) {
                frequencyBand?.let { add(it) }
                signalDbm?.let { add("$it дБм") }
                linkSpeedMbps?.let { add("$it Мбит/с") }
            } else if (transport == NetworkTransportType.CELLULAR) {
                cellularTech?.let { add(it) }
                signalDbm?.let { add("$it дБм") }
            } else if (transport == NetworkTransportType.ETHERNET) {
                interfaceName?.let { add(it) }
                linkSpeedMbps?.let { add("$it Мбит/с") }
            }
            if (!ipAddress.isNullOrBlank()) {
                add(if (cidrPrefix != null) "$ipAddress/$cidrPrefix" else ipAddress)
            }
            if (!gateway.isNullOrBlank()) {
                add("GW $gateway")
            }
            if (dnsServers.isNotEmpty()) {
                add("DNS ${dnsServers.take(2).joinToString(",")}")
            }
        }.joinToString(" · ")

    val detailedLabel: String
        get() = buildString {
            append(transport.displayName)
            val meta = buildList {
                if (transport == NetworkTransportType.CELLULAR && !cellularTech.isNullOrBlank()) add(cellularTech)
                if (transport == NetworkTransportType.WIFI && !frequencyBand.isNullOrBlank()) add(frequencyBand)
                if (signalDbm != null) add("$signalDbm дБм")
                if (linkSpeedMbps != null) add("$linkSpeedMbps Мбит/с")
                if (!interfaceName.isNullOrBlank()) add(interfaceName)
                if (!ipAddress.isNullOrBlank()) {
                    add(if (cidrPrefix != null) "$ipAddress/$cidrPrefix" else ipAddress)
                }
                if (!gateway.isNullOrBlank()) add("GW $gateway")
            }
            if (meta.isNotEmpty()) {
                append(" (")
                append(meta.joinToString(", "))
                append(")")
            }
        }
}

@Serializable
data class OutageEvent(
    val host: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val lostPackets: Int,
    val durationSeconds: Int
)

@Serializable
data class TimelinePoint(
    val second: Int,
    val avgRttMs: Double? = null,
    val lossPercent: Double = 0.0,
    val samples: Int = if (avgRttMs == null) 0 else 1
)

@Serializable
data class HostStatsSnapshot(
    val host: String,
    val sent: Int = 0,
    val received: Int = 0,
    val minRttMs: Double? = null,
    val avgRttMs: Double? = null,
    val maxRttMs: Double? = null,
    val p95RttMs: Double? = null,
    val jitterMs: Double? = null,
    val lastRttMs: Double? = null,
    val lastError: String? = null,
    val outageCount: Int = 0,
    val maxOutageSeconds: Int = 0,
    val totalDowntimeSeconds: Int = 0
) {
    val lost: Int
        get() = (sent - received).coerceAtLeast(0)

    val receivedPercent: Double
        get() = if (sent > 0) (received.toDouble() * 100.0) / sent else 0.0

    val lossPercent: Double
        get() = if (sent > 0) (lost.toDouble() * 100.0) / sent else 0.0
}

@Serializable
data class AggregateStats(
    val sent: Int = 0,
    val received: Int = 0,
    val minRttMs: Double? = null,
    val avgRttMs: Double? = null,
    val maxRttMs: Double? = null,
    val p95RttMs: Double? = null,
    val jitterMs: Double? = null,
    val outageCount: Int = 0,
    val maxOutageSeconds: Int = 0,
    val totalDowntimeSeconds: Int = 0
) {
    val lost: Int
        get() = (sent - received).coerceAtLeast(0)

    val receivedPercent: Double
        get() = if (sent > 0) (received.toDouble() * 100.0) / sent else 0.0

    val lossPercent: Double
        get() = if (sent > 0) (lost.toDouble() * 100.0) / sent else 0.0

    companion object {
        fun fromHosts(
            hosts: List<HostStatsSnapshot>,
            p95Override: Double? = null,
            jitterOverride: Double? = null
        ): AggregateStats {
            val totalSent = hosts.sumOf { it.sent }
            val totalReceived = hosts.sumOf { it.received }
            val mins = hosts.mapNotNull { it.minRttMs }
            val maxs = hosts.mapNotNull { it.maxRttMs }
            val p95s = hosts.mapNotNull { it.p95RttMs }
            val jitters = hosts.mapNotNull { it.jitterMs }
            var weightedRttSum = 0.0
            var rttCount = 0
            for (h in hosts) {
                val avg = h.avgRttMs
                if (avg != null && h.received > 0) {
                    weightedRttSum += avg * h.received
                    rttCount += h.received
                }
            }
            return AggregateStats(
                sent = totalSent,
                received = totalReceived,
                minRttMs = mins.minOrNull(),
                avgRttMs = if (rttCount > 0) weightedRttSum / rttCount else null,
                maxRttMs = maxs.maxOrNull(),
                p95RttMs = p95Override ?: p95s.maxOrNull(),
                jitterMs = jitterOverride ?: if (jitters.isNotEmpty()) jitters.average() else null,
                outageCount = hosts.sumOf { it.outageCount },
                maxOutageSeconds = hosts.maxOfOrNull { it.maxOutageSeconds } ?: 0,
                totalDowntimeSeconds = hosts.maxOfOrNull { it.totalDowntimeSeconds } ?: 0
            )
        }
    }
}

@Serializable
data class IntermediateIntervalReport(
    val index: Int,
    val fromSecond: Int,
    val toSecond: Int,
    val timestampMillis: Long,
    val networkLabel: String,
    val networkChangedFrom: String? = null,
    val aggregate: AggregateStats,
    val perHost: List<HostStatsSnapshot>
)

@Serializable
data class TestSessionReport(
    val id: String = UUID.randomUUID().toString(),
    val profileId: String,
    val profileName: String,
    val hosts: List<String>,
    val plannedDurationSeconds: Int,
    val unlimitedDuration: Boolean = false,
    val actualDurationSeconds: Int,
    val intervalSeconds: Int,
    val packetSizeBytes: Int = 56,
    val startedAtMillis: Long,
    val finishedAtMillis: Long,
    val wasStoppedEarly: Boolean,
    val networkSummary: String,
    val overall: AggregateStats,
    val perHostFinal: List<HostStatsSnapshot>,
    val intervals: List<IntermediateIntervalReport>,
    val outages: List<OutageEvent> = emptyList(),
    val timeline: List<TimelinePoint> = emptyList(),
    val stopReason: String? = null,
    val cancelledProbes: Int = 0,
    val intervalCount: Int = intervals.size,
    val outageTotal: Int = outages.size,
    val pooledP95: Boolean = false
) {
    val statusLabel get() = stopReason ?: if (wasStoppedEarly) "Остановлен вручную" else "Завершён"
    val p95Label get() = if (pooledP95) "P95" else "Макс. P95 по адресам"
}

enum class SessionStatus {
    IDLE,
    RUNNING,
    COMPLETED,
    STOPPED
}

data class LiveSessionState(
    val status: SessionStatus = SessionStatus.IDLE,
    val activeProfile: TestProfile? = null,
    val elapsedSeconds: Int = 0,
    val plannedDurationSeconds: Int = 0,
    val unlimitedDuration: Boolean = false,
    val nextSnapshotInSeconds: Int = 0,
    val networkLabel: String = "",
    val overallLive: AggregateStats = AggregateStats(),
    val perHostLive: List<HostStatsSnapshot> = emptyList(),
    val recentRttHistory: Map<String, List<Double?>> = emptyMap(),
    val timelineLive: List<TimelinePoint> = emptyList(),
    val intervals: List<IntermediateIntervalReport> = emptyList(),
    val outages: List<OutageEvent> = emptyList(),
    val intervalCount: Int = 0,
    val pendingProbes: Int = 0,
    val error: String? = null,
    val finalReport: TestSessionReport? = null
)

enum class QualityVerdict(val label: String) {
    EXCELLENT("ОТЛИЧНО"),
    GOOD("ХОРОШО"),
    DEGRADED("НЕСТАБИЛЬНО"),
    CRITICAL("КРИТИЧНО"),
    NO_DATA("НЕТ ДАННЫХ");

    companion object {
        fun evaluate(stats: AggregateStats): QualityVerdict {
            if (stats.sent == 0) return NO_DATA
            val loss = stats.lossPercent
            val avg = stats.avgRttMs
            val jitter = stats.jitterMs
            return when {
                stats.received == 0 || loss >= 15.0 -> CRITICAL
                loss >= 3.0 || (avg != null && avg >= 200.0) || (jitter != null && jitter >= 50.0) -> DEGRADED
                loss > 0.0 || (avg != null && avg >= 80.0) || (jitter != null && jitter >= 20.0) -> GOOD
                else -> EXCELLENT
            }
        }
    }
}
