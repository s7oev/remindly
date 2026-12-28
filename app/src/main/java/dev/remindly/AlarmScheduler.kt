package dev.remindly

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

class AlarmScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    fun cancel(id: Long) {
        val existing = PendingIntent.getBroadcast(context, 0, alarmIntent(id),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        alarms.cancel(existing)
        existing.cancel()
    }

    fun schedule(reminder: Reminder) {
        cancel(reminder.id)
        if (!reminder.enabled || reminder.state != "scheduled") return
        check(exactAllowed()) { "Allow exact alarms in diagnostics to schedule reminders" }
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val delivery = PendingIntent.getBroadcast(context, 0,
            alarmIntent(reminder.id).putExtra("generation", reminder.generation),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(reminder.next, open), delivery)
        } catch (e: SecurityException) {
            throw IllegalStateException("Exact alarm access was revoked. Check alarm diagnostics.", e)
        }
    }

    private fun alarmIntent(id: Long): Intent = Intent(context, AlarmReceiver::class.java)
        .setData(Uri.parse("remindly://alarm/$id"))
        .putExtra("id", id)
}
