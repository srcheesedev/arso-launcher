package dev.launcher.widgets

/** A placed widget: its AppWidget id and the height the user gave it. */
data class WidgetEntry(val id: Int, val heightDp: Int)

/** Pure layout logic for the home-screen widgets, top to bottom. */
object WidgetLayout {
    const val MIN_DP = 48
    const val MAX_DP = 640
    const val STEP_DP = 48

    fun clamp(heightDp: Int): Int = heightDp.coerceIn(MIN_DP, MAX_DP)

    /** Format: `id:height,id:height`. Malformed or duplicate entries are dropped. */
    fun decode(raw: String?): List<WidgetEntry> =
        raw.orEmpty().split(',').mapNotNull { part ->
            val (id, h) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            WidgetEntry(id.toIntOrNull() ?: return@mapNotNull null, clamp(h.toIntOrNull() ?: return@mapNotNull null))
        }.distinctBy { it.id }

    fun encode(entries: List<WidgetEntry>): String = entries.joinToString(",") { "${it.id}:${it.heightDp}" }

    fun add(entries: List<WidgetEntry>, id: Int, heightDp: Int): List<WidgetEntry> =
        entries.filterNot { it.id == id } + WidgetEntry(id, clamp(heightDp))

    fun remove(entries: List<WidgetEntry>, id: Int): List<WidgetEntry> = entries.filterNot { it.id == id }

    fun resize(entries: List<WidgetEntry>, id: Int, steps: Int): List<WidgetEntry> =
        entries.map { if (it.id == id) it.copy(heightDp = clamp(it.heightDp + steps * STEP_DP)) else it }
}
