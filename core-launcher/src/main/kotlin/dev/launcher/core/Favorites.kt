package dev.launcher.core

/** Pure logic for the home-screen favourites: an ordered list of [AppEntry.key], at most [MAX]. */
object Favorites {
    const val MAX = 10

    fun decode(raw: String?): List<String> =
        raw.orEmpty().split('\n').filter { it.isNotBlank() }.distinct().take(MAX)

    fun encode(keys: List<String>): String = keys.joinToString("\n")

    /**
     * Adds or removes [key]. Keys of uninstalled apps are dropped first, so they never
     * hold a slot; adding beyond [MAX] is ignored.
     */
    fun toggle(keys: List<String>, key: String, installed: Set<String>): List<String> {
        val live = keys.filter { it in installed }
        return when {
            key in live -> live - key
            live.size >= MAX -> live
            else -> live + key
        }
    }

    /** Favourites that are still installed, in the user's order. */
    fun resolve(keys: List<String>, apps: List<AppEntry>): List<AppEntry> {
        val byKey = apps.associateBy { it.key }
        return keys.mapNotNull(byKey::get)
    }
}
