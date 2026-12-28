package dev.remindly

import android.app.Service
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

class RingingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repo: ReminderRepository
    private lateinit var notifications: AlarmNotifications
    private lateinit var playback: AlarmPlayback
    private var active = emptyList<Reminder>()
    private var settings = Settings()
    private var ready = false
    private var pendingStarts = 0

    override fun onCreate() {
        super.onCreate()
        repo = ReminderRepository.get(this)
        notifications = AlarmNotifications(this)
        playback = AlarmPlayback(this)
        notifications.createChannels()
        startForeground(1, notifications.foreground())
        observeReminders()
        monitorTimeouts()
    }

    private fun observeReminders() = scope.launch {
        settings = Preferences(this@RingingService).flow.first()
        ready = true
        repo.reminders.collect { rows ->
            active = rows.filter { it.enabled && it.state == "ringing" }
            reconcile()
        }
    }

    private fun monitorTimeouts() = scope.launch {
        while (isActive) {
            val now = System.currentTimeMillis()
            active.filter { it.ringUntil <= now }.forEach { reminder ->
                Transitions.timeout(reminder, now, settings.autoMinutes)?.let {
                    repo.snooze(reminder.id, it.next, reminder.generation)
                }
            }
            delay(500)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pendingStarts++
        scope.launch {
            try {
                val config = Preferences(this@RingingService).flow.first()
                if (intent != null) {
                    repo.claim(intent.getLongExtra("id", -1), intent.getLongExtra("generation", -1),
                        System.currentTimeMillis() + config.ringSeconds * 1000)
                }
            } finally {
                pendingStarts--
                // Room invalidation is asynchronous. Read current rows before stopping.
                active = AppDatabase.get(this@RingingService).reminders().all().filter { it.enabled && it.state == "ringing" }
                reconcile()
            }
        }
        return START_STICKY
    }

    private fun reconcile() {
        if (!ready) return
        notifications.update(active)
        if (active.isNotEmpty()) {
            playback.start(settings)
        } else {
            playback.stop()
            if (pendingStarts == 0) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        playback.stop()
        notifications.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
