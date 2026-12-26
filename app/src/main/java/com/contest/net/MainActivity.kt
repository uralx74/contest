package com.contest.net

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.contest.net.data.ReportFormatter
import com.contest.net.data.SessionStatus
import com.contest.net.data.TestProfile
import com.contest.net.data.TestSessionReport
import com.contest.net.network.HostValidator
import com.contest.net.ui.ConTestViewModel
import com.contest.net.ui.components.NetworkBadgePill
import com.contest.net.ui.screens.HistoryScreen
import com.contest.net.ui.screens.MonitorScreen
import com.contest.net.ui.screens.NetworkSelectorSheet
import com.contest.net.ui.screens.ProfileEditorDialog
import com.contest.net.ui.screens.ProfilesScreen
import com.contest.net.ui.screens.SettingsAboutSheet
import com.contest.net.ui.theme.ConTestTheme
import com.contest.net.ui.theme.MonoMetricMedium
import com.contest.net.ui.theme.MonoMicro
import com.contest.net.ui.theme.TechColors
import java.io.File
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val icon: ImageVector) {
    MONITOR("Монитор", Icons.Rounded.Radar),
    PROFILES("Профили", Icons.Rounded.Tune),
    HISTORY("История", Icons.Rounded.History)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ConTestTheme {
                ConTestRootScreen()
            }
        }
    }
}

@Composable
private fun ConTestRootScreen(vm: ConTestViewModel = viewModel()) {
    val context = LocalContext.current
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val selectedProfileId by vm.selectedProfileId.collectAsStateWithLifecycle()
    val selectedProfile by vm.selectedProfile.collectAsStateWithLifecycle()
    val networkState by vm.networkState.collectAsStateWithLifecycle()
    val sessionState by vm.sessionState.collectAsStateWithLifecycle()
    val reports by vm.reports.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.MONITOR) }
    var showNetworkSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<TestProfile?>(null) }
    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val isRunning = sessionState.status == SessionStatus.RUNNING

    // Keep screen awake during active testing when enabled in settings
    DisposableEffect(settings.keepScreenOn, isRunning) {
        val window = (context as? Activity)?.window
        if (settings.keepScreenOn && isRunning) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val action = pendingStartAction
        pendingStartAction = null
        if (Build.VERSION.SDK_INT >= 37 && grants[Manifest.permission.ACCESS_LOCAL_NETWORK] == false) {
            Toast.makeText(context, "Для проверки этих адресов нужен доступ к локальной сети",
                Toast.LENGTH_LONG).show()
        } else action?.invoke()
    }

    fun startWithPermissions(profile: TestProfile, action: () -> Unit) {
        val missing = buildList {
            if (Build.VERSION.SDK_INT >= 37 && profile.hosts.any(HostValidator::isLocalTarget) &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) !=
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.ACCESS_LOCAL_NETWORK)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isEmpty()) action() else {
            pendingStartAction = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    val scope = rememberCoroutineScope()
    val history = (context.applicationContext as ConTestApp).historyRepository
    val historyError by vm.historyError.collectAsStateWithLifecycle()
    val migrationWarning by history.migrationWarning.collectAsStateWithLifecycle()
    if (migrationWarning) AlertDialog(
        onDismissRequest = { history.migrationWarning.value = false },
        title = { Text("Не удалось перенести старую историю") },
        text = { Text("Файл истории повреждён. Исходный файл и его копия сохранены. Новые отчёты будут записываться отдельно.") },
        confirmButton = { TextButton(onClick = { history.migrationWarning.value = false }) { Text("Понятно") } }
    )
    val profileError by vm.profileError.collectAsStateWithLifecycle()
    val recoveryAvailable by vm.canRecover.collectAsStateWithLifecycle()
    var confirmRecovery by remember { mutableStateOf(false) }
    if (confirmRecovery) AlertDialog(
        onDismissRequest = { confirmRecovery = false },
        title = { Text("Восстановить профили?") },
        text = { Text("Приложение загрузит предыдущую копию или стандартные профили. Повреждённый файл сохранится отдельно.") },
        confirmButton = { TextButton(onClick = { confirmRecovery = false; vm.recoverProfiles() }) { Text("Восстановить") } },
        dismissButton = { TextButton(onClick = { confirmRecovery = false }) { Text("Отмена") } }
    )
    var exporting by remember { mutableStateOf(false) }

    fun export(report: TestSessionReport, csv: Boolean = false, copy: Boolean = false) {
        if (exporting) return
        exporting = true
        scope.launch {
            try {
                val shortText = "ConTest · ${report.profileName.take(120)} · ${report.statusLabel}\n" +
                    "Ответы ${report.overall.received}/${report.overall.sent} · " +
                    "Потери ${ReportFormatter.formatPercent(report.overall.lossPercent)} · " +
                    "RTT ${ReportFormatter.formatRtt(report.overall.avgRttMs)}"
                if (copy) {
                    val text = history.readDetails(report) { intervals, outages ->
                        val limited = LimitedText(32_000)
                        try {
                            ReportFormatter.writeText(report, limited, intervals, outages)
                            limited.toString()
                        } catch (_: TextLimitReached) { shortText }
                    }
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("ConTest", text))
                    Toast.makeText(context, if (text == shortText) "Скопирована сводка. Полный отчёт доступен файлом."
                        else "Отчёт скопирован", Toast.LENGTH_SHORT).show()
                } else {
                    val file = history.readDetails(report) { intervals, outages ->
                        val folder = File(context.cacheDir, "exports").apply { mkdirs() }
                        val prefix = ReportFormatter.buildCsvFilename(report).removeSuffix(".csv") + "_"
                        val output = File.createTempFile(prefix, if (csv) ".csv" else ".txt", folder)
                        output.bufferedWriter().use { writer ->
                            if (csv) ReportFormatter.writeCsv(report, writer, intervals)
                            else ReportFormatter.writeText(report, writer, intervals, outages)
                        }
                        output
                    }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = if (csv) "text/csv" else "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, file.name)
                        putExtra(Intent.EXTRA_STREAM, uri)
                        if (!csv) putExtra(Intent.EXTRA_TEXT, shortText)
                        clipData = ClipData.newRawUri(file.name, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Поделиться отчётом"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, "Ошибка экспорта. ${e.message.orEmpty().take(80)}", Toast.LENGTH_LONG).show()
            } finally {
                exporting = false
            }
        }
    }

    fun copyReport(report: TestSessionReport) = export(report, copy = true)
    fun shareReport(report: TestSessionReport) = export(report)
    var csvChoice by remember { mutableStateOf<TestSessionReport?>(null) }
    var pendingCsvId by rememberSaveable { mutableStateOf<String?>(null) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val id = pendingCsvId
        pendingCsvId = null
        if (uri != null && id != null) {
            exporting = true
            scope.launch {
                try {
                    val report = reports.find { it.id == id } ?: sessionState.finalReport?.takeIf { it.id == id }
                        ?: error("Сохранённый отчёт не найден")
                    history.readDetails(report) { intervals, _ ->
                        val stream = context.contentResolver.openOutputStream(uri, "wt")
                            ?: error("Не удалось открыть файл")
                        stream.bufferedWriter().use { ReportFormatter.writeCsv(report, it, intervals) }
                    }
                    Toast.makeText(context, "CSV сохранён", Toast.LENGTH_SHORT).show()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, "Ошибка записи CSV. ${e.message.orEmpty().take(80)}", Toast.LENGTH_LONG).show()
                } finally {
                    exporting = false
                }
            }
        }
    }
    fun exportCsvReport(report: TestSessionReport) { if (!exporting) csvChoice = report }
    csvChoice?.let { report ->
        AlertDialog(
            onDismissRequest = { csvChoice = null },
            title = { Text("Экспорт CSV") },
            text = { Text(ReportFormatter.buildCsvFilename(report)) },
            confirmButton = {
                TextButton(onClick = {
                    csvChoice = null
                    pendingCsvId = report.id
                    saveCsv.launch(ReportFormatter.buildCsvFilename(report))
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { csvChoice = null; export(report, csv = true) }) { Text("Поделиться") }
            }
        )
    }

    val hasActiveAlerts = settings.vibrateOnLoss || settings.soundOnLoss

    Scaffold(
        containerColor = TechColors.BgObsidian,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TechColors.SurfaceCard)
                    .statusBarsPadding()
            ) {
                (profileError ?: historyError)?.let { message ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(message, Modifier.weight(1f), color = TechColors.AmberWarn, style = MonoMicro)
                        if (recoveryAvailable) TextButton(onClick = { confirmRecovery = true }) { Text("Восстановить") }
                        else TextButton(onClick = vm::retryStorage) { Text("Повторить") }
                    }
                }
                if (exporting) Text("Подготовка отчёта…", color = TechColors.CyanAccent, style = MonoMicro)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "CONTEST",
                            style = MonoMetricMedium,
                            color = TechColors.TextPrimary
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "// NET",
                            style = MonoMicro,
                            color = TechColors.CyanAccent
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NetworkBadgePill(
                            networkState = networkState,
                            onClick = { showNetworkSheet = true }
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(TechColors.SurfaceElevated)
                                .border(1.dp, TechColors.BorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { showSettingsSheet = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Настройки и о приложении",
                                tint = TechColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            if (hasActiveAlerts) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(TechColors.CyanAccent)
                                )
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TechColors.BorderSubtle)
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TechColors.SurfaceCard)
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TechColors.BorderSubtle)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AppTab.entries.forEach { tab ->
                        val active = currentTab == tab
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (active) TechColors.CyanDim.copy(alpha = 0.65f)
                                    else TechColors.SurfaceCard
                                )
                                .clickable { currentTab = tab }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (active) TechColors.CyanAccent else TechColors.TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = tab.label.uppercase(),
                                style = MonoMicro,
                                color = if (active) TechColors.CyanAccent else TechColors.TextMuted
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.MONITOR -> MonitorScreen(
                    profiles = profiles,
                    selectedProfile = selectedProfile,
                    networkState = networkState,
                    sessionState = sessionState,
                    onSelectProfile = vm::selectProfile,
                    onEditProfile = {
                        vm.refreshNetworkTelemetry()
                        editingProfile = it
                        showEditor = true
                    },
                    onCreateProfile = {
                        vm.refreshNetworkTelemetry()
                        editingProfile = null
                        showEditor = true
                    },
                    onOpenNetworkSheet = { showNetworkSheet = true },
                    onStart = {
                        selectedProfile?.let { profile -> startWithPermissions(profile) { vm.startProfile(profile) } }
                    },
                    onStop = vm::stopTest,
                    onCopyReport = ::copyReport,
                    onShareReport = ::shareReport,
                    onExportCsv = ::exportCsvReport
                )

                AppTab.PROFILES -> ProfilesScreen(
                    profiles = profiles,
                    selectedProfileId = selectedProfileId,
                    isTestRunning = isRunning,
                    onCreateProfile = {
                        vm.refreshNetworkTelemetry()
                        editingProfile = null
                        showEditor = true
                    },
                    onEditProfile = {
                        vm.refreshNetworkTelemetry()
                        editingProfile = it
                        showEditor = true
                    },
                    onDeleteProfile = vm::deleteProfile,
                    onSelectProfile = vm::selectProfile,
                    onRunProfile = { profile ->
                        startWithPermissions(profile) {
                            vm.startProfile(profile)
                            currentTab = AppTab.MONITOR
                        }
                    }
                )

                AppTab.HISTORY -> HistoryScreen(
                    reports = reports,
                    loadPage = vm::page,
                    onCopyReport = ::copyReport,
                    onShareReport = ::shareReport,
                    onExportCsv = ::exportCsvReport,
                    onDeleteReport = vm::deleteReport,
                    onClearAll = vm::clearHistory
                )
            }
        }
    }

    if (showNetworkSheet) {
        NetworkSelectorSheet(
            networkState = networkState,
            isTestRunning = isRunning,
            onRefresh = vm::refreshNetworkTelemetry,
            onSelectNetwork = vm::selectNetwork,
            onDismiss = { showNetworkSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsAboutSheet(
            settings = settings,
            onUpdateSettings = vm::updateSettings,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showEditor) {
        ProfileEditorDialog(
            initialProfile = editingProfile,
            detectedGateway = networkState.activeGateway,
            onDismiss = {
                showEditor = false
                editingProfile = null
            },
            onSave = { saved ->
                vm.saveProfile(saved)
                showEditor = false
                editingProfile = null
            }
        )
    }
}
