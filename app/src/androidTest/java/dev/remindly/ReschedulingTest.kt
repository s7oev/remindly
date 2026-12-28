package dev.remindly

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReschedulingTest {
    @Test fun editingAndDisablingCancelPreviousAlarms() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = ReminderRepository.get(context)
        assumeTrue("Grant exact alarm access before running", repository.exactAllowed())
        val title = "Rescheduling test ${System.currentTimeMillis()}"
        val dao = AppDatabase.get(context).reminders()
        repository.save(null, title, "", System.currentTimeMillis() + 5000, Repeat.NONE, 0)
        val reminder = repository.reminders.first().single { it.title == title }
        try {
            val newTime = System.currentTimeMillis() + 12000
            repository.save(reminder.id, title, "", newTime, Repeat.NONE, 0)
            delay(7000)
            assertEquals("scheduled", dao.get(reminder.id)?.state)
            repository.enable(reminder.id, false)
            delay(maxOf(0, newTime - System.currentTimeMillis()) + 2000)
            val disabled = dao.get(reminder.id)!!
            assertFalse(disabled.enabled)
            assertEquals("scheduled", disabled.state)
        } finally {
            repository.delete(reminder.id)
        }
        assertNull(dao.get(reminder.id))
    }
}
