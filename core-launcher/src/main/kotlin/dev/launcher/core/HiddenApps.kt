package dev.launcher.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("launcher")
private val HIDDEN = stringSetPreferencesKey("hidden_apps")

/** Set of [AppEntry.key] the user chose to hide. */
class HiddenApps(context: Context) {
    private val store = context.applicationContext.store

    val keys: Flow<Set<String>> = store.data.map { it[HIDDEN].orEmpty() }

    suspend fun setHidden(key: String, hidden: Boolean) {
        store.edit { p -> p[HIDDEN] = p[HIDDEN].orEmpty().let { if (hidden) it + key else it - key } }
    }
}
