package dev.remindly

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val anchor: Long,
    val original: Long = anchor,
    val next: Long = anchor,
    val zone: String,
    val repeat: String = Repeat.NONE.name,
    val days: Int = 0,
    val enabled: Boolean = true,
    val state: String = "scheduled",
    val snoozes: Long = 0,
    val generation: Long = 0,
    val ringUntil: Long = 0
)

@Entity(tableName = "history")
data class Completion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val original: Long,
    val completed: Long
)

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY next") fun observe(): Flow<List<Reminder>>
    @Query("SELECT * FROM reminders ORDER BY next") suspend fun all(): List<Reminder>
    @Query("SELECT * FROM reminders WHERE id = :id") suspend fun get(id: Long): Reminder?
    @Insert suspend fun insert(r: Reminder): Long
    @Update suspend fun update(r: Reminder)
    @Query("DELETE FROM reminders WHERE id = :id") suspend fun delete(id: Long)
    @Insert suspend fun complete(c: Completion)
    @Query("SELECT * FROM history ORDER BY completed DESC") fun history(): Flow<List<Completion>>
}

@Database(entities = [Reminder::class, Completion::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reminders(): ReminderDao
    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "remindly.db")
                .build().also { instance = it }
        }
    }
}
