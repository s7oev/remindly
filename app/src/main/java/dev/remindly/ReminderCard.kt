package dev.remindly

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun EmptyState(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(48.dp))
        Text("◷", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ReminderCard(reminder: Reminder, vm: ReminderViewModel, edit: () -> Unit) {
    var deleting by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            ReminderCardHeader(reminder, onEnable = { vm.enable(reminder.id, it) },
                onEdit = edit, onDuplicate = { vm.duplicate(reminder.id) }, onDelete = { deleting = true })
            ReminderDetails(reminder)
        }
    }
    if (deleting) {
        AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete reminder?") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    vm.delete(reminder.id)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } })
    }
}

@Composable
private fun ReminderCardHeader(
    reminder: Reminder,
    onEnable: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(reminder.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            val status = if (reminder.state == "ringing") " · Ringing" else ""
            Text(formatTime(reminder.next, "HH:mm") + status, color = MaterialTheme.colorScheme.primary)
        }
        Switch(checked = reminder.enabled, onCheckedChange = onEnable)
        ReminderMenu(onEdit, onDuplicate, onDelete)
    }
}

@Composable
private fun ReminderMenu(edit: () -> Unit, duplicate: () -> Unit, delete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            listOf("Edit" to edit, "Duplicate" to duplicate, "Delete" to delete).forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    expanded = false
                    action()
                })
            }
        }
    }
}

@Composable
private fun ReminderDetails(reminder: Reminder) {
    if (reminder.description.isNotBlank()) {
        Text(reminder.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (reminder.snoozes > 0) {
        Text("Snoozed ${reminder.snoozes} · Originally ${formatTime(reminder.original)}",
            style = MaterialTheme.typography.bodySmall)
    }
    if (reminder.repeat != Repeat.NONE.name) {
        Text(reminder.repeat.lowercase().replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelMedium)
    }
}
