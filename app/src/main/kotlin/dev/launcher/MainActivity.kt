package dev.launcher

import android.content.Intent
import android.os.Bundle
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
}
