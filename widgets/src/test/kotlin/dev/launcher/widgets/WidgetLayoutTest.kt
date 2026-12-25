package dev.launcher.widgets

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetLayoutTest {
    @Test fun roundTripAndMalformedInput() {
        val l = listOf(WidgetEntry(3, 96), WidgetEntry(7, 200))
        assertEquals(l, WidgetLayout.decode(WidgetLayout.encode(l)))
        assertEquals(listOf(WidgetEntry(3, 96)), WidgetLayout.decode("3:96,x:1,4,5:,3:200,"))
        assertEquals(emptyList<WidgetEntry>(), WidgetLayout.decode(null))
    }

    @Test fun heightsAreClamped() {
        assertEquals(listOf(WidgetEntry(1, WidgetLayout.MIN_DP), WidgetEntry(2, WidgetLayout.MAX_DP)), WidgetLayout.decode("1:1,2:99999"))
        val one = listOf(WidgetEntry(1, WidgetLayout.MIN_DP))
        assertEquals(WidgetLayout.MIN_DP, WidgetLayout.resize(one, 1, -3).single().heightDp)
        assertEquals(WidgetLayout.MIN_DP + WidgetLayout.STEP_DP, WidgetLayout.resize(one, 1, 1).single().heightDp)
    }

    @Test fun addAppendsOnceAndRemoveDrops() {
        val l = WidgetLayout.add(WidgetLayout.add(emptyList(), 1, 100), 2, 100)
        assertEquals(listOf(1, 2), l.map { it.id })
        assertEquals(listOf(2, 1), WidgetLayout.add(l, 1, 100).map { it.id })
        assertEquals(listOf(2), WidgetLayout.remove(l, 1).map { it.id })
    }
}
