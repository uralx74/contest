package com.contest.net.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.contest.net.data.NetworkTransportType
import com.contest.net.network.NetworkState
import com.contest.net.ui.components.SectionLabel
import com.contest.net.ui.components.transportIcon
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.MonoSmall
import com.contest.net.ui.theme.TechColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkSelectorSheet(
    networkState: NetworkState,
    isTestRunning: Boolean,
    onRefresh: () -> Unit,
    onSelectNetwork: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    LaunchedEffect(Unit) {
        onRefresh()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TechColors.SurfaceCard,
        contentColor = TechColors.TextPrimary,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionLabel(text = "Сетевой интерфейс и телеметрия")
            Text(
                text = "Поддерживаются Wi-Fi, мобильная сеть и USB-сетевые адаптеры (Ethernet).",
                style = MaterialTheme.typography.bodySmall,
                color = TechColors.TextSecondary
            )

            InterfaceOptionRow(
                icon = Icons.Rounded.AutoMode,
                title = "Авто (системный маршрут)",
                subtitle = networkState.activeInterface?.let {
                    "Сейчас: ${it.detailedLabel}"
                } ?: "Нет активного подключения",
                extraLine = null,
                badge = "AUTO",
                selected = networkState.selectedNetworkHandle == null,
                enabled = !isTestRunning,
                onClick = {
                    onSelectNetwork(null)
                    onDismiss()
                }
            )

            if (networkState.availableInterfaces.isEmpty()) {
                Text(
                    text = "Активные интерфейсы не обнаружены. Подключите Wi-Fi, мобильную сеть или USB Ethernet-адаптер.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TechColors.CrimsonAlert,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            } else {
                networkState.availableInterfaces.forEach { iface ->
                    val statusTag = when {
                        iface.isDefault -> "ОСНОВНОЙ"
                        iface.isValidated -> "ИНТЕРНЕТ"
                        iface.transport == NetworkTransportType.ETHERNET -> "LAN / USB"
                        else -> "АКТИВЕН"
                    }
                    val radioLine = buildList {
                        iface.frequencyBand?.let { add(it) }
                        iface.cellularTech?.let { add(it) }
                        iface.signalDbm?.let { add("$it дБм") }
                        iface.linkSpeedMbps?.let { add("$it Мбит/с") }
                        iface.interfaceName?.let { add(it) }
                    }.joinToString(" · ").ifBlank { iface.transport.displayName }

                    val ipLine = buildList {
                        iface.ipAddress?.let {
                            add(if (iface.cidrPrefix != null) "IP $it/${iface.cidrPrefix}" else "IP $it")
                        }
                        iface.gateway?.let { add("GW $it") }
                        if (iface.dnsServers.isNotEmpty()) {
                            add("DNS ${iface.dnsServers.take(2).joinToString(", ")}")
                        }
                    }.joinToString(" · ").ifBlank { null }

                    InterfaceOptionRow(
                        icon = transportIcon(iface.transport),
                        title = iface.transport.displayName,
                        subtitle = radioLine,
                        extraLine = ipLine,
                        badge = statusTag,
                        selected = networkState.selectedNetworkHandle == iface.networkHandle,
                        enabled = !isTestRunning,
                        onClick = {
                            onSelectNetwork(iface.networkHandle)
                            onDismiss()
                        }
                    )
                }
            }

            if (isTestRunning) {
                Text(
                    text = "Остановите текущий тест, чтобы сменить интерфейс.",
                    style = MonoMicro,
                    color = TechColors.AmberWarn
                )
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun InterfaceOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    extraLine: String?,
    badge: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) TechColors.CyanAccent else TechColors.BorderSubtle
    val bgColor = if (selected) TechColors.CyanDim.copy(alpha = 0.55f) else TechColors.SurfaceElevated

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) TechColors.CyanAccent else TechColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TechColors.TextPrimary
                )
                Text(
                    text = badge,
                    style = MonoMicro,
                    color = if (selected) TechColors.CyanAccent else TechColors.TextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(TechColors.BgObsidian.copy(alpha = 0.7f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MonoSmall,
                color = TechColors.TextSecondary
            )
            if (extraLine != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = extraLine,
                    style = MonoMicro,
                    color = TechColors.TextMuted
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) TechColors.CyanAccent else TechColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}
