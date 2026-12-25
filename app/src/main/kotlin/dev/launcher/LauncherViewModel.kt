package dev.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.launcher.core.AppEntry
import dev.launcher.core.AppList
import dev.launcher.core.AppRepository
import dev.launcher.core.HiddenApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val items: List<AppEntry> = emptyList(),
    val sections: List<Pair<Char, Int>> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val query: String = "",
)

sealed interface LauncherEvent {
    data class Query(val text: String) : LauncherEvent
    data class Launch(val app: AppEntry) : LauncherEvent
    data class ToggleHidden(val app: AppEntry) : LauncherEvent
    data class AppInfo(val app: AppEntry) : LauncherEvent
}

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepository(app)
    private val hiddenApps = HiddenApps(app)
    private val apps = MutableStateFlow<List<AppEntry>>(emptyList())
    private val query = MutableStateFlow("")

    // WhileSubscribed: upstream (DataStore included) stops when the UI is not visible.
    val state: StateFlow<UiState> = combine(apps, hiddenApps.keys, query) { all, hidden, q ->
        val items = AppList.visible(all, hidden, q)
        UiState(items, if (q.isBlank()) AppList.sections(items) else emptyList(), hidden, q)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** Reloads on start and on every package change; suspends until the caller is cancelled. */
    suspend fun watchApps() {
        repo.changes().onStart { emit(Unit) }.collectLatest {
            apps.value = withContext(Dispatchers.IO) { repo.load() }
        }
    }

    fun onEvent(e: LauncherEvent) {
        when (e) {
            is LauncherEvent.Query -> query.value = e.text
            is LauncherEvent.Launch -> { repo.launch(e.app, null); query.value = "" }
            is LauncherEvent.AppInfo -> repo.openAppInfo(e.app)
            is LauncherEvent.ToggleHidden -> viewModelScope.launch {
                hiddenApps.setHidden(e.app.key, e.app.key !in state.value.hidden)
            }
        }
    }
}
