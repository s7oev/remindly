package dev.remindly

import android.app.*
import android.content.*
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.*
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*

private const val CHANNEL = "alarms"
private const val SERVICE_CHANNEL = "playback"

private fun channels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reminder alarms", NotificationManager.IMPORTANCE_HIGH).apply {
        setSound(null, null)
        enableVibration(false)
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    })
    nm.createNotificationChannel(NotificationChannel(SERVICE_CHANNEL, "Alarm playback", NotificationManager.IMPORTANCE_LOW))
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "complete" || intent.action == "snooze") {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val repo = Repository.get(context)
                    val id = intent.getLongExtra("id", -1)
                    if (intent.action == "complete") repo.complete(id)
                    else repo.snooze(id, Timing.snooze(System.currentTimeMillis(), Preferences(context).flow.first().defaultMinutes))
                } finally { pending.finish() }
            }
        } else {
            val service = Intent(context, RingingService::class.java)
                .putExtra("id", intent.getLongExtra("id", -1))
                .putExtra("generation", intent.getLongExtra("generation", -1))
            context.startForegroundService(service)
        }
    }
}

class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = Repository.get(context)
                // A reboot removes playback. Requeue interrupted sessions for delivery.
                if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    repo.requeueRinging()
                }
                repo.restore(intent.action == Intent.ACTION_TIMEZONE_CHANGED)
            } finally { pending.finish() }
        }
    }
}

class RingingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repo: Repository
    private var tone: Ringtone? = null
    private var wake: PowerManager.WakeLock? = null
    private var playing = false
    private val shown = mutableSetOf<Long>()
    private var active = emptyList<Reminder>()
    private var settings = Settings()
    private var ready = false
    private var pendingStarts = 0

    override fun onCreate() {
        super.onCreate()
        repo = Repository.get(this)
        channels(this)
        startForeground(1, NotificationCompat.Builder(this, SERVICE_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Remindly alarm")
            .setPriority(NotificationCompat.PRIORITY_LOW).setOngoing(true).build())
        scope.launch {
            settings = Preferences(this@RingingService).flow.first()
            ready = true
            repo.reminders.collect { rows ->
                active = rows.filter { it.enabled && it.state == "ringing" }
                reconcile()
            }
        }
        scope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                active.filter { it.ringUntil <= now }.forEach {
                    Transitions.timeout(it, now, settings.autoMinutes)?.let { next -> repo.snooze(it.id, next.next) }
                }
                delay(500)
            }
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
                // Room invalidation is asynchronous, so read the current rows before stopping.
                active = AppDatabase.get(this@RingingService).reminders().all().filter { it.enabled && it.state == "ringing" }
                reconcile()
            }
        }
        return START_STICKY
    }

    private fun reconcile() {
        if (!ready) return
        val nm = getSystemService(NotificationManager::class.java)
        val ids = active.map { it.id }.toSet()
        (shown - ids).forEach { nm.cancel("ring", it.hashCode()); shown.remove(it) }
        active.filter { it.id !in shown }.forEach { r ->
            val open = PendingIntent.getActivity(this, r.id.hashCode(),
                Intent(this, AlarmActivity::class.java).setData(Uri.parse("remindly://ring/${r.id}")),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            fun action(name: String): PendingIntent = PendingIntent.getBroadcast(this, 0,
                Intent(this, AlarmReceiver::class.java).setAction(name)
                    .setData(Uri.parse("remindly://action/${r.id}/$name")).putExtra("id", r.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(r.title).setContentText(r.description.ifBlank { "Reminder due" })
                .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true)
                .setContentIntent(open).setFullScreenIntent(open, true)
                .addAction(0, "Complete", action("complete")).addAction(0, "Snooze", action("snooze")).build()
            nm.notify("ring", r.id.hashCode(), notification)
            shown.add(r.id)
        }
        if (active.isNotEmpty() && !playing) startPlayback()
        if (active.isEmpty()) {
            stopPlayback()
            if (pendingStarts == 0) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
    }

    private fun startPlayback() {
        playing = true
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Remindly:alarm")
            .apply { acquire(24 * 60 * 60 * 1000L) }
        if (settings.sound) {
            val uri = if (settings.soundUri == "default") RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) else Uri.parse(settings.soundUri)
            tone = RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                isLooping = true
                volume = settings.volume
                play()
            }
        }
        if (settings.vibration) {
            val vibrator = getSystemService(Vibrator::class.java)
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
        }
    }
    private fun stopPlayback() {
        tone?.stop(); tone = null
        if (playing && settings.vibration) getSystemService(Vibrator::class.java).cancel()
        wake?.let { if (it.isHeld) it.release() }; wake = null
        playing = false
    }
    override fun onDestroy() { scope.cancel(); stopPlayback(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}
