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
fun ReminderCard(r: Reminder, vm: ReminderViewModel, edit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(formatTime(r.next, "HH:mm") + if (r.state == "ringing") " · Ringing" else "", color = MaterialTheme.colorScheme.primary)
                }
                Switch(checked = r.enabled, onCheckedChange = { vm.enable(r.id, it) })
                Box {
                    IconButton(onClick = { menu = true }) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; edit() })
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; vm.duplicate(r.id) })
                        DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; deleting = true })
                    }
                }
            }
            if (r.description.isNotBlank()) Text(r.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.snoozes > 0) Text("Snoozed ${r.snoozes} · Originally ${formatTime(r.original)}", style = MaterialTheme.typography.bodySmall)
            if (r.repeat != Repeat.NONE.name) Text(r.repeat.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium)
        }
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete reminder?") },
        confirmButton = { TextButton(onClick = { deleting = false; vm.delete(r.id) }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } })
}
