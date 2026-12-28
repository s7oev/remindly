package dev.remindly

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CalendarScreen(rows: List<Reminder>, vm: ReminderViewModel, edit: (Reminder) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    val entries = remember(rows, month) { rows.flatMap { r -> occurrences(r, month).map { r to it } } }
    val byDate = remember(entries) {
        entries.groupBy { Instant.ofEpochMilli(it.second).atZone(ZoneId.systemDefault()).toLocalDate() }
    }
    val dayEntries = byDate[selected].orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp)
    ) {
        item { MonthHeader(month) { newMonth ->
            month = newMonth
            selected = newMonth.atDay(1)
        } }
        item { MonthGrid(month, selected, byDate.keys) { selected = it } }
        item {
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text(selected.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())),
                style = MaterialTheme.typography.titleMedium)
            if (dayEntries.isEmpty()) {
                Text("No reminders on this day", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(dayEntries) { (reminder, _) ->
            ReminderCard(reminder, vm) { edit(reminder) }
        }
    }
}

@Composable
private fun MonthHeader(month: YearMonth, change: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = { change(month.minusMonths(1)) }) { Text("‹", style = MaterialTheme.typography.headlineMedium) }
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())), style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = { change(month.plusMonths(1)) }) { Text("›", style = MaterialTheme.typography.headlineMedium) }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, selected: LocalDate, marked: Set<LocalDate>, select: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEach {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it) }
        }
    }
    val offset = month.atDay(1).dayOfWeek.value - 1
    val weeks = (offset + month.lengthOfMonth() + 6) / 7
    repeat(weeks) { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { column ->
                val day = week * 7 + column - offset + 1
                Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                    if (day in 1..month.lengthOfMonth()) {
                        val date = month.atDay(day)
                        DayCell(date, date == selected, date in marked) { select(date) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, selected: Boolean, marked: Boolean, select: () -> Unit) {
    Surface(onClick = select, shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
        Column(Modifier.size(42.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(date.dayOfMonth.toString())
            if (marked) Text("•", color = MaterialTheme.colorScheme.primary)
        }
    }
}
