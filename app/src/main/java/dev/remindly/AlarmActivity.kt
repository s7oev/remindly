package dev.remindly

import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val repo = ReminderRepository.get(this)
        setContent {
            AppTheme {
                val rows by repo.reminders.collectAsState(initial = null)
                val settings by Preferences(this).flow.collectAsState(initial = Settings())
                val ringing = rows?.filter { it.enabled && it.state == "ringing" }
                LaunchedEffect(ringing) { if (ringing != null && ringing.isEmpty()) finish() }
                val requested = intent.data?.lastPathSegment?.toLongOrNull()
                val r = ringing?.firstOrNull { it.id == requested } ?: ringing?.firstOrNull()
                if (r != null) AlarmPanel(r, settings,
                    complete = { lifecycleScope.launch { repo.complete(r.id, r.generation) } },
                    snooze = { at -> confirmSnooze(repo, r, at) })
            }
        }
    }

    private fun confirmSnooze(repo: ReminderRepository, reminder: Reminder, at: Long) {
        lifecycleScope.launch {
            // The ringing screen can finish as soon as Room emits the updated row.
            withContext(NonCancellable) {
                val message = try {
                    if (repo.snooze(reminder.id, at, reminder.generation)) {
                        getString(R.string.snoozed_until, displaySnoozeTime(at))
                    } else {
                        getString(R.string.snooze_unavailable)
                    }
                } catch (_: IllegalStateException) {
                    getString(R.string.snooze_failed)
                }
                Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun displaySnoozeTime(at: Long): String {
        val time = DateFormat.getTimeFormat(this).format(at)
        return if (DateUtils.isToday(at)) time else "${formatTime(at, "EEE, MMM d")} · $time"
    }
}
