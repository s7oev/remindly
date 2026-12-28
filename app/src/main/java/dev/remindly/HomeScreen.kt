package dev.remindly

import android.app.NotificationManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private enum class HomeTab(val label: String, val symbol: String) {
    UPCOMING("Upcoming", "◷"),
    CALENDAR("Calendar", "▦"),
    HISTORY("History", "↺"),
    SETTINGS("Settings", "⚙")
}

@Composable
fun Home(vm: ReminderViewModel) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(HomeTab.UPCOMING) }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var editor by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    LaunchedEffect(vm.error) {
        vm.error?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
            vm.clearError()
        }
    }
    BackHandler(enabled = editor || diagnostics) {
        if (editor) editor = false else diagnostics = false
    }
    if (editor) {
        Editor(editing, onClose = { editor = false }, onSave = { title, desc, at, repeat, days ->
            val id = editing?.id
            vm.save(id, title, desc, at, repeat, days) { editor = false }
        })
        return
    }
    if (diagnostics) {
        Diagnostics { diagnostics = false }
        return
    }

    val edit: (Reminder) -> Unit = {
        editing = it
        editor = true
    }
    Scaffold(
        topBar = { HomeHeader(tab) },
        bottomBar = { HomeNavigation(tab) { tab = it } },
        floatingActionButton = {
            if (tab == HomeTab.UPCOMING || tab == HomeTab.CALENDAR) {
                FloatingActionButton(onClick = {
                    editing = null
                    editor = true
                }) {
                    Text("+", style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (tab == HomeTab.UPCOMING || tab == HomeTab.CALENDAR) {
                DeliveryWarnings(vm, onDiagnostics = { diagnostics = true })
            }
            when (tab) {
                HomeTab.UPCOMING -> UpcomingScreen(rows, vm, edit)
                HomeTab.CALENDAR -> CalendarScreen(rows, vm, edit)
                HomeTab.HISTORY -> HistoryScreen(history)
                HomeTab.SETTINGS -> SettingsScreen(settings, vm, onDiagnostics = { diagnostics = true })
            }
        }
    }
}

@Composable
private fun HomeHeader(tab: HomeTab) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text("REMINDLY", style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text(tab.label, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HomeNavigation(tab: HomeTab, onSelect: (HomeTab) -> Unit) {
    NavigationBar {
        HomeTab.entries.forEach {
            NavigationBarItem(selected = tab == it, onClick = { onSelect(it) },
                icon = { Text(it.symbol, style = MaterialTheme.typography.titleLarge) },
                label = { Text(it.label) })
        }
    }
}

@Composable
private fun DeliveryWarnings(vm: ReminderViewModel, onDiagnostics: () -> Unit) {
    val ctx = LocalContext.current
    val notifications = ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    val message = when {
        !vm.exactAllowed() -> "Exact alarms are off. Open diagnostics to enable reliable delivery."
        !notifications -> "Notifications are off. Open diagnostics for alarm permissions."
        else -> null
    }
    if (message != null) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, onClick = onDiagnostics) {
            Text(message, Modifier.fillMaxWidth().padding(16.dp))
        }
    }
}

@Composable
private fun UpcomingScreen(rows: List<Reminder>, vm: ReminderViewModel, edit: (Reminder) -> Unit) {
    if (rows.isEmpty()) {
        EmptyState("Nothing scheduled", "Create a reminder to get started.")
        return
    }
    val (enabled, disabled) = rows.partition { it.enabled }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        enabled.sortedBy { it.next }.groupBy { formatTime(it.next, "EEEE, MMM d") }.forEach { (day, reminders) ->
            item { SectionHeading(day) }
            items(reminders, key = { it.id }) { ReminderCard(it, vm) { edit(it) } }
        }
        if (disabled.isNotEmpty()) {
            item { SectionHeading("Disabled") }
            items(disabled, key = { it.id }) { ReminderCard(it, vm) { edit(it) } }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(title, Modifier.padding(8.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun HistoryScreen(history: List<Completion>) {
    if (history.isEmpty()) {
        EmptyState("No completions yet", "Completed reminders will appear here.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(history, key = { it.id }) { completion ->
            CompletionCard(completion)
        }
    }
}

@Composable
private fun CompletionCard(completion: Completion) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(completion.title, style = MaterialTheme.typography.titleMedium)
            Text("Originally ${formatTime(completion.original)}")
            Text("Completed ${formatTime(completion.completed)}", color = MaterialTheme.colorScheme.primary)
        }
    }
}

