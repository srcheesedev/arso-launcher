package dev.launcher.iconpacks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.StringReader

class AppFilterTest {

    @Test fun componentKeyHandlesAbsoluteRelativeAndMalformed() {
        assertEquals("com.a/com.a.Main", AppFilter.componentKey("ComponentInfo{com.a/com.a.Main}"))
        assertEquals("com.a/com.a.Main", AppFilter.componentKey("ComponentInfo{com.a/.Main}"))
        assertEquals("com.a/com.a.Main", AppFilter.componentKey("ComponentInfo{ com.a/com.a.Main }"))
        assertNull(AppFilter.componentKey("ComponentInfo{com.a}"))
        assertNull(AppFilter.componentKey("ComponentInfo{/com.a.Main}"))
        assertNull(AppFilter.componentKey("ComponentInfo{com.a/}"))
        assertNull(AppFilter.componentKey("com.a/com.a.Main"))
        assertNull(AppFilter.componentKey(":LAUNCHER_ACTION_APP_DRAWER"))
    }

    @Test fun parseKeepsFirstMappingAndSkipsBrokenItems() {
        val xml = """
            <resources>
              <iconback img1="back"/>
              <item component="ComponentInfo{com.a/.Main}" drawable="a_icon"/>
              <item component="ComponentInfo{com.a/com.a.Main}" drawable="a_dupe"/>
              <item component="ComponentInfo{com.b/com.b.Home}" drawable=""/>
              <item component="broken" drawable="x"/>
              <item drawable="no_component"/>
              <item component="ComponentInfo{com.c/com.c.Start}" drawable="c_icon"/>
            </resources>
        """.trimIndent()
        val parser = KXmlParser().apply { setInput(StringReader(xml)) }
        assertEquals(mapOf("com.a/com.a.Main" to "a_icon", "com.c/com.c.Start" to "c_icon"), AppFilter.parse(parser))
    }
}
