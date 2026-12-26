package com.contest.net.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("contest_settings_v1", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings = AppSettings(
        keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
        vibrateOnLoss = prefs.getBoolean(KEY_VIBRATE_ON_LOSS, false),
        soundOnLoss = prefs.getBoolean(KEY_SOUND_ON_LOSS, false),
        alertConsecutiveLosses = prefs.getInt(KEY_ALERT_CONSECUTIVE, 2).coerceIn(1, 10)
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit {
            putBoolean(KEY_KEEP_SCREEN_ON, next.keepScreenOn)
            putBoolean(KEY_VIBRATE_ON_LOSS, next.vibrateOnLoss)
            putBoolean(KEY_SOUND_ON_LOSS, next.soundOnLoss)
            putInt(KEY_ALERT_CONSECUTIVE, next.alertConsecutiveLosses)
        }
    }

    companion object {
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_VIBRATE_ON_LOSS = "vibrate_on_loss"
        private const val KEY_SOUND_ON_LOSS = "sound_on_loss"
        private const val KEY_ALERT_CONSECUTIVE = "alert_consecutive_losses"
    }
}
