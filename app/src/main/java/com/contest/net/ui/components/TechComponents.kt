package com.contest.net.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.contest.net.data.NetworkTransportType
import com.contest.net.data.QualityVerdict
import com.contest.net.network.NetworkState
import com.contest.net.ui.theme.MonoMetricLarge
import com.contest.net.ui.theme.MonoMetricMedium
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.MonoSmall
import com.contest.net.ui.theme.SectionHeaderStyle
import com.contest.net.ui.theme.TechColors

@Composable
fun TechPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = TechColors.BorderSubtle,
    backgroundColor: Color = TechColors.SurfaceCard,
    contentPadding: androidx.compose.ui.unit.Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text.uppercase(),
            style = SectionHeaderStyle,
            color = TechColors.TextMuted
        )
        trailing?.invoke()
    }
}

@Composable
fun TelemetryStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subValue: String? = null,
    valueColor: Color = TechColors.TextPrimary
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(TechColors.SurfaceElevated)
            .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MonoMicro,
            color = TechColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MonoMetricLarge,
            color = valueColor,
            maxLines = 1
        )
        if (subValue != null) {
            Text(
                text = subValue,
                style = MonoSmall,
                color = TechColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun QualityBadge(verdict: QualityVerdict, modifier: Modifier = Modifier) {
    val (fg, bg) = when (verdict) {
        QualityVerdict.EXCELLENT -> TechColors.EmeraldOk to TechColors.EmeraldDim
        QualityVerdict.GOOD -> TechColors.CyanAccent to TechColors.CyanDim
        QualityVerdict.DEGRADED -> TechColors.AmberWarn to TechColors.AmberDim
        QualityVerdict.CRITICAL -> TechColors.CrimsonAlert to TechColors.CrimsonDim
        QualityVerdict.NO_DATA -> TechColors.TextSecondary to TechColors.SurfaceElevated
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = verdict.label,
            style = MonoMicro,
            color = fg
        )
    }
}

@Composable
fun NetworkBadgePill(
    networkState: NetworkState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = networkState.activeInterface
    val transport = active?.transport ?: NetworkTransportType.NONE
    val accent = when (transport) {
        NetworkTransportType.ETHERNET -> TechColors.CyanAccent
        NetworkTransportType.WIFI -> TechColors.EmeraldOk
        NetworkTransportType.CELLULAR -> TechColors.AmberWarn
        NetworkTransportType.VPN -> TechColors.CyanAccent
        NetworkTransportType.OTHER -> TechColors.TextPrimary
        NetworkTransportType.NONE -> TechColors.CrimsonAlert
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(TechColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (networkState.isManualSelection) TechColors.CyanAccent else TechColors.BorderSubtle,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = transportIcon(transport),
            contentDescription = transport.displayName,
            tint = accent,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = networkState.displayLabel,
            style = MonoMicro,
            color = TechColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun transportIcon(type: NetworkTransportType): ImageVector = when (type) {
    NetworkTransportType.ETHERNET -> Icons.Rounded.SettingsEthernet
    NetworkTransportType.WIFI -> Icons.Rounded.Wifi
    NetworkTransportType.CELLULAR -> Icons.Rounded.CellTower
    NetworkTransportType.VPN -> Icons.Rounded.VpnLock
    NetworkTransportType.OTHER -> Icons.Rounded.Public
    NetworkTransportType.NONE -> Icons.Rounded.SignalWifiOff
}

fun deliveryColor(receivedPercent: Double, sent: Int): Color {
    if (sent == 0) return TechColors.TextSecondary
    return when {
        receivedPercent >= 99.9 -> TechColors.EmeraldOk
        receivedPercent >= 95.0 -> TechColors.CyanAccent
        receivedPercent >= 80.0 -> TechColors.AmberWarn
        else -> TechColors.CrimsonAlert
    }
}

fun lossColor(lossPercent: Double, sent: Int): Color {
    if (sent == 0) return TechColors.TextSecondary
    return when {
        lossPercent == 0.0 -> TechColors.EmeraldOk
        lossPercent < 5.0 -> TechColors.AmberWarn
        else -> TechColors.CrimsonAlert
    }
}

@Composable
fun CompactMetricPair(
    label: String,
    value: String,
    valueColor: Color = TechColors.TextPrimary
) {
    Column {
        Text(text = label, style = MonoMicro, color = TechColors.TextMuted)
        Text(text = value, style = MonoMetricMedium, color = valueColor)
    }
}
