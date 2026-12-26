package com.contest.net.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportFormatter {

    fun formatDuration(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        val hours = s / 3600
        val mins = (s % 3600) / 60
        val secs = s % 60
        return when {
            hours > 0 -> String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
            else -> String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatDurationHuman(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return buildString {
            if (h > 0) append("${h}ч ")
            if (m > 0) append("${m}м ")
            if (sec > 0 || isEmpty()) append("${sec}с")
        }.trim()
    }

    fun formatPercent(value: Double): String =
        String.format(Locale.US, "%.1f%%", value)

    fun formatRtt(ms: Double?): String =
        if (ms == null) "—" else String.format(Locale.US, "%.1f мс", ms)

    fun formatMsPlain(ms: Double?): String =
        if (ms == null) "" else String.format(Locale.US, "%.2f", ms)

    fun formatTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatTimeShort(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun buildCsvFilename(report: TestSessionReport): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        val safeName = report.profileName
            .replace(Regex("[^A-Za-z0-9А-Яа-яЁё_-]"), "_")
            .take(24)
            .ifBlank { "profile" }
        return "ConTest_${safeName}_${sdf.format(Date(report.startedAtMillis))}.csv"
    }

    fun formatTextReport(report: TestSessionReport): String = buildString {
        writeText(report, this)
    }.trimEnd()

    fun writeText(
        report: TestSessionReport,
        sb: Appendable,
        intervals: Sequence<IntermediateIntervalReport> = report.intervals.asSequence(),
        outages: Sequence<OutageEvent> = report.outages.asSequence()
    ) {
        val verdict = QualityVerdict.evaluate(report.overall)
        val planLabel = if (report.unlimitedDuration) "∞ (без лимита)" else formatDurationHuman(report.plannedDurationSeconds)

        sb.appendLine("=== ConTest // Отчёт анализа связи ===")
        sb.appendLine("Профиль: ${report.profileName}")
        sb.appendLine("Статус: ${report.statusLabel} · Оценка: ${verdict.label}")
        if (report.cancelledProbes > 0) sb.appendLine("Отменено запросов: ${report.cancelledProbes}")
        sb.appendLine("Сеть: ${report.networkSummary}")
        sb.appendLine("Начало: ${formatTimestamp(report.startedAtMillis)}")
        sb.appendLine("Длительность: ${formatDurationHuman(report.actualDurationSeconds)} / план $planLabel · интервал ${formatDurationHuman(report.intervalSeconds)} · пакет ${report.packetSizeBytes} Б")
        sb.appendLine()
        sb.appendLine("--- ОБЩИЙ ИТОГ ---")
        sb.appendLine(
            "Отправлено: ${report.overall.sent} шт | " +
                "Получено: ${report.overall.received} шт (${formatPercent(report.overall.receivedPercent)}) | " +
                "Потери: ${report.overall.lost} шт (${formatPercent(report.overall.lossPercent)})"
        )
        sb.appendLine(
            "RTT: мин ${formatRtt(report.overall.minRttMs)} / " +
                "сред ${formatRtt(report.overall.avgRttMs)} / " +
                "${report.p95Label} ${formatRtt(report.overall.p95RttMs)} / " +
                "макс ${formatRtt(report.overall.maxRttMs)} · " +
                "Jitter: ${formatRtt(report.overall.jitterMs)}"
        )
        if (report.overall.outageCount > 0 || report.outageTotal > 0) {
            val count = maxOf(report.overall.outageCount, report.outageTotal)
            sb.appendLine(
                "Разрывы связи: $count · макс. простой ${formatDurationHuman(report.overall.maxOutageSeconds)} · " +
                    "всего простоя ${formatDurationHuman(report.overall.totalDowntimeSeconds)}"
            )
        }
        sb.appendLine()
        sb.appendLine("По адресам:")
        for (h in report.perHostFinal) {
            sb.appendLine(
                "  • ${h.host}: отпр ${h.sent} шт, получ ${h.received} шт (${formatPercent(h.receivedPercent)}), " +
                    "потери ${h.lost} шт (${formatPercent(h.lossPercent)}), avg ${formatRtt(h.avgRttMs)}, " +
                    "P95 ${formatRtt(h.p95RttMs)}, jitter ${formatRtt(h.jitterMs)}"
            )
        }

        if (report.outageTotal > 0) {
            sb.appendLine()
            sb.appendLine("--- ЗАФИКСИРОВАННЫЕ РАЗРЫВЫ (${report.outageTotal}) ---")
            for (o in outages) {
                sb.appendLine(
                    "  • ${o.host}: ${formatTimeShort(o.startedAtMillis)}–${formatTimeShort(o.endedAtMillis)} " +
                        "(${formatDurationHuman(o.durationSeconds)}, потеряно ${o.lostPackets} пак.)"
                )
            }
        }

        if (report.intervalCount > 0) {
            sb.appendLine()
            sb.appendLine("--- ПРОМЕЖУТОЧНЫЕ ИТОГИ (${report.intervalCount}) ---")
            for (iv in intervals) {
                val netSwitchNote = if (!iv.networkChangedFrom.isNullOrBlank()) {
                    " [СМЕНА СЕТИ: ${iv.networkChangedFrom} -> ${iv.networkLabel}]"
                } else {
                    ""
                }
                sb.appendLine(
                    "[#${iv.index} ${formatDuration(iv.fromSecond)}–${formatDuration(iv.toSecond)} · ${iv.networkLabel}$netSwitchNote] " +
                        "Отпр: ${iv.aggregate.sent} шт | Получ: ${iv.aggregate.received} шт (${formatPercent(iv.aggregate.receivedPercent)}) | " +
                        "Потери: ${iv.aggregate.lost} шт (${formatPercent(iv.aggregate.lossPercent)}) | " +
                        "Avg: ${formatRtt(iv.aggregate.avgRttMs)} | P95: ${formatRtt(iv.aggregate.p95RttMs)} | Jitter: ${formatRtt(iv.aggregate.jitterMs)}"
                )
                for (h in iv.perHost) {
                    sb.appendLine(
                        "    ${h.host}: ${h.received}/${h.sent} шт (${formatPercent(h.receivedPercent)}) avg ${formatRtt(h.avgRttMs)} jitter ${formatRtt(h.jitterMs)}"
                    )
                }
            }
        }

    }

    /**
     * Generates a UTF-8 with BOM CSV file suitable for direct import into Excel / Google Sheets.
     */
    fun formatCsvReport(report: TestSessionReport): String = buildString { writeCsv(report, this) }

    fun writeCsv(
        report: TestSessionReport,
        sb: Appendable,
        intervals: Sequence<IntermediateIntervalReport> = report.intervals.asSequence()
    ) {
        sb.append('\uFEFF') // UTF-8 BOM for Russian Excel compatibility
        sb.appendLine("section,interval_index,time_window,timestamp,network,network_switched_from,host,sent_pcs,received_pcs,received_pct,lost_pcs,loss_pct,min_ms,avg_ms,p95_ms,max_ms,jitter_ms,outages,max_outage_sec,status,cancelled,p95_scope")

        fun csvCell(value: String): String {
            val escaped = value.replace("\"", "\"\"")
            return if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) {
                "\"$escaped\""
            } else {
                escaped
            }
        }

        val totalWindow = "00:00-${formatDuration(report.actualDurationSeconds)}"
        // Overall aggregate row
        sb.appendLine(
            listOf(
                "SUMMARY",
                "0",
                totalWindow,
                formatTimestamp(report.finishedAtMillis),
                report.networkSummary,
                "",
                "ALL",
                report.overall.sent.toString(),
                report.overall.received.toString(),
                String.format(Locale.US, "%.1f", report.overall.receivedPercent),
                report.overall.lost.toString(),
                String.format(Locale.US, "%.1f", report.overall.lossPercent),
                formatMsPlain(report.overall.minRttMs),
                formatMsPlain(report.overall.avgRttMs),
                formatMsPlain(report.overall.p95RttMs),
                formatMsPlain(report.overall.maxRttMs),
                formatMsPlain(report.overall.jitterMs),
                report.overall.outageCount.toString(),
                report.overall.maxOutageSeconds.toString(),
                report.statusLabel, report.cancelledProbes.toString(), report.p95Label
            ).joinToString(",") { csvCell(it) }
        )

        // Overall per-host rows
        for (h in report.perHostFinal) {
            sb.appendLine(
                listOf(
                    "SUMMARY_HOST",
                    "0",
                    totalWindow,
                    formatTimestamp(report.finishedAtMillis),
                    report.networkSummary,
                    "",
                    h.host,
                    h.sent.toString(),
                    h.received.toString(),
                    String.format(Locale.US, "%.1f", h.receivedPercent),
                    h.lost.toString(),
                    String.format(Locale.US, "%.1f", h.lossPercent),
                    formatMsPlain(h.minRttMs),
                    formatMsPlain(h.avgRttMs),
                    formatMsPlain(h.p95RttMs),
                    formatMsPlain(h.maxRttMs),
                    formatMsPlain(h.jitterMs),
                    h.outageCount.toString(),
                    h.maxOutageSeconds.toString(), "", "", "host"
                ).joinToString(",") { csvCell(it) }
            )
        }

        // Intermediate intervals
        for (iv in intervals) {
            val win = "${formatDuration(iv.fromSecond)}-${formatDuration(iv.toSecond)}"
            val ts = formatTimestamp(iv.timestampMillis)
            val sw = iv.networkChangedFrom.orEmpty()
            sb.appendLine(
                listOf(
                    "INTERVAL",
                    iv.index.toString(),
                    win,
                    ts,
                    iv.networkLabel,
                    sw,
                    "ALL",
                    iv.aggregate.sent.toString(),
                    iv.aggregate.received.toString(),
                    String.format(Locale.US, "%.1f", iv.aggregate.receivedPercent),
                    iv.aggregate.lost.toString(),
                    String.format(Locale.US, "%.1f", iv.aggregate.lossPercent),
                    formatMsPlain(iv.aggregate.minRttMs),
                    formatMsPlain(iv.aggregate.avgRttMs),
                    formatMsPlain(iv.aggregate.p95RttMs),
                    formatMsPlain(iv.aggregate.maxRttMs),
                    formatMsPlain(iv.aggregate.jitterMs),
                    iv.aggregate.outageCount.toString(),
                    iv.aggregate.maxOutageSeconds.toString(), "", "", report.p95Label
                ).joinToString(",") { csvCell(it) }
            )
            for (h in iv.perHost) {
                sb.appendLine(
                    listOf(
                        "INTERVAL_HOST",
                        iv.index.toString(),
                        win,
                        ts,
                        iv.networkLabel,
                        sw,
                        h.host,
                        h.sent.toString(),
                        h.received.toString(),
                        String.format(Locale.US, "%.1f", h.receivedPercent),
                        h.lost.toString(),
                        String.format(Locale.US, "%.1f", h.lossPercent),
                        formatMsPlain(h.minRttMs),
                        formatMsPlain(h.avgRttMs),
                        formatMsPlain(h.p95RttMs),
                        formatMsPlain(h.maxRttMs),
                        formatMsPlain(h.jitterMs),
                        h.outageCount.toString(),
                        h.maxOutageSeconds.toString(), "", "", "host"
                    ).joinToString(",") { csvCell(it) }
                )
            }
        }

    }
}
