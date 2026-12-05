package pl.submt.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import pl.submt.data.settings.AppSettings
import pl.submt.data.settings.AppTheme
import pl.submt.data.settings.SettingsRepository
import java.io.IOException

sealed interface PreferencesState {
    data object Loading : PreferencesState
    data object ReadError : PreferencesState
    data class Ready(val settings: AppSettings) : PreferencesState
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SettingsRepository(application)
    private val reloadCount = MutableStateFlow(0)
    private val writeFailed = MutableStateFlow(false)
    val saveError = writeFailed.asStateFlow()
    val state = reloadCount.flatMapLatest {
        repository.settings.map<AppSettings, PreferencesState> { PreferencesState.Ready(it) }
            .catch { failure ->
                if (failure !is IOException) throw failure
                emit(PreferencesState.ReadError)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PreferencesState.Loading)

    fun retry() = reloadCount.update { it + 1 }

    private fun save(change: suspend () -> Unit) {
        viewModelScope.launch {
            writeFailed.value = try {
                change()
                false
            } catch (_: IOException) {
                true
            }
        }
    }

    fun setCurrency(value: String) = save { repository.setCurrency(value) }
    fun setReminderDays(value: Int) = save { repository.setReminderDays(value) }
    fun setTheme(value: AppTheme) = save { repository.setTheme(value) }
    fun setLockRequested(value: Boolean) = save { repository.setLockRequested(value) }
}
