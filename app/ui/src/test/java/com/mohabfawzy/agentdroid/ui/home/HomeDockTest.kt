package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockCell
import com.mohabfawzy.agentdroid.home.layout.DockLayout
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import de.mm20.launcher2.search.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric's default screen is 320dp wide; the dock is checked on a 360dp phone.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class HomeDockTest {
    @get:Rule
    val rule = createComposeRule()

    private fun setDock(cells: List<DockCell>, actions: HomeDockActions = NoDockActions) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(Modifier.width(360.dp)) {
                    HomeDock(
                        cells = cells,
                        orbMode = OrbMode.Still,
                        orbDescription = "Search",
                        needsYou = false,
                        breathKey = 0,
                        actions = actions,
                        modifier = Modifier.fillMaxWidth(),
                        slot = { position ->
                            Box(Modifier.size(48.dp).semantics { contentDescription = "app$position" })
                        },
                    )
                }
            }
        }
    }

    /** Content descriptions under the dock, in semantics (reading) order. */
    private fun dockDescriptions(): List<String> =
        rule.onAllNodes(hasAnyAncestor(hasTestTag(HomeDockTag)) and hasContentDescriptionAny())
            .fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() }

    private fun hasContentDescriptionAny() =
        androidx.compose.ui.test.SemanticsMatcher("has a content description") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.isNotEmpty() == true
        }

    @Test
    fun dockOfFourHasOrbInMiddle() {
        setDock(DockLayout.arrange(4, aiEnabled = true))
        assertEquals(listOf("app0", "app1", "Search", "app2", "app3"), dockDescriptions())
    }

    @Test
    fun aiOffShowsFiveAppsNoOrb() {
        setDock(DockLayout.arrange(4, aiEnabled = false))
        // The orb's place is slot 4, in the middle.
        assertEquals(listOf("app0", "app1", "app4", "app2", "app3"), dockDescriptions())
        rule.onAllNodesWithContentDescription("Search").assertCountEquals(0)
    }

    /**
     * The dock has no labels under icons (F20), so its TalkBack descriptions carry
     * the names: a folder reads "Folder <label>, <n> apps" in full however long the
     * label is, and an empty slot reads "Empty dock slot" (outside edit mode). At 2x font scale
     * nothing may spill out of the dock and every cell keeps its description.
     */
    @Test
    fun dockDescriptionsAreFullAtDoubleFontScale() {
        // The folder only counts its apps; it never calls into them.
        val app = java.lang.reflect.Proxy.newProxyInstance(
            Application::class.java.classLoader,
            arrayOf(Application::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "equals" -> proxy === args?.get(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "fake app"
                else -> null
            }
        } as Application
        val folder = ResolvedItem.Folder(
            FolderEntry("f1", "Work and travel and more", listOf("a", "b")),
            listOf(app, app),
        )
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                GlassTheme(reduceMotion = true) {
                    Box(Modifier.width(360.dp)) {
                        HomeDock(
                            cells = DockLayout.arrange(4, aiEnabled = true),
                            orbMode = OrbMode.Still,
                            orbDescription = "Search",
                            needsYou = false,
                            breathKey = 0,
                            actions = NoDockActions,
                            modifier = Modifier.fillMaxWidth(),
                            slot = { position ->
                                DockSlot(
                                    item = if (position % 2 == 0) folder else null,
                                    editMode = false,
                                    onChooseEmpty = {},
                                    // The real preview icon needs the icon service (Koin).
                                    folderPreview = {},
                                )
                            },
                        )
                    }
                }
            }
        }
        val dock = rule.onNodeWithTag(HomeDockTag).getUnclippedBoundsInRoot()
        val nodes = rule.onAllNodes(hasAnyAncestor(hasTestTag(HomeDockTag))).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty())
        for (i in nodes.indices) {
            val b = rule.onAllNodes(hasAnyAncestor(hasTestTag(HomeDockTag)))[i].getUnclippedBoundsInRoot()
            assertTrue(
                "node $i ($b) spills out of the dock ($dock)",
                b.left >= dock.left && b.right <= dock.right && b.top >= dock.top && b.bottom <= dock.bottom,
            )
        }
        assertEquals(
            listOf(
                "Folder Work and travel and more, 2 apps",
                "Empty dock slot",
                "Search",
                "Folder Work and travel and more, 2 apps",
                "Empty dock slot",
            ),
            dockDescriptions(),
        )
        // No text is drawn in the dock: the folder has no visible label.
        rule.onAllNodes(hasAnyAncestor(hasTestTag(HomeDockTag)) and hasTextAction()).assertCountEquals(0)
    }

    /**
     * Gate M6: outside edit mode an empty slot does nothing on a tap, so it must not claim an
     * action: it reads "Empty dock slot" and has no click. In edit mode it reads "Choose for
     * this slot" and a tap opens the Replace sheet.
     */
    @Test
    fun anEmptySlotClaimsAnActionOnlyInEditMode() {
        var editMode by mutableStateOf(false)
        var chosen = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(Modifier.size(64.dp)) {
                    DockSlot(item = null, editMode = editMode, onChooseEmpty = { chosen++ })
                }
            }
        }
        rule.onAllNodesWithContentDescription("Choose for this slot").assertCountEquals(0)
        rule.onNodeWithContentDescription("Empty dock slot").assert(hasNoClickAction())
        rule.onNodeWithContentDescription("Empty dock slot").performClick()
        rule.runOnIdle { assertEquals(0, chosen) }

        editMode = true
        rule.onAllNodesWithContentDescription("Empty dock slot").assertCountEquals(0)
        rule.onNodeWithContentDescription("Choose for this slot").assert(hasClickAction()).performClick()
        rule.runOnIdle { assertEquals(1, chosen) }
    }

    private fun hasTextAction() =
        androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)

    @Test
    fun dockHasCustomActions() {
        val calls = mutableListOf<String>()
        val actions = HomeDockActions(
            onOpenDrawer = { calls += "drawer" },
            onNotifications = { calls += "notifications" },
            onLock = { calls += "lock" },
            onEditHome = { calls += "edit" },
            onOrbTap = {},
            onOrbHoldStart = {},
            onOrbHoldEnd = {},
        )
        setDock(DockLayout.arrange(4, aiEnabled = true), actions)
        val labels = listOf("Apps and search", "Notifications", "Lock screen", "Edit home")

        // TalkBack lands on the orb: a labelled, clickable node that merges its
        // dot pattern, so its custom actions are reachable.
        val orb = rule.onAllNodesWithContentDescription("Search")[0]
            .assert(hasClickAction())
            .fetchSemanticsNode()
        assertTrue("the orb merges its content", orb.config.isMergingSemanticsOfDescendants)
        val custom = orb.config[SemanticsActions.CustomActions]
        assertEquals(labels, custom.map { it.label })
        rule.runOnIdle { custom.forEach { assertTrue(it.action()) } }
        assertEquals(listOf("drawer", "notifications", "lock", "edit"), calls)

        // The dock container is labelled "Dock" and carries the same actions.
        val dock = rule.onNodeWithTag(HomeDockTag).fetchSemanticsNode()
        assertEquals(listOf("Dock"), dock.config[SemanticsProperties.ContentDescription])
        assertEquals(labels, dock.config[SemanticsActions.CustomActions].map { it.label })
    }

    @Test
    fun orbTapAndHoldReachTheController() {
        val calls = mutableListOf<String>()
        val actions = HomeDockActions(
            onOpenDrawer = {},
            onNotifications = {},
            onLock = {},
            onEditHome = {},
            onOrbTap = { calls += "tap" },
            onOrbHoldStart = { calls += "holdStart" },
            onOrbHoldEnd = { cancelled -> calls += "holdEnd:$cancelled" },
        )
        setDock(DockLayout.arrange(4, aiEnabled = true), actions)
        val orb = rule.onAllNodesWithContentDescription("Search")[0]
        orb.performClick()
        rule.runOnIdle { assertEquals(listOf("tap"), calls) }
        orb.performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(listOf("tap", "holdStart", "holdEnd:false"), calls) }
        assertFalse(calls.contains("holdEnd:true"))
    }
}
