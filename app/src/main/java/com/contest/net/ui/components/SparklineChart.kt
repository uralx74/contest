package com.contest.net.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.contest.net.ui.theme.TechColors

/**
 * Minimalist latency bar strip showing the last N ping probes.
 * Successful pings render as scaled cyan/emerald/amber vertical bars;
 * lost packets (null) render as crisp crimson base ticks.
 */
@Composable
fun SparklineChart(
    samples: List<Double?>,
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    maxSlots: Int = 32
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val baselineY = size.height
        // Subtle horizontal baseline
        drawLine(
            color = TechColors.BorderSubtle,
            start = Offset(0f, baselineY - 0.5f),
            end = Offset(size.width, baselineY - 0.5f),
            strokeWidth = 1f
        )

        if (samples.isEmpty()) return@Canvas

        val visible = samples.takeLast(maxSlots)
        val validMax = visible.filterNotNull().maxOrNull()?.coerceAtLeast(25.0) ?: 100.0
        val slotWidth = size.width / maxSlots.toFloat()
        val barWidth = (slotWidth * 0.64f).coerceAtLeast(2f)
        val startSlot = (maxSlots - visible.size).coerceAtLeast(0)

        visible.forEachIndexed { idx, rtt ->
            val x = (startSlot + idx) * slotWidth + (slotWidth - barWidth) / 2f
            if (rtt == null) {
                val lossH = (size.height * 0.32f).coerceAtLeast(4f)
                drawRoundRect(
                    color = TechColors.CrimsonAlert,
                    topLeft = Offset(x, size.height - lossH),
                    size = Size(barWidth, lossH),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            } else {
                val normalized = (rtt / validMax).toFloat().coerceIn(0.14f, 1f)
                val barH = (size.height - 2f) * normalized
                val barColor = when {
                    rtt >= 200.0 -> TechColors.AmberWarn
                    rtt >= 80.0 -> TechColors.CyanAccent
                    else -> TechColors.EmeraldOk
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }
        }
    }
}
