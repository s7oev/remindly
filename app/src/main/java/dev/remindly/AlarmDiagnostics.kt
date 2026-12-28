package dev.remindly

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

data class DiagnosticStatus(
    val exactAlarms: Boolean,
    val notifications: Boolean,
    val alarmChannel: Boolean,
    val fullScreen: Boolean,
    val batteryExempt: Boolean
)

class AlarmDiagnostics(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    fun status() = DiagnosticStatus(
        exactAlarms = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms(),
        notifications = notifications.areNotificationsEnabled(),
        alarmChannel = notifications.getNotificationChannel(AlarmNotifications.ALARMS)
            ?.importance?.let { it >= NotificationManager.IMPORTANCE_HIGH } ?: true,
        fullScreen = Build.VERSION.SDK_INT < 34 || notifications.canUseFullScreenIntent(),
        batteryExempt = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
    )

    fun openExactAlarms() {
        if (Build.VERSION.SDK_INT >= 31) open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri())
    }

    fun openNotifications() = launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))

    fun openChannel() = launch(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, AlarmNotifications.ALARMS))

    fun openFullScreen() {
        if (Build.VERSION.SDK_INT >= 34) open(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri())
    }

    fun openBattery() = open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    private fun packageUri() = Uri.parse("package:${context.packageName}")

    private fun open(action: String, uri: Uri? = null) = launch(Intent(action, uri))

    private fun launch(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, "This setting is unavailable on this device", android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
