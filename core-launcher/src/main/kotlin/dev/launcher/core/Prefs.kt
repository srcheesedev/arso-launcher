package dev.launcher.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// One DataStore per file per process: every preference shares this instance.
internal val Context.store by preferencesDataStore("launcher")
private val ICON_PACK = stringPreferencesKey("icon_pack")
private val FAVORITES = stringPreferencesKey("favorites")

/** Selected icon pack package; null means system icons. */
class IconPackPref(context: Context) {
    private val store = context.applicationContext.store

    val packageName: Flow<String?> = store.data.map { it[ICON_PACK] }

    suspend fun set(packageName: String?) {
        store.edit { if (packageName == null) it.remove(ICON_PACK) else it[ICON_PACK] = packageName }
    }
}

/** Ordered home-screen favourites; see [Favorites]. */
class FavoritesPref(context: Context) {
    private val store = context.applicationContext.store

    val keys: Flow<List<String>> = store.data.map { Favorites.decode(it[FAVORITES]) }

    suspend fun toggle(key: String, installed: Set<String>) {
        store.edit { it[FAVORITES] = Favorites.encode(Favorites.toggle(Favorites.decode(it[FAVORITES]), key, installed)) }
    }
}
