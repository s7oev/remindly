package dev.remindly

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("settings")
data class Settings(
    val defaultMinutes: Long = 10,
    val autoMinutes: Long = 10,
    val ringSeconds: Long = 60,
    val vibration: Boolean = true,
    val sound: Boolean = true,
    val volume: Float = 0.8f,
    val soundUri: String = "default",
    val presets: List<Long> = listOf(5, 10, 15, 30, 60, 120)
)
class Preferences(private val context: Context) {
    private val d = longPreferencesKey("default")
    private val a = longPreferencesKey("auto")
    private val r = longPreferencesKey("ring")
    private val v = booleanPreferencesKey("vibration")
    private val s = booleanPreferencesKey("sound")
    private val l = floatPreferencesKey("volume")
    private val u = stringPreferencesKey("soundUri")
    private val p = stringPreferencesKey("presets")
    val flow = context.settingsStore.data.map {
        Settings(it[d] ?: 10, it[a] ?: 10, it[r] ?: 60, it[v] ?: true, it[s] ?: true,
            it[l] ?: .8f, it[u] ?: "default", it[p]?.split(",")?.mapNotNull(String::toLongOrNull)?.filter { n -> n > 0 }?.takeIf { x -> x.isNotEmpty() } ?: Settings().presets)
    }
    suspend fun save(x: Settings) {
        context.settingsStore.edit {
            it[d] = x.defaultMinutes
            it[a] = x.autoMinutes
            it[r] = x.ringSeconds
            it[u] = x.soundUri
            it[v] = x.vibration
            it[s] = x.sound
            it[l] = x.volume
            it[p] = x.presets.joinToString(",")
        }
    }
}
