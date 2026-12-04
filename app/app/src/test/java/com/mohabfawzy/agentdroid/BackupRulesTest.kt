package com.mohabfawzy.agentdroid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BackupRulesTest {

    private val required = listOf(
        "database" to "agentdroid.db",
        "database" to "agentdroid.db-wal",
        "database" to "agentdroid.db-shm",
        "file" to "datastore/agentdroid_settings.preferences_pb",
        "sharedpref" to "agentdroid_secrets.xml",
        "file" to "crash_guard",
    )

    private fun parse(path: String): Element {
        val file = File("src/main/$path")
        assertTrue("Missing ${file.absolutePath}", file.exists())
        return DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(file).documentElement
    }

    private fun excludes(section: Element): Set<Pair<String, String>> {
        val nodes = section.getElementsByTagName("exclude")
        return (0 until nodes.length).map {
            val e = nodes.item(it) as Element
            e.getAttribute("domain") to e.getAttribute("path")
        }.toSet()
    }

    private fun assertHasAll(actual: Set<Pair<String, String>>, where: String) {
        for (r in required) {
            assertTrue("$where is missing exclude $r (has $actual)", r in actual)
        }
    }

    @Test
    fun cloudBackupExcludesAgentdroidData() {
        val root = parse("res/xml/data_extraction_rules.xml")
        for (name in listOf("cloud-backup", "device-transfer")) {
            val sections = root.getElementsByTagName(name)
            assertEquals("Expected exactly one <$name>", 1, sections.length)
            assertHasAll(excludes(sections.item(0) as Element), "<$name>")
        }
    }

    @Test
    fun legacyBackupExcludesAgentdroidData() {
        val root = parse("res/xml/full_backup_rules.xml")
        assertHasAll(excludes(root), "full_backup_rules.xml")
    }

    @Test
    fun noCleartext() {
        val app = parse("AndroidManifest.xml").getElementsByTagName("application").item(0) as Element
        assertEquals(
            "false",
            app.getAttributeNS("http://schemas.android.com/apk/res/android", "usesCleartextTraffic")
                .ifEmpty { app.getAttribute("android:usesCleartextTraffic") }
        )
    }
}
