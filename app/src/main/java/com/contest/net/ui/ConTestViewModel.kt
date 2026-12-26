package com.contest.net.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.contest.net.ConTestApp
import com.contest.net.data.AppSettings
import com.contest.net.data.LiveSessionState
import com.contest.net.data.TestProfile
import com.contest.net.data.TestSessionReport
import com.contest.net.network.NetworkState
import com.contest.net.network.PingForegroundService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ConTestViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ConTestApp
    private val profileRepo = app.profileRepository
    private val historyRepo = app.historyRepository
    private val settingsRepo = app.settingsRepository
    private val networkMonitor = app.networkMonitor
    private val sessionEngine = app.sessionEngine

    val profiles: StateFlow<List<TestProfile>> = profileRepo.profiles
    val selectedProfileId: StateFlow<String?> = profileRepo.selectedProfileId
    val historyError = historyRepo.error
    val profileError = profileRepo.error
    val canRecover = profileRepo.recoveryAvailable
    fun recoverProfiles() { viewModelScope.launch { profileRepo.recover() } }
    fun retryStorage() {
        viewModelScope.launch { profileRepo.retry() }
        viewModelScope.launch { historyRepo.retry() }
    }
    suspend fun page(id: String, offset: Int, size: Int) = historyRepo.page(id, offset, size)
    val reports: StateFlow<List<TestSessionReport>> = historyRepo.reports
    val settings: StateFlow<AppSettings> = settingsRepo.settings
    val networkState: StateFlow<NetworkState> = networkMonitor.state
    val sessionState: StateFlow<LiveSessionState> = sessionEngine.sessionState

    val selectedProfile: StateFlow<TestProfile?> = combine(
        profiles,
        selectedProfileId
    ) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, profileRepo.profiles.value.firstOrNull())

    fun selectProfile(profileId: String) {
        if (!sessionEngine.isRunning()) {
            profileRepo.selectProfile(profileId)
        }
    }

    fun saveProfile(profile: TestProfile) {
        viewModelScope.launch {
            profileRepo.upsertProfile(profile)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            profileRepo.deleteProfile(profileId)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsRepo.update(transform)
    }

    fun refreshNetworkTelemetry() {
        networkMonitor.refreshTelemetry()
    }

    fun selectNetwork(networkHandle: Long?) {
        networkMonitor.selectNetwork(networkHandle)
    }

    fun startProfile(profile: TestProfile) {
        if (sessionEngine.isRunning()) return
        profileRepo.selectProfile(profile.id)
        PingForegroundService.start(app, profile.id)
    }

    fun stopTest() {
        sessionEngine.stopSession()
    }

    fun clearSessionSummary() {
        sessionEngine.resetToIdle()
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            historyRepo.deleteReport(reportId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepo.clearAll()
        }
    }
}
