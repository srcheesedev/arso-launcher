package dev.launcher

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Velocity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.key
import androidx.compose.ui.viewinterop.AndroidView
import dev.launcher.widgets.LauncherWidgetHost.Companion.setSizeDp
import dev.launcher.widgets.WidgetProvider
import dev.launcher.core.AppEntry
import dev.launcher.core.Favorites
import dev.launcher.iconpacks.IconPackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val shadow = Shadow(Color.Black, blurRadius = 6f)
private val labelStyle = TextStyle(color = Color.White, fontSize = 18.sp, shadow = shadow)
private val smallStyle = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, shadow = shadow)
private val ICON = 36.dp

/** Default-home helpers, provided by the activity. */
class DefaultHome(
    val isDefault: () -> Boolean,
    val requestIntent: () -> Intent,
    val settingsIntent: () -> Intent,
)

/** Widget helpers, provided by the activity (adding needs its result callbacks). */
class WidgetActions(
    val createView: (Context, Int, AppWidgetProviderInfo) -> AppWidgetHostView,
    val providers: suspend () -> List<WidgetProvider>,
    val add: (AppWidgetProviderInfo) -> Unit,
)

private enum class Screen { Home, Apps, Settings, WidgetPicker }

@Composable
fun LauncherScreen(
    state: UiState,
    homePresses: Int,
    cachedIcon: (String, Int) -> Bitmap?,
    loadIcon: (String, Int) -> Bitmap?,
    loadIconPacks: suspend () -> List<IconPackInfo>,
    defaultHome: DefaultHome,
    widgetActions: WidgetActions,
    onEvent: (LauncherEvent) -> Unit,
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var screen by remember { mutableStateOf(Screen.Home) }
    var expanded by remember { mutableStateOf<String?>(null) }
    // The text field only exists while searching: an idle focusable field gets focus back
    // (and reopens the keyboard) whenever the window regains focus.
    var searching by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    val dismiss = {
        keyboard?.hide()
        searching = false
        screen = Screen.Home
        expanded = null
        if (state.query.isNotEmpty()) onEvent(LauncherEvent.Query(""))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { dismiss() }
    val launch = { app: AppEntry -> dismiss(); onEvent(LauncherEvent.Launch(app)) }
    val openApps = { expanded = null; screen = Screen.Apps }

    // Hoisted: the dialog pauses the activity, which leaves Settings, so the result must land here.
    val requestDefault = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Dialog dismissed or unavailable (e.g. denied twice): fall back to the system page.
        if (!defaultHome.isDefault()) runCatching { context.startActivity(defaultHome.settingsIntent()) }
    }

    BackHandler(screen != Screen.Home || searching || expanded != null) { dismiss() }
    LaunchedEffect(homePresses) { dismiss(); list.scrollToItem(0) }
    LaunchedEffect(state.query) { list.scrollToItem(0) }

    // Host views outlive screen switches: leaving Home must not rebuild every widget.
    val widgetViews = remember { HashMap<Int, AppWidgetHostView>() }
    LaunchedEffect(state.widgets) { widgetViews.keys.retainAll(state.widgets.mapTo(HashSet()) { it.id }) }

    val favoriteKeys = remember(state.favorites) { state.favorites.mapTo(HashSet()) { it.key } }
    val row: @Composable (AppEntry) -> Unit = { app ->
        AppRow(
            app = app,
            hidden = app.key in state.hidden,
            favorite = app.key in favoriteKeys,
            canAddFavorite = state.favorites.size < Favorites.MAX,
            iconVersion = state.iconVersion,
            expanded = expanded == app.key,
            cachedIcon = cachedIcon,
            loadIcon = loadIcon,
            onClick = { launch(app) },
            onLongClick = { expanded = if (expanded == app.key) null else app.key },
            onEvent = onEvent,
        )
    }

    // Settings get a darker scrim so text stays readable over any wallpaper.
    val scrim = if (screen == Screen.Settings || screen == Screen.WidgetPicker) Color(0xCC000000) else Color(0x40000000)
    Box(Modifier.fillMaxSize().background(scrim).safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize()) {
            when (screen) {
                Screen.Home -> HomeScreen(
                    widgets = state.widgets,
                    widgetView = { ctx, w -> widgetViews.getOrPut(w.id) { widgetActions.createView(ctx, w.id, w.info) } },
                    favorites = state.favorites,
                    row = row,
                    onAllApps = openApps,
                    onSettings = { expanded = null; screen = Screen.Settings },
                )
                Screen.WidgetPicker -> WidgetPicker(widgetActions.providers, onClose = { screen = Screen.Settings }) {
                    screen = Screen.Home
                    widgetActions.add(it)
                }
                Screen.Settings -> SettingsScreen(
                    state = state,
                    loadIconPacks = loadIconPacks,
                    isDefaultHome = remember { defaultHome.isDefault() },
                    onSetDefault = { runCatching { requestDefault.launch(defaultHome.requestIntent()) } },
                    onAddWidget = { screen = Screen.WidgetPicker },
                    onEvent = onEvent,
                    onClose = { screen = Screen.Home },
                )
                Screen.Apps -> {
                    if (searching) {
                        SearchField(state.query, onEvent) { if (state.query.isNotBlank()) state.items.firstOrNull()?.let(launch) }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(stringResource(R.string.search), Modifier.weight(1f)) { expanded = null; searching = true }
                            TextButton(stringResource(R.string.settings)) { expanded = null; screen = Screen.Settings }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        LazyColumn(Modifier.fillMaxSize().padding(end = 32.dp), state = list) {
                            items(state.items, key = { it.key }) { row(it) }
                        }
                        if (state.sections.size > 1) {
                            AzBar(state.sections, Modifier.align(Alignment.CenterEnd)) { scope.launch { list.scrollToItem(it) } }
                        }
                    }
                }
            }
        }
    }
}

/** Favourites at the bottom, thumb-reachable. Swipe up or tap "Todas las apps" for the full list. */
@Composable
private fun ColumnScope.HomeScreen(
    widgets: List<WidgetUi>,
    widgetView: (Context, WidgetUi) -> AppWidgetHostView,
    favorites: List<AppEntry>,
    row: @Composable (AppEntry) -> Unit,
    onAllApps: () -> Unit,
    onSettings: () -> Unit,
) {
    val swipeUp = remember {
        object : NestedScrollConnection {
            var pulled = 0f
            // Upward drag the list could not use (it fits or is at its end) opens the app list.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    pulled += available.y
                    if (pulled < -150f) { pulled = 0f; onAllApps() }
                }
                return Offset.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        val widthDp = maxWidth.value
        Column {
            widgets.forEach { w ->
                key(w.id) {
                    AndroidView(
                        factory = { ctx -> widgetView(ctx, w).also { (it.parent as? ViewGroup)?.removeView(it) } },
                        // Only tell the provider when the size really changes: each call wakes it up.
                        update = { v ->
                            val size = widthDp to w.heightDp.toFloat()
                            if (v.tag != size) { v.tag = size; v.setSizeDp(size.first, size.second) }
                        },
                        modifier = Modifier.fillMaxWidth().height(w.heightDp.dp).padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth().nestedScroll(swipeUp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        if (favorites.isEmpty()) item(key = "empty") { Hint(stringResource(R.string.no_favorites)) }
        items(favorites, key = { it.key }) { row(it) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(stringResource(R.string.all_apps), Modifier.weight(1f), onAllApps)
        TextButton(stringResource(R.string.settings), onClick = onSettings)
    }
}

@Composable
private fun TextButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    BasicText(
        text,
        style = smallStyle,
        modifier = modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 16.dp),
    )
}

@Composable
private fun SearchField(query: String, onEvent: (LauncherEvent) -> Unit, onGo: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value = query,
        onValueChange = { onEvent(LauncherEvent.Query(it)) },
        singleLine = true,
        textStyle = labelStyle,
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).padding(horizontal = 24.dp, vertical = 16.dp),
        decorationBox = { inner ->
            if (query.isEmpty()) BasicText(stringResource(R.string.search), style = smallStyle)
            inner()
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppEntry,
    hidden: Boolean,
    favorite: Boolean,
    canAddFavorite: Boolean,
    iconVersion: Int,
    expanded: Boolean,
    cachedIcon: (String, Int) -> Bitmap?,
    loadIcon: (String, Int) -> Bitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEvent: (LauncherEvent) -> Unit,
) {
    val sizePx = with(LocalDensity.current) { ICON.roundToPx() }
    // Cache hit renders on the first frame; a miss decodes once off the main thread.
    // Always re-resolve: produceState keeps the old value when a key (e.g. iconVersion) changes.
    val icon by produceState<ImageBitmap?>(cachedIcon(app.key, sizePx)?.asImageBitmap(), app.key, sizePx, iconVersion) {
        value = (cachedIcon(app.key, sizePx) ?: withContext(Dispatchers.IO) { loadIcon(app.key, sizePx) })?.asImageBitmap()
    }
    Column(
        Modifier.fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Image(it, contentDescription = null, Modifier.size(ICON)) } ?: Spacer(Modifier.size(ICON))
            Spacer(Modifier.width(16.dp))
            BasicText(app.label, style = if (hidden) labelStyle.copy(color = Color.White.copy(alpha = 0.5f)) else labelStyle)
            if (!app.isMainProfile) {
                Spacer(Modifier.width(8.dp))
                BasicText(stringResource(R.string.work_profile), style = smallStyle)
            }
        }
        if (expanded) {
            // FlowRow: three actions do not fit one line on narrow phones.
            FlowRow(Modifier.padding(start = ICON + 8.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (favorite || canAddFavorite) {
                    Action(stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite)) {
                        onEvent(LauncherEvent.ToggleFavorite(app))
                    }
                }
                Action(stringResource(if (hidden) R.string.unhide else R.string.hide)) { onEvent(LauncherEvent.ToggleHidden(app)) }
                Action(stringResource(R.string.app_info)) { onEvent(LauncherEvent.AppInfo(app)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Action(text: String, onClick: () -> Unit) {
    BasicText(text, style = smallStyle, modifier = Modifier.combinedClickable(role = Role.Button, onClick = onClick).padding(8.dp))
}

/** Tap or drag along the bar to jump to a letter. */
@Composable
private fun AzBar(sections: List<Pair<Char, Int>>, modifier: Modifier, onPick: (Int) -> Unit) {
    var height by remember { mutableIntStateOf(1) }
    var last by remember { mutableIntStateOf(-1) }
    val pick = { y: Float ->
        val i = (y / height * sections.size).toInt().coerceIn(0, sections.lastIndex)
        if (i != last) { last = i; onPick(sections[i].second) }
    }
    Column(
        modifier.fillMaxHeight().width(32.dp).padding(vertical = 8.dp)
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .pointerInput(sections) { detectTapGestures { last = -1; pick(it.y) } }
            .pointerInput(sections) { detectVerticalDragGestures(onDragStart = { last = -1 }) { c, _ -> pick(c.position.y) } },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        sections.forEach { (letter, index) ->
            val label = stringResource(R.string.jump_to, letter.toString())
            BasicText(
                letter.toString(),
                style = smallStyle.copy(fontSize = 12.sp),
                modifier = Modifier.semantics { onClick(label) { onPick(index); true } },
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    state: UiState,
    loadIconPacks: suspend () -> List<IconPackInfo>,
    isDefaultHome: Boolean,
    onSetDefault: () -> Unit,
    onAddWidget: () -> Unit,
    onEvent: (LauncherEvent) -> Unit,
    onClose: () -> Unit,
) {
    val packs by produceState<List<IconPackInfo>?>(null) { value = loadIconPacks() }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "header") {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.settings), style = labelStyle, modifier = Modifier.weight(1f))
                Action(stringResource(R.string.close), onClose)
            }
        }
        if (!isDefaultHome) item(key = "default-home") {
            BasicText(
                stringResource(R.string.set_default_home),
                style = labelStyle,
                modifier = Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onSetDefault)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
        item(key = "widgets-title") { SectionTitle(stringResource(R.string.widgets)) }
        if (state.widgets.isEmpty()) item(key = "no-widgets") { Hint(stringResource(R.string.no_widgets)) }
        items(state.widgets, key = { "widget:" + it.id }) { w ->
            Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(w.label, style = labelStyle, modifier = Modifier.weight(1f))
                Action(stringResource(R.string.shorter)) { onEvent(LauncherEvent.ResizeWidget(w.id, -1)) }
                Action(stringResource(R.string.taller)) { onEvent(LauncherEvent.ResizeWidget(w.id, 1)) }
                Action(stringResource(R.string.remove)) { onEvent(LauncherEvent.RemoveWidget(w.id)) }
            }
        }
        item(key = "add-widget") {
            BasicText(
                stringResource(R.string.add_widget),
                style = labelStyle,
                modifier = Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onAddWidget)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
        item(key = "packs-title") { SectionTitle(stringResource(R.string.icon_pack)) }
        item(key = "pack:system") {
            Choice(stringResource(R.string.system_icons), state.iconPack == null) { onEvent(LauncherEvent.SetIconPack(null)) }
        }
        items(packs.orEmpty(), key = { "pack:" + it.packageName }) { pack ->
            Choice(pack.label, state.iconPack == pack.packageName) { onEvent(LauncherEvent.SetIconPack(pack.packageName)) }
        }
        if (packs?.isEmpty() == true) item(key = "no-packs") { Hint(stringResource(R.string.no_icon_packs)) }
        item(key = "hidden-title") { SectionTitle(stringResource(R.string.hidden_apps)) }
        if (state.hiddenApps.isEmpty()) item(key = "no-hidden") { Hint(stringResource(R.string.no_hidden_apps)) }
        items(state.hiddenApps, key = { "hidden:" + it.key }) { app ->
            Row(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(app.label, style = labelStyle, modifier = Modifier.weight(1f))
                Action(stringResource(R.string.unhide)) { onEvent(LauncherEvent.ToggleHidden(app)) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    BasicText(text, style = smallStyle, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp))
}

@Composable
private fun Hint(text: String) {
    BasicText(text, style = smallStyle.copy(color = Color.White.copy(alpha = 0.6f)), modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    BasicText(
        (if (selected) "\u25CF  " else "\u25CB  ") + text,
        style = labelStyle,
        modifier = Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
    )
}

@Composable
private fun WidgetPicker(
    loadProviders: suspend () -> List<WidgetProvider>,
    onClose: () -> Unit,
    onPick: (AppWidgetProviderInfo) -> Unit,
) {
    val providers by produceState<List<WidgetProvider>?>(null) { value = loadProviders() }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "header") {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(R.string.pick_widget), style = labelStyle, modifier = Modifier.weight(1f))
                Action(stringResource(R.string.close), onClose)
            }
        }
        items(providers.orEmpty(), key = { it.info.provider.flattenToString() + "#" + it.info.profile.hashCode() }) { p ->
            Column(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button) { onPick(p.info) }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                BasicText(p.label, style = labelStyle)
                BasicText(p.appLabel, style = smallStyle)
            }
        }
    }
}
