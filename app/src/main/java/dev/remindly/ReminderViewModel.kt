package dev.remindly

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.*

class ReminderViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = ReminderRepository.get(app)
    private val preferences = Preferences(app)

    val rows = repository.reminders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history = repository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = preferences.flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())
    var error by mutableStateOf<String?>(null)
        private set

    fun exactAllowed() = repository.exactAllowed()

    fun clearError() { error = null }

    fun restore() = launchAction { repository.restore() }

    fun save(id: Long?, title: String, description: String, at: Long, repeat: Repeat, days: Int, onSaved: () -> Unit) =
        launchAction {
            repository.save(id, title, description, at, repeat, days)
            onSaved()
        }

    fun delete(id: Long) = launchAction { repository.delete(id) }

    fun duplicate(id: Long) = launchAction { repository.duplicate(id) }

    fun enable(id: Long, enabled: Boolean) = launchAction { repository.enable(id, enabled) }

    fun saveSettings(settings: Settings) = launchAction { preferences.save(settings) }

    private fun launchAction(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Operation failed"
            }
        }
    }
}
