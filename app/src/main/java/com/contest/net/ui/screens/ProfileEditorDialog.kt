package com.contest.net.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.contest.net.data.ReportFormatter
import com.contest.net.data.TestProfile
import com.contest.net.data.ProfileLimits
import com.contest.net.network.HostValidator
import com.contest.net.ui.components.SectionLabel
import com.contest.net.ui.components.TechPanel
import com.contest.net.ui.theme.MonoMetricMedium
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.MonoSmall
import com.contest.net.ui.theme.TechColors
import java.util.UUID

private enum class TimeUnitOption(val label: String, val multiplier: Int) {
    SECONDS("сек", 1),
    MINUTES("мин", 60)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorDialog(
    initialProfile: TestProfile?,
    detectedGateway: String?,
    onDismiss: () -> Unit,
    onSave: (TestProfile) -> Unit
) {
    val isEditing = initialProfile != null

    var name by remember { mutableStateOf(initialProfile?.name ?: "") }
    val hosts = remember {
        mutableStateListOf<String>().apply {
            if (initialProfile != null) addAll(initialProfile.hosts)
        }
    }
    var hostInput by remember { mutableStateOf("") }
    var hostError by remember { mutableStateOf<String?>(null) }

    var unlimitedDuration by remember { mutableStateOf(initialProfile?.unlimitedDuration ?: false) }

    val initialDurSec = initialProfile?.durationSeconds ?: 60
    val initialDurIsMin = initialDurSec >= 60 && initialDurSec % 60 == 0
    var durationUnit by remember {
        mutableStateOf(if (initialDurIsMin) TimeUnitOption.MINUTES else TimeUnitOption.SECONDS)
    }
    var durationText by remember {
        mutableStateOf(
            if (initialDurIsMin) (initialDurSec / 60).toString() else initialDurSec.toString()
        )
    }

    val initialIntSec = initialProfile?.intervalSeconds ?: 10
    val initialIntIsMin = initialIntSec >= 60 && initialIntSec % 60 == 0
    var intervalUnit by remember {
        mutableStateOf(if (initialIntIsMin) TimeUnitOption.MINUTES else TimeUnitOption.SECONDS)
    }
    var intervalText by remember {
        mutableStateOf(
            if (initialIntIsMin) (initialIntSec / 60).toString() else initialIntSec.toString()
        )
    }

    var showAdvanced by remember {
        mutableStateOf(
            (initialProfile?.packetSizeBytes ?: 56) != 56 ||
                (initialProfile?.pingPeriodMs ?: 1000L) != 1000L ||
                (initialProfile?.pingTimeoutSeconds ?: 2) != 2
        )
    }
    var pingPeriodSecText by remember {
        mutableStateOf(((initialProfile?.pingPeriodMs ?: 1000L) / 1000L).coerceAtLeast(1L).toString())
    }
    var timeoutSecText by remember {
        mutableStateOf((initialProfile?.pingTimeoutSeconds ?: 2).toString())
    }
    var packetSizeText by remember {
        mutableStateOf((initialProfile?.packetSizeBytes ?: 56).toString())
    }
    var formError by remember { mutableStateOf<String?>(null) }

    fun tryAddHost(raw: String) {
        val normalized = HostValidator.normalize(raw)
        val err = HostValidator.validateOrError(normalized)
        if (err != null) {
            hostError = err
            return
        }
        if (hosts.any { it.equals(normalized, ignoreCase = true) }) {
            hostError = "Адрес уже добавлен"
            return
        }
        hosts.add(normalized)
        hostInput = ""
        hostError = null
        formError = null
    }

    val quickHostPresets = listOf("ya.ru", "8.8.8.8", "1.1.1.1", "77.88.8.8", "google.com")
    val durationPresets = listOf(30, 60, 180, 300, 600, 1800, 3600)
    val intervalPresets = listOf(5, 10, 15, 30, 60)
    val packetSizePresets = listOf(56, 512, 1400)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = TechColors.BgObsidian
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TechColors.SurfaceCard)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Закрыть",
                                tint = TechColors.TextSecondary
                            )
                        }
                        Text(
                            text = if (isEditing) "Редактирование профиля" else "Новый профиль",
                            style = MaterialTheme.typography.titleMedium,
                            color = TechColors.TextPrimary
                        )
                    }
                    Button(
                        onClick = {
                            if (hostInput.isNotBlank()) {
                                val normalized = HostValidator.normalize(hostInput)
                                tryAddHost(normalized)
                                if (hostError != null) {
                                    formError = hostError
                                    return@Button
                                }
                            }
                            val durVal = durationText.toIntOrNull()
                            val intVal = intervalText.toIntOrNull()
                            val durationSec = if (unlimitedDuration) {
                                (durVal?.times(durationUnit.multiplier) ?: 60).coerceIn(5, 86400)
                            } else {
                                if (durVal != null) durVal * durationUnit.multiplier else 0
                            }
                            val intervalSec = if (intVal != null) intVal * intervalUnit.multiplier else 0
                            val pingPeriodSec = pingPeriodSecText.toIntOrNull() ?: 0
                            val timeoutSec = timeoutSecText.toIntOrNull() ?: 0
                            val packetSize = packetSizeText.toIntOrNull() ?: 0

                            when {
                                hosts.isEmpty() -> formError = "Добавьте хотя бы 1 адрес (IP или DNS)"
                                !unlimitedDuration && (durationSec < 5 || durationSec > 86400) ->
                                    formError = "Длительность должна быть от 5 сек до 24 часов"
                                intervalSec < 2 ->
                                    formError = "Периодичность статистики должна быть не менее 2 сек"
                                intervalSec !in ProfileLimits.intervalRange(unlimitedDuration, durationSec) ->
                                    formError = if (unlimitedDuration) "Периодичность не более 60 минут"
                                        else "Периодичность не может превышать длительность теста"
                                pingPeriodSec !in 1..10 || timeoutSec !in 1..10 ->
                                    formError = "Период и таймаут должны быть от 1 до 10 секунд"
                                packetSize !in 8..8192 -> formError = "Размер пакета от 8 до 8192 байт"
                                else -> {
                                    val finalName = name.trim().ifEmpty {
                                        "Профиль (${hosts.first()}${if (hosts.size > 1) " +${hosts.size - 1}" else ""})"
                                    }
                                    onSave(
                                        TestProfile(
                                            id = initialProfile?.id ?: UUID.randomUUID().toString(),
                                            name = finalName,
                                            hosts = hosts.toList(),
                                            durationSeconds = durationSec,
                                            unlimitedDuration = unlimitedDuration,
                                            intervalSeconds = intervalSec,
                                            pingPeriodMs = pingPeriodSec * 1000L,
                                            pingTimeoutSeconds = timeoutSec,
                                            packetSizeBytes = packetSize,
                                            createdAtMillis = initialProfile?.createdAtMillis
                                                ?: System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TechColors.CyanAccent,
                            contentColor = TechColors.BgObsidian
                        )
                    ) {
                        Text("СОХРАНИТЬ", style = MonoMicro)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TechColors.BorderSubtle)
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (formError != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(TechColors.CrimsonDim)
                                .border(1.dp, TechColors.CrimsonAlert.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = formError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = TechColors.CrimsonAlert
                            )
                        }
                    }

                    // 1. Profile Name
                    TechPanel {
                        SectionLabel(text = "Название профиля")
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = { Text("Например: Офис / USB-модем", color = TechColors.TextMuted) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = techTextFieldColors(),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }

                    // 2. Target Addresses (1-5 or more) + Auto Gateway button
                    TechPanel {
                        SectionLabel(
                            text = "Адреса для ping (IP / DNS)",
                            trailing = {
                                Text(
                                    text = "ДОБАВЛЕНО: ${hosts.size}",
                                    style = MonoMicro,
                                    color = if (hosts.isNotEmpty()) TechColors.CyanAccent else TechColors.TextMuted
                                )
                            }
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = hostInput,
                                onValueChange = {
                                    hostInput = it
                                    hostError = null
                                },
                                placeholder = { Text("ya.ru или 8.8.8.8", color = TechColors.TextMuted) },
                                singleLine = true,
                                isError = hostError != null,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { tryAddHost(hostInput) }),
                                modifier = Modifier.weight(1f),
                                textStyle = MonoMetricMedium.copy(color = TechColors.TextPrimary),
                                colors = techTextFieldColors(),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Surface(
                                onClick = { tryAddHost(hostInput) },
                                shape = RoundedCornerShape(8.dp),
                                color = TechColors.CyanDim,
                                border = BorderStroke(1.dp, TechColors.CyanAccent),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Добавить адрес",
                                        tint = TechColors.CyanAccent
                                    )
                                }
                            }
                        }

                        if (hostError != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = hostError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = TechColors.CrimsonAlert
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Быстрое добавление:",
                            style = MonoMicro,
                            color = TechColors.TextMuted
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Auto-detected Gateway button
                            if (!detectedGateway.isNullOrBlank()) {
                                val gwAdded = hosts.any { it.equals(detectedGateway, ignoreCase = true) }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (gwAdded) TechColors.BgObsidian else TechColors.EmeraldDim)
                                        .border(
                                            1.dp,
                                            if (gwAdded) TechColors.BorderSubtle else TechColors.EmeraldOk.copy(alpha = 0.7f),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable(enabled = !gwAdded) { tryAddHost(detectedGateway) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Router,
                                        contentDescription = null,
                                        tint = if (gwAdded) TechColors.TextMuted else TechColors.EmeraldOk,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (gwAdded) "✓ Шлюз ($detectedGateway)" else "+ Шлюз ($detectedGateway)",
                                        style = MonoSmall,
                                        color = if (gwAdded) TechColors.TextMuted else TechColors.EmeraldOk
                                    )
                                }
                            }

                            quickHostPresets.forEach { preset ->
                                val alreadyAdded = hosts.any { it.equals(preset, ignoreCase = true) }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (alreadyAdded) TechColors.BgObsidian else TechColors.SurfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (alreadyAdded) TechColors.BorderSubtle else TechColors.BorderStrong,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable(enabled = !alreadyAdded) { tryAddHost(preset) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (alreadyAdded) "✓ $preset" else "+ $preset",
                                        style = MonoSmall,
                                        color = if (alreadyAdded) TechColors.TextMuted else TechColors.TextSecondary
                                    )
                                }
                            }
                        }

                        if (hosts.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                hosts.forEachIndexed { idx, host ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(TechColors.SurfaceElevated)
                                            .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
                                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "${idx + 1}.",
                                                style = MonoSmall,
                                                color = TechColors.CyanAccent
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = host,
                                                style = MonoMetricMedium,
                                                color = TechColors.TextPrimary
                                            )
                                            if (host == detectedGateway) {
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "GW",
                                                    style = MonoMicro,
                                                    color = TechColors.EmeraldOk,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(TechColors.EmeraldDim)
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { hosts.removeAt(idx) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Удалить",
                                                tint = TechColors.TextMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Test Duration + Unlimited mode
                    TechPanel {
                        SectionLabel(text = "Продолжительность тестирования")
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PresetChip(
                                label = "∞ Без лимита",
                                selected = unlimitedDuration,
                                onClick = {
                                    unlimitedDuration = true
                                    formError = null
                                }
                            )
                            val currentDurSec = (durationText.toIntOrNull() ?: 0) * durationUnit.multiplier
                            durationPresets.forEach { presetSec ->
                                val selected = !unlimitedDuration && currentDurSec == presetSec
                                PresetChip(
                                    label = ReportFormatter.formatDurationHuman(presetSec),
                                    selected = selected,
                                    onClick = {
                                        unlimitedDuration = false
                                        if (presetSec >= 60 && presetSec % 60 == 0) {
                                            durationUnit = TimeUnitOption.MINUTES
                                            durationText = (presetSec / 60).toString()
                                        } else {
                                            durationUnit = TimeUnitOption.SECONDS
                                            durationText = presetSec.toString()
                                        }
                                        formError = null
                                    }
                                )
                            }
                        }
                        if (!unlimitedDuration) {
                            Spacer(Modifier.height(10.dp))
                            DurationInputRow(
                                value = durationText,
                                onValueChange = {
                                    durationText = it.filter { c -> c.isDigit() }.take(5)
                                    formError = null
                                },
                                unit = durationUnit,
                                onUnitChange = { durationUnit = it }
                            )
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Тест будет идти непрерывно (аналог ping -t) до нажатия кнопки СТОП.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TechColors.CyanAccent
                            )
                        }
                    }

                    // 4. Intermediate Statistics Periodicity
                    TechPanel {
                        SectionLabel(text = "Периодичность промежуточной статистики")
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val currentIntSec = (intervalText.toIntOrNull() ?: 0) * intervalUnit.multiplier
                            intervalPresets.forEach { presetSec ->
                                val selected = currentIntSec == presetSec
                                PresetChip(
                                    label = ReportFormatter.formatDurationHuman(presetSec),
                                    selected = selected,
                                    onClick = {
                                        if (presetSec >= 60 && presetSec % 60 == 0) {
                                            intervalUnit = TimeUnitOption.MINUTES
                                            intervalText = (presetSec / 60).toString()
                                        } else {
                                            intervalUnit = TimeUnitOption.SECONDS
                                            intervalText = presetSec.toString()
                                        }
                                        formError = null
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        DurationInputRow(
                            value = intervalText,
                            onValueChange = {
                                intervalText = it.filter { c -> c.isDigit() }.take(5)
                                formError = null
                            },
                            unit = intervalUnit,
                            onUnitChange = { intervalUnit = it }
                        )
                    }

                    // 5. Optional Ping Engine Parameters (size -s, period, timeout)
                    TechPanel {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvanced = !showAdvanced },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionLabel(
                                text = "Параметры ping (пакет / пауза / таймаут)",
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = TechColors.TextMuted
                            )
                        }
                        if (showAdvanced) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Размер пакета ICMP (-s, байт)",
                                style = MonoMicro,
                                color = TechColors.TextSecondary
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val currentSize = packetSizeText.toIntOrNull() ?: 56
                                packetSizePresets.forEach { sz ->
                                    PresetChip(
                                        label = "$sz Б",
                                        selected = currentSize == sz,
                                        onClick = { packetSizeText = sz.toString() }
                                    )
                                }
                                OutlinedTextField(
                                    value = packetSizeText,
                                    onValueChange = { packetSizeText = it.filter(Char::isDigit).take(4) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    textStyle = MonoMetricMedium.copy(color = TechColors.TextPrimary),
                                    colors = techTextFieldColors(),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Пауза между ping (сек)", style = MonoMicro, color = TechColors.TextSecondary)
                                    Spacer(Modifier.height(4.dp))
                                    OutlinedTextField(
                                        value = pingPeriodSecText,
                                        onValueChange = { pingPeriodSecText = it.filter(Char::isDigit).take(2) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        textStyle = MonoMetricMedium.copy(color = TechColors.TextPrimary),
                                        colors = techTextFieldColors(),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Таймаут ответа (сек)", style = MonoMicro, color = TechColors.TextSecondary)
                                    Spacer(Modifier.height(4.dp))
                                    OutlinedTextField(
                                        value = timeoutSecText,
                                        onValueChange = { timeoutSecText = it.filter(Char::isDigit).take(2) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        textStyle = MonoMetricMedium.copy(color = TechColors.TextPrimary),
                                        colors = techTextFieldColors(),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) TechColors.CyanDim else TechColors.SurfaceElevated)
            .border(
                1.dp,
                if (selected) TechColors.CyanAccent else TechColors.BorderSubtle,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MonoSmall,
            color = if (selected) TechColors.CyanAccent else TechColors.TextSecondary
        )
    }
}

@Composable
private fun DurationInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    unit: TimeUnitOption,
    onUnitChange: (TimeUnitOption) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MonoMetricMedium.copy(color = TechColors.TextPrimary),
            colors = techTextFieldColors(),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(TechColors.SurfaceElevated)
                .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            TimeUnitOption.entries.forEach { option ->
                val active = unit == option
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) TechColors.CyanAccent else TechColors.SurfaceElevated)
                        .clickable { onUnitChange(option) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = option.label,
                        style = MonoSmall,
                        color = if (active) TechColors.BgObsidian else TechColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun techTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TechColors.CyanAccent,
    unfocusedBorderColor = TechColors.BorderSubtle,
    errorBorderColor = TechColors.CrimsonAlert,
    focusedContainerColor = TechColors.SurfaceElevated,
    unfocusedContainerColor = TechColors.SurfaceElevated,
    cursorColor = TechColors.CyanAccent,
    focusedTextColor = TechColors.TextPrimary,
    unfocusedTextColor = TechColors.TextPrimary
)
