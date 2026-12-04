package com.mohabfawzy.agentdroid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Reads the launcher icon resources as files. core:base cannot depend on the
 * glass module, so the Dock orb pattern is written here as well as in
 * `OrbSize.Dock` (pre-flight P14).
 */
class LauncherIconTest {

    // 7 x 7 Dock orb: '.' off, 'a' ring, 'b' core. Same cells as the mockup.
    private val pattern = listOf(
        ".aaaaa.",
        "aabbbaa",
        "abbbbba",
        "abbbbba",
        "abbbbba",
        "aabbbaa",
        ".aaaaa.",
    )

    private val res = File("src/main/res")
    private val radius = 2.3
    private val step = 7.0
    private val centre = 54.0

    private fun vector(name: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(res, "drawable/$name.xml")).documentElement

    private fun paths(root: Element): List<Element> {
        val nodes = root.getElementsByTagName("path")
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun dotCount(pathData: String) = Regex("a2\\.3,2\\.3").findAll(pathData).count() / 2

    /** Dot centres from each "M x,y" start. A dot starts at its left edge, so x is centre - r. */
    private fun centres(pathData: String): List<Pair<Double, Double>> =
        Regex("M(-?[0-9.]+),(-?[0-9.]+)").findAll(pathData).map {
            (it.groupValues[1].toDouble() + radius) to it.groupValues[2].toDouble()
        }.toList()

    private fun cells(kind: Char): Set<Pair<Double, Double>> = buildSet {
        pattern.forEachIndexed { r, row ->
            row.forEachIndexed { c, ch ->
                if (ch == kind) add((centre + (c - 3) * step) to (centre + (r - 3) * step))
            }
        }
    }

    private fun assertSameCells(expected: Set<Pair<Double, Double>>, actual: List<Pair<Double, Double>>) {
        assertEquals("no dot is repeated", actual.size, actual.toSet().size)
        assertEquals(expected.size, actual.size)
        for ((x, y) in actual) {
            assertTrue(
                "dot at $x,$y is not on the grid",
                expected.any { abs(it.first - x) < 0.01 && abs(it.second - y) < 0.01 },
            )
        }
        for ((ex, ey) in expected) {
            assertTrue(
                "grid cell $ex,$ey has no dot",
                actual.any { abs(it.first - ex) < 0.01 && abs(it.second - ey) < 0.01 },
            )
        }
    }

    @Test
    fun foregroundIsTheDockOrb() {
        val root = vector("ic_launcher_foreground")
        assertEquals("108dp", root.getAttribute("android:width"))
        assertEquals("108", root.getAttribute("android:viewportWidth"))
        val p = paths(root)
        assertEquals(2, p.size)
        assertEquals("#FFC8C8C8", p[0].getAttribute("android:fillColor"))
        assertEquals(24, dotCount(p[0].getAttribute("android:pathData")))
        assertEquals("#FFFF3B30", p[1].getAttribute("android:fillColor"))
        assertEquals(21, dotCount(p[1].getAttribute("android:pathData")))
    }

    @Test
    fun dotsSitOnTheGridInsideTheSafeZone() {
        val p = paths(vector("ic_launcher_foreground"))
        val ring = centres(p[0].getAttribute("android:pathData"))
        val core = centres(p[1].getAttribute("android:pathData"))
        assertSameCells(cells('a'), ring)
        assertSameCells(cells('b'), core)
        for ((x, y) in ring + core) {
            val distance = hypot(x - centre, y - centre)
            assertTrue("dot at $x,$y leaves the 66dp safe zone", distance + radius <= 33.0)
        }
    }

    @Test
    fun monochromeHasAll45Dots() {
        val root = vector("ic_launcher_monochrome")
        assertEquals("108dp", root.getAttribute("android:width"))
        val p = paths(root)
        assertEquals(1, p.size)
        assertEquals("#FF000000", p[0].getAttribute("android:fillColor"))
        val d = p[0].getAttribute("android:pathData")
        assertEquals(45, dotCount(d))
        assertSameCells(cells('a') + cells('b'), centres(d))
    }

    @Test
    fun backgroundIsNearBlack() {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(res, "values/ic_launcher_background.xml")).documentElement
        val colors = root.getElementsByTagName("color")
        val bg = (0 until colors.length).map { colors.item(it) as Element }
            .single { it.getAttribute("name") == "ic_launcher_background" }
        assertEquals("#040404", bg.textContent.trim())
    }
}
