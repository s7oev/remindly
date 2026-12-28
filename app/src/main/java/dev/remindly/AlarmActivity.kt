package dev.remindly

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.*
import kotlinx.coroutines.launch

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
                    snooze = { at -> lifecycleScope.launch { repo.snooze(r.id, at, r.generation) } })
            }
        }
    }
}

