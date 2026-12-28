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
class AutomaticSnoozeTest {
    @Test fun unansweredAlarmSnoozesAfterTimeout() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = ReminderRepository.get(context)
        assumeTrue("Grant exact alarm access before running", repo.exactAllowed())
        val prefs = Preferences(context)
        val previous = prefs.flow.first()
        val title = "Timeout test ${System.currentTimeMillis()}"
        try {
            prefs.save(previous.copy(ringSeconds = 2, autoMinutes = 1))
            repo.save(null, title, "", System.currentTimeMillis() + 5000, Repeat.NONE, 0)
            val row = withTimeout(45000) {
                var found: Reminder? = null
                while (found == null) {
                    found = repo.reminders.first().firstOrNull { it.title == title && it.snoozes > 0 }
                    if (found == null) delay(200)
                }
                found
            }
            assertEquals("scheduled", row.state)
            assertEquals(1L, row.snoozes)
            assertTrue(row.next > row.original)
        } finally {
            repo.reminders.first().filter { it.title == title }.forEach { repo.delete(it.id) }
            prefs.save(previous)
        }
    }
}
