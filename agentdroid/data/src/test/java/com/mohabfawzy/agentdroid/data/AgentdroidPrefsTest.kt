package com.mohabfawzy.agentdroid.data

import androidx.datastore.core.DataStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * File-backed tests write each file at most once: DataStore's JVM storage replaces
 * a file with `File.renameTo`, which cannot overwrite on Windows. (On Android it
 * can.) Tests that need several writes use [FakeStore] instead.
 */
class AgentdroidPrefsTest {
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<Job>()

    private class FakeStore : DataStore<AgentdroidData> {
        private val state = MutableStateFlow(AgentdroidData())
        override val data: Flow<AgentdroidData> = state
        override suspend fun updateData(transform: suspend (t: AgentdroidData) -> AgentdroidData): AgentdroidData {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    @Before
    fun setUp() {
        dir = File.createTempFile("agentdroid-prefs", "").also {
            it.delete()
            it.mkdirs()
        }
        file = File(dir, "agentdroid_settings.json")
    }

    @After
    fun tearDown() {
        closeAll()
        dir.deleteRecursively()
    }

    private fun newScope(): CoroutineScope {
        val job = SupervisorJob()
        scopes += job
        return CoroutineScope(Dispatchers.IO + job)
    }

    /** Closes every DataStore so a fresh instance can open the same file. */
    private fun closeAll() = runBlocking {
        scopes.forEach { it.cancelAndJoin() }
        scopes.clear()
    }

    private val bak get() = File(dir, "agentdroid_settings.json.bak")

    @Test
    fun defaultsWhenFileMissing() = runBlocking {
        val prefs = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(HomeSettings(), prefs.settings.first())
        assertFalse(prefs.layout.first().seeded)
    }

    @Test
    fun layoutRoundTrips() = runBlocking {
        val layout = HomeLayout(
            dock = listOf(
                DockEntry(0, HomeItem.App("app://com.whatsapp:com.whatsapp.Main")),
                DockEntry(1, HomeItem.Folder("f1")),
            ),
            grid = listOf(
                GridEntry("e1", page = 0, x = 1, y = 2, item = HomeItem.App("app://a:b")),
                GridEntry("e2", page = 0, x = 0, y = 0, item = HomeItem.Folder("f1")),
                GridEntry("e3", page = 1, x = 0, y = 3, spanX = 4, spanY = 2, item = HomeItem.Stack("s1")),
            ),
            folders = listOf(FolderEntry("f1", "Social", listOf("app://a:b", "app://c:d"))),
            today = listOf("s2", "s3"),
            seeded = true,
        )
        AgentdroidPrefs.forFile(file, newScope()).updateLayout { layout }
        closeAll()

        val reread = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(layout, reread.layout.first())
        assertEquals("settings stay at their defaults", HomeSettings(), reread.settings.first())
    }

    @Test
    fun settingsRoundTrip() = runBlocking {
        val settings = HomeSettings(
            aiEnabled = false,
            pages = listOf(PageRef(PageKind.Today), PageRef(PageKind.Apps, 0), PageRef(PageKind.Apps, 1)),
            hiddenPages = setOf(PageRef(PageKind.Artifacts)),
            homePage = PageRef(PageKind.Apps, 1),
            dockSize = 5,
        )
        AgentdroidPrefs.forFile(file, newScope()).updateSettings { settings }
        closeAll()

        val reread = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(settings, reread.settings.first())
        assertFalse(reread.aiEnabled.first())
    }

    @Test
    fun corruptFileFallsBackToDefaults() = runBlocking {
        file.writeText("{nope")
        val prefs = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(HomeSettings(), prefs.settings.first())
        assertEquals(HomeLayout(), prefs.layout.first())
    }

    @Test
    fun corruptFileIsCopiedToBakBeforeItIsReplaced() = runBlocking {
        file.writeText("{nope")
        val prefs = AgentdroidPrefs.forFile(file, newScope())
        prefs.settings.first()

        assertTrue("the bad file must be kept as a .bak sibling", bak.exists())
        assertEquals("{nope", bak.readText())
        // The live file was replaced by valid defaults.
        closeAll()
        val reopened = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(HomeSettings(), reopened.settings.first())
        assertEquals("{nope", bak.readText())
    }

    @Test
    fun healthyFileMakesNoBak() = runBlocking {
        file.writeText("""{"settings":{"dockSize":5}}""")
        val prefs = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(5, prefs.settings.first().dockSize)
        assertFalse(bak.exists())
    }

    @Test
    fun wrongShapedJsonIsTreatedAsCorrupt() = runBlocking {
        file.writeText("""{"settings": {"dockSize": "four"}}""")
        val prefs = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(HomeSettings(), prefs.settings.first())
        assertTrue(bak.exists())
    }

    @Test
    fun unknownFieldsAreIgnored() = runBlocking {
        file.writeText(
            """{"schemaVersion":1,"fromTheFuture":{"a":1},"settings":{"dockSize":5,"newThing":true},"layout":{"seeded":true}}""",
        )
        val prefs = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(5, prefs.settings.first().dockSize)
        assertTrue(prefs.layout.first().seeded)
        assertFalse("unknown fields are not corruption", bak.exists())
    }

    @Test
    fun updatesChangeOnlyTheirOwnPart() = runBlocking {
        val prefs = AgentdroidPrefs(FakeStore())
        prefs.updateLayout { it.copy(seeded = true, today = listOf("s")) }
        prefs.updateSettings { it.copy(dockSize = 5) }
        prefs.setAiEnabled(false)
        val settings = prefs.settings.first()
        assertFalse(settings.aiEnabled)
        assertEquals(5, settings.dockSize)
        assertEquals(HomeLayout(seeded = true, today = listOf("s")), prefs.layout.first())
        assertFalse(prefs.aiEnabled.first())
        prefs.setAiEnabled(true)
        assertTrue(prefs.aiEnabled.first())
        assertEquals(5, prefs.settings.first().dockSize)
    }

    @Test
    fun drawerViewDefaultsToTheAzGrid() = runBlocking {
        assertEquals(DrawerView.Grid, HomeSettings().drawerView)
        // An old file with no drawerView key keeps today's drawer.
        file.writeText("""{"settings":{"dockSize":5}}""")
        assertEquals(DrawerView.Grid, AgentdroidPrefs.forFile(file, newScope()).settings.first().drawerView)
    }

    @Test
    fun drawerViewPersistsAndLeavesOtherSettingsAlone() = runBlocking {
        // In memory: the choice reaches the flow and changes nothing else.
        val fake = AgentdroidPrefs(FakeStore())
        for (view in DrawerView.entries) {
            fake.updateSettings { it.copy(drawerView = view) }
            assertEquals(view, fake.settings.first().drawerView)
        }
        assertEquals(HomeSettings(drawerView = DrawerView.entries.last()), fake.settings.first())

        // On disk: one write, then a fresh store reads it back.
        AgentdroidPrefs.forFile(file, newScope()).updateSettings { it.copy(drawerView = DrawerView.Dense) }
        closeAll()
        assertEquals(DrawerView.Dense, AgentdroidPrefs.forFile(file, newScope()).settings.first().drawerView)
    }

    @Test
    fun pageKeyIsStableAndDistinct() {
        val refs = DefaultPages + PageRef(PageKind.Apps, 1)
        assertEquals(refs.size, refs.map { it.key }.toSet().size)
        assertEquals(PageRef(PageKind.Apps, 1).key, PageRef(PageKind.Apps, 1).key)
    }
}
