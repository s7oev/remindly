package dev.remindly

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as OS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(existing: Reminder?, onClose: () -> Unit, onSave: (String, String, Long, Repeat, Int) -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var at by remember { mutableLongStateOf(existing?.next?.takeIf { it > System.currentTimeMillis() } ?: quickTime("15 min")) }
    var repeat by remember { mutableStateOf(existing?.repeat?.let { Repeat.valueOf(it) } ?: Repeat.NONE) }
    var days by remember { mutableIntStateOf(existing?.days ?: 0) }
    var expanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Scaffold(topBar = {
        TopAppBar(title = { Text(if (existing == null) "New reminder" else "Edit reminder") },
            navigationIcon = { TextButton(onClick = onClose) { Text("Back") } })
    }, bottomBar = {
        Surface(tonalElevation = 3.dp) {
            Button(onClick = {
                error = Timing.validate(title, at, System.currentTimeMillis(), repeat, days)
                if (error == null) onSave(title, desc, at, repeat, days)
            }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("Save reminder") }
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(desc, { desc = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
            Text("Quick schedule", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("15 min", "30 min", "1 hour", "Tonight", "Tomorrow").forEach {
                    FilterChip(selected = false, onClick = { at = quickTime(it) }, label = { Text(it) })
                }
            }
            OutlinedButton(onClick = { pickDateTime(ctx, at) { at = it } }, modifier = Modifier.fillMaxWidth()) {
                Text(formatTime(at, "EEEE, MMM d yyyy · HH:mm"))
            }
            Text("Repeat", style = MaterialTheme.typography.titleMedium)
            Box {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(repeat.name.lowercase().replaceFirstChar { it.uppercase() }) }
                DropdownMenu(expanded, { expanded = false }) {
                    Repeat.entries.forEach { choice ->
                        DropdownMenuItem(text = { Text(choice.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            onClick = { repeat = choice; expanded = false })
                    }
                }
            }
            if (repeat == Repeat.WEEKDAYS) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { index, label ->
                        FilterChip(selected = days and (1 shl index) != 0, onClick = { days = days xor (1 shl index) }, label = { Text(label) })
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

fun occurrences(r: Reminder, month: YearMonth): List<Long> {
    if (!r.enabled) return emptyList()
    val zone = ZoneId.of(r.zone)
    val start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val result = mutableListOf<Long>()
    if (r.next in start until end) result.add(r.next)
    var cursor = maxOf(start - 1, r.original - 1)
    while (true) {
        val n = Timing.next(r.anchor, cursor, zone, Repeat.valueOf(r.repeat), r.days) ?: break
        if (n >= end) break
        if (n >= r.original && n != r.next && n >= start) result.add(n)
        cursor = n
    }
    return result.sorted()
}

@Composable
fun CalendarScreen(rows: List<Reminder>, vm: ReminderModel, edit: (Reminder) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    val entries = remember(rows, month) { rows.flatMap { r -> occurrences(r, month).map { r to it } } }
    val zone = ZoneId.systemDefault()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { month = month.minusMonths(1); selected = month.atDay(1) }) { Text("‹", style = MaterialTheme.typography.headlineMedium) }
            Text(month.toString(), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { month = month.plusMonths(1); selected = month.atDay(1) }) { Text("›", style = MaterialTheme.typography.headlineMedium) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it) } }
        }
        val offset = month.atDay(1).dayOfWeek.value - 1
        val weeks = (offset + month.lengthOfMonth() + 6) / 7
        repeat(weeks) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val day = week * 7 + col - offset + 1
                    Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                        if (day in 1..month.lengthOfMonth()) {
                            val date = month.atDay(day)
                            val has = entries.any { Instant.ofEpochMilli(it.second).atZone(zone).toLocalDate() == date }
                            Surface(onClick = { selected = date }, shape = CircleShape,
                                color = if (selected == date) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                                Column(Modifier.size(42.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(day.toString())
                                    if (has) Text("•", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text(selected.toString(), style = MaterialTheme.typography.titleMedium)
        val dayEntries = entries.filter { Instant.ofEpochMilli(it.second).atZone(zone).toLocalDate() == selected }
        if (dayEntries.isEmpty()) Text("No reminders on this day", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(dayEntries) { (r, _) -> ReminderCard(r, vm) { edit(r) } }
        }
    }
}

@Composable
fun NumberDialog(title: String, initial: String, dismiss: () -> Unit, save: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) },
        text = { OutlinedTextField(value, { value = it }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { save(value) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
fun SettingsScreen(settings: Settings, vm: ReminderModel, onDiagnostics: () -> Unit) {
    var field by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val ringtone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            vm.run { vm.preferences.save(settings.copy(soundUri = uri?.toString() ?: "")) }
        }
    }
    fun save(s: Settings) = vm.run { vm.preferences.save(s) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Alarm behavior", style = MaterialTheme.typography.titleLarge)
        listOf("Default snooze (minutes)" to settings.defaultMinutes, "Automatic snooze (minutes)" to settings.autoMinutes,
            "Ringing duration (seconds)" to settings.ringSeconds).forEach { (label, n) ->
            OutlinedButton(onClick = { field = label }, modifier = Modifier.fillMaxWidth()) { Text("$label · $n") }
        }
        OutlinedButton(onClick = { field = "Snooze presets" }, modifier = Modifier.fillMaxWidth()) { Text("Snooze presets · ${settings.presets.joinToString()}") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sound", Modifier.weight(1f)); Switch(settings.sound, { save(settings.copy(sound = it)) })
        }
        OutlinedButton(onClick = {
            val i = Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALARM)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            ringtone.launch(i)
        }) { Text("Choose alarm sound") }
        Text("Volume")
        Slider(settings.volume, { save(settings.copy(volume = it)) }, valueRange = 0f..1f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Vibration", Modifier.weight(1f)); Switch(settings.vibration, { save(settings.copy(vibration = it)) })
        }
        HorizontalDivider()
        Button(onClick = onDiagnostics, modifier = Modifier.fillMaxWidth()) { Text("Alarm diagnostics and permissions") }
    }
    field?.let { f ->
        val initial = when (f) {
            "Default snooze (minutes)" -> settings.defaultMinutes.toString()
            "Automatic snooze (minutes)" -> settings.autoMinutes.toString()
            "Ringing duration (seconds)" -> settings.ringSeconds.toString()
            else -> settings.presets.joinToString(", ")
        }
        NumberDialog(f, initial, { field = null }) { value ->
            if (f == "Snooze presets") {
                val nums = value.split(",").mapNotNull { it.trim().toLongOrNull() }
                if (nums.size == value.split(",").size && nums.size in 1..12 && nums.all { it in 1..525600 }) {
                    save(settings.copy(presets = nums.distinct())); field = null
                } else android.widget.Toast.makeText(ctx, "Enter 1–12 positive minute values", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                val n = value.toLongOrNull()
                if (n != null && n in 1..(if (f.startsWith("Ringing")) 3600 else 525600)) {
                    save(when (f) {
                        "Default snooze (minutes)" -> settings.copy(defaultMinutes = n)
                        "Automatic snooze (minutes)" -> settings.copy(autoMinutes = n)
                        else -> settings.copy(ringSeconds = n)
                    }); field = null
                } else android.widget.Toast.makeText(ctx, "Enter a valid positive value", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
fun Diagnostics(back: () -> Unit) {
    val ctx = LocalContext.current
    val am = ctx.getSystemService(AlarmManager::class.java)
    val nm = ctx.getSystemService(NotificationManager::class.java)
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val exact = remember(refresh) { Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms() }
    val notifications = remember(refresh) { nm.areNotificationsEnabled() }
    val full = remember(refresh) { Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent() }
    val battery = remember(refresh) { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }
    val channel = remember(refresh) { nm.getNotificationChannel("alarms")?.importance?.let { it >= NotificationManager.IMPORTANCE_HIGH } ?: true }
    fun open(action: String, uri: Uri? = null) {
        runCatching { ctx.startActivity(Intent(action, uri)) }
    }
    Scaffold(topBar = {
        TextButton(onClick = back, modifier = Modifier.statusBarsPadding().padding(12.dp)) { Text("‹ Settings") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Alarm diagnostics", style = MaterialTheme.typography.headlineMedium)
            val packageUri = Uri.parse("package:${ctx.packageName}")
            Diagnostic("Exact alarms", exact, "Allow alarms and reminders in system settings.") {
                if (Build.VERSION.SDK_INT >= 31) open(OS.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
            }
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
            Diagnostic("Notifications", notifications, "Allow notifications for alarm controls and full-screen delivery.") {
                if (Build.VERSION.SDK_INT >= 33 && !notifications) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else runCatching { ctx.startActivity(Intent(OS.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(OS.EXTRA_APP_PACKAGE, ctx.packageName)) }
            }
            Diagnostic("Alarm notification priority", channel, "Set the Reminder alarms channel to high importance.") {
                runCatching { ctx.startActivity(Intent(OS.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(OS.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(OS.EXTRA_CHANNEL_ID, "alarms")) }
            }
            Diagnostic("Full-screen intent", full, "Allow full-screen alerts on supported devices.") {
                if (Build.VERSION.SDK_INT >= 34) open(OS.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri)
            }
            Diagnostic("Battery optimization exemption", battery, "Optional. Review battery restrictions if your device delays alarms.") {
                open(OS.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
            Text("Android may show a heads-up notification while the device is unlocked. Force-stopping the app prevents delivery until you open it again. Device manufacturers may impose additional restrictions.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Diagnostic(title: String, good: Boolean, detail: String, fix: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("${if (good) "✓" else "!"}  $title", style = MaterialTheme.typography.titleMedium,
                color = if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            Text(detail)
            if (!good) TextButton(onClick = fix) { Text("Open settings") }
        }
    }
}
