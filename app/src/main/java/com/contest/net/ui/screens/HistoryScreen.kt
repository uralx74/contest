package com.contest.net.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import com.contest.net.data.IntermediateIntervalReport
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.contest.net.data.QualityVerdict
import com.contest.net.data.ReportFormatter
import com.contest.net.data.TestSessionReport
import com.contest.net.ui.components.QualityBadge
import com.contest.net.ui.components.SectionLabel
import com.contest.net.ui.components.SessionTimelineChart
import com.contest.net.ui.components.TechPanel
import com.contest.net.ui.components.deliveryColor
import com.contest.net.ui.components.lossColor
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.MonoSmall
import com.contest.net.ui.theme.TechColors

@Composable
fun HistoryScreen(
    reports: List<TestSessionReport>,
    loadPage: suspend (String, Int, Int) -> List<IntermediateIntervalReport>,
    onCopyReport: (TestSessionReport) -> Unit,
    onShareReport: (TestSessionReport) -> Unit,
    onExportCsv: (TestSessionReport) -> Unit,
    onDeleteReport: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Очистить историю?") },
        text = { Text("Будут удалены все сохранённые отчёты (${reports.size}).") },
        confirmButton = { TextButton(onClick = { confirm = false; onClearAll() }) { Text("Удалить все") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } }
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "history_header") {
            SectionLabel(
                text = "История замеров (${reports.size})",
                trailing = {
                    if (reports.isNotEmpty()) {
                        Text(
                            text = "ОЧИСТИТЬ",
                            style = MonoMicro,
                            color = TechColors.CrimsonAlert,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { confirm = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            )
        }

        if (reports.isEmpty()) {
            item(key = "empty_history") {
                TechPanel {
                    Text(
                        text = "Журнал пуст",
                        style = MaterialTheme.typography.titleSmall,
                        color = TechColors.TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Завершённые тесты с общими и промежуточными итогами будут автоматически сохраняться здесь.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TechColors.TextSecondary
                    )
                }
            }
        } else {
            items(reports, key = { it.id }) { report ->
                HistoryReportCard(
                    report = report,
                    loadPage = loadPage,
                    onCopy = { onCopyReport(report) },
                    onShare = { onShareReport(report) },
                    onExportCsv = { onExportCsv(report) },
                    onDelete = { onDeleteReport(report.id) }
                )
            }
        }
    }
}

@Composable
private fun HistoryReportCard(
    report: TestSessionReport,
    loadPage: suspend (String, Int, Int) -> List<IntermediateIntervalReport>,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onExportCsv: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember(report.id) { mutableStateOf(false) }
    val verdict = QualityVerdict.evaluate(report.overall)

    TechPanel(contentPadding = 12.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report.profileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TechColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${ReportFormatter.formatTimestamp(report.startedAtMillis)} · ${ReportFormatter.formatDurationHuman(report.actualDurationSeconds)}",
                    style = MonoMicro,
                    color = TechColors.TextMuted
                )
            }
            Spacer(Modifier.width(8.dp))
            QualityBadge(verdict = verdict)
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = TechColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = report.networkSummary,
            style = MonoMicro,
            color = TechColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(TechColors.SurfaceElevated)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Отпр ${report.overall.sent} шт",
                style = MonoSmall,
                color = TechColors.TextPrimary
            )
            Text(
                text = "Получ ${report.overall.received} шт (${ReportFormatter.formatPercent(report.overall.receivedPercent)})",
                style = MonoSmall,
                color = deliveryColor(report.overall.receivedPercent, report.overall.sent)
            )
            Text(
                text = "Avg ${ReportFormatter.formatRtt(report.overall.avgRttMs)}",
                style = MonoMicro,
                color = TechColors.CyanAccent
            )
        }

        if (expanded) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${report.p95Label}: ${ReportFormatter.formatRtt(report.overall.p95RttMs)} · Jitter: ${ReportFormatter.formatRtt(report.overall.jitterMs)}",
                    style = MonoMicro,
                    color = TechColors.TextSecondary
                )
                if (report.overall.outageCount > 0) {
                    Text(
                        text = "Разрывов: ${report.overall.outageCount}",
                        style = MonoMicro,
                        color = TechColors.CrimsonAlert
                    )
                }
            }

            if (report.timeline.size >= 2) {
                Spacer(Modifier.height(8.dp))
                SessionTimelineChart(points = report.timeline, height = 74.dp)
            }

            Spacer(Modifier.height(10.dp))
            Text(text = "ОБЩИЙ ИТОГ ПО УЗЛАМ", style = MonoMicro, color = TechColors.TextMuted)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                report.perHostFinal.forEach { h ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = h.host,
                            style = MonoSmall,
                            color = TechColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${h.received}/${h.sent} (${ReportFormatter.formatPercent(h.receivedPercent)}) · ${ReportFormatter.formatRtt(h.avgRttMs)}",
                            style = MonoSmall,
                            color = deliveryColor(h.receivedPercent, h.sent)
                        )
                    }
                }
            }

            Text(report.statusLabel + if (report.cancelledProbes > 0) " · отменено ${report.cancelledProbes}" else "",
                style = MonoMicro, color = TechColors.TextSecondary)
            if (report.intervalCount > 0) {
                var offset by remember { mutableIntStateOf(0) }
                var page by remember { mutableStateOf<List<IntermediateIntervalReport>>(emptyList()) }
                var failed by remember { mutableStateOf(false) }
                LaunchedEffect(report.id, offset) {
                    page = emptyList()
                    failed = false
                    try {
                        page = loadPage(report.id, offset, 25)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) { failed = true }
                }
                if (failed) Text("Ошибка чтения срезов", color = TechColors.CrimsonAlert)
                if (report.intervalCount > 25) Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { offset -= 25 }, enabled = offset > 0) { Text("Назад") }
                    Text("${offset + 1}–${minOf(offset + 25, report.intervalCount)}", style = MonoMicro)
                    TextButton(onClick = { offset += 25 }, enabled = offset + 25 < report.intervalCount) { Text("Далее") }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ПРОМЕЖУТОЧНЫЕ ИТОГИ (${report.intervalCount})",
                    style = MonoMicro,
                    color = TechColors.TextMuted
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    page.forEach { iv ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(5.dp))
                                .background(TechColors.BgObsidian)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "#${iv.index} ${ReportFormatter.formatDuration(iv.fromSecond)}–${ReportFormatter.formatDuration(iv.toSecond)}",
                                style = MonoMicro,
                                color = TechColors.CyanAccent
                            )
                            Text(
                                text = "${iv.aggregate.received}/${iv.aggregate.sent} шт (${ReportFormatter.formatPercent(iv.aggregate.receivedPercent)})",
                                style = MonoMicro,
                                color = deliveryColor(iv.aggregate.receivedPercent, iv.aggregate.sent)
                            )
                            Text(
                                text = "Пот. ${ReportFormatter.formatPercent(iv.aggregate.lossPercent)}",
                                style = MonoMicro,
                                color = lossColor(iv.aggregate.lossPercent, iv.aggregate.sent)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TechColors.BorderStrong)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = TechColors.TextPrimary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ТЕКСТ", style = MonoMicro, color = TechColors.TextPrimary)
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TechColors.CyanAccent)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = TechColors.CyanAccent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ОТПР.", style = MonoMicro, color = TechColors.CyanAccent)
                }
                OutlinedButton(
                    onClick = onExportCsv,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TechColors.EmeraldOk)
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, tint = TechColors.EmeraldOk, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV", style = MonoMicro, color = TechColors.EmeraldOk)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Удалить отчёт",
                        tint = TechColors.CrimsonAlert,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
