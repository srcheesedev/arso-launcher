package dev.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesTest {
    private fun app(n: Int) = AppEntry("p$n", "C", 0, "App $n", true)
    private val apps = (1..12).map(::app)
    private val installed = apps.map { it.key }.toSet()

    @Test fun roundTripKeepsOrderAndDropsBlanksAndDupes() {
        val keys = listOf("b", "a", "c")
        assertEquals(keys, Favorites.decode(Favorites.encode(keys)))
        assertEquals(listOf("a", "b"), Favorites.decode("a\n\nb\na\n"))
        assertEquals(emptyList<String>(), Favorites.decode(null))
    }

    @Test fun toggleAddsAtEndAndRemoves() {
        val k = apps.map { it.key }
        val two = Favorites.toggle(Favorites.toggle(emptyList(), k[1], installed), k[0], installed)
        assertEquals(listOf(k[1], k[0]), two)
        assertEquals(listOf(k[0]), Favorites.toggle(two, k[1], installed))
    }

    @Test fun cannotExceedMax() {
        val ten = apps.take(10).map { it.key }
        assertEquals(ten, Favorites.toggle(ten, apps[10].key, installed))
    }

    @Test fun uninstalledFavouritesFreeTheirSlot() {
        val ten = listOf("gone/C#0") + apps.take(9).map { it.key }
        val result = Favorites.toggle(ten, apps[10].key, installed)
        assertEquals(apps.take(9).map { it.key } + apps[10].key, result)
    }

    @Test fun resolveKeepsUserOrderAndSkipsMissing() {
        val keys = listOf(apps[2].key, "gone/C#0", apps[0].key)
        assertEquals(listOf(apps[2], apps[0]), Favorites.resolve(keys, apps))
    }
}
