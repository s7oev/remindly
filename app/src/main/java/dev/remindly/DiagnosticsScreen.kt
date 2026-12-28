package dev.remindly

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as OS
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
