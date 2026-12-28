package dev.remindly

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

class ReminderModel(app: android.app.Application) : AndroidViewModel(app) {
    val repo = Repository.get(app)
    val rows = repo.reminders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history = repo.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val preferences = Preferences(app)
    val settings = preferences.flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())
    var error by mutableStateOf<String?>(null)
    fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Operation failed" }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val model by lazy { androidx.lifecycle.ViewModelProvider(this)[ReminderModel::class.java] }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppTheme { Home(model) } }
    }
    override fun onResume() {
        super.onResume()
        model.run { model.repo.restore() }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) darkColorScheme(primary = Color(0xff81d5c4), secondary = Color(0xffa4ccc2), secondaryContainer = Color(0xff294b43))
        else lightColorScheme(primary = Color(0xff006b60), secondary = Color(0xff42645c), primaryContainer = Color(0xffa3efdd), secondaryContainer = Color(0xffc5e8dc), background = Color(0xfff8faf8), surface = Color(0xfff8faf8))
    MaterialTheme(colorScheme = colors, content = content)
}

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(vm: ReminderModel) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var editor by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    LaunchedEffect(vm.error) {
        vm.error?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.error = null }
    }
    BackHandler(enabled = editor || diagnostics) {
        if (editor) editor = false else diagnostics = false
    }
    if (editor) {
        Editor(editing, onClose = { editor = false }, onSave = { title, desc, at, repeat, days ->
            val id = editing?.id
            vm.run { vm.repo.save(id, title, desc, at, repeat, days); editor = false }
        })
        return
    }
    if (diagnostics) {
        Diagnostics { diagnostics = false }
        return
    }
    val names = listOf("Upcoming", "Calendar", "History", "Settings")
    val glyphs = listOf("◷", "▦", "↺", "⚙")
    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
                Text("REMINDLY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(names[tab], style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
            }
        },
        bottomBar = {
            NavigationBar {
                names.forEachIndexed { index, name ->
                    NavigationBarItem(selected = tab == index, onClick = { tab = index },
                        icon = { Text(glyphs[index], style = MaterialTheme.typography.titleLarge) }, label = { Text(name) })
                }
            }
        },
        floatingActionButton = {
            if (tab == 0 || tab == 1) FloatingActionButton(onClick = { editing = null; editor = true }) { Text("+", style = MaterialTheme.typography.headlineMedium) }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!vm.repo.exactAllowed() && (tab == 0 || tab == 1)) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, onClick = { diagnostics = true }) {
                    Text("Exact alarms are off. Open diagnostics to enable reliable delivery.", Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            if (tab == 0 && !ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, onClick = { diagnostics = true }) {
                    Text("Notifications are off. Open diagnostics for alarm permissions.", Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            when (tab) {
                0 -> {
                    val scheduled = rows.filter { it.enabled }.sortedBy { it.next }
                    if (scheduled.isEmpty()) EmptyState("Nothing scheduled", "Create a reminder to get started.")
                    else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        scheduled.groupBy { formatTime(it.next, "EEEE, MMM d") }.forEach { (day, items) ->
                            item { Text(day, Modifier.padding(8.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
                            items(items, key = { it.id }) { r -> ReminderCard(r, vm) { editing = r; editor = true } }
                        }
                        val disabled = rows.filter { !it.enabled }
                        if (disabled.isNotEmpty()) {
                            item { Text("Disabled", Modifier.padding(8.dp), fontWeight = FontWeight.Bold) }
                            items(disabled, key = { it.id }) { r -> ReminderCard(r, vm) { editing = r; editor = true } }
                        }
                    }
                    if (scheduled.isEmpty() && rows.any { !it.enabled }) {
                        LazyColumn { items(rows) { r -> ReminderCard(r, vm) { editing = r; editor = true } } }
                    }
                }
                1 -> CalendarScreen(rows, vm) { editing = it; editor = true }
                2 -> if (history.isEmpty()) EmptyState("No completions yet", "Completed reminders will appear here.")
                    else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history) { h ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(h.title, style = MaterialTheme.typography.titleMedium)
                                    Text("Originally ${formatTime(h.original)}")
                                    Text("Completed ${formatTime(h.completed)}", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                3 -> SettingsScreen(settings, vm, onDiagnostics = { diagnostics = true })
            }
        }
    }
}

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
fun ReminderCard(r: Reminder, vm: ReminderModel, edit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(formatTime(r.next, "HH:mm") + if (r.state == "ringing") " · Ringing" else "", color = MaterialTheme.colorScheme.primary)
                }
                Switch(checked = r.enabled, onCheckedChange = { vm.run { vm.repo.enable(r.id, it) } })
                Box {
                    IconButton(onClick = { menu = true }) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; edit() })
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; vm.run { vm.repo.duplicate(r.id) } })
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
        confirmButton = { TextButton(onClick = { deleting = false; vm.run { vm.repo.delete(r.id) } }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } })
}
