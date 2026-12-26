package com.contest.net.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.contest.net.data.ReportFormatter
import com.contest.net.data.TestProfile
import com.contest.net.ui.components.SectionLabel
import com.contest.net.ui.components.TechPanel
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.MonoSmall
import com.contest.net.ui.theme.TechColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(
    profiles: List<TestProfile>,
    selectedProfileId: String?,
    isTestRunning: Boolean,
    onCreateProfile: () -> Unit,
    onEditProfile: (TestProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onRunProfile: (TestProfile) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "profiles_top") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel(
                    text = "Сохранённые профили (${profiles.size})",
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onCreateProfile,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TechColors.CyanAccent,
                        contentColor = TechColors.BgObsidian
                    )
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("НОВЫЙ", style = MonoMicro)
                }
            }
        }

        if (profiles.isEmpty()) {
            item(key = "empty_profiles") {
                TechPanel {
                    Text(
                        text = "Профилей пока нет",
                        style = MaterialTheme.typography.titleSmall,
                        color = TechColors.TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Создайте профиль: укажите список IP/DNS адресов, длительность тестирования и периодичность промежуточной статистики.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TechColors.TextSecondary
                    )
                }
            }
        } else {
            items(profiles, key = { it.id }) { profile ->
                val isSelected = profile.id == selectedProfileId
                val durStr = if (profile.unlimitedDuration) {
                    "∞ без лимита"
                } else {
                    ReportFormatter.formatDurationHuman(profile.durationSeconds)
                }
                val sizeStr = if (profile.packetSizeBytes != 56) " · ${profile.packetSizeBytes} Б" else ""

                TechPanel(
                    borderColor = if (isSelected) TechColors.CyanAccent else TechColors.BorderSubtle
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TechColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isSelected) {
                                    Text(
                                        text = "АКТИВЕН",
                                        style = MonoMicro,
                                        color = TechColors.CyanAccent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(TechColors.CyanDim)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "Длит.: $durStr · Срез: ${ReportFormatter.formatDurationHuman(profile.intervalSeconds)}$sizeStr",
                                style = MonoMicro,
                                color = TechColors.TextSecondary
                            )
                        }

                        Row {
                            IconButton(
                                onClick = { onEditProfile(profile) },
                                enabled = !isTestRunning,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Редактировать",
                                    tint = TechColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteProfile(profile.id) },
                                enabled = !isTestRunning,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить",
                                    tint = TechColors.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        profile.hosts.forEach { host ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(TechColors.SurfaceElevated)
                                    .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = host,
                                    style = MonoSmall,
                                    color = TechColors.TextPrimary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSelectProfile(profile.id) },
                            enabled = !isTestRunning && !isSelected,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) TechColors.BorderSubtle else TechColors.BorderStrong
                            )
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = TechColors.CyanAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = if (isSelected) "ВЫБРАН" else "ВЫБРАТЬ",
                                style = MonoMicro,
                                color = if (isSelected) TechColors.CyanAccent else TechColors.TextPrimary
                            )
                        }
                        Button(
                            onClick = { onRunProfile(profile) },
                            enabled = !isTestRunning,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TechColors.CyanDim,
                                contentColor = TechColors.CyanAccent,
                                disabledContainerColor = TechColors.SurfaceElevated,
                                disabledContentColor = TechColors.TextMuted
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isTestRunning) TechColors.BorderSubtle else TechColors.CyanAccent
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ПУСК", style = MonoMicro)
                        }
                    }
                }
            }
        }
    }
}
