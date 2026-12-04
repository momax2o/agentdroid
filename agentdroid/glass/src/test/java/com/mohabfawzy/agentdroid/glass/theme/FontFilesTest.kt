package com.mohabfawzy.agentdroid.glass.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import java.io.File
import java.security.MessageDigest

// Plain JVM: reads the module's source tree (Gradle runs tests in the module dir).
@Ignore("Task 1b: fonts pending owner OK")
class FontFilesTest {
    private val main = File("src/main")
    private val fonts = listOf(
        "doto.ttf", "host_grotesk.ttf",
        "ibm_plex_sans_arabic_regular.ttf", "ibm_plex_sans_arabic_medium.ttf",
        "ibm_plex_sans_arabic_semibold.ttf", "ibm_plex_sans_arabic_bold.ttf",
    ).map { File(main, "res/font/$it") }

    @Test
    fun allSixFontsArePresentTrueType() {
        assertEquals(6, fonts.size)
        for (f in fonts) {
            assertTrue("${f.name} missing", f.isFile)
            assertTrue("${f.name} is under 50 KB", f.length() > 50 * 1024)
            val head = f.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
            assertEquals(
                "${f.name} is not TrueType",
                listOf<Byte>(0, 1, 0, 0), head.toList(),
            )
        }
    }

    @Test
    fun licencesAreOfl() {
        val licences = mapOf(
            "Doto-OFL.txt" to "Doto",
            "HostGrotesk-OFL.txt" to "Host Grotesk",
            "IBMPlexSansArabic-OFL.txt" to "IBM",
        )
        for ((file, project) in licences) {
            val f = File(main, "assets/licenses/fonts/$file")
            assertTrue("$file missing", f.isFile)
            val text = f.readText()
            assertTrue("$file is not OFL 1.1", text.contains("SIL OPEN FONT LICENSE Version 1.1"))
            assertTrue(
                "$file has no $project copyright line",
                text.lines().any { it.contains("Copyright", ignoreCase = true) && it.contains(project, ignoreCase = true) },
            )
        }
    }

    @Test
    fun fontsMdHashesMatch() {
        val md = File("FONTS.md")
        assertTrue("FONTS.md missing", md.isFile)
        val text = md.readText()
        for (f in fonts) {
            val digest = MessageDigest.getInstance("SHA-256")
            val hex = digest.digest(f.readBytes()).joinToString("") { "%02x".format(it) }
            assertTrue("FONTS.md has no row for ${f.name} with hash $hex", text.lines().any { it.contains(f.name) && it.contains(hex) })
        }
    }
}
