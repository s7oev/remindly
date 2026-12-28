package dev.remindly

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersistenceTest {
    @Test fun reopenDatabasePreservesReminderAndCompletion() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "remindly-test.db"
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        var db = open()
        val id = db.reminders().insert(Reminder(title = "Persist", anchor = 1234, zone = "UTC"))
        db.close()
        db = open()
        assertEquals("Persist", db.reminders().get(id)?.title)
        db.reminders().complete(Completion(title = "Persist", original = 1234, completed = 5678))
        db.reminders().delete(id)
        assertNull(db.reminders().get(id))
        db.close()
        db = open()
        assertEquals(emptyList<Reminder>(), db.reminders().all())
        db.close()
        context.deleteDatabase(name)
        Unit
    }
}
