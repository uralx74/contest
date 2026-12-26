package com.contest.net.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.contest.net.data.HostStatsSnapshot
import com.contest.net.data.IntermediateIntervalReport
import com.contest.net.data.LiveSessionState
import com.contest.net.data.QualityVerdict
import com.contest.net.data.ReportFormatter
import com.contest.net.data.SessionStatus
import com.contest.net.data.TestProfile
import com.contest.net.data.TestSessionReport
import com.contest.net.network.NetworkState
import com.contest.net.ui.components.QualityBadge
import com.contest.net.ui.components.SectionLabel
import com.contest.net.ui.components.SessionTimelineChart
import com.contest.net.ui.components.SparklineChart
import com.contest.net.ui.components.TechPanel
import com.contest.net.ui.components.TelemetryStatTile
import com.contest.net.ui.components.deliveryColor
import com.contest.net.ui.components.lossColor
import com.contest.net.ui.theme.MonoMetricLarge
import com.contest.net.ui.theme.MonoMetricMedium
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.MonoSmall
import com.contest.net.ui.theme.TechColors
import java.util.Locale

@Composable
fun MonitorScreen(
    profiles: List<TestProfile>,
    selectedProfile: TestProfile?,
    networkState: NetworkState,
    sessionState: LiveSessionState,
    onSelectProfile: (String) -> Unit,
    onEditProfile: (TestProfile) -> Unit,
    onCreateProfile: () -> Unit,
    onOpenNetworkSheet: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCopyReport: (TestSessionReport) -> Unit,
    onShareReport: (TestSessionReport) -> Unit,
    onExportCsv: (TestSessionReport) -> Unit
) {
    val isRunning = sessionState.status == SessionStatus.RUNNING
    val isFinished = sessionState.status == SessionStatus.COMPLETED || sessionState.status == SessionStatus.STOPPED
    val displayedProfile = if (isRunning) sessionState.activeProfile ?: selectedProfile else selectedProfile

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Live Link Telemetry Strip (Wi-Fi dBm/GHz/Mbps, LTE dBm, USB Ethernet IP/GW/DNS)
        val telemetryLine = networkState.telemetrySummary
        if (telemetryLine.isNotBlank()) {
            item(key = "link_telemetry") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TechColors.SurfaceCard)
                        .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenNetworkSheet)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = telemetryLine,
                        style = MonoMicro,
                        color = TechColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 1. Active Profile Selector Panel
        item(key = "profile_selector") {
            ProfileSelectorCard(
                profiles = profiles,
                selectedProfile = displayedProfile,
                enabled = !isRunning,
                onSelectProfile = onSelectProfile,
                onEditProfile = onEditProfile,
                onCreateProfile = onCreateProfile
            )
        }

        // 2. Command Control Panel (START / STOP + Progress)
        item(key = "command_control") {
            CommandControlPanel(
                profile = displayedProfile,
                sessionState = sessionState,
                onStart = onStart,
                onStop = onStop
            )
        }

        // 3. Overall Summary / Live Aggregate Telemetry
        if (sessionState.status != SessionStatus.IDLE) {
            item(key = "overall_summary") {
                OverallTelemetryCard(
                    sessionState = sessionState,
                    isFinished = isFinished,
                    onCopyReport = onCopyReport,
                    onShareReport = onShareReport,
                    onExportCsv = onExportCsv
                )
            }
        }

        // 4. Per-Host Telemetry Cards
        val hostSnapshots = when {
            sessionState.status != SessionStatus.IDLE -> sessionState.perHostLive
            displayedProfile != null -> displayedProfile.hosts.map { HostStatsSnapshot(host = it) }
            else -> emptyList()
        }

        if (hostSnapshots.isNotEmpty()) {
            item(key = "hosts_header") {
                val pktSize = sessionState.activeProfile?.packetSizeBytes ?: displayedProfile?.packetSizeBytes ?: 56
                SectionLabel(
                    text = "Узлы (${hostSnapshots.size})",
                    trailing = {
                        Text(
                            text = if (pktSize != 56) "PING -s $pktSize · ОТПР / ПОЛУЧ" else "PING · ОТПР / ПОЛУЧ",
                            style = MonoMicro,
                            color = TechColors.TextMuted
                        )
                    }
                )
            }
            items(hostSnapshots, key = { "host_${it.host}" }) { hostSnap ->
                HostTelemetryCard(
                    snapshot = hostSnap,
                    samples = sessionState.recentRttHistory[hostSnap.host].orEmpty(),
                    showLivePlaceholder = sessionState.status == SessionStatus.IDLE
                )
            }
        }

        // 5. Intermediate Intervals Log
        if (sessionState.intervals.isNotEmpty()) {
            item(key = "intervals_header") {
                Spacer(Modifier.height(2.dp))
                SectionLabel(
                    text = "Последние срезы (${sessionState.intervals.size} из ${sessionState.intervalCount})",
                    trailing = {
                        val stepSec = sessionState.activeProfile?.intervalSeconds
                            ?: displayedProfile?.intervalSeconds
                        if (stepSec != null) {
                            Text(
                                text = "ШАГ ${ReportFormatter.formatDurationHuman(stepSec)}",
                                style = MonoMicro,
                                color = TechColors.CyanAccent
                            )
                        }
                    }
                )
            }
            items(sessionState.intervals, key = { "interval_${it.index}_${it.timestampMillis}" }) { interval ->
                IntermediateIntervalCard(interval = interval)
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ProfileSelectorCard(
    profiles: List<TestProfile>,
    selectedProfile: TestProfile?,
    enabled: Boolean,
    onSelectProfile: (String) -> Unit,
    onEditProfile: (TestProfile) -> Unit,
    onCreateProfile: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    TechPanel(contentPadding = 12.dp) {
        SectionLabel(
            text = "Активный профиль",
            trailing = {
                if (selectedProfile != null && enabled) {
                    Text(
                        text = "ИЗМЕНИТЬ",
                        style = MonoMicro,
                        color = TechColors.CyanAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onEditProfile(selectedProfile) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        )
        Spacer(Modifier.height(8.dp))

        if (selectedProfile == null) {
            OutlinedButton(
                onClick = onCreateProfile,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, TechColors.CyanAccent)
            ) {
                Text("СОЗДАТЬ ПРОФИЛЬ", style = MonoSmall, color = TechColors.CyanAccent)
            }
        } else {
            val durLabel = if (selectedProfile.unlimitedDuration) {
                "∞ без лимита"
            } else {
                ReportFormatter.formatDurationHuman(selectedProfile.durationSeconds)
            }
            val sizeLabel = if (selectedProfile.packetSizeBytes != 56) {
                " · ${selectedProfile.packetSizeBytes}Б"
            } else {
                ""
            }

            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TechColors.SurfaceElevated)
                        .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable(enabled = enabled && profiles.size > 1) { menuExpanded = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedProfile.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = TechColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "${selectedProfile.hosts.size} адр. · Длит. $durLabel · Срез ${ReportFormatter.formatDurationHuman(selectedProfile.intervalSeconds)}$sizeLabel",
                            style = MonoMicro,
                            color = TechColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (enabled && profiles.size > 1) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Выбрать профиль",
                            tint = TechColors.TextSecondary
                        )
                    } else if (enabled) {
                        IconButton(
                            onClick = { onEditProfile(selectedProfile) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Редактировать",
                                tint = TechColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(TechColors.SurfaceElevated)
                ) {
                    profiles.forEach { profile ->
                        val pDur = if (profile.unlimitedDuration) "∞" else ReportFormatter.formatDurationHuman(profile.durationSeconds)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (profile.id == selectedProfile.id) {
                                            TechColors.CyanAccent
                                        } else {
                                            TechColors.TextPrimary
                                        }
                                    )
                                    Text(
                                        text = "${profile.hosts.size} адр. · $pDur / ${ReportFormatter.formatDurationHuman(profile.intervalSeconds)}",
                                        style = MonoMicro,
                                        color = TechColors.TextMuted
                                    )
                                }
                            },
                            onClick = {
                                onSelectProfile(profile.id)
                                menuExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandControlPanel(
    profile: TestProfile?,
    sessionState: LiveSessionState,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val isRunning = sessionState.status == SessionStatus.RUNNING
    val borderColor by animateColorAsState(
        targetValue = if (isRunning) TechColors.CyanAccent else TechColors.BorderSubtle,
        label = "cmd_border"
    )

    TechPanel(borderColor = borderColor) {
        if (isRunning) {
            val timerText = if (sessionState.unlimitedDuration) {
                "${ReportFormatter.formatDuration(sessionState.elapsedSeconds)} / ∞"
            } else {
                "${ReportFormatter.formatDuration(sessionState.elapsedSeconds)} / ${ReportFormatter.formatDuration(sessionState.plannedDurationSeconds)}"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(TechColors.CyanAccent)
                    )
                    Text(
                        text = if (sessionState.unlimitedDuration) "НЕПРЕРЫВНЫЙ ТЕСТ" else "ТЕСТИРОВАНИЕ",
                        style = MonoMicro,
                        color = TechColors.CyanAccent
                    )
                }
                Text(
                    text = timerText,
                    style = MonoMetricLarge,
                    color = TechColors.TextPrimary
                )
            }

            Spacer(Modifier.height(10.dp))
            if (sessionState.unlimitedDuration) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = TechColors.CyanAccent,
                    trackColor = TechColors.SurfaceElevated
                )
            } else {
                val progress = if (sessionState.plannedDurationSeconds > 0) {
                    (sessionState.elapsedSeconds.toFloat() / sessionState.plannedDurationSeconds.toFloat())
                        .coerceIn(0f, 1f)
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = TechColors.CyanAccent,
                    trackColor = TechColors.SurfaceElevated
                )
            }
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "След. срез через ${ReportFormatter.formatDurationHuman(sessionState.nextSnapshotInSeconds)}",
                    style = MonoMicro,
                    color = TechColors.TextSecondary
                )
                Text(
                    text = sessionState.networkLabel,
                    style = MonoMicro,
                    color = TechColors.TextMuted
                )
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TechColors.CrimsonDim,
                    contentColor = TechColors.CrimsonAlert
                ),
                border = BorderStroke(1.dp, TechColors.CrimsonAlert)
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("СТОП", style = MonoMetricMedium)
            }
        } else {
            Button(
                onClick = onStart,
                enabled = profile != null && profile.hosts.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TechColors.CyanAccent,
                    contentColor = TechColors.BgObsidian,
                    disabledContainerColor = TechColors.SurfaceElevated,
                    disabledContentColor = TechColors.TextMuted
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (sessionState.status == SessionStatus.IDLE) "ПУСК" else "ПОВТОРИТЬ ТЕСТ",
                    style = MonoMetricMedium
                )
            }
        }
    }
}

@Composable
private fun OverallTelemetryCard(
    sessionState: LiveSessionState,
    isFinished: Boolean,
    onCopyReport: (TestSessionReport) -> Unit,
    onShareReport: (TestSessionReport) -> Unit,
    onExportCsv: (TestSessionReport) -> Unit
) {
    val stats = sessionState.overallLive
    val verdict = QualityVerdict.evaluate(stats)
    val title = when (sessionState.status) {
        SessionStatus.RUNNING -> "Текущая сводка"
        SessionStatus.COMPLETED -> "Общий итог · Завершён"
        SessionStatus.STOPPED -> "Общий итог · Остановлен"
        SessionStatus.IDLE -> "Сводка"
    }

    TechPanel(
        borderColor = if (isFinished) TechColors.BorderStrong else TechColors.BorderSubtle
    ) {
        SectionLabel(
            text = title,
            trailing = { QualityBadge(verdict = verdict) }
        )
        sessionState.error?.let { Text(it, color = TechColors.CrimsonAlert, style = MonoSmall) }
        sessionState.finalReport?.let { report ->
            Text("${report.profileName} · ${report.statusLabel}", color = TechColors.TextSecondary, style = MonoSmall)
            if (report.cancelledProbes > 0) Text("Отменено запросов: ${report.cancelledProbes}", style = MonoMicro,
                color = TechColors.AmberWarn)
        }
        if (sessionState.pendingProbes > 0) Text("Ожидают обработки: ${sessionState.pendingProbes}",
            style = MonoMicro, color = TechColors.TextSecondary)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryStatTile(
                label = "Отправлено",
                value = "${stats.sent} шт",
                subValue = "100.0%",
                valueColor = TechColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            TelemetryStatTile(
                label = "Получено",
                value = "${stats.received} шт",
                subValue = ReportFormatter.formatPercent(stats.receivedPercent),
                valueColor = deliveryColor(stats.receivedPercent, stats.sent),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryStatTile(
                label = "Потери",
                value = "${stats.lost} шт",
                subValue = ReportFormatter.formatPercent(stats.lossPercent),
                valueColor = lossColor(stats.lossPercent, stats.sent),
                modifier = Modifier.weight(1f)
            )
            TelemetryStatTile(
                label = "RTT сред.",
                value = ReportFormatter.formatRtt(stats.avgRttMs),
                subValue = if (stats.minRttMs != null && stats.maxRttMs != null) {
                    "${String.format(Locale.US, "%.0f", stats.minRttMs)}–${String.format(Locale.US, "%.0f", stats.maxRttMs)} мс"
                } else {
                    "мин / макс"
                },
                valueColor = TechColors.CyanAccent,
                modifier = Modifier.weight(1f)
            )
        }

        // Jitter & P95 compact telemetry strip
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(TechColors.SurfaceElevated)
                .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "P95: ${ReportFormatter.formatRtt(stats.p95RttMs)}",
                style = MonoSmall,
                color = TechColors.TextPrimary
            )
            Text(
                text = "Jitter: ${ReportFormatter.formatRtt(stats.jitterMs)}",
                style = MonoSmall,
                color = if ((stats.jitterMs ?: 0.0) >= 30.0) TechColors.AmberWarn else TechColors.CyanAccent
            )
        }

        // Serial Outage / Downtime indicator
        val outageCount = maxOf(stats.outageCount, sessionState.outages.size)
        if (outageCount > 0) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(TechColors.CrimsonDim.copy(alpha = 0.7f))
                    .border(1.dp, TechColors.CrimsonAlert.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = TechColors.CrimsonAlert,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Разрывов: $outageCount · макс. ${ReportFormatter.formatDurationHuman(stats.maxOutageSeconds)} · простой ${ReportFormatter.formatDurationHuman(stats.totalDowntimeSeconds)}",
                    style = MonoMicro,
                    color = TechColors.CrimsonAlert,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Compact Session Timeline Chart (RTT curve + loss markers)
        val timeline = sessionState.finalReport?.timeline ?: sessionState.timelineLive
        if (timeline.size >= 2) {
            Spacer(Modifier.height(10.dp))
            SessionTimelineChart(points = timeline)
        }

        val report = sessionState.finalReport
        if (isFinished && report != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Сеть: ${report.networkSummary} · Факт. время: ${ReportFormatter.formatDurationHuman(report.actualDurationSeconds)}",
                style = MonoMicro,
                color = TechColors.TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { onCopyReport(report) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TechColors.BorderStrong)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = TechColors.TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("ТЕКСТ", style = MonoMicro, color = TechColors.TextPrimary)
                }
                OutlinedButton(
                    onClick = { onShareReport(report) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TechColors.CyanAccent)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = TechColors.CyanAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("ОТПР.", style = MonoMicro, color = TechColors.CyanAccent)
                }
                OutlinedButton(
                    onClick = { onExportCsv(report) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TechColors.EmeraldOk)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TableChart,
                        contentDescription = null,
                        tint = TechColors.EmeraldOk,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("CSV", style = MonoMicro, color = TechColors.EmeraldOk)
                }
            }
        }
    }
}

@Composable
private fun HostTelemetryCard(
    snapshot: HostStatsSnapshot,
    samples: List<Double?>,
    showLivePlaceholder: Boolean
) {
    TechPanel(contentPadding = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = snapshot.host,
                style = MonoMetricMedium,
                color = TechColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            val statusText = when {
                showLivePlaceholder -> "ГОТОВ"
                snapshot.lastRttMs != null -> ReportFormatter.formatRtt(snapshot.lastRttMs)
                snapshot.lastError != null -> snapshot.lastError
                else -> "ОЖИДАНИЕ"
            }
            val statusColor = when {
                showLivePlaceholder -> TechColors.TextMuted
                snapshot.lastRttMs != null -> TechColors.EmeraldOk
                snapshot.lastError != null -> TechColors.CrimsonAlert
                else -> TechColors.TextSecondary
            }
            Text(
                text = statusText,
                style = MonoMicro,
                color = statusColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(TechColors.SurfaceElevated)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        if (!showLivePlaceholder) {
            Spacer(Modifier.height(8.dp))
            SparklineChart(samples = samples, height = 22.dp)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Отпр: ${snapshot.sent} шт",
                    style = MonoSmall,
                    color = TechColors.TextSecondary
                )
                Text(
                    text = "Получ: ${snapshot.received} шт (${ReportFormatter.formatPercent(snapshot.receivedPercent)})",
                    style = MonoSmall,
                    color = deliveryColor(snapshot.receivedPercent, snapshot.sent)
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Потери: ${snapshot.lost} шт (${ReportFormatter.formatPercent(snapshot.lossPercent)})",
                    style = MonoMicro,
                    color = lossColor(snapshot.lossPercent, snapshot.sent)
                )
                Text(
                    text = "Avg ${ReportFormatter.formatRtt(snapshot.avgRttMs)} · J ${ReportFormatter.formatRtt(snapshot.jitterMs)}",
                    style = MonoMicro,
                    color = TechColors.TextMuted
                )
            }
        }
    }
}

@Composable
fun IntermediateIntervalCard(
    interval: IntermediateIntervalReport,
    initiallyExpanded: Boolean = true
) {
    var expanded by remember(interval.index) { mutableStateOf(initiallyExpanded) }
    val agg = interval.aggregate

    TechPanel(contentPadding = 12.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "#${interval.index}",
                    style = MonoMicro,
                    color = TechColors.CyanAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(TechColors.CyanDim)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text(
                    text = "${ReportFormatter.formatDuration(interval.fromSecond)}–${ReportFormatter.formatDuration(interval.toSecond)}",
                    style = MonoMetricMedium,
                    color = TechColors.TextPrimary
                )
                Text(
                    text = interval.networkLabel,
                    style = MonoMicro,
                    color = TechColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = ReportFormatter.formatTimeShort(interval.timestampMillis),
                    style = MonoMicro,
                    color = TechColors.TextMuted
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = TechColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (!interval.networkChangedFrom.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(5.dp))
                    .background(TechColors.AmberDim)
                    .border(1.dp, TechColors.AmberWarn.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = TechColors.AmberWarn,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "СМЕНА СЕТИ: ${interval.networkChangedFrom} -> ${interval.networkLabel}",
                    style = MonoMicro,
                    color = TechColors.AmberWarn,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(TechColors.SurfaceElevated)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Отпр ${agg.sent} шт",
                style = MonoSmall,
                color = TechColors.TextPrimary
            )
            Text(
                text = "Получ ${agg.received} шт (${ReportFormatter.formatPercent(agg.receivedPercent)})",
                style = MonoSmall,
                color = deliveryColor(agg.receivedPercent, agg.sent)
            )
            Text(
                text = "Пот. ${ReportFormatter.formatPercent(agg.lossPercent)}",
                style = MonoMicro,
                color = lossColor(agg.lossPercent, agg.sent)
            )
        }

        if (expanded && interval.perHost.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                interval.perHost.forEach { h ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = h.host,
                            style = MonoSmall,
                            color = TechColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${h.received}/${h.sent} (${ReportFormatter.formatPercent(h.receivedPercent)})",
                            style = MonoSmall,
                            color = deliveryColor(h.receivedPercent, h.sent)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = ReportFormatter.formatRtt(h.avgRttMs),
                            style = MonoMicro,
                            color = TechColors.TextMuted
                        )
                    }
                }
            }
        }
    }
}
