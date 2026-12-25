package dev.launcher.widgets

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.widgetStore by preferencesDataStore("widgets")
private val LAYOUT = stringPreferencesKey("layout")

/** Persisted widget layout; see [WidgetLayout]. */
class WidgetsPref(context: Context) {
    private val store = context.applicationContext.widgetStore

    val entries: Flow<List<WidgetEntry>> = store.data.map { WidgetLayout.decode(it[LAYOUT]) }

    suspend fun update(change: (List<WidgetEntry>) -> List<WidgetEntry>) {
        store.edit { it[LAYOUT] = WidgetLayout.encode(change(WidgetLayout.decode(it[LAYOUT]))) }
    }
}
