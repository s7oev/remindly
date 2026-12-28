package dev.remindly

import java.time.*

enum class Repeat { NONE, DAILY, WEEKLY, MONTHLY, WEEKDAYS }

object Timing {
    fun validate(title: String, at: Long, now: Long, repeat: Repeat, days: Int): String? = when {
        title.isBlank() -> "Enter a title"
        at <= now -> "Choose a future time"
        repeat == Repeat.WEEKDAYS && days and 127 == 0 -> "Select at least one weekday"
        else -> null
    }

    fun snooze(now: Long, minutes: Long): Long {
        require(minutes > 0)
        return Math.addExact(now, Math.multiplyExact(minutes, 60_000L))
    }

    fun next(anchor: Long, after: Long, zone: ZoneId, repeat: Repeat, days: Int): Long? {
        if (repeat == Repeat.NONE) return null
        val base = Instant.ofEpochMilli(anchor).atZone(zone).toLocalDateTime()
        val cutoff = Instant.ofEpochMilli(after).atZone(zone).toLocalDateTime()
        val time = base.toLocalTime()
        var date = when (repeat) {
            Repeat.DAILY, Repeat.WEEKDAYS -> maxOf(base.toLocalDate(), cutoff.toLocalDate())
            Repeat.WEEKLY -> {
                val n = maxOf(0L, java.time.temporal.ChronoUnit.DAYS.between(base.toLocalDate(), cutoff.toLocalDate()) / 7)
                base.toLocalDate().plusWeeks(n)
            }
            Repeat.MONTHLY -> {
                val n = maxOf(0L, java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(base), YearMonth.from(cutoff)))
                base.toLocalDate().plusMonths(n)
            }
            else -> return null
        }
        while (true) {
            val instant = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
            val allowed = repeat != Repeat.WEEKDAYS || days and (1 shl (date.dayOfWeek.value - 1)) != 0
            if (instant > after && instant >= anchor && allowed) return instant
            date = when (repeat) {
                Repeat.WEEKLY -> date.plusWeeks(1)
                Repeat.MONTHLY -> YearMonth.from(date).plusMonths(1).let { it.atDay(minOf(base.dayOfMonth, it.lengthOfMonth())) }
                else -> date.plusDays(1)
            }
        }
    }
}
