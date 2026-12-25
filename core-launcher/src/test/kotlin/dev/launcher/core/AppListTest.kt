package dev.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AppListTest {
    private fun app(label: String, serial: Long = 0) = AppEntry("p.$label", "C", serial, label, serial == 0L)

    @Test fun sectionFoldsAccentsAndGroupsNonLetters() {
        assertEquals('A', AppList.sectionOf("Ágora"))
        assertEquals('Z', AppList.sectionOf("  zoom"))
        assertEquals('#', AppList.sectionOf("2048"))
        assertEquals('#', AppList.sectionOf(""))
    }

    @Test fun sortIgnoresCaseAndAccents() {
        val sorted = AppList.sort(listOf(app("chrome"), app("Ágora"), app("Banco")))
        assertEquals(listOf("Ágora", "Banco", "chrome"), sorted.map { it.label })
    }

    @Test fun hiddenAppsOnlyAppearWhenSearching() {
        val apps = listOf(app("Maps"), app("Mail"))
        val hidden = setOf(apps[1].key)
        assertEquals(listOf("Maps"), AppList.visible(apps, hidden, "").map { it.label })
        assertEquals(listOf("Mail"), AppList.visible(apps, hidden, "mai").map { it.label })
    }

    @Test fun searchPutsPrefixMatchesFirst() {
        val apps = listOf(app("Gmail"), app("Mail"))
        assertEquals(listOf("Mail", "Gmail"), AppList.visible(apps, emptySet(), "MAÍL").map { it.label })
    }

    @Test fun sectionsPointAtFirstItemOfEachLetter() {
        val items = listOf(app("1Password"), app("Ágora"), app("Agenda"), app("Banco"))
        assertEquals(listOf('#' to 0, 'A' to 1, 'B' to 3), AppList.sections(items))
    }

    @Test fun sameAppInTwoProfilesHasDistinctKeys() {
        assert(app("Maps", 0).key != app("Maps", 10).key)
    }
}
