package dev.remindly

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmDeliveryTest {
    @Test fun exactAlarmSnoozeRestoreAndComplete() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = ReminderRepository.get(context)
        assumeTrue("Grant exact alarm access before running", repo.exactAllowed())
        val title = "Delivery test ${System.currentTimeMillis()}"
        suspend fun awaitState(state: String): Reminder = withTimeout(45000) {
            var match: Reminder? = null
            while (match == null) {
                match = repo.reminders.first().firstOrNull { it.title == title && it.state == state }
                if (match == null) delay(200)
            }
            match
        }
        try {
            repo.save(null, title, "Instrumentation", System.currentTimeMillis() + 10000, Repeat.NONE, 0)
            val ringing = awaitState("ringing")
            delay(1000)
            assertEquals("ringing", AppDatabase.get(context).reminders().get(ringing.id)?.state)
            repo.snooze(ringing.id, System.currentTimeMillis() + 5000)
            val scheduled = awaitState("scheduled")
            assertEquals(1L, scheduled.snoozes)
            assertEquals(ringing.original, scheduled.original)
            repo.restore()
            val again = awaitState("ringing")
            repo.complete(again.id)
            assertNull(AppDatabase.get(context).reminders().get(again.id))
            assertTrue(repo.history.first().any { it.title == title })
        } finally {
            repo.reminders.first().filter { it.title == title }.forEach { repo.delete(it.id) }
        }
    }
}
