package dev.remindly

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private class ReminderDraft(existing: Reminder?) {
    var title by mutableStateOf(existing?.title ?: "")
    var description by mutableStateOf(existing?.description ?: "")
    var time by mutableLongStateOf(existing?.next?.takeIf { it > System.currentTimeMillis() } ?: quickTime("15 min"))
        private set
    var quickSelection by mutableStateOf(if (existing == null) "15 min" else null)
        private set

    fun selectQuickSchedule(option: String) {
        time = quickTime(option)
        quickSelection = option
    }

    fun selectCustomTime(value: Long) {
        time = value
        quickSelection = null
    }

    var repeat by mutableStateOf(existing?.repeat?.let(Repeat::valueOf) ?: Repeat.NONE)
    var days by mutableIntStateOf(existing?.days ?: 0)
    var error by mutableStateOf<String?>(null)

    fun submit(save: (String, String, Long, Repeat, Int) -> Unit) {
        error = Timing.validate(title, time, System.currentTimeMillis(), repeat, days)
        if (error == null) save(title, description, time, repeat, days)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(existing: Reminder?, onClose: () -> Unit, onSave: (String, String, Long, Repeat, Int) -> Unit) {
    val draft = remember(existing?.id) { ReminderDraft(existing) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(if (existing == null) "New reminder" else "Edit reminder") },
                navigationIcon = { TextButton(onClick = onClose) { Text("Back") } })
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(onClick = { draft.submit(onSave) },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    Text("Save reminder")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(draft.title, { draft.title = it }, label = { Text("Title") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(draft.description, { draft.description = it },
                label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
            ScheduleFields(draft)
            RepeatFields(draft)
            draft.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun ScheduleFields(draft: ReminderDraft) {
    val context = LocalContext.current
    Text("Quick schedule", style = MaterialTheme.typography.titleMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("15 min", "30 min", "1 hour", "Tonight", "Tomorrow").forEach { option ->
            FilterChip(
                selected = draft.quickSelection == option,
                onClick = { draft.selectQuickSchedule(option) },
                label = { Text(option) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }
    OutlinedButton(onClick = { pickDateTime(context, draft.time, draft::selectCustomTime) },
        modifier = Modifier.fillMaxWidth()) {
        Text(formatTime(draft.time, "EEEE, MMM d yyyy · HH:mm"))
    }
}

@Composable
private fun RepeatFields(draft: ReminderDraft) {
    var expanded by remember { mutableStateOf(false) }
    Text("Repeat", style = MaterialTheme.typography.titleMedium)
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(draft.repeat.name.lowercase().replaceFirstChar { it.uppercase() })
        }
        DropdownMenu(expanded, { expanded = false }) {
            Repeat.entries.forEach { choice ->
                DropdownMenuItem(text = { Text(choice.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    onClick = {
                        draft.repeat = choice
                        expanded = false
                    })
            }
        }
    }
    if (draft.repeat == Repeat.WEEKDAYS) WeekdayFields(draft)
}

@Composable
private fun WeekdayFields(draft: ReminderDraft) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { index, label ->
            FilterChip(selected = draft.days and (1 shl index) != 0,
                onClick = { draft.days = draft.days xor (1 shl index) }, label = { Text(label) })
        }
    }
}
