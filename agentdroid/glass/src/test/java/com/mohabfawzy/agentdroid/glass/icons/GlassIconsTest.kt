package com.mohabfawzy.agentdroid.glass.icons

import android.content.Context
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.PathParser
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
class GlassIconsTest {

    private val drawableDir = File("src/main/res/drawable")

    private fun iconFiles(): List<File> =
        drawableDir.listFiles { f -> f.name.startsWith("glass_ic_") && f.extension == "xml" }
            .orEmpty()
            .sortedBy { it.name }

    private fun parse(file: File): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    private fun pathsOf(root: Element): List<Element> {
        val nodes = root.getElementsByTagName("path")
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    @Test
    fun all42MockupIconsExist() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(42, GlassIcons.all.size)
        assertEquals(
            setOf(
                "i-phone", "i-msg", "i-camera", "i-globe", "i-search", "i-mic", "i-file", "i-user",
                "i-spark", "i-up", "i-cal", "i-gear", "i-folder", "i-mail", "i-pin", "i-music",
                "i-image", "i-clock", "i-note", "i-wallet", "i-sun", "i-bag", "i-grid", "i-bot",
                "i-arrow", "i-lock", "i-calc", "i-wa", "i-sms", "i-check", "i-stop", "i-undo",
                "i-chev", "i-pc", "i-alert", "i-pinI", "i-power", "i-hand", "i-fold", "i-palette",
                "i-backup", "i-gesture",
            ),
            GlassIcons.all.keys,
        )
        for ((id, res) in GlassIcons.all) {
            assertNotNull(
                "$id must resolve to a drawable",
                ResourcesCompat.getDrawable(context.resources, res, null),
            )
        }
        assertEquals("every id maps to its own drawable", 42, GlassIcons.all.values.toSet().size)
    }

    /**
     * Plan 3 F15: the four icons the mockup sprite lacks (More, Close, Plus, Minus)
     * are drawn in the sprite's own stroke style and sit beside [GlassIcons.all],
     * which stays the 42 mockup icons. Send has no icon of its own: it is Arrow.
     */
    @Test
    fun addedIconsExistAndAreDistinct() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(
            mapOf(
                "more" to GlassIcons.More,
                "close" to GlassIcons.Close,
                "plus" to GlassIcons.Plus,
                "minus" to GlassIcons.Minus,
            ),
            GlassIcons.added,
        )
        for ((id, res) in GlassIcons.added) {
            assertNotNull(
                "$id must resolve to a drawable",
                ResourcesCompat.getDrawable(context.resources, res, null),
            )
        }
        val every = GlassIcons.all.values + GlassIcons.added.values
        assertEquals("no added icon reuses a sprite drawable", 46, every.toSet().size)
        assertEquals("Send is the sprite's Arrow", GlassIcons.Arrow, GlassIcons.Send)
    }

    @Test
    fun everyIconIsA24dpStrokeIcon() {
        val files = iconFiles()
        assertEquals(GlassIcons.all.size + GlassIcons.added.size, files.size)
        for (file in files) {
            val root = parse(file)
            assertEquals(file.name, "24dp", root.getAttribute("android:width"))
            assertEquals(file.name, "24dp", root.getAttribute("android:height"))
            assertEquals(file.name, "24", root.getAttribute("android:viewportWidth"))
            assertEquals(file.name, "24", root.getAttribute("android:viewportHeight"))
            val paths = pathsOf(root)
            assertTrue("${file.name} has at least one path", paths.isNotEmpty())
            for (path in paths) {
                assertEquals(file.name, "1.7", path.getAttribute("android:strokeWidth"))
                assertEquals(file.name, "round", path.getAttribute("android:strokeLineCap"))
                assertEquals(file.name, "round", path.getAttribute("android:strokeLineJoin"))
                assertEquals(file.name, "#00000000", path.getAttribute("android:fillColor"))
                assertEquals(file.name, "#FFFFFFFF", path.getAttribute("android:strokeColor"))
            }
        }
    }

    @Test
    fun everyPathDataParses() {
        for (file in iconFiles()) {
            for (path in pathsOf(parse(file))) {
                val d = path.getAttribute("android:pathData")
                assertTrue("${file.name} has path data", d.isNotBlank())
                assertNotNull("${file.name}: $d", PathParser.createPathFromPathData(d))
            }
        }
    }
}
