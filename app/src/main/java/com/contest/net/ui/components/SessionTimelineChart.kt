package com.contest.net.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.contest.net.data.ReportFormatter
import com.contest.net.data.TimelinePoint
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.TechColors

/**
 * Minimalist technical chart displaying average RTT curve across the session timeline,
 * overlaid with crimson vertical markers wherever packet loss occurred.
 */
@Composable
fun SessionTimelineChart(
    points: List<TimelinePoint>,
    modifier: Modifier = Modifier,
    height: Dp = 88.dp
) {
    if (points.size < 2) return

    val validRtts = points.mapNotNull { it.avgRttMs }
    val maximum = validRtts.maxOrNull()
    val maxRtt = (maximum ?: 50.0).coerceAtLeast(10.0) * 1.15
    val totalSec = points.last().second.coerceAtLeast(1)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(TechColors.BgObsidian)
            .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ГРАФИК RTT / ПОТЕРИ",
                style = MonoMicro,
                color = TechColors.TextMuted
            )
            Text(
                text = "МАКС ${ReportFormatter.formatRtt(maximum)}",
                style = MonoMicro,
                color = TechColors.CyanAccent
            )
        }

        Spacer(Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 4f
            val padBottom = 4f
            val chartH = (h - padTop - padBottom).coerceAtLeast(1f)

            // Subtle horizontal reference grid (0%, 50%, 100%)
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = padTop + chartH * frac
                drawLine(
                    color = TechColors.BorderSubtle.copy(alpha = 0.7f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }

            val stepX = if (points.size > 1) w / (points.size - 1).toFloat() else w

            // Draw loss vertical bars first so RTT curve stays crisp on top
            points.forEach { pt ->
                if (pt.lossPercent > 0.0) {
                    val x = w * pt.second.toFloat() / totalSec
                    val barH = chartH * (pt.lossPercent / 100.0).toFloat().coerceIn(0.18f, 1f)
                    drawLine(
                        color = TechColors.CrimsonAlert.copy(alpha = 0.65f),
                        start = Offset(x, padTop + chartH),
                        end = Offset(x, padTop + chartH - barH),
                        strokeWidth = (stepX * 0.55f).coerceIn(2f, 6f),
                        cap = StrokeCap.Butt
                    )
                }
            }

            // Build RTT stroke and gradient fill paths (breaking cleanly across 100% loss gaps)
            val linePath = Path()
            val fillPath = Path()
            var segmentStarted = false
            var segmentStartX = 0f
            var lastValidX = 0f

            fun closeFillSegment() {
                if (segmentStarted) {
                    fillPath.lineTo(lastValidX, padTop + chartH)
                    fillPath.lineTo(segmentStartX, padTop + chartH)
                    fillPath.close()
                    segmentStarted = false
                }
            }

            points.forEach { pt ->
                val rtt = pt.avgRttMs
                val x = w * pt.second.toFloat() / totalSec
                if (rtt != null) {
                    val norm = (rtt / maxRtt).toFloat().coerceIn(0f, 1f)
                    val y = padTop + chartH * (1f - norm)
                    if (!segmentStarted) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, y)
                        segmentStartX = x
                        segmentStarted = true
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    lastValidX = x
                } else {
                    closeFillSegment()
                }
            }
            closeFillSegment()

            if (validRtts.isNotEmpty()) {
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            TechColors.CyanAccent.copy(alpha = 0.24f),
                            TechColors.CyanAccent.copy(alpha = 0.01f)
                        ),
                        startY = padTop,
                        endY = padTop + chartH
                    )
                )
                drawPath(
                    path = linePath,
                    color = TechColors.CyanAccent,
                    style = Stroke(
                        width = 2.2f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "00:00", style = MonoMicro, color = TechColors.TextMuted)
            Text(text = ReportFormatter.formatDuration(totalSec / 2), style = MonoMicro, color = TechColors.TextMuted)
            Text(text = ReportFormatter.formatDuration(totalSec), style = MonoMicro, color = TechColors.TextMuted)
        }
    }
}
