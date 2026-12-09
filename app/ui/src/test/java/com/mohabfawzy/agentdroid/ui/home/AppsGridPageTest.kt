package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import com.mohabfawzy.agentdroid.home.layout.ResolvedItem
import com.mohabfawzy.agentdroid.home.layout.resolve
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import com.mohabfawzy.agentdroid.home.ui.FolderIcon
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.locals.LocalGridSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy

/**
 * The Your apps page on a 360x600dp box: 16dp of side padding leaves 328dp, so a
 * cell is 82x100dp. Cells are drawn by injected lambdas (no Koin, no icon
 * service); the real `GridItem` is reached only on a device (see the task report).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class AppsGridPageTest {
    @get:Rule
    val rule = createComposeRule()

    private val size = GridSize()

    private fun fakeApp(key: String, label: String = key): Application = Proxy.newProxyInstance(
        Application::class.java.classLoader,
        arrayOf(Application::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getKey" -> key
            "getLabel" -> label
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "fake $key"
            else -> null
        }
    } as Application

    private fun appEntry(id: String, x: Int, y: Int) = GridEntry(id, 0, x, y, item = HomeItem.App("app://$id"))

    private fun resolve(layout: HomeLayout, missing: Set<String> = emptySet()): ResolvedHome<Application> =
        layout.resolve { key -> if (key in missing) null else fakeApp(key) }

    private val plainCells = AppsGridCells(
        app = { app -> Box(Modifier.size(40.dp).testTag("cell_${app.key}")) },
        stack = { id, modifier -> Box(modifier.height(100.dp).testTag("stack_$id")) },
        folderPreview = { Box(Modifier.size(10.dp)) },
    )

    private fun setGrid(
        resolved: ResolvedHome<Application>,
        editMode: Boolean = false,
        cells: AppsGridCells = plainCells,
        onEditTap: (String) -> Unit = {},
        onTakeOut: (String, String) -> Unit = { _, _ -> },
        folderSheet: (@Composable (ResolvedItem.Folder<Application>, Boolean, () -> Unit) -> Unit)? = null,
        direction: LayoutDirection = LayoutDirection.Ltr,
        fontScale: Float = 1f,
        hidden: Set<String> = emptySet(),
    ) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalDensity provides Density(density.density, fontScale),
                LocalHiddenKeys provides hidden,
            ) {
                GlassTheme(reduceMotion = true) {
                    Box(Modifier.size(width = 360.dp, height = 600.dp).testTag("page")) {
                        AppsGridContent(
                            page = 0,
                            resolved = resolved,
                            editMode = editMode,
                            cells = cells,
                            modifier = Modifier.size(width = 360.dp, height = 600.dp),
                            onEditTap = { onEditTap(it.entry.id) },
                            folderSheet = folderSheet ?: { folder, edit, dismiss ->
                                FolderSheetHost(
                                    folder = folder,
                                    editMode = edit,
                                    onRename = {},
                                    onTakeOut = { onTakeOut(folder.folder.id, it) },
                                    onDismiss = dismiss,
                                    appCell = cells.app,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    private fun DpRect.centerX() = (left + right) / 2
    private fun DpRect.centerY() = (top + bottom) / 2

    @Test
    fun placesItemAtItsCell() {
        setGrid(resolve(HomeLayout(grid = listOf(appEntry("a", 2, 3)))))
        val bounds = rule.onNodeWithTag("cell_app://a").getBoundsInRoot()
        // Cell (2, 3): 16dp of padding + 2 cells of 82dp, and 3 cells of 100dp.
        assertEquals(16f + 2 * 82f + 41f, bounds.centerX().value, 0.6f)
        assertEquals(3 * 100f + 50f, bounds.centerY().value, 0.6f)
    }

    @Test
    fun unresolvedKeyKeepsItsCell() {
        val layout = HomeLayout(grid = listOf(appEntry("a", 0, 0), appEntry("gone", 1, 0)))
        val resolved = resolve(layout, missing = setOf("app://gone"))
        setGrid(resolved)
        rule.onNodeWithTag("cell_app://a").assertExists()
        // The unresolved app draws nothing...
        rule.onAllNodesWithTag("cell_app://gone").assertCountEquals(0)
        // ...but its cell is taken, and the cell next to it is not.
        val layoutSize = IntSize(328, 600)
        val occupied = resolved.occupiedOn(0)
        assertFalse(isEmptyAt(Offset(82f + 41f, 50f), layoutSize, size, occupied))
        assertTrue(isEmptyAt(Offset(2 * 82f + 41f, 50f), layoutSize, size, occupied))
    }

    @Test
    fun emptyAtFollowsCellAt() {
        val occupied = listOf(appEntry("a", 0, 0))
        val layoutSize = IntSize(400, 600)
        assertFalse(isEmptyAt(Offset(10f, 10f), layoutSize, size, occupied))
        assertTrue(isEmptyAt(Offset(110f, 10f), layoutSize, size, occupied))
        // Outside the grid is empty too.
        assertTrue(isEmptyAt(Offset(-5f, 10f), layoutSize, size, occupied))
        // A stack covers every cell of its block.
        val stack = GridEntry("s", 0, 0, 2, 4, 2, HomeItem.Stack("st"))
        assertFalse(isEmptyAt(Offset(390f, 350f), layoutSize, size, listOf(stack)))
        assertTrue(isEmptyAt(Offset(10f, 590f), layoutSize, size, listOf(stack)))
        assertTrue(isEmptyAt(Offset(10f, 190f), layoutSize, size, listOf(stack)))
    }

    @Test
    fun cellAtMapsOffsetsAndMirrorsInRtl() {
        val layoutSize = IntSize(400, 600)
        assertEquals(0 to 0, cellAt(Offset(0f, 0f), layoutSize, size))
        assertEquals(3 to 5, cellAt(Offset(399f, 599f), layoutSize, size))
        assertEquals(1 to 2, cellAt(Offset(150f, 250f), layoutSize, size))
        assertNull(cellAt(Offset(400f, 10f), layoutSize, size))
        assertNull(cellAt(Offset(10f, -1f), layoutSize, size))
        assertNull(cellAt(Offset(10f, 10f), IntSize.Zero, size))
        // Column 0 is on the right in RTL.
        assertEquals(3 to 0, cellAt(Offset(10f, 10f), layoutSize, size, LayoutDirection.Rtl))
        assertEquals(0 to 0, cellAt(Offset(390f, 10f), layoutSize, size, LayoutDirection.Rtl))
    }

    @Test
    fun columnOrderMirrorsInRtl() {
        val layout = HomeLayout(grid = listOf(appEntry("a", 0, 0)))
        setGrid(resolve(layout), direction = LayoutDirection.Rtl)
        val bounds = rule.onNodeWithTag("cell_app://a").getBoundsInRoot()
        // Column 0 is the right-most cell: 360 - 16 - 41.
        assertEquals(360f - 16f - 41f, bounds.centerX().value, 0.6f)
    }

    @Test
    fun stackSpansFullWidth() {
        val layout = HomeLayout(grid = listOf(GridEntry("s", 0, 0, 1, 4, 2, HomeItem.Stack("st"))))
        setGrid(resolve(layout))
        val bounds = rule.onNodeWithTag("stack_st").getBoundsInRoot()
        assertEquals(328f, bounds.width.value, 0.6f)
        assertEquals(16f, bounds.left.value, 0.6f)
    }

    @Test
    fun emptyPageShowsHint() {
        setGrid(resolve(HomeLayout()))
        rule.onNodeWithText("This page is empty. Long-press to add apps or widgets.").assertExists()
    }

    @Test
    fun pageWithOnlyAnUnresolvedAppIsNotEmpty() {
        val layout = HomeLayout(grid = listOf(appEntry("gone", 0, 0)))
        setGrid(resolve(layout, missing = setOf("app://gone")))
        rule.onAllNodesWithText("This page is empty. Long-press to add apps or widgets.").assertCountEquals(0)
    }

    @Test
    fun entriesOfOtherPagesAreNotDrawn() {
        val layout = HomeLayout(
            grid = listOf(appEntry("a", 0, 0), GridEntry("b", 1, 0, 0, item = HomeItem.App("app://b"))),
        )
        setGrid(resolve(layout))
        rule.onNodeWithTag("cell_app://a").assertExists()
        rule.onAllNodesWithTag("cell_app://b").assertCountEquals(0)
    }

    @Test
    fun entriesHeldByAnUndoOfferAreNotDrawn() {
        val layout = HomeLayout(grid = listOf(appEntry("a", 0, 0), appEntry("b", 1, 0)))
        setGrid(resolve(layout), hidden = setOf("a"))
        rule.onAllNodesWithTag("cell_app://a").assertCountEquals(0)
        rule.onNodeWithTag("cell_app://b").assertExists()
    }

    private val folderLayout = HomeLayout(
        grid = listOf(GridEntry("fe", 0, 0, 0, item = HomeItem.Folder("f1"))),
        folders = listOf(FolderEntry("f1", "Work", listOf("app://a", "app://b", "app://c"))),
    )

    private val folderCells = AppsGridCells(
        app = { app -> Box(Modifier.size(40.dp).testTag("cell_${app.key}")) },
        stack = { _, modifier -> Box(modifier) },
        folderPreview = { Box(Modifier.size(10.dp)) },
    )

    @Test
    fun folderOpensSheet() {
        setGrid(resolve(folderLayout), cells = folderCells)
        // Closed: the folder's apps are not on the page.
        rule.onAllNodesWithTag("cell_app://a").assertCountEquals(0)
        rule.onNodeWithContentDescription("Folder Work, 3 apps").performClick()
        // Open: the sheet draws its apps with the injected cell, one per app.
        for (key in listOf("app://a", "app://b", "app://c")) {
            rule.onNodeWithTag("cell_$key").assertExists()
        }
        rule.onAllNodes(hasTestTag("cell_app://a") or hasTestTag("cell_app://b") or hasTestTag("cell_app://c"))
            .assertCountEquals(3)
        // The sheet's title (the folder icon on the page also carries the text "Work").
        rule.onNode(hasText("Work") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
    }

    @Test
    fun takeOutOfFolderIsOfferedOnlyInEditMode() {
        val takenOut = mutableListOf<Pair<String, String>>()
        setGrid(resolve(folderLayout), editMode = true, cells = folderCells, onTakeOut = { f, k -> takenOut += f to k })
        rule.onNodeWithContentDescription("Folder Work, 3 apps").performClick()
        rule.onAllNodesWithText("Take out of folder").assertCountEquals(0)
        // In edit mode the cell is one node, read as the app label.
        rule.onNodeWithContentDescription("app://b").performClick()
        rule.onNodeWithText("Take out of folder").performClick()
        rule.runOnIdle { assertEquals(listOf("f1" to "app://b"), takenOut) }
    }

    @Test
    fun appsInAnOpenFolderOutsideEditModeOfferNothing() {
        setGrid(resolve(folderLayout), editMode = false, cells = folderCells)
        rule.onNodeWithContentDescription("Folder Work, 3 apps").performClick()
        rule.onNodeWithTag("cell_app://b").performClick()
        rule.onAllNodesWithText("Take out of folder").assertCountEquals(0)
    }

    /** F18: the stand-in cell launches on every tap, exactly as upstream `GridItem` does. */
    private fun launchingCells(launched: MutableList<String>) = AppsGridCells(
        app = { app ->
            Box(Modifier.size(40.dp).testTag("cell_${app.key}").clickable { launched += app.key })
        },
        stack = { _, modifier -> Box(modifier) },
        folderPreview = { Box(Modifier.size(10.dp)) },
    )

    @Test
    fun tapInNormalModeReachesTheCell() {
        val launched = mutableListOf<String>()
        val taps = mutableListOf<String>()
        setGrid(
            resolve(HomeLayout(grid = listOf(appEntry("a", 0, 0)))),
            cells = launchingCells(launched),
            onEditTap = { taps += it },
        )
        rule.onNodeWithTag("cell_app://a").performClick()
        rule.runOnIdle {
            assertEquals(listOf("app://a"), launched)
            assertEquals(emptyList<String>(), taps)
        }
    }

    @Test
    fun editModeTapNeverLaunches() {
        val launched = mutableListOf<String>()
        val taps = mutableListOf<String>()
        setGrid(
            resolve(HomeLayout(grid = listOf(appEntry("a", 0, 0)))),
            editMode = true,
            cells = launchingCells(launched),
            onEditTap = { taps += it },
        )
        rule.onNodeWithContentDescription("app://a").performClick()
        rule.runOnIdle {
            assertEquals("a tap in edit mode must not launch", emptyList<String>(), launched)
            assertEquals(listOf("a"), taps)
        }
    }

    /** I-2: TalkBack in edit mode finds exactly one click per cell, and it never launches. */
    @Test
    fun editModeCellHasExactlyOneClickNodeForTalkBack() {
        val launched = mutableListOf<String>()
        val taps = mutableListOf<String>()
        setGrid(
            resolve(HomeLayout(grid = listOf(appEntry("a", 0, 0)))),
            editMode = true,
            cells = launchingCells(launched),
            onEditTap = { taps += it },
        )
        val clickable = SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
        // The merged tree is what TalkBack reads (the cleared child stays only in the unmerged one).
        rule.onAllNodes(hasAnyAncestor(hasTestTag("page")) and clickable).assertCountEquals(1)
        val node = rule.onNodeWithContentDescription("app://a").fetchSemanticsNode()
        rule.runOnIdle { node.config[SemanticsActions.OnClick].action?.invoke() }
        rule.runOnIdle {
            assertEquals(emptyList<String>(), launched)
            assertEquals(listOf("a"), taps)
        }
    }

    /** Normal mode keeps upstream's semantics: the cell's own click launches. */
    @Test
    fun normalModeCellKeepsItsOwnClick() {
        val launched = mutableListOf<String>()
        setGrid(
            resolve(HomeLayout(grid = listOf(appEntry("a", 0, 0)))),
            cells = launchingCells(launched),
        )
        val node = rule.onNodeWithTag("cell_app://a").fetchSemanticsNode()
        rule.runOnIdle { node.config[SemanticsActions.OnClick].action?.invoke() }
        rule.runOnIdle { assertEquals(listOf("app://a"), launched) }
    }

    /** I-1: the one binding of folder renames and take-outs changes the layout. */
    @Test
    fun boundFolderSheetRenamesAndTakesOutThroughTheLayout() {
        var layout by mutableStateOf(
            HomeLayout(
                grid = folderLayout.grid,
                folders = listOf(FolderEntry("f1", "Work", listOf("app://a", "app://b", "app://c"))),
                seeded = true,
            ),
        )
        setGrid(
            resolve(layout),
            editMode = true,
            cells = folderCells,
            folderSheet = { folder, edit, dismiss ->
                BoundFolderSheet(
                    folder = folder,
                    editMode = edit,
                    updateLayout = { transform -> layout = transform(layout) },
                    appPages = { 1 },
                    onDismiss = dismiss,
                    appCell = folderCells.app,
                )
            },
        )
        rule.onNodeWithContentDescription("Folder Work, 3 apps").performClick()
        rule.onNodeWithContentDescription("app://b").performClick()
        rule.onNodeWithText("Take out of folder").performClick()
        rule.runOnIdle {
            assertEquals(listOf("app://a", "app://c"), layout.folders.single().keys)
            assertTrue(layout.grid.any { it.item == HomeItem.App("app://b") })
        }
    }

    /** M11: a take-out with no free cell says so instead of failing silently. */
    @Test
    fun boundFolderSheetSaysWhenThereIsNoRoomToTakeOut() {
        val grid = size
        val fillers = buildList {
            for (y in 0 until grid.rows) for (x in 0 until grid.columns) {
                if (x != 0 || y != 0) add(GridEntry("z$x-$y", 0, x, y, item = HomeItem.App("app://z$x-$y")))
            }
        }
        val full = HomeLayout(
            grid = folderLayout.grid + fillers,
            folders = listOf(FolderEntry("f1", "Work", listOf("app://a", "app://b", "app://c"))),
            seeded = true,
        )
        var layout by mutableStateOf(full)
        var noRoom = 0
        setGrid(
            resolve(layout),
            editMode = true,
            cells = folderCells,
            folderSheet = { folder, edit, dismiss ->
                BoundFolderSheet(
                    folder = folder,
                    editMode = edit,
                    updateLayout = { transform -> layout = transform(layout) },
                    appPages = { 1 },
                    onDismiss = dismiss,
                    appCell = folderCells.app,
                    onNoRoom = { noRoom++ },
                )
            },
        )
        rule.onNodeWithContentDescription("Folder Work, 3 apps").performClick()
        rule.onNodeWithContentDescription("app://b").performClick()
        rule.onNodeWithText("Take out of folder").performClick()
        rule.runOnIdle {
            assertEquals("the owner is told", 1, noRoom)
            assertEquals("and nothing moved", full, layout)
        }
    }

    @Test
    fun pageTouchesAreMadeRelativeToThePaddedGrid() {
        // 360x600 page, system insets of 10dp top and bottom, 16dp sides: grid 328x580.
        val occupied = listOf(appEntry("a", 0, 0), appEntry("gone", 3, 5))
        fun empty(x: Float, y: Float, dir: LayoutDirection = LayoutDirection.Ltr) = isEmptyAtPage(
            Offset(x, y), IntSize(360, 600), 16, 10, 16, 10, size, occupied, dir,
        )
        assertFalse(empty(16f + 5f, 10f + 5f))          // inside cell (0, 0)
        assertTrue(empty(5f, 5f))                        // in the padding
        assertTrue(empty(16f + 82f + 5f, 10f + 5f))      // cell (1, 0)
        assertFalse(empty(360f - 16f - 5f, 600f - 10f - 5f)) // cell (3, 5): a locked app's, drawn as nothing
        // RTL: column 0 is on the right.
        assertFalse(empty(360f - 16f - 5f, 10f + 5f, LayoutDirection.Rtl))
        assertTrue(empty(16f + 5f, 10f + 5f, LayoutDirection.Rtl))
    }

    @Test
    fun iconSizeIsSetThroughGridSettingsOnly() {
        var seen: Triple<Int, Int, Boolean>? = null
        val cells = AppsGridCells(
            app = { app ->
                val settings = LocalGridSettings.current
                seen = Triple(settings.columnCount, settings.iconSize, settings.showLabels)
                Box(Modifier.size(40.dp).testTag("cell_${app.key}"))
            },
            stack = { _, modifier -> Box(modifier) },
            folderPreview = { Box(Modifier.size(10.dp)) },
        )
        setGrid(resolve(HomeLayout(grid = listOf(appEntry("a", 0, 0)))), cells = cells)
        rule.runOnIdle { assertEquals(Triple(4, 48, true), seen) }
    }

    /**
     * The folder icon is our own composable and sits in a grid cell like any
     * cell: at 2x font scale its tile stays inside the cell and its label stays on
     * one line, with the full text kept for TalkBack.
     */
    @Test
    fun folderIconAtDoubleFontScaleStaysInItsCell() {
        val long = "Work and travel and more things"
        val layout = HomeLayout(
            grid = listOf(GridEntry("fe", 0, 1, 1, item = HomeItem.Folder("f1"))),
            folders = listOf(FolderEntry("f1", long, listOf("app://a", "app://b"))),
        )
        val cells = AppsGridCells(
            app = { Box(Modifier.size(40.dp)) },
            stack = { _, modifier -> Box(modifier) },
            folderPreview = { Box(Modifier.size(10.dp)) },
        )
        setGrid(resolve(layout), cells = cells, fontScale = 2f)
        val icon = rule.onNodeWithContentDescription("Folder $long, 2 apps")
        val bounds = icon.getBoundsInRoot()
        // Cell (1, 1): x from 16 + 82 to 16 + 164, y from 100 to 200.
        assertTrue("icon $bounds inside the cell", bounds.left.value >= 16f + 82f - 0.6f)
        assertTrue("icon $bounds inside the cell", bounds.right.value <= 16f + 164f + 0.6f)
        assertTrue("icon $bounds inside the cell", bounds.top.value >= 100f - 0.6f)
        assertTrue("icon $bounds inside the cell", bounds.bottom.value <= 200f + 0.6f)
        assertTrue("the tile keeps at least 48dp", bounds.width.value >= 48f)
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(long, useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertEquals(1, layouts.single().lineCount)
    }

    @Test
    fun folderIconStandsAlone() {
        // The mini grid shows at most the first four icons.
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                FolderIcon(
                    label = "F",
                    appCount = 6,
                    previews = List(6) { i -> { Box(Modifier.size(10.dp).testTag("p$i")) } },
                    onClick = {},
                )
            }
        }
        rule.onAllNodes(hasTestTag("p0") or hasTestTag("p1") or hasTestTag("p2") or hasTestTag("p3"), true)
            .assertCountEquals(4)
        rule.onAllNodesWithTag("p4", true).assertCountEquals(0)
    }

    /**
     * A long press in the gap around an icon (inside its cell) opens edit mode; on the icon
     * it does not. The page's detector reads cells only for stacks and unresolved entries.
     */
    @Test
    fun longPressInTheGapAroundAnIconIsEmptySpace() {
        var longPresses = 0
        val resolved = resolve(HomeLayout(grid = listOf(appEntry("a", 0, 0))))
        val clickableCells = AppsGridCells(
            app = { app -> Box(Modifier.size(40.dp).testTag("cell_${app.key}").clickable { }) },
            stack = plainCells.stack,
            folderPreview = plainCells.folderPreview,
        )
        rule.setContent {
            val density = LocalDensity.current
            GlassTheme(reduceMotion = true) {
                Box(
                    Modifier
                        .size(width = 360.dp, height = 600.dp)
                        .testTag("page")
                        .homeEmptySpaceGestures(
                            isEmptyAt = { offset ->
                                isEmptyAtPage(
                                    offset = offset,
                                    pageSize = IntSize((360 * density.density).toInt(), (600 * density.density).toInt()),
                                    left = 0, top = 0, right = 0, bottom = 0,
                                    size = size,
                                    occupied = resolved.untouchableOn(0),
                                )
                            },
                            onLongPress = { longPresses++ },
                            onDoubleTap = {},
                        ),
                ) {
                    AppsGridContent(
                        page = 0, resolved = resolved, editMode = false, cells = clickableCells,
                        modifier = Modifier.size(width = 360.dp, height = 600.dp),
                        onEditTap = {}, folderSheet = { _, _, _ -> },
                    )
                }
            }
        }
        // The cell of "a" is 82x100dp at (16, 0); its 40dp icon is centred in it. (20, 5) is in the cell, off the icon.
        rule.onNodeWithTag("page").performTouchInput { longClick(Offset(20.dp.toPx(), 5.dp.toPx())) }
        rule.runOnIdle { assertEquals("the gap in the cell", 1, longPresses) }
        rule.onNodeWithTag("cell_app://a").performTouchInput { longClick(center) }
        rule.runOnIdle { assertEquals("on the icon", 1, longPresses) }
    }
}
