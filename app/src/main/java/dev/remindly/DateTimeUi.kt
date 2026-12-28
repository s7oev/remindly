package dev.remindly

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatTime(ms: Long, pattern: String = "EEE, MMM d · HH:mm"): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

fun pickDateTime(context: Context, initial: Long, selected: (Long) -> Unit) {
    val date = Instant.ofEpochMilli(initial).atZone(ZoneId.systemDefault())
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            selected(LocalDate.of(year, month + 1, day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        }, date.hour, date.minute, android.text.format.DateFormat.is24HourFormat(context)).show()
    }, date.year, date.monthValue - 1, date.dayOfMonth).show()
}

fun tomorrow(): Long = LocalDate.now().plusDays(1).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun quickTime(option: String): Long = when (option) {
    "15 min" -> System.currentTimeMillis() + 15 * 60_000
    "30 min" -> System.currentTimeMillis() + 30 * 60_000
    "1 hour" -> System.currentTimeMillis() + 60 * 60_000
    "Tonight" -> LocalDate.now().atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        .takeIf { it > System.currentTimeMillis() } ?: tomorrow()
    else -> tomorrow()
}

