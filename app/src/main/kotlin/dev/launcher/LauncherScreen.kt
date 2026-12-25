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
import dev.launcher.core.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val shadow = Shadow(Color.Black, blurRadius = 6f)
private val labelStyle = TextStyle(color = Color.White, fontSize = 18.sp, shadow = shadow)
private val smallStyle = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, shadow = shadow)
private val ICON = 36.dp

@Composable
fun LauncherScreen(
    state: UiState,
    homePresses: Int,
    cachedIcon: (String, Int) -> Bitmap?,
    loadIcon: (String, Int) -> Bitmap?,
    onEvent: (LauncherEvent) -> Unit,
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf<String?>(null) }
    // The text field only exists while searching: an idle focusable field gets focus back
    // (and reopens the keyboard) whenever the window regains focus.
    var searching by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    val dismiss = {
        keyboard?.hide()
        searching = false
        expanded = null
        if (state.query.isNotEmpty()) onEvent(LauncherEvent.Query(""))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { dismiss() }
    val launch = { app: AppEntry -> dismiss(); onEvent(LauncherEvent.Launch(app)) }

    BackHandler(searching || expanded != null) { dismiss() }
    LaunchedEffect(homePresses) { dismiss(); list.scrollToItem(0) }
    LaunchedEffect(state.query) { list.scrollToItem(0) }

    Box(Modifier.fillMaxSize().background(Color(0x40000000)).safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize()) {
            if (searching) {
                SearchField(state.query, onEvent) { if (state.query.isNotBlank()) state.items.firstOrNull()?.let(launch) }
            } else {
                BasicText(
                    stringResource(R.string.search),
                    style = smallStyle,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { expanded = null; searching = true }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
            Box(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize().padding(end = 32.dp), state = list) {
                    items(state.items, key = { it.key }) { app ->
                        AppRow(
                            app = app,
                            hidden = app.key in state.hidden,
                            expanded = expanded == app.key,
                            cachedIcon = cachedIcon,
                            loadIcon = loadIcon,
                            onClick = { launch(app) },
                            onLongClick = { expanded = if (expanded == app.key) null else app.key },
                            onEvent = onEvent,
                        )
                    }
                }
                if (state.sections.size > 1) {
                    AzBar(state.sections, Modifier.align(Alignment.CenterEnd)) { scope.launch { list.scrollToItem(it) } }
                }
            }
        }
    }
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
    expanded: Boolean,
    cachedIcon: (String, Int) -> Bitmap?,
    loadIcon: (String, Int) -> Bitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEvent: (LauncherEvent) -> Unit,
) {
    val sizePx = with(LocalDensity.current) { ICON.roundToPx() }
    // Cache hit renders on the first frame; a miss decodes once off the main thread.
    val icon by produceState<ImageBitmap?>(cachedIcon(app.key, sizePx)?.asImageBitmap(), app.key, sizePx) {
        if (value == null) value = withContext(Dispatchers.IO) { loadIcon(app.key, sizePx) }?.asImageBitmap()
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
            Row(Modifier.padding(start = ICON + 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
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
