package dev.launcher

import android.app.Activity
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    private val homePresses = mutableIntStateOf(0)

    // Widget add flow: allocate -> bind (maybe ask the user) -> configure (maybe) -> save.
    private var pendingWidget: Pair<Int, AppWidgetProviderInfo>? = null
    private val bindWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) configureOrSaveWidget() else cancelWidget()
    }

    private fun addWidget(info: AppWidgetProviderInfo) {
        val id = vm.widgetHost.allocate()
        pendingWidget = id to info
        if (vm.widgetHost.bindIfAllowed(id, info)) configureOrSaveWidget()
        else bindWidget.launch(vm.widgetHost.bindIntent(id, info))
    }

    private fun configureOrSaveWidget() {
        val (id, info) = pendingWidget ?: return
        if (!vm.widgetHost.needsConfigure(info)) return saveWidget()
        // Providers may refuse or have vanished; never leave the id allocated.
        runCatching { vm.widgetHost.startConfigure(this, id, REQUEST_CONFIGURE) }.onFailure { cancelWidget() }
    }

    private fun saveWidget() {
        val (id, info) = pendingWidget ?: return
        pendingWidget = null
        vm.addWidget(id, info)
    }

    private fun cancelWidget() {
        pendingWidget?.let { vm.widgetHost.delete(it.first) }
        pendingWidget = null
    }

    // startAppWidgetConfigureActivityForResult only reports through the legacy callback.
    @Deprecated("Needed for AppWidgetHost configure results")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIGURE) {
            if (resultCode == Activity.RESULT_OK) saveWidget() else cancelWidget()
        }
    }

    // Widgets get updates only while the launcher is visible.
    override fun onStart() {
        super.onStart()
        vm.widgetHost.startListening()
    }

    override fun onStop() {
        vm.widgetHost.stopListening()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Package callback lives only while visible: zero work at rest.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { vm.watchApps() } }
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            LauncherScreen(
                state = state,
                homePresses = homePresses.intValue,
                cachedIcon = vm.repo::cachedIcon,
                loadIcon = vm.repo::icon,
                loadIconPacks = vm::iconPacks,
                defaultHome = remember { DefaultHome(vm::isDefaultHome, vm::defaultHomeIntent, vm::homeSettingsIntent) },
                widgetActions = remember { WidgetActions(vm.widgetHost::createView, vm::widgetProviders, ::addWidget) },
                onEvent = vm::onEvent,
            )
        }
    }

    // Home pressed while already on top: reset to the list head.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.onEvent(LauncherEvent.Query(""))
        homePresses.intValue++
    }

    private companion object {
        const val REQUEST_CONFIGURE = 1
    }
}
