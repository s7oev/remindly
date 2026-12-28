package dev.remindly

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.*

class Repository private constructor(private val context: Context) {
    private val db = AppDatabase.get(context)
    private val dao = db.reminders()
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val mutex = Mutex()
    val reminders = dao.observe()
    val history = dao.history()
    fun exactAllowed() = alarms.canScheduleExactAlarms()

    private fun intent(id: Long, generation: Long = 0): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java)
            .setData(Uri.parse("remindly://alarm/$id"))
            .putExtra("id", id).putExtra("generation", generation)
        return PendingIntent.getBroadcast(context, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun cancel(id: Long) {
        alarms.cancel(intent(id))
    }
    private fun schedule(r: Reminder) {
        cancel(r.id)
        if (!r.enabled || r.state != "scheduled" || !exactAllowed()) return
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(r.next, open), intent(r.id, r.generation))
        } catch (_: SecurityException) {
            // Permission can be revoked between the check and scheduling.
        }
    }
    suspend fun save(id: Long?, title: String, description: String, at: Long, repeat: Repeat, days: Int) = mutex.withLock {
        require(Timing.validate(title, at, System.currentTimeMillis(), repeat, days) == null)
        val old = id?.let { dao.get(it) }
        val r = Reminder(id = old?.id ?: 0, title = title.trim(), description = description.trim(),
            anchor = at, zone = ZoneId.systemDefault().id, repeat = repeat.name, days = days,
            enabled = old?.enabled ?: true, generation = (old?.generation ?: 0) + 1)
        if (old == null) {
            val key = dao.insert(r)
            schedule(r.copy(id = key))
        } else {
            cancel(old.id); dao.update(r); schedule(r)
        }
    }
    suspend fun delete(id: Long) = mutex.withLock { cancel(id); dao.delete(id) }
    suspend fun enable(id: Long, enabled: Boolean) = mutex.withLock {
        val r = dao.get(id) ?: return@withLock
        cancel(id)
        val next = if (enabled && r.next <= System.currentTimeMillis()) System.currentTimeMillis() + 1000 else r.next
        val updated = r.copy(enabled = enabled, state = "scheduled", next = next, ringUntil = 0, generation = r.generation + 1)
        dao.update(updated); schedule(updated)
    }
    suspend fun duplicate(id: Long) = mutex.withLock {
        val r = dao.get(id) ?: return@withLock
        val at = maxOf(System.currentTimeMillis() + 60_000, r.next)
        val copy = r.copy(id = 0, title = "${r.title} (copy)", anchor = at, original = at, next = at,
            enabled = true, state = "scheduled", snoozes = 0, generation = 1, ringUntil = 0)
        val key = dao.insert(copy); schedule(copy.copy(id = key))
    }
    suspend fun claim(id: Long, generation: Long, until: Long): Boolean = mutex.withLock {
        val r = dao.get(id) ?: return@withLock false
        if (!r.enabled || r.state != "scheduled" || r.generation != generation || r.next > System.currentTimeMillis() + 1000) return@withLock false
        dao.update(r.copy(state = "ringing", ringUntil = until))
        true
    }
    suspend fun snooze(id: Long, at: Long) = mutex.withLock {
        val r = dao.get(id) ?: return@withLock
        if (r.state != "ringing" || at <= System.currentTimeMillis()) return@withLock
        val updated = r.copy(next = at, state = "scheduled", snoozes = r.snoozes + 1,
            generation = r.generation + 1, ringUntil = 0)
        dao.update(updated); schedule(updated)
    }
    suspend fun complete(id: Long) = mutex.withLock {
        val r = dao.get(id) ?: return@withLock
        if (r.state != "ringing") return@withLock
        val now = System.currentTimeMillis()
        val next = Timing.next(r.anchor, maxOf(now, r.original), ZoneId.of(r.zone), Repeat.valueOf(r.repeat), r.days)
        cancel(id)
        db.withTransaction {
            dao.complete(Completion(title = r.title, original = r.original, completed = now))
            if (next == null) dao.delete(id)
            else dao.update(r.copy(original = next, next = next, state = "scheduled", snoozes = 0,
                generation = r.generation + 1, ringUntil = 0))
        }
        if (next != null) dao.get(id)?.let(::schedule)
    }
    suspend fun requeueRinging() = mutex.withLock {
        dao.all().filter { it.state == "ringing" }.forEach { r ->
            dao.update(r.copy(state = "scheduled", next = System.currentTimeMillis() + 1000,
                ringUntil = 0, generation = r.generation + 1))
        }
    }
    suspend fun restore(zoneChanged: Boolean = false) = mutex.withLock {
        for (r in dao.all()) {
            if (!r.enabled) { cancel(r.id); continue }
            if (r.state == "ringing") continue
            var updated = r
            if (zoneChanged && r.repeat != Repeat.NONE.name && r.zone != ZoneId.systemDefault().id) {
                val zone = ZoneId.systemDefault()
                fun shift(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.of(r.zone)).toLocalDateTime()
                    .atZone(zone).toInstant().toEpochMilli()
                updated = r.copy(anchor = shift(r.anchor), original = shift(r.original),
                    next = if (r.snoozes == 0L) shift(r.next) else r.next, zone = zone.id, generation = r.generation + 1)
                dao.update(updated)
            }
            schedule(updated)
        }
    }
    companion object {
        @Volatile private var instance: Repository? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Repository(context.applicationContext).also { instance = it }
        }
    }
}
