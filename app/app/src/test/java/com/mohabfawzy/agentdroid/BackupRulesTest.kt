package com.mohabfawzy.agentdroid

import com.mohabfawzy.agentdroid.core.AgentdroidStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BackupRulesTest {

    private val required: List<Pair<String, String>> =
        AgentdroidStorage.DATABASE_FILES.map { "database" to it } +
            AgentdroidStorage.DATASTORE_FILES.map { "file" to it } +
            AgentdroidStorage.SECRETS_FILES.map { "sharedpref" to it } +
            ("file" to AgentdroidStorage.CRASH_GUARD_FILE)

    @Test
    fun requiredListCoversEveryStorageShape() {
        val names = required.map { it.second }.toSet()
        for (expected in listOf(
            "agentdroid.db", "agentdroid.db-journal", "agentdroid.db-wal", "agentdroid.db-shm",
            "datastore/agentdroid_settings.preferences_pb",
            "datastore/agentdroid_settings.preferences_pb.tmp",
            "datastore/agentdroid_settings.json",
            "datastore/agentdroid_settings.json.tmp",
            "datastore/agentdroid_settings.pb",
            "datastore/agentdroid_settings.pb.tmp",
            "agentdroid_secrets.xml", "agentdroid_secrets.xml.bak",
            "crash_guard",
        )) {
            assertTrue("AgentdroidStorage no longer lists $expected", expected in names)
        }
    }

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
