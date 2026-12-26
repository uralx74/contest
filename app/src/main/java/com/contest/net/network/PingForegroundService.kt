package com.contest.net.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.contest.net.ConTestApp
import com.contest.net.MainActivity
import com.contest.net.R
import com.contest.net.data.ReportFormatter
import com.contest.net.data.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class PingForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as ConTestApp
        val engine = app.sessionEngine

        when (intent?.action) {
            ACTION_STOP -> {
                if (engine.isRunning()) engine.stopSession() else stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (engine.isRunning()) return START_NOT_STICKY
                val profileId = intent.getStringExtra(EXTRA_PROFILE_ID)
                val profile = app.profileRepository.profiles.value.firstOrNull { it.id == profileId }
                if (profile == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                val notification = buildNotification(
                    title = "ConTest · ${profile.name}",
                    text = "Инициализация тестирования (${profile.hosts.size} адр.)..."
                )
                startForegroundCompat(notification)
                val wakeDurationSec = if (profile.unlimitedDuration) 6 * 3600 else profile.durationSeconds
                acquireWakeLock(wakeDurationSec)

                val accepted = engine.startSession(profile) {
                    serviceScope.launch {
                        if (!engine.isRunning()) stopForegroundAndSelf()
                    }
                }
                if (accepted) observeProgress(engine) else if (!engine.isRunning()) stopForegroundAndSelf()
            }
            else -> {
                if (!engine.isRunning()) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun observeProgress(engine: PingSessionEngine) {
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            engine.sessionState.collectLatest { state ->
                if (state.status == SessionStatus.RUNNING) {
                    val profileName = state.activeProfile?.name ?: "Тест связи"
                    val elapsed = ReportFormatter.formatDuration(state.elapsedSeconds)
                    val planned = if (state.unlimitedDuration) "∞" else ReportFormatter.formatDuration(state.plannedDurationSeconds)
                    val stats = state.overallLive
                    val body = "$elapsed/$planned · Отпр ${stats.sent} · Получ ${stats.received} (${ReportFormatter.formatPercent(stats.receivedPercent)}) · ${state.networkLabel}"
                    if (Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) return@collectLatest
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(title = "ConTest · $profileName", text = body)
                    )
                }
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun acquireWakeLock(durationSeconds: Int) {
        releaseWakeLock()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ConTest::PingSessionLock").apply {
                setReferenceCounted(false)
                acquire((durationSeconds + 30) * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun stopForegroundAndSelf() {
        observerJob?.cancel()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        (application as ConTestApp).sessionEngine.stopSession("Достигнут лимит фоновой работы Android")
        // Checkpoints are already durable. Do not keep Android waiting for disk or network I/O.
        stopForegroundAndSelf()
    }

    override fun onDestroy() {
        (application as ConTestApp).sessionEngine.stopSession("Фоновая служба остановлена")
        observerJob?.cancel()
        serviceScope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Активный тест связи",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Отображение прогресса анализа качества сети (ping)"
            setShowBadge(false)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PingForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_ping)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "СТОП", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "contest_ping_session"
        private const val NOTIFICATION_ID = 4091
        const val ACTION_START = "com.contest.net.action.START"
        const val ACTION_STOP = "com.contest.net.action.STOP"
        const val EXTRA_PROFILE_ID = "extra_profile_id"

        fun start(context: Context, profileId: String) {
            val intent = Intent(context, PingForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PROFILE_ID, profileId)
            }
            context.startForegroundService(intent)
        }

    }
}
