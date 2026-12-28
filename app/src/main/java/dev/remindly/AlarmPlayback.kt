package dev.remindly

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator

class AlarmPlayback(private val context: Context) {
    private var tone: Ringtone? = null
    private var wake: PowerManager.WakeLock? = null
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private var vibrating = false

    fun start(settings: Settings) {
        if (wake != null) return
        wake = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Remindly:alarm")
            .apply { acquire(24 * 60 * 60 * 1000L) }
        if (settings.sound) playSound(settings)
        if (settings.vibration) {
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
            vibrating = true
        }
    }

    private fun playSound(settings: Settings) {
        val uri = if (settings.soundUri == "default") {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        } else Uri.parse(settings.soundUri)
        tone = RingtoneManager.getRingtone(context, uri)?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            isLooping = true
            volume = settings.volume
            play()
        }
    }

    fun stop() {
        tone?.stop()
        tone = null
        if (vibrating) vibrator.cancel()
        vibrating = false
        wake?.let { if (it.isHeld) it.release() }
        wake = null
    }
}
