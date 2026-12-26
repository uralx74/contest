package com.contest.net

import android.app.Application
import kotlinx.coroutines.*
import com.contest.net.data.HistoryRepository
import com.contest.net.data.ProfileRepository
import com.contest.net.data.SettingsRepository
import com.contest.net.network.LossAlertNotifier
import com.contest.net.network.NetworkMonitor
import com.contest.net.network.PingSessionEngine
import com.contest.net.network.SystemPingExecutor

class ConTestApp : Application() {

    lateinit var profileRepository: ProfileRepository
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var networkMonitor: NetworkMonitor
        private set

    lateinit var lossAlertNotifier: LossAlertNotifier
        private set

    lateinit var sessionEngine: PingSessionEngine
        private set

    override fun onCreate() {
        super.onCreate()
        profileRepository = ProfileRepository(this)
        historyRepository = HistoryRepository(this)
        val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        io.launch { profileRepository.retry() }
        io.launch { historyRepository.retry() }
        settingsRepository = SettingsRepository(this)
        networkMonitor = NetworkMonitor(this)
        lossAlertNotifier = LossAlertNotifier(this)
        sessionEngine = PingSessionEngine(
            pingRunner = SystemPingExecutor(),
            networkMonitor = networkMonitor,
            historyRepository = historyRepository,
            onLoss = { lossAlertNotifier.notifyPacketLossIfEnabled(settingsRepository.settings.value, it) },
            clock = android.os.SystemClock::elapsedRealtime
        )
    }
}
