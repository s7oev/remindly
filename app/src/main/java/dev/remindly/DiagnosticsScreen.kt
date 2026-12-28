package dev.remindly

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun Diagnostics(back: () -> Unit) {
    val context = LocalContext.current
    val diagnostics = remember(context) { AlarmDiagnostics(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var refresh by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val status = remember(refresh) { diagnostics.status() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    Scaffold(topBar = {
        TextButton(onClick = back, modifier = Modifier.statusBarsPadding().padding(12.dp)) { Text("‹ Settings") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Alarm diagnostics", style = MaterialTheme.typography.headlineMedium)
            Diagnostic("Exact alarms", status.exactAlarms, "Allow alarms and reminders in system settings.", diagnostics::openExactAlarms)
            Diagnostic("Notifications", status.notifications, "Allow notifications for alarm controls and full-screen delivery.") {
                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else diagnostics.openNotifications()
            }
            if (!status.notifications) {
                TextButton(onClick = diagnostics::openNotifications) { Text("Open notification settings") }
            }
            Diagnostic("Alarm notification priority", status.alarmChannel,
                "Set the Reminder alarms channel to high importance.", diagnostics::openChannel)
            Diagnostic("Full-screen intent", status.fullScreen,
                "Allow full-screen alerts on supported devices.", diagnostics::openFullScreen)
            Diagnostic("Battery optimization exemption", status.batteryExempt,
                "Optional. Review battery restrictions if your device delays alarms.", diagnostics::openBattery)
            Text("Android may show a heads-up notification while the device is unlocked. Force-stopping the app prevents delivery until you open it again. Device manufacturers may impose additional restrictions.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Diagnostic(title: String, good: Boolean, detail: String, fix: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("${if (good) "✓" else "!"}  $title", style = MaterialTheme.typography.titleMedium,
                color = if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            Text(detail)
            if (!good) TextButton(onClick = fix) { Text("Open settings") }
        }
    }
}
