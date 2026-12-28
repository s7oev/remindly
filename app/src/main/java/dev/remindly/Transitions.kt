package dev.remindly

object Transitions {
    fun claim(r: Reminder, generation: Long, now: Long, durationSeconds: Long): Reminder? {
        if (!r.enabled || r.state != "scheduled" || r.generation != generation || r.next > now + 1000) return null
        return r.copy(state = "ringing", ringUntil = Timing.snooze(now, 1) - 60_000 + durationSeconds * 1000)
    }
    fun snooze(r: Reminder, at: Long, now: Long): Reminder? {
        if (r.state != "ringing" || at <= now) return null
        return r.copy(next = at, state = "scheduled", snoozes = r.snoozes + 1,
            generation = r.generation + 1, ringUntil = 0)
    }
    fun timeout(r: Reminder, now: Long, autoMinutes: Long): Reminder? {
        if (r.state != "ringing" || r.ringUntil > now) return null
        return snooze(r, Timing.snooze(now, autoMinutes), now)
    }
}
