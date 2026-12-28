package dev.remindly

import android.content.*
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private fun BroadcastReceiver.runAsync(work: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            work()
        } catch (e: Exception) {
            Log.e("RemindlyReceiver", "Broadcast processing failed", e)
        } finally {
            pending.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "complete", "snooze" -> handleAction(context, intent)
            else -> startPlayback(context, intent)
        }
    }

    private fun handleAction(context: Context, intent: Intent) = runAsync {
        val repository = ReminderRepository.get(context)
        val id = intent.getLongExtra("id", -1)
        val generation = intent.getLongExtra("generation", -1)
        if (intent.action == "complete") {
            repository.complete(id, generation)
        } else {
            val minutes = Preferences(context).flow.first().defaultMinutes
            repository.snooze(id, Timing.snooze(System.currentTimeMillis(), minutes), generation)
        }
    }

    private fun startPlayback(context: Context, intent: Intent) {
        val service = Intent(context, RingingService::class.java)
            .putExtra("id", intent.getLongExtra("id", -1))
            .putExtra("generation", intent.getLongExtra("generation", -1))
        context.startForegroundService(service)
    }
}

class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = runAsync {
        val repository = ReminderRepository.get(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            repository.requeueRinging()
        }
        repository.restore()
    }
}
