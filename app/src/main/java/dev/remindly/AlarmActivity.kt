package dev.remindly

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val repo = Repository.get(this)
        setContent {
            AppTheme {
                val rows by repo.reminders.collectAsState(initial = null)
                val settings by Preferences(this).flow.collectAsState(initial = Settings())
                val ringing = rows?.filter { it.enabled && it.state == "ringing" }
                LaunchedEffect(ringing) { if (ringing != null && ringing.isEmpty()) finish() }
                val requested = intent.data?.lastPathSegment?.toLongOrNull()
                val r = ringing?.firstOrNull { it.id == requested } ?: ringing?.firstOrNull()
                if (r != null) AlarmPanel(r, settings,
                    complete = { lifecycleScope.launch { repo.complete(r.id) } },
                    snooze = { at -> lifecycleScope.launch { repo.snooze(r.id, at) } })
            }
        }
    }
}

@Composable
fun AlarmPanel(r: Reminder, settings: Settings, complete: () -> Unit, snooze: (Long) -> Unit) {
    val ctx = LocalContext.current
    var custom by remember { mutableStateOf(false) }
    fun minutes(n: Long) = snooze(Timing.snooze(System.currentTimeMillis(), n))
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(16.dp))
            Text("REMINDER ALARM", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(r.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            if (r.description.isNotBlank()) Text(r.description, style = MaterialTheme.typography.bodyLarge)
            Text("Originally ${formatTime(r.original)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Snoozed ${r.snoozes} times", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { minutes(settings.defaultMinutes) }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text("Snooze · ${settings.defaultMinutes} min", style = MaterialTheme.typography.titleLarge)
            }
            Button(onClick = complete, modifier = Modifier.fillMaxWidth().height(60.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) { Text("Complete", style = MaterialTheme.typography.titleLarge) }
            HorizontalDivider()
            Text("Other snooze options", style = MaterialTheme.typography.labelLarge)
            settings.presets.chunked(3).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { n ->
                        FilledTonalButton(onClick = { minutes(n) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(if (n >= 60 && n % 60 == 0L) "${n / 60}h" else "${n}m")
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { snooze(tomorrow()) }, modifier = Modifier.weight(1f)) { Text("Tomorrow") }
                OutlinedButton(onClick = { custom = true }, modifier = Modifier.weight(1f)) { Text("Custom") }
            }
            TextButton(onClick = { pickDateTime(ctx, System.currentTimeMillis() + 3600000) { at ->
                if (at > System.currentTimeMillis()) snooze(at)
                else android.widget.Toast.makeText(ctx, "Choose a future time", android.widget.Toast.LENGTH_SHORT).show()
            } }) { Text("Snooze until date and time") }
        }
    }
    if (custom) {
        var days by remember { mutableStateOf("0") }
        var hours by remember { mutableStateOf("0") }
        var mins by remember { mutableStateOf("10") }
        var invalid by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { custom = false }, title = { Text("Custom snooze") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(days, { days = it }, label = { Text("Days") }, singleLine = true)
                    OutlinedTextField(hours, { hours = it }, label = { Text("Hours") }, singleLine = true)
                    OutlinedTextField(mins, { mins = it }, label = { Text("Minutes") }, singleLine = true)
                    if (invalid) Text("Enter a positive duration up to 365 days", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton(onClick = {
                val d = days.toLongOrNull(); val h = hours.toLongOrNull(); val m = mins.toLongOrNull()
                if (d != null && h != null && m != null && d in 0..365 && h in 0..23 && m in 0..59 &&
                    d * 1440 + h * 60 + m in 1..525600) {
                    minutes(d * 1440 + h * 60 + m); custom = false
                } else invalid = true
            }) { Text("Snooze") } },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("Cancel") } })
    }
}
