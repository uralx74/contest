package com.contest.net.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal class ProfileFile(private val storage: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun load(): List<TestProfile> {
        if (!storage.exists()) return ProfileRepository.defaultProfiles().also(::save)
        val profiles = try {
            json.decodeFromString<List<TestProfile>>(storage.readText())
        } catch (e: IllegalArgumentException) {
            val backup = File(storage.parentFile, storage.name + ".damaged")
            if (!backup.exists()) storage.copyTo(backup)
            throw IllegalStateException("Повреждены профили. Копия сохранена в ${backup.name}", e)
        }
        return profiles.map(ProfileLimits::normalize)
    }

    private val previous = File(storage.parentFile, storage.name + ".previous")

    fun recover(): List<TestProfile> {
        val restored = if (previous.isFile) {
            json.decodeFromString<List<TestProfile>>(previous.readText()).map(ProfileLimits::normalize)
        } else ProfileRepository.defaultProfiles()
        if (storage.exists()) storage.copyTo(File(storage.parentFile, storage.name + ".damaged-" + System.currentTimeMillis()))
        commit(restored)
        return restored
    }

    fun save(profiles: List<TestProfile>) {
        if (storage.isFile) storage.copyTo(previous, overwrite = true)
        commit(profiles)
    }

    private fun commit(profiles: List<TestProfile>) {
        val temp = File(storage.parentFile, storage.name + ".tmp")
        temp.outputStream().use {
            it.write(json.encodeToString(profiles).toByteArray())
            it.fd.sync()
        }
        Files.move(temp.toPath(), storage.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}

class ProfileRepository(context: Context) {
    private val file = ProfileFile(File(context.filesDir, "profiles_v1.json"))
    private val prefs = context.getSharedPreferences("contest_prefs", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val _profiles = MutableStateFlow<List<TestProfile>>(emptyList())
    val profiles = _profiles.asStateFlow()
    private val _selectedProfileId = MutableStateFlow<String?>(null)
    val selectedProfileId = _selectedProfileId.asStateFlow()
    val error = MutableStateFlow<String?>(null)
    val recoveryAvailable = MutableStateFlow(false)
    private var initialized = false
    private var retryOperation: (() -> Unit)? = null

    private fun initialize() {
        if (initialized) return
        val list = try { file.load() } catch (e: IllegalStateException) {
            recoveryAvailable.value = true
            throw e
        }
        recoveryAvailable.value = false
        val saved = prefs.getString(KEY_SELECTED_PROFILE, null)
        _profiles.value = list
        _selectedProfileId.value = list.firstOrNull { it.id == saved }?.id ?: list.firstOrNull()?.id
        initialized = true
    }

    private suspend fun perform(action: (() -> Unit)?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val operation = action ?: retryOperation
            try {
                initialize()
                operation?.invoke()
                retryOperation = null
                error.value = null
            } catch (e: Exception) {
                retryOperation = operation
                error.value = "Профили не сохранены или недоступны. " + e.message.orEmpty().take(120)
            }
        }
    }

    suspend fun retry() = perform(null)

    suspend fun recover() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!recoveryAvailable.value) return@withLock
            try {
                file.recover()
                initialize()
                retryOperation = null
                error.value = null
            } catch (e: Exception) {
                error.value = "Не удалось восстановить профили. " + e.message.orEmpty().take(80)
            }
        }
    }

    fun selectProfile(profileId: String) {
        if (_profiles.value.any { it.id == profileId }) {
            _selectedProfileId.value = profileId
            prefs.edit { putString(KEY_SELECTED_PROFILE, profileId) }
        }
    }

    suspend fun upsertProfile(profile: TestProfile) = perform {
        val updated = _profiles.value.toMutableList()
        val index = updated.indexOfFirst { it.id == profile.id }
        if (index < 0) updated.add(0, profile) else updated[index] = profile
        file.save(updated)
        _profiles.value = updated
        selectProfile(profile.id)
    }

    suspend fun deleteProfile(profileId: String) = perform {
        val updated = _profiles.value.filterNot { it.id == profileId }
        file.save(updated)
        _profiles.value = updated
        if (_selectedProfileId.value == profileId) {
            val next = updated.firstOrNull()?.id
            _selectedProfileId.value = next
            prefs.edit { putString(KEY_SELECTED_PROFILE, next) }
        }
    }

    companion object {
        private const val KEY_SELECTED_PROFILE = "selected_profile_id"

        fun defaultProfiles(): List<TestProfile> = listOf(
            TestProfile(
                id = "default-basic",
                name = "Базовый интернет",
                hosts = listOf("ya.ru", "8.8.8.8", "1.1.1.1"),
                durationSeconds = 60,
                intervalSeconds = 10,
                pingPeriodMs = 1000L,
                pingTimeoutSeconds = 2
            ),
            TestProfile(
                id = "default-extended",
                name = "Расширенный (5 узлов)",
                hosts = listOf("ya.ru", "77.88.8.8", "8.8.8.8", "1.1.1.1", "google.com"),
                durationSeconds = 300,
                intervalSeconds = 30,
                pingPeriodMs = 1000L,
                pingTimeoutSeconds = 2
            )
        )
    }
}
