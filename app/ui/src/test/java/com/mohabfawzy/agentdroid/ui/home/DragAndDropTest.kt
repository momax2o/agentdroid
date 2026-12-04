package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.click
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.home.layout.EdgeFlip
import com.mohabfawzy.agentdroid.home.layout.ResolvedHome
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WeatherWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.resolve
import com.mohabfawzy.agentdroid.home.ui.EditTopBarTag
import com.mohabfawzy.agentdroid.home.ui.RemoveZoneTag
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import com.mohabfawzy.agentdroid.ui.home.edit.HomeDragState
import com.mohabfawzy.agentdroid.ui.home.edit.LocalHomeDrag
import com.mohabfawzy.agentdroid.ui.home.edit.RemovalActions
import com.mohabfawzy.agentdroid.ui.home.edit.rememberHomeDragState
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.Flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.lang.reflect.Proxy
import java.util.UUID

/**
 * Task 7: dragging in edit mode, through the real [EditModeContent] (remove zone, drag layer)
 * and [AppsGridContent] (sources and the grid target). The "fake VM" is Home's layout held
 * here and written through the same seam as `HomeVM.applyLayout`; removals go through the
 * real [RemovalActions] and [UndoQueue], shown by the real [UndoHost].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class DragAndDropTest {
    @get:Rule
    val rule = createComposeRule()

    private val labels = mapOf("app://maps" to "Maps", "app://mail" to "Mail")

    private fun fakeApp(key: String): Application = Proxy.newProxyInstance(
        Application::class.java.classLoader,
        arrayOf(Application::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getKey" -> key
            "getLabel" -> labels.getValue(key)
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "fake $key"
            else -> null
        }
    } as Application

    /** Removing an app never touches widgets. */
    private object NoWidgets : WidgetRepository {
        override fun get(parent: UUID?, limit: Int, offset: Int): Flow<List<Widget>> = error("unused")
        override fun update(widget: Widget) = error("unused")
        override fun create(widget: Widget, position: Int, parentId: UUID?) = error("unused")
        override fun delete(widget: Widget) = error("unused")
        override fun set(widgets: List<Widget>, parentId: UUID?) = error("unused")
        override fun exists(type: String): Flow<Boolean> = error("unused")
        override fun count(type: String): Flow<Int> = error("unused")
        override suspend fun backup(toDir: File) = error("unused")
        override suspend fun restore(fromDir: File) = error("unused")
    }

    private val start = HomeLayout(
        grid = listOf(
            GridEntry("maps", 0, 0, 0, item = HomeItem.App("app://maps")),
            GridEntry("mail", 0, 1, 0, item = HomeItem.App("app://mail")),
        ),
        seeded = true,
    )

    private var layout by mutableStateOf(start)
    private var clock = 0L
    private val queue = UndoQueue(now = { clock })
    private val removal = RemovalActions(
        undo = queue,
        timeoutMillis = 5_000,
        updateLayout = { transform -> layout = transform(layout) },
        deletion = WidgetDeletion(NoWidgets) {},
    )
    private lateinit var drag: HomeDragState

    private val cells = AppsGridCells(
        app = { app -> Box(Modifier.size(40.dp).testTag("cell_${app.key}")) },
        stack = { _, modifier -> Box(modifier) },
        folderPreview = { Box(Modifier.size(10.dp)) },
    )

    private fun show(editing: Boolean) = showWith(editing) { resolved ->
        AppsGridContent(
            page = 0,
            resolved = resolved,
            editMode = editing,
            cells = cells,
            modifier = Modifier.fillMaxSize(),
            folderSheet = { _, _, _ -> },
        )
    }

    /** Home's edit mode around [pager], with the drag state, undo toast and hidden keys of a real Home. */
    private fun showWith(
        editing: Boolean,
        onFlip: (Int) -> Unit = {},
        pager: @Composable (ResolvedHome<Application>) -> Unit,
    ) {
        rule.setContent {
            val pending by queue.current.collectAsState()
            val hidden = pending?.hiddenKeys ?: emptySet()
            val resolved = layout.resolve { fakeApp(it) }
            drag = rememberHomeDragState(
                resolved = resolved,
                hidden = hidden,
                updateLayout = { transform -> layout = transform(layout) },
                removal = removal,
                onFlip = onFlip,
            )
            CompositionLocalProvider(LocalHiddenKeys provides hidden, LocalHomeDrag provides drag) {
                GlassTheme(reduceMotion = true) {
                    Box(Modifier.fillMaxSize()) {
                        EditModeContent(
                            active = editing,
                            onDone = {},
                            removeZoneActive = false,
                            onWallpaper = {},
                            onWidgets = {},
                            onPages = {},
                            onSettings = {},
                            drag = drag,
                        ) {
                            pager(resolved)
                        }
                        UndoHost(bottomClearance = 0.dp, queue = queue, now = { clock })
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.centerInRoot(): Offset = fetchSemanticsNode().boundsInRoot.center

    /** Long-presses at [from] (past the long-press timeout), then moves a little to lift. */
    private fun liftAt(from: Offset) {
        rule.onRoot().performTouchInput {
            down(from)
            moveTo(from, delayMillis = viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(from + Offset(8f, 8f))
        }
        rule.waitForIdle()
    }

    /** Moves to [to] in steps and lets go there. */
    private fun dropAt(to: Offset) {
        rule.onRoot().performTouchInput {
            moveTo((currentPosition()!! + to) / 2f)
            moveTo(to)
            moveTo(to, delayMillis = 50)
            up()
        }
        rule.waitForIdle()
    }

    @Test
    fun dragAppOntoAppCreatesFolder() {
        show(editing = true)
        val from = rule.onNodeWithContentDescription("Maps").centerInRoot()
        val to = rule.onNodeWithContentDescription("Mail").centerInRoot()

        liftAt(from)
        assertTrue("the long press lifted Maps", drag.dragging)
        // While dragging, the top bar is the remove zone.
        rule.onNodeWithTag(RemoveZoneTag).assertIsDisplayed()

        dropAt(to)
        assertFalse(drag.dragging)
        rule.onAllNodesWithTag(RemoveZoneTag).assertCountEquals(0)
        // The folder takes Mail's cell and entry; Maps' own entry goes.
        val folderId = (layout.grid.single().item as HomeItem.Folder).folderId
        assertEquals(GridEntry("mail", 0, 1, 0, item = HomeItem.Folder(folderId)), layout.grid.single())
        assertEquals(listOf(FolderEntry(folderId, "Folder", listOf("app://mail", "app://maps"))), layout.folders)
    }

    @Test
    fun dragToRemoveZoneOffersUndo() {
        show(editing = true)
        val from = rule.onNodeWithContentDescription("Maps").centerInRoot()
        val zone = rule.onNodeWithTag(EditTopBarTag).centerInRoot()

        liftAt(from)
        dropAt(zone)

        rule.onNodeWithText("Maps removed").assertIsDisplayed()
        rule.onNodeWithText("Undo").assertIsDisplayed()
        // Hidden at once, but nothing is written until the hold runs out.
        rule.onAllNodesWithContentDescription("Maps").assertCountEquals(0)
        assertEquals(start, layout)

        clock = 5_000
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
        assertEquals(start.copy(grid = start.grid.filterNot { it.id == "maps" }), layout)
        rule.onAllNodesWithText("Maps removed").assertCountEquals(0)
    }

    @Test
    fun noDragOutsideEditMode() {
        show(editing = false)
        val from = rule.onNodeWithTag("cell_app://maps").centerInRoot()
        val to = rule.onNodeWithTag("cell_app://mail").centerInRoot()

        liftAt(from)
        assertFalse("nothing lifts outside edit mode", drag.dragging)
        dropAt(to)

        assertEquals(start, layout)
        assertEquals(null, queue.current.value)
    }

    /**
     * I1: three Your apps pages. Holding at the pager's right edge flips once per hold; two
     * flips carry Maps from page 0 to page 2 (its own page is then two pages away) and it lands
     * in the cell it is let go over.
     */
    @Test
    fun edgeFlipsCarryAnAppTwoPages() {
        val pages = (0..2).map { HomePage(PageRef(PageKind.Apps, it), "Your apps ${it + 1}") }
        lateinit var controller: HomePagerController
        lateinit var scope: CoroutineScope
        showWith(
            editing = true,
            onFlip = { direction ->
                val target = controller.pagerState.currentPage + direction
                if (target in pages.indices) scope.launch { controller.pagerState.scrollToPage(target) }
            },
        ) { resolved ->
            scope = rememberCoroutineScope()
            controller = rememberHomePagerController(0) { pages.size }
            HomePagerContent(pages, controller) { page ->
                AppsGridContent(
                    page = page.ref.appsIndex,
                    resolved = resolved,
                    editMode = true,
                    cells = cells,
                    modifier = Modifier.fillMaxSize(),
                    folderSheet = { _, _, _ -> },
                )
            }
        }

        liftAt(rule.onNodeWithContentDescription("Maps").centerInRoot())
        assertTrue(drag.dragging)
        val pagerBounds = drag.pager!!.boundsInRoot()
        rule.onRoot().performTouchInput { moveTo(Offset(pagerBounds.right - 4f, pagerBounds.center.y)) }
        rule.waitForIdle()
        // The hold is timed by hand: the clock moves only when told to.
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(EdgeFlip.HOLD_MS + 100)
        assertEquals(1, controller.pagerState.currentPage)
        rule.mainClock.advanceTimeBy(EdgeFlip.HOLD_MS)
        assertEquals(2, controller.pagerState.currentPage)
        rule.mainClock.advanceTimeBy(100)
        assertTrue("the drag survives its page leaving the pager's window", drag.dragging)
        rule.mainClock.autoAdvance = true

        val grid = drag.grids.getValue(2).boundsInRoot()
        dropAt(Offset(grid.left + grid.width * 2.5f / 4, grid.top + grid.height * 1.5f / 6))
        assertFalse(drag.dragging)
        assertEquals(GridEntry("maps", 2, 2, 1, item = HomeItem.App("app://maps")), layout.grid.first { it.id == "maps" })
    }

    private var menus = 0
    private val weather = WeatherWidget(UUID.randomUUID())
    private val music = MusicWidget(UUID.randomUUID())

    /** A two-widget stack drawn by the real [WidgetStackContent] (its own HorizontalPager inside). */
    private val stackCells = AppsGridCells(
        app = { app -> Box(Modifier.size(40.dp).testTag("cell_${app.key}")) },
        stack = { _, modifier ->
            WidgetStackContent(
                widgets = listOf(weather, music),
                editMode = true,
                modifier = modifier,
                onOpenMenu = { menus++ },
            ) { widget ->
                // Like a hosted AppWidget view, the widget takes every touch that reaches it.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("widget_${widget.id}")
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        },
                )
            }
        },
        folderPreview = { Box(Modifier.size(10.dp)) },
    )

    private val stackLayout = HomeLayout(
        grid = listOf(GridEntry("stack", 0, 0, 0, spanX = 4, spanY = 2, item = HomeItem.Stack("s1"))),
        seeded = true,
    )

    private fun showStack() {
        layout = stackLayout
        showWith(editing = true) { resolved ->
            AppsGridContent(
                page = 0,
                resolved = resolved,
                editMode = true,
                cells = stackCells,
                modifier = Modifier.fillMaxSize(),
                folderSheet = { _, _, _ -> },
            )
        }
    }

    /** I2: a long press on the stack's widgets lifts it; its own pager never takes the drag. */
    @Test
    fun dragStackToFreeRowsMovesIt() {
        showStack()
        val body = rule.onNodeWithTag(StackPagerTag).centerInRoot()

        liftAt(body)
        assertTrue("the long press lifted the stack", drag.dragging)
        // Sideways first, well past touch slop: the stack's pager must not take it over.
        rule.onRoot().performTouchInput {
            moveBy(Offset(80f, 0f))
            moveBy(Offset(-80f, 0f))
        }
        rule.waitForIdle()
        assertTrue("the stack's pager did not end the drag", drag.dragging)

        val rowHeight = drag.grids.getValue(0).boundsInRoot().height / 6
        dropAt(body + Offset(0f, 3 * rowHeight))
        assertFalse(drag.dragging)
        assertEquals(stackLayout.grid.single().copy(y = 3), layout.grid.single())
    }

    /** I2: in edit mode the ⋯ button stays above the overlay; a tap on the widgets does nothing. */
    @Test
    fun stackOptionsButtonStillOpensMenuInEditMode() {
        showStack()
        rule.onNodeWithTag(StackPagerTag).performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(0, menus)
        assertFalse(drag.dragging)

        rule.onNodeWithTag(StackOptionsButtonTag).performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(1, menus)
        assertEquals(stackLayout, layout)
    }

    /** Edit mode ending mid-drag ends the drag: the item snaps back and nothing is written. */
    @Test
    fun editModeEndingCancelsDrag() {
        var editing by mutableStateOf(true)
        showWith(editing = true) { resolved ->
            AppsGridContent(
                page = 0,
                resolved = resolved,
                editMode = editing,
                cells = cells,
                modifier = Modifier.fillMaxSize(),
                folderSheet = { _, _, _ -> },
            )
        }
        liftAt(rule.onNodeWithContentDescription("Maps").centerInRoot())
        assertTrue(drag.dragging)

        editing = false
        rule.waitForIdle()
        assertFalse(drag.dragging)
        dropAt(rule.onNodeWithTag("cell_app://mail").centerInRoot())
        assertEquals(start, layout)
    }
}
