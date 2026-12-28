package dev.remindly

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun AlarmPanel(reminder: Reminder, settings: Settings, complete: () -> Unit, snooze: (Long) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val snoozeMinutes: (Long) -> Unit = { snooze(Timing.snooze(System.currentTimeMillis(), it)) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AlarmHeading(reminder)
            AlarmPrimaryActions(settings.defaultMinutes, complete, snoozeMinutes)
            HorizontalDivider()
            SnoozeOptions(settings.presets, snoozeMinutes, snooze, onCustom = { custom = true })
        }
    }
    if (custom) CustomSnoozeDialog(dismiss = { custom = false }) {
        snoozeMinutes(it)
        custom = false
    }
}

@Composable
private fun AlarmHeading(reminder: Reminder) {
    Spacer(Modifier.height(16.dp))
    Text("REMINDER ALARM", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    Text(reminder.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
    if (reminder.description.isNotBlank()) Text(reminder.description, style = MaterialTheme.typography.bodyLarge)
    Text("Originally ${formatTime(reminder.original)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Snoozed ${reminder.snoozes} times", color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AlarmPrimaryActions(defaultMinutes: Long, complete: () -> Unit, snooze: (Long) -> Unit) {
    Button(onClick = { snooze(defaultMinutes) }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
        Text("Snooze · $defaultMinutes min", style = MaterialTheme.typography.titleLarge)
    }
    Button(onClick = complete, modifier = Modifier.fillMaxWidth().height(60.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
        Text("Complete", style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun SnoozeOptions(
    presets: List<Long>,
    minutes: (Long) -> Unit,
    until: (Long) -> Unit,
    onCustom: () -> Unit
) {
    val context = LocalContext.current
    Text("Other snooze options", style = MaterialTheme.typography.labelLarge)
    presets.chunked(3).forEach { group ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            group.forEach { value ->
                FilledTonalButton(onClick = { minutes(value) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(if (value >= 60 && value % 60 == 0L) "${value / 60}h" else "${value}m")
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { until(tomorrow()) }, modifier = Modifier.weight(1f)) { Text("Tomorrow") }
        OutlinedButton(onClick = onCustom, modifier = Modifier.weight(1f)) { Text("Custom") }
    }
    TextButton(onClick = {
        pickDateTime(context, System.currentTimeMillis() + 3600000) { at ->
            if (at > System.currentTimeMillis()) until(at)
            else Toast.makeText(context, "Choose a future time", Toast.LENGTH_SHORT).show()
        }
    }) { Text("Snooze until date and time") }
}

@Composable
private fun CustomSnoozeDialog(dismiss: () -> Unit, save: (Long) -> Unit) {
    var days by remember { mutableStateOf("0") }
    var hours by remember { mutableStateOf("0") }
    var minutes by remember { mutableStateOf("10") }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Custom snooze") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DurationField(days, { days = it }, "Days")
                DurationField(hours, { hours = it }, "Hours")
                DurationField(minutes, { minutes = it }, "Minutes")
                if (invalid) Text("Enter a positive duration up to 365 days", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val duration = Timing.durationMinutes(days, hours, minutes)
                if (duration == null) invalid = true else save(duration)
            }) { Text("Snooze") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun DurationField(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(value, change, label = { Text(label) }, singleLine = true)
}
