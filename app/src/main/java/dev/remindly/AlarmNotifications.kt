package dev.remindly

import android.app.*
import android.content.*
import android.net.Uri
import androidx.core.app.NotificationCompat

class AlarmNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val shown = mutableSetOf<Long>()

    fun createChannels() {
        manager.createNotificationChannel(NotificationChannel(ALARMS, "Reminder alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        manager.createNotificationChannel(NotificationChannel(PLAYBACK, "Alarm playback", NotificationManager.IMPORTANCE_LOW))
    }

    fun foreground(): Notification = NotificationCompat.Builder(context, PLAYBACK)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("Remindly alarm")
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setOngoing(true)
        .build()

    fun update(active: List<Reminder>) {
        val ids = active.map { it.id }.toSet()
        (shown - ids).forEach {
            manager.cancel(TAG, it.hashCode())
            shown.remove(it)
        }
        active.filter { it.id !in shown }.forEach {
            manager.notify(TAG, it.id.hashCode(), build(it))
            shown.add(it.id)
        }
    }

    fun clear() = update(emptyList())

    private fun build(reminder: Reminder): Notification {
        val open = PendingIntent.getActivity(context, reminder.id.hashCode(),
            Intent(context, AlarmActivity::class.java).setData(Uri.parse("remindly://ring/${reminder.id}")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, ALARMS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(reminder.title)
            .setContentText(reminder.description.ifBlank { "Reminder due" })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, "Complete", action(reminder, "complete"))
            .addAction(0, "Snooze", action(reminder, "snooze"))
            .build()
    }

    private fun action(reminder: Reminder, name: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(name)
            .setData(Uri.parse("remindly://action/${reminder.id}/${reminder.generation}/$name"))
            .putExtra("id", reminder.id)
            .putExtra("generation", reminder.generation)
        return PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val ALARMS = "alarms"
        private const val PLAYBACK = "playback"
        private const val TAG = "ring"
    }
}
