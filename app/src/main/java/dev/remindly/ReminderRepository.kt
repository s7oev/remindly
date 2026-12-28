package dev.remindly

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.*

class ReminderRepository private constructor(context: Context) {
    private val db = AppDatabase.get(context)
    private val dao = db.reminders()
    private val scheduler = AlarmScheduler(context)
    private val mutex = Mutex()

    val reminders = dao.observe()
    val history = dao.history()

    fun exactAllowed() = scheduler.exactAllowed()

    suspend fun save(id: Long?, title: String, description: String, at: Long, repeat: Repeat, days: Int) = mutex.withLock {
        val error = Timing.validate(title, at, System.currentTimeMillis(), repeat, days)
        require(error == null) { error ?: "Invalid reminder" }
        val old = id?.let { requireNotNull(dao.get(it)) { "Reminder no longer exists" } }
        check(old?.enabled == false || scheduler.exactAllowed()) {
            "Allow exact alarms in diagnostics to schedule reminders"
        }
        val reminder = if (old != null && at == old.next && repeat.name == old.repeat && days == old.days) {
            old.copy(title = title.trim(), description = description.trim())
        } else Reminder(
            id = old?.id ?: 0,
            title = title.trim(),
            description = description.trim(),
            anchor = at,
            zone = ZoneId.systemDefault().id,
            repeat = repeat.name,
            days = days,
            enabled = old?.enabled ?: true,
            generation = (old?.generation ?: 0) + 1
        )
        val saved = if (old == null) {
            reminder.copy(id = dao.insert(reminder))
        } else {
            dao.update(reminder)
            reminder
        }
        scheduler.schedule(saved)
    }

    suspend fun delete(id: Long) = mutex.withLock {
        scheduler.cancel(id)
        dao.delete(id)
    }

    suspend fun enable(id: Long, enabled: Boolean) = mutex.withLock {
        val reminder = dao.get(id) ?: return@withLock
        check(!enabled || scheduler.exactAllowed()) {
            "Allow exact alarms in diagnostics to enable reminders"
        }
        val now = System.currentTimeMillis()
        val updated = reminder.copy(
            enabled = enabled,
            state = "scheduled",
            next = if (enabled && reminder.next <= now) now + 1000 else reminder.next,
            ringUntil = 0,
            generation = reminder.generation + 1
        )
        dao.update(updated)
        scheduler.schedule(updated)
    }

    suspend fun duplicate(id: Long) = mutex.withLock {
        val reminder = dao.get(id) ?: return@withLock
        val at = maxOf(System.currentTimeMillis() + 60_000, reminder.next)
        val copy = reminder.copy(
            id = 0, title = "${reminder.title} (copy)",
            anchor = at, original = at, next = at,
            enabled = true, state = "scheduled", snoozes = 0, generation = 1, ringUntil = 0
        )
        scheduler.schedule(copy.copy(id = dao.insert(copy)))
    }

    suspend fun claim(id: Long, generation: Long, until: Long): Boolean = mutex.withLock {
        val reminder = dao.get(id) ?: return@withLock false
        val now = System.currentTimeMillis()
        val seconds = maxOf(1, (until - now + 999) / 1000)
        val claimed = Transitions.claim(reminder, generation, now, seconds) ?: return@withLock false
        dao.update(claimed)
        true
    }

    suspend fun snooze(id: Long, at: Long, generation: Long? = null): Boolean = mutex.withLock {
        val reminder = dao.get(id) ?: return@withLock false
        if (generation != null && reminder.generation != generation) return@withLock false
        val updated = Transitions.snooze(reminder, at, System.currentTimeMillis()) ?: return@withLock false
        check(scheduler.exactAllowed()) { "Exact alarm access is required" }
        dao.update(updated)
        scheduler.schedule(updated)
        true
    }

    suspend fun complete(id: Long, generation: Long? = null) = mutex.withLock {
        val reminder = dao.get(id) ?: return@withLock
        if (reminder.state != "ringing" || (generation != null && reminder.generation != generation)) return@withLock
        val now = System.currentTimeMillis()
        val next = Timing.next(reminder.anchor, maxOf(now, reminder.original),
            ZoneId.of(reminder.zone), Repeat.valueOf(reminder.repeat), reminder.days)
        db.withTransaction {
            dao.complete(Completion(title = reminder.title, original = reminder.original, completed = now))
            if (next == null) {
                dao.delete(id)
            } else {
                dao.update(reminder.copy(original = next, next = next, state = "scheduled", snoozes = 0,
                    generation = reminder.generation + 1, ringUntil = 0))
            }
        }
        if (next == null) scheduler.cancel(id)
        else dao.get(id)?.let(scheduler::schedule)
    }

    suspend fun requeueRinging() = mutex.withLock {
        dao.all().filter { it.state == "ringing" }.forEach { reminder ->
            dao.update(reminder.copy(state = "scheduled", next = System.currentTimeMillis() + 1000,
                ringUntil = 0, generation = reminder.generation + 1))
        }
    }

    suspend fun restore() = mutex.withLock {
        for (reminder in dao.all()) {
            val updated = reminder.inSystemZone()
            if (updated != reminder) dao.update(updated)
            if (exactAllowed()) scheduler.schedule(updated)
            else scheduler.cancel(updated.id)
        }
    }

    private fun Reminder.inSystemZone(): Reminder {
        val current = ZoneId.systemDefault()
        if (repeat == Repeat.NONE.name || zone == current.id) return this
        val previous = ZoneId.of(zone)
        fun shift(time: Long): Long = Instant.ofEpochMilli(time).atZone(previous).toLocalDateTime()
            .atZone(current).toInstant().toEpochMilli()
        return copy(anchor = shift(anchor), original = shift(original),
            next = if (snoozes == 0L && state == "scheduled") shift(next) else next,
            zone = current.id, generation = generation + 1)
    }

    companion object {
        @Volatile private var instance: ReminderRepository? = null

        fun get(context: Context): ReminderRepository = instance ?: synchronized(this) {
            instance ?: ReminderRepository(context.applicationContext).also { instance = it }
        }
    }
}
