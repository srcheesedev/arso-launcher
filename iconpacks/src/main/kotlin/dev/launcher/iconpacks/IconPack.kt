package dev.launcher.iconpacks

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml

data class IconPackInfo(val packageName: String, val label: String)

/**
 * An installed ADW/Nova/Apex-style icon pack. Apps the pack does not cover return null,
 * so the caller falls back to the system icon.
 * shortcut: ignores iconback/iconmask/scale theming of uncovered apps; add it if users ask.
 */
class IconPack private constructor(
    val packageName: String,
    private val res: Resources,
    private val drawables: Map<String, String>,
) {
    private val ids = HashMap<String, Int>()

    // getIdentifier is the only way to resolve names from another app's appfilter.
    @SuppressLint("DiscouragedApi")
    fun drawable(component: ComponentName, densityDpi: Int): Drawable? {
        val name = drawables["${component.packageName}/${component.className}"] ?: return null
        val id = synchronized(ids) { ids.getOrPut(name) { res.getIdentifier(name, "drawable", packageName) } }
        if (id == 0) return null
        return runCatching { res.getDrawableForDensity(id, densityDpi, null) }.getOrNull()
    }

    companion object {
        private val ACTIONS = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme",
            "org.adw.launcher.icons.ACTION_PICK_ICON",
        )

        /** Blocking IPC: installed icon packs, sorted by name. */
        fun installed(pm: PackageManager): List<IconPackInfo> =
            ACTIONS.flatMap { pm.queryIntentActivities(Intent(it), 0) }
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .map { IconPackInfo(it.packageName, pm.getApplicationLabel(it).toString()) }
                .sortedBy { it.label.lowercase() }

        /** Blocking: parses the pack's appfilter. Null if the pack is gone or unreadable. */
        @SuppressLint("DiscouragedApi")
        fun load(pm: PackageManager, packageName: String): IconPack? {
            val res = runCatching { pm.getResourcesForApplication(packageName) }.getOrNull() ?: return null
            val map = runCatching {
                val id = res.getIdentifier("appfilter", "xml", packageName)
                if (id != 0) {
                    val xml = res.getXml(id)
                    try { AppFilter.parse(xml) } finally { xml.close() }
                } else {
                    res.assets.open("appfilter.xml").use { AppFilter.parse(Xml.newPullParser().apply { setInput(it, null) }) }
                }
            }.getOrNull() ?: return null
            return IconPack(packageName, res, map)
        }
    }
}
