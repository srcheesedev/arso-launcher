package dev.launcher.core

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** Pure list logic: sorting, A-Z sections and search. */
object AppList {

    /** Collator built per call so a locale change is picked up on the next reload. */
    fun sort(apps: List<AppEntry>): List<AppEntry> {
        val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
        return apps.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    /** First letter without accents, upper-cased; non-letters go under '#'. */
    fun sectionOf(label: String): Char {
        val c = fold(label.trimStart()).firstOrNull() ?: return '#'
        return if (c in 'a'..'z') c.uppercaseChar() else '#'
    }

    /** Hidden apps only show up while searching, so they can still be found and unhidden. */
    fun visible(sorted: List<AppEntry>, hidden: Set<String>, query: String): List<AppEntry> {
        val q = fold(query.trim())
        if (q.isEmpty()) return sorted.filter { it.key !in hidden }
        val matches = sorted.filter { fold(it.label).contains(q) }
        // Prefix matches first so Enter launches the most likely app.
        return matches.sortedBy { if (fold(it.label).startsWith(q)) 0 else 1 }
    }

    /** Letter -> index of its first item, in list order. Assumes [items] is sorted. */
    fun sections(items: List<AppEntry>): List<Pair<Char, Int>> {
        val out = ArrayList<Pair<Char, Int>>()
        items.forEachIndexed { i, app ->
            val s = sectionOf(app.label)
            if (out.none { it.first == s }) out += s to i
        }
        return out
    }

    private fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
}
