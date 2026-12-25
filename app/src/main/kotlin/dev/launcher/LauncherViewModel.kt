package dev.launcher

import android.app.Application
import android.app.role.RoleManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.launcher.core.AppEntry
import dev.launcher.core.AppList
import dev.launcher.core.AppRepository
import dev.launcher.core.Favorites
import dev.launcher.core.FavoritesPref
import dev.launcher.core.HiddenApps
import dev.launcher.core.IconPackPref
import dev.launcher.iconpacks.IconPackInfo
import dev.launcher.widgets.LauncherWidgetHost
import dev.launcher.widgets.WidgetLayout
import dev.launcher.widgets.WidgetProvider
import dev.launcher.widgets.WidgetsPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val items: List<AppEntry> = emptyList(),
    val sections: List<Pair<Char, Int>> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val query: String = "",
    val iconPack: String? = null,
    val iconVersion: Int = 0,
    val hiddenApps: List<AppEntry> = emptyList(),
    val favorites: List<AppEntry> = emptyList(),
    val widgets: List<WidgetUi> = emptyList(),
)

/** A placed widget whose provider is still installed. */
data class WidgetUi(val id: Int, val heightDp: Int, val label: String, val info: AppWidgetProviderInfo)

sealed interface LauncherEvent {
    data class Query(val text: String) : LauncherEvent
    data class Launch(val app: AppEntry) : LauncherEvent
    data class ToggleHidden(val app: AppEntry) : LauncherEvent
    data class AppInfo(val app: AppEntry) : LauncherEvent
    data class SetIconPack(val packageName: String?) : LauncherEvent
    data class ToggleFavorite(val app: AppEntry) : LauncherEvent
    data class RemoveWidget(val id: Int) : LauncherEvent
    data class ResizeWidget(val id: Int, val steps: Int) : LauncherEvent
}

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepository(app)
    private val hiddenApps = HiddenApps(app)
    private val iconPackPref = IconPackPref(app)
    private val favoritesPref = FavoritesPref(app)
    val widgetHost = LauncherWidgetHost(app)
    private val widgetsPref = WidgetsPref(app)

    init {
        // Once per process: free ids left behind by an add flow that never finished.
        viewModelScope.launch(Dispatchers.IO) {
            widgetHost.deleteOrphans(widgetsPref.entries.first().mapTo(HashSet()) { it.id })
        }
    }

    // Widgets whose provider was uninstalled drop out here (getAppWidgetInfo returns null).
    private val widgets = widgetsPref.entries.map { entries ->
        val pm = app.packageManager
        entries.mapNotNull { e -> widgetHost.info(e.id)?.let { WidgetUi(e.id, e.heightDp, it.loadLabel(pm), it) } }
    }.flowOn(Dispatchers.IO)
    private val apps = MutableStateFlow<List<AppEntry>>(emptyList())
    private val appliedPack = MutableStateFlow<Pair<String?, Int>>(null to 0)
    private val query = MutableStateFlow("")

    // WhileSubscribed: upstream (DataStore included) stops when the UI is not visible.
    val state: StateFlow<UiState> = combine(apps, hiddenApps.keys, query, appliedPack, favoritesPref.keys) { all, hidden, q, pack, favs ->
        val items = AppList.visible(all, hidden, q)
        UiState(
            items = items,
            sections = if (q.isBlank()) AppList.sections(items) else emptyList(),
            hidden = hidden,
            query = q,
            iconPack = pack.first,
            iconVersion = pack.second,
            hiddenApps = all.filter { it.key in hidden },
            favorites = Favorites.resolve(favs, all),
        )
    }.flowOn(Dispatchers.Default)
        .combine(widgets) { s, w -> s.copy(widgets = w) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /**
     * Reloads on start, on every package change and on icon pack change; suspends until cancelled.
     * The pack is applied before the list is published, so icons never flash from system to pack.
     */
    suspend fun watchApps() {
        val changed = repo.changes().map<String, String?> { it }.onStart { emit(null) }
        combine(changed, iconPackPref.packageName) { pkg, pack -> pkg to pack }.collectLatest { (pkg, pack) ->
            val (inUse, list) = withContext(Dispatchers.IO) {
                repo.setIconPack(pack, force = pkg != null && pkg == pack) to repo.load()
            }
            appliedPack.value = inUse to repo.iconVersion
            apps.value = list
        }
    }

    fun isDefaultHome(): Boolean {
        val ctx = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= 29) return ctx.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == ctx.packageName
    }

    /** System "choose home app" dialog (API 29+), else the home-app settings page. */
    fun defaultHomeIntent(): Intent =
        if (Build.VERSION.SDK_INT >= 29) {
            getApplication<Application>().getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else {
            homeSettingsIntent()
        }

    fun homeSettingsIntent(): Intent = Intent(Settings.ACTION_HOME_SETTINGS)

    suspend fun widgetProviders(): List<WidgetProvider> = withContext(Dispatchers.IO) { widgetHost.providers() }

    /** Called once the system bound (and, if needed, configured) widget [id]. */
    fun addWidget(id: Int, info: AppWidgetProviderInfo) = viewModelScope.launch {
        val minDp = (info.minHeight / getApplication<Application>().resources.displayMetrics.density).toInt()
        // minHeight alone clips many widgets (seen with the Clock widget); one step of headroom fixes it.
        widgetsPref.update { WidgetLayout.add(it, id, minDp + WidgetLayout.STEP_DP) }
    }

    suspend fun iconPacks(): List<IconPackInfo> = withContext(Dispatchers.IO) { repo.iconPacks() }

    fun onEvent(e: LauncherEvent) {
        when (e) {
            is LauncherEvent.Query -> query.value = e.text
            is LauncherEvent.Launch -> { repo.launch(e.app, null); query.value = "" }
            is LauncherEvent.AppInfo -> repo.openAppInfo(e.app)
            is LauncherEvent.ToggleHidden -> viewModelScope.launch {
                hiddenApps.setHidden(e.app.key, e.app.key !in state.value.hidden)
            }
            is LauncherEvent.SetIconPack -> viewModelScope.launch { iconPackPref.set(e.packageName) }
            is LauncherEvent.RemoveWidget -> viewModelScope.launch {
                widgetsPref.update { WidgetLayout.remove(it, e.id) }
                widgetHost.delete(e.id)
            }
            is LauncherEvent.ResizeWidget -> viewModelScope.launch {
                widgetsPref.update { WidgetLayout.resize(it, e.id, e.steps) }
            }
            is LauncherEvent.ToggleFavorite -> viewModelScope.launch {
                favoritesPref.toggle(e.app.key, apps.value.mapTo(HashSet()) { it.key })
            }
        }
    }
}
