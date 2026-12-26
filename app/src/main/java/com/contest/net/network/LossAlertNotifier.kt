package com.contest.net.network

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.contest.net.data.AppSettings
import java.util.concurrent.atomic.AtomicLong

/**
 * Triggers short tactile vibration and/or crisp technical beep on consecutive packet losses,
 * with a cooldown to prevent continuous buzzing when multiple hosts fail together.
 */
class LossAlertNotifier(context: Context) {

    private val appContext = context.applicationContext
    private val lastAlertAtMs = AtomicLong(0L)

    fun notifyPacketLossIfEnabled(settings: AppSettings, consecutiveLosses: Int) {
        if (!settings.vibrateOnLoss && !settings.soundOnLoss) return
        if (consecutiveLosses < settings.alertConsecutiveLosses.coerceAtLeast(1)) return

        val now = android.os.SystemClock.elapsedRealtime()
        val prev = lastAlertAtMs.get()
        if (prev > 0 && now - prev < COOLDOWN_MS) return
        if (!lastAlertAtMs.compareAndSet(prev, now)) return

        if (settings.vibrateOnLoss) {
            triggerVibration()
        }
        if (settings.soundOnLoss) {
            triggerBeep()
        }
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(
                VibrationEffect.createOneShot(90L, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (_: Exception) {
        }
    }

    private fun triggerBeep() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 130)
            // Release after tone completes in a tiny daemon thread to avoid blocking ping engine
            Thread {
                try {
                    Thread.sleep(220)
                } catch (_: InterruptedException) {
                } finally {
                    try { tg.release() } catch (_: Exception) { }
                }
            }.apply { isDaemon = true }.start()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val COOLDOWN_MS = 2500L
    }
}
