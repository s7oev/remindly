package dev.remindly

import java.time.YearMonth
import java.time.ZoneId

fun occurrences(reminder: Reminder, month: YearMonth): List<Long> {
    if (!reminder.enabled) return emptyList()
    val zone = ZoneId.of(reminder.zone)
    val start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val result = mutableListOf<Long>()
    if (reminder.next in start until end) result.add(reminder.next)
    var cursor = maxOf(start - 1, reminder.original)
    while (true) {
        val next = Timing.next(reminder.anchor, cursor, zone, Repeat.valueOf(reminder.repeat), reminder.days) ?: break
        if (next >= end) break
        if (next != reminder.next && next >= start) result.add(next)
        cursor = next
    }
    return result.sorted()
}
