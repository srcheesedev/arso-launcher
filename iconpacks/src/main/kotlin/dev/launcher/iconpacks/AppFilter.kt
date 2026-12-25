package dev.launcher.iconpacks

import org.xmlpull.v1.XmlPullParser

/** Parser for an icon pack's appfilter.xml: component -> drawable name. */
object AppFilter {

    /** `ComponentInfo{pkg/cls}` -> `pkg/cls`, expanding a relative `.cls`. Null if malformed. */
    fun componentKey(raw: String): String? {
        val open = raw.indexOf('{')
        val close = raw.indexOf('}', open + 1)
        if (open < 0 || close < 0) return null
        val inner = raw.substring(open + 1, close).trim()
        val slash = inner.indexOf('/')
        if (slash <= 0 || slash == inner.lastIndex) return null
        val pkg = inner.substring(0, slash)
        val cls = inner.substring(slash + 1)
        return "$pkg/" + if (cls.startsWith(".")) pkg + cls else cls
    }

    /** Reads every `<item component=".." drawable=".."/>`; the first mapping of a component wins. */
    fun parse(parser: XmlPullParser): Map<String, String> {
        val map = HashMap<String, String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val component = parser.getAttributeValue(null, "component")?.let(::componentKey) ?: continue
            val drawable = parser.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() } ?: continue
            map.putIfAbsent(component, drawable)
        }
        return map
    }
}
