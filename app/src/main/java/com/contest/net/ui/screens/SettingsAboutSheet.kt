package com.contest.net.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.contest.net.BuildConfig
import com.contest.net.data.AppSettings
import com.contest.net.ui.components.SectionLabel
import com.contest.net.ui.theme.MonoMetricMedium
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.MonoSmall
import com.contest.net.ui.theme.TechColors

private const val AUTHOR_EMAIL = "utnpsys@gmail.com"
private const val GITHUB_URL = "https://github.com/uralx74/contest"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAboutSheet(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    fun openUri(uriString: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uriString.toUri())
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Скопировано: $text", Toast.LENGTH_SHORT).show()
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionLabel(text = "Полевые настройки")

            SettingToggleRow(
                icon = Icons.Rounded.ScreenLockPortrait,
                title = "Не гасить экран при тесте",
                subtitle = "Держать дисплей активным, пока идёт мониторинг",
                checked = settings.keepScreenOn,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(keepScreenOn = enabled) }
                }
            )

            SettingToggleRow(
                icon = Icons.Rounded.Vibration,
                title = "Вибрация при потере пакетов",
                subtitle = "Короткий вибросигнал при обрывах связи",
                checked = settings.vibrateOnLoss,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(vibrateOnLoss = enabled) }
                }
            )

            SettingToggleRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Звуковой сигнал при потерях",
                subtitle = "Короткий технический бип при потерях подряд",
                checked = settings.soundOnLoss,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(soundOnLoss = enabled) }
                }
            )

            if (settings.vibrateOnLoss || settings.soundOnLoss) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TechColors.SurfaceElevated)
                        .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ПОРОГ ОПОВЕЩЕНИЯ (ПОТЕРЬ ПОДРЯД)",
                        style = MonoMicro,
                        color = TechColors.TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 2, 3, 5).forEach { threshold ->
                            val selected = settings.alertConsecutiveLosses == threshold
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) TechColors.CyanDim else TechColors.BgObsidian)
                                    .border(
                                        1.dp,
                                        if (selected) TechColors.CyanAccent else TechColors.BorderSubtle,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable {
                                        onUpdateSettings { it.copy(alertConsecutiveLosses = threshold) }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$threshold пак.",
                                    style = MonoSmall,
                                    color = if (selected) TechColors.CyanAccent else TechColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TechColors.BorderSubtle)
            )
            Spacer(Modifier.height(2.dp))

            SectionLabel(
                text = "О приложении",
                trailing = {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MonoMicro,
                        color = TechColors.CyanAccent
                    )
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TechColors.SurfaceElevated)
                    .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "CONTEST",
                        style = MonoMetricMedium,
                        color = TechColors.TextPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "// NET QUALITY ANALYZER",
                        style = MonoMicro,
                        color = TechColors.CyanAccent
                    )
                }
                Text(
                    text = "Инструмент анализа качества сетевого соединения по Wi-Fi, мобильной сети и USB Ethernet-адаптерам.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TechColors.TextSecondary
                )

                // Author Email Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TechColors.BgObsidian)
                        .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { openUri("mailto:$AUTHOR_EMAIL?subject=ConTest%20v${BuildConfig.VERSION_NAME}") }
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Email,
                        contentDescription = null,
                        tint = TechColors.CyanAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ПОЧТА АВТОРА",
                            style = MonoMicro,
                            color = TechColors.TextMuted
                        )
                        Text(
                            text = AUTHOR_EMAIL,
                            style = MonoSmall,
                            color = TechColors.TextPrimary
                        )
                    }
                    IconButton(
                        onClick = { copyToClipboard("Email", AUTHOR_EMAIL) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Копировать почту",
                            tint = TechColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // GitHub Link Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TechColors.BgObsidian)
                        .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { openUri(GITHUB_URL) }
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = TechColors.EmeraldOk,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ПРОЕКТ НА GITHUB",
                            style = MonoMicro,
                            color = TechColors.TextMuted
                        )
                        Text(
                            text = "github.com/uralx74/contest",
                            style = MonoSmall,
                            color = TechColors.CyanAccent
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Открыть GitHub",
                        tint = TechColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TechColors.SurfaceElevated)
            .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) TechColors.CyanAccent else TechColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TechColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TechColors.TextSecondary
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TechColors.BgObsidian,
                checkedTrackColor = TechColors.CyanAccent,
                uncheckedThumbColor = TechColors.TextSecondary,
                uncheckedTrackColor = TechColors.BgObsidian,
                uncheckedBorderColor = TechColors.BorderStrong
            )
        )
    }
}
