package com.mohabfawzy.agentdroid.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.ui.EditBottomBarTag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.mohabfawzy.agentdroid.data.AgentdroidData
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.DrawerView
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.home.layout.DockLayout
import com.mohabfawzy.agentdroid.home.pages.pageRows
import com.mohabfawzy.agentdroid.ui.home.edit.ItemEditActions
import com.mohabfawzy.agentdroid.ui.home.edit.ItemMoveTag
import com.mohabfawzy.agentdroid.ui.home.edit.ItemRemoveTag
import com.mohabfawzy.agentdroid.ui.home.edit.MoveTarget
import com.mohabfawzy.agentdroid.ui.home.edit.WallpaperChooseTag
import com.mohabfawzy.agentdroid.ui.home.edit.WallpaperDotFieldTag
import com.mohabfawzy.agentdroid.ui.home.edit.WallpaperSheet
import com.mohabfawzy.agentdroid.ui.home.edit.startWallpaperPicker
import com.mohabfawzy.agentdroid.ui.home.edit.PagesActions
import com.mohabfawzy.agentdroid.ui.home.edit.PagesAddTag
import com.mohabfawzy.agentdroid.ui.home.edit.PagesHideTag
import com.mohabfawzy.agentdroid.ui.home.edit.PagesHomeTag
import com.mohabfawzy.agentdroid.ui.home.edit.PagesRemoveTag
import com.mohabfawzy.agentdroid.ui.home.edit.PagesSheet
import com.mohabfawzy.agentdroid.ui.home.edit.PagesSheetContent
import com.mohabfawzy.agentdroid.ui.home.edit.HomeSettingsSheet
import com.mohabfawzy.agentdroid.ui.home.edit.ReplaceCandidate
import com.mohabfawzy.agentdroid.ui.home.edit.ItemEditSheetHost
import com.mohabfawzy.agentdroid.ui.home.edit.ReplaceLeaveEmptyTag
import com.mohabfawzy.agentdroid.ui.home.edit.ReplaceSheetContent
import com.mohabfawzy.agentdroid.ui.home.edit.SettingsAiTag
import com.mohabfawzy.agentdroid.ui.home.edit.SettingsClaudeTag
import com.mohabfawzy.agentdroid.ui.home.edit.SettingsDockTagPrefix
import com.mohabfawzy.agentdroid.ui.home.edit.SettingsDrawerTagPrefix
import com.mohabfawzy.agentdroid.ui.home.edit.SettingsKeyboardTag
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class EditModeTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var locks = 0
    private var unlocks = 0
    private lateinit var edit: EditModeController

    /** The real host around one page that enters edit mode on a long press, as Home's pages do. */
    private fun showHost(onWidgets: () -> Unit = {}) {
        rule.setContent {
            val scope = rememberCoroutineScope()
            edit = remember { EditModeController(scope, lock = { locks++ }, unlock = { unlocks++ }) }
            GlassTheme(reduceMotion = true) {
                EditModeHost(edit, onWidgets = onWidgets) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .testTag("page")
                            .homeEmptySpaceGestures(
                                isEmptyAt = { true },
                                onLongPress = edit::enter,
                                onDoubleTap = {},
                                onTap = {},
                            ),
                    )
                }
            }
        }
    }

    private val chrome = listOf("EDITING HOME", "Done", "Wallpaper", "Widgets", "Pages", "Settings", "Tap a dock icon to replace it")

    @Test
    fun longPressShowsEditChrome() {
        showHost()
        for (text in chrome) rule.onAllNodesWithText(text).assertCountEquals(0)
        val fullWidth = rule.onNodeWithTag("page").getBoundsInRoot().width
        assertEquals(360f, fullWidth.value, 0.5f)

        rule.onNodeWithTag("page").performTouchInput { longClick(center) }
        rule.waitForIdle()

        assertTrue(edit.active)
        assertEquals("the scaffold was locked once", 1, locks)
        for (text in chrome) rule.onNodeWithText(text).assertIsDisplayed()
        // The pager is scaled to 0.86, drawn smaller than its layout.
        val scaled = rule.onNodeWithTag("page").getBoundsInRoot().width
        assertEquals(360f * 0.86f, scaled.value, 1f)
    }

    @Test
    fun doneLeavesEditMode() {
        showHost()
        rule.runOnIdle { edit.enter() }
        rule.onNodeWithText("Done").performClick()
        rule.waitForIdle()
        assertFalse(edit.active)
        assertEquals("the scaffold was unlocked once", 1, unlocks)
        for (text in chrome) rule.onAllNodesWithText(text).assertCountEquals(0)
        assertEquals(360f, rule.onNodeWithTag("page").getBoundsInRoot().width.value, 0.5f)
    }

    @Test
    fun backLeavesEditMode() {
        showHost()
        rule.runOnIdle { edit.enter() }
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(edit.active)
        assertEquals("the scaffold was unlocked once", 1, unlocks)
        for (text in chrome) rule.onAllNodesWithText(text).assertCountEquals(0)
    }

    /** The bottom bar's buttons are 6b's seams: each calls its lambda and nothing else. */
    @Test
    fun widgetsButtonCallsItsSeam() {
        var widgets = 0
        showHost(onWidgets = { widgets++ })
        rule.runOnIdle { edit.enter() }
        rule.onNodeWithText("Widgets").performClick()
        assertEquals(1, widgets)
        rule.onNodeWithTag(EditBottomBarTag).assertIsDisplayed()
        assertTrue("still editing", edit.active)
    }

    // --- Edit-mode sheets (Task 6b) ---

    private val agents = PageRef(PageKind.Agents)
    private val today = PageRef(PageKind.Today)
    private val apps0 = PageRef(PageKind.Apps, 0)
    private val apps1 = PageRef(PageKind.Apps, 1)
    private val apps2 = PageRef(PageKind.Apps, 2)
    private val artifacts = PageRef(PageKind.Artifacts)

    private class RecordedPageActions {
        val hidden = mutableListOf<Pair<PageRef, Boolean>>()
        val homes = mutableListOf<PageRef>()
        val removed = mutableListOf<PageRef>()
        var added = 0
        val actions = PagesActions(
            onMove = { _, _ -> },
            onSetHidden = { page, hide -> hidden += page to hide },
            onSetHome = { homes += it },
            onRemove = { removed += it },
            onAdd = { added++ },
        )
    }

    private fun showPages(settings: HomeSettings, layout: HomeLayout, recorded: RecordedPageActions) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Column {
                    PagesSheetContent(
                        rows = pageRows(settings, layout),
                        appsPages = settings.pages.count { it.kind == PageKind.Apps },
                        actions = recorded.actions,
                    )
                }
            }
        }
    }

    private fun appAt(page: Int) =
        GridEntry("e$page", page, 0, 0, item = HomeItem.App("app://p$page:p$page.Main"))

    @Test
    fun homePageHideDisabled() {
        val recorded = RecordedPageActions()
        showPages(HomeSettings(), HomeLayout(), recorded)

        // Today is Home: its Hide button is off and a tap does nothing; it has no "Set as Home".
        rule.onNodeWithTag(PagesHideTag + today.key).assertIsNotEnabled().performClick()
        rule.onAllNodesWithTag(PagesHomeTag + today.key).assertCountEquals(0)
        assertTrue("a tap on Hide for Home changed nothing", recorded.hidden.isEmpty())

        // Any other page can be hidden, and can be made Home.
        rule.onNodeWithTag(PagesHideTag + apps0.key).assertIsEnabled().performClick()
        assertEquals(listOf(apps0 to true), recorded.hidden)
        rule.onNodeWithTag(PagesHomeTag + apps0.key).assertIsEnabled().performClick()
        assertEquals(listOf(apps0), recorded.homes)
    }

    @Test
    fun removeEmptyAppsPageOnlyWhenEmpty() {
        val settings = HomeSettings(pages = listOf(agents, today, apps0, apps1, apps2, artifacts))
        val layout = HomeLayout(grid = listOf(appAt(0), appAt(1)))
        val recorded = RecordedPageActions()
        showPages(settings, layout, recorded)

        // Pages 1 and 2 hold apps and page 3... only the empty third apps page offers removal.
        rule.onAllNodesWithTag(PagesRemoveTag + apps0.key).assertCountEquals(0)
        rule.onAllNodesWithTag(PagesRemoveTag + apps1.key).assertCountEquals(0)
        rule.onAllNodesWithTag(PagesRemoveTag + today.key).assertCountEquals(0)
        rule.onNodeWithTag(PagesRemoveTag + apps2.key).performClick()
        assertEquals(listOf(apps2), recorded.removed)
    }

    @Test
    fun theOnlyAppsPageIsNeverRemovable() {
        val recorded = RecordedPageActions()
        showPages(HomeSettings(), HomeLayout(), recorded)
        rule.onAllNodesWithTag(PagesRemoveTag + apps0.key).assertCountEquals(0)
        rule.onNodeWithTag(PagesAddTag).performClick()
        assertEquals(1, recorded.added)
    }

    private fun storeOf(settings: HomeSettings = HomeSettings(), layout: HomeLayout = HomeLayout()) =
        FakeAgentdroidStore(AgentdroidData(settings = settings, layout = layout))

    @Test
    fun pagesSheetRemovesAnEmptyPageAndRenumbersTheLayout() {
        val settings = HomeSettings(pages = listOf(agents, today, apps0, apps1, apps2, artifacts))
        val layout = HomeLayout(grid = listOf(appAt(0), appAt(2)))
        val store = storeOf(settings, layout)
        rule.setContent { GlassTheme(reduceMotion = true) { PagesSheet(AgentdroidPrefs(store), onDismiss = {}) } }
        rule.waitForIdle()

        rule.onNodeWithTag(PagesRemoveTag + apps1.key).performClick()
        rule.waitForIdle()

        val data = runBlocking { store.data.first() }
        assertEquals(listOf(agents, today, apps0, PageRef(PageKind.Apps, 1), artifacts), data.settings.pages)
        assertEquals("the app of the page after it moved down", listOf(0, 1), data.layout.grid.map { it.page })
    }

    @Test
    fun aiSwitchWritesSetting() {
        val store = storeOf(HomeSettings(aiEnabled = true))
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                HomeSettingsSheet(
                    prefs = AgentdroidPrefs(store),
                    openKeyboard = false,
                    onOpenKeyboardChange = {},
                    onAllSettings = {},
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        assertTrue(runBlocking { store.data.first() }.settings.aiEnabled)

        rule.onNodeWithTag(SettingsAiTag).performClick()
        rule.waitForIdle()
        assertFalse("switching it off is stored", runBlocking { store.data.first() }.settings.aiEnabled)

        rule.onNodeWithTag(SettingsAiTag).performClick()
        rule.waitForIdle()
        assertTrue("and back on", runBlocking { store.data.first() }.settings.aiEnabled)
    }

    @Test
    fun claudeSettingsRowOpensTheSettingsActivity() {
        val store = storeOf(HomeSettings())
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                HomeSettingsSheet(
                    prefs = AgentdroidPrefs(store),
                    openKeyboard = false,
                    onOpenKeyboardChange = {},
                    onAllSettings = {},
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag(SettingsClaudeTag).performClick()
        val started = org.robolectric.Shadows.shadowOf(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity
        assertEquals(
            com.mohabfawzy.agentdroid.ui.ai.AiSettingsActivity::class.java.name,
            started.component?.className,
        )
    }

    @Test
    fun dockSizeAndKeyboardChoicesAreWritten() {
        val store = storeOf(HomeSettings(dockSize = 4))
        var keyboard = false
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                HomeSettingsSheet(
                    prefs = AgentdroidPrefs(store),
                    openKeyboard = keyboard,
                    onOpenKeyboardChange = { keyboard = it },
                    onAllSettings = {},
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag(SettingsDockTagPrefix + 5).performClick()
        rule.waitForIdle()
        assertEquals(5, runBlocking { store.data.first() }.settings.dockSize)
        rule.onNodeWithTag(SettingsKeyboardTag).performClick()
        assertTrue("the keyboard switch goes to upstream's setting", keyboard)
    }

    @Test
    fun drawerViewPickerStartsOnTheGridAndWritesTheChoice() {
        val store = storeOf(HomeSettings())
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                HomeSettingsSheet(
                    prefs = AgentdroidPrefs(store),
                    openKeyboard = false,
                    onOpenKeyboardChange = {},
                    onAllSettings = {},
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Drawer view").assertExists()
        rule.onNodeWithTag(SettingsDrawerTagPrefix + DrawerView.Grid.name).assertIsOn()
        rule.onNodeWithTag(SettingsDrawerTagPrefix + DrawerView.List.name).assertIsOff()

        rule.onNodeWithTag(SettingsDrawerTagPrefix + DrawerView.Dense.name).performClick()
        rule.waitForIdle()
        assertEquals(DrawerView.Dense, runBlocking { store.data.first() }.settings.drawerView)
        rule.onNodeWithTag(SettingsDrawerTagPrefix + DrawerView.Dense.name).assertIsOn()

        rule.onNodeWithTag(SettingsDrawerTagPrefix + DrawerView.List.name).performClick()
        rule.waitForIdle()
        assertEquals(DrawerView.List, runBlocking { store.data.first() }.settings.drawerView)
    }

    private val apps = listOf("Calendar", "Camera", "Clock", "Maps", "Notes").map {
        ReplaceCandidate("app://${it.lowercase()}:main", it)
    }

    private fun showReplace(fontScale: Float = 1f, currentLabel: String? = "Phone") {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = fontScale)) {
                GlassTheme(reduceMotion = true) {
                    Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                        Column {
                            ReplaceSheetContent(
                                slot = 1,
                                slots = 4,
                                currentLabel = currentLabel,
                                query = "",
                                onQueryChange = {},
                                apps = apps,
                                mostUsed = apps.take(4),
                                onPick = {},
                                onLeaveEmpty = {},
                                icon = { Box(Modifier.size(40.dp)) },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun assertLeaveEmptyIsSeparated() {
        val leave = rule.onNodeWithTag(ReplaceLeaveEmptyTag).getUnclippedBoundsInRoot()
        val folder = rule.onNodeWithTag("replace_app_" + apps[3].key).getUnclippedBoundsInRoot()
        val gap: Dp = leave.top - folder.bottom
        assertTrue("Leave this slot empty is ${gap.value}dp below the last app choice, 16dp needed", gap >= 16.dp)
        assertTrue("it is the last thing on the sheet", leave.top > folder.bottom)
        assertTrue("and at least 48dp tall", leave.bottom - leave.top >= 48.dp)
        // Every app choice is above it, at least 16dp clear.
        apps.take(4).forEach {
            val cell = rule.onNodeWithTag("replace_app_" + it.key).getUnclippedBoundsInRoot()
            assertTrue("${it.label} is clear of it", leave.top - cell.bottom >= 16.dp)
        }
    }

    @Test
    fun replaceSheetLeaveEmptyIsSeparated() {
        showReplace()
        assertLeaveEmptyIsSeparated()
        // The sheet is anchored at the bottom: its destructive action is in the bottom 40%.
        val leave = rule.onNodeWithTag(ReplaceLeaveEmptyTag).getUnclippedBoundsInRoot()
        assertTrue("Leave this slot empty starts at ${leave.top.value}dp of 800", leave.top >= 800.dp * 0.6f)
        rule.onNodeWithText("Replace Phone").assertIsDisplayed()
        rule.onNodeWithText("Dock slot 2 of 4").assertIsDisplayed()
    }

    @Test
    fun replaceSheetLeaveEmptyStaysSeparatedAtDoubleFontScale() {
        showReplace(fontScale = 2f)
        assertLeaveEmptyIsSeparated()
    }

    @Test
    fun anEmptySlotOffersNoLeaveEmpty() {
        showReplace(currentLabel = null)
        rule.onAllNodesWithTag(ReplaceLeaveEmptyTag).assertCountEquals(0)
        rule.onNodeWithText("Choose for this slot").assertIsDisplayed()
    }

    private fun showDock(aiEnabled: Boolean, editMode: Boolean, orbTaps: IntArray, slotTaps: MutableList<Int>) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(Modifier.width(360.dp)) {
                    HomeDock(
                        cells = DockLayout.arrange(4, aiEnabled),
                        orbMode = OrbMode.Still,
                        orbDescription = "Search",
                        needsYou = false,
                        breathKey = 0,
                        actions = HomeDockActions({}, {}, {}, {}, { orbTaps[0]++ }, { orbTaps[1]++ }, {}),
                        modifier = Modifier.fillMaxWidth(),
                        editMode = editMode,
                        slot = { position ->
                            DockSlot(
                                item = null,
                                editMode = editMode,
                                onChooseEmpty = {},
                                onEditTap = { slotTaps += position },
                            )
                        },
                    )
                }
            }
        }
    }

    @Test
    fun orbSlotNotReplaceableWhileAiOn() {
        val orbTaps = IntArray(2)
        val slotTaps = mutableListOf<Int>()
        showDock(aiEnabled = true, editMode = true, orbTaps = orbTaps, slotTaps = slotTaps)

        rule.onNodeWithContentDescription("Search").performClick()
        rule.waitForIdle()

        assertEquals("the orb says it is locked", "The orb stays in the middle", ShadowToast.getTextOfLatestToast())
        assertTrue("and opens no Replace sheet", slotTaps.isEmpty())
        assertEquals("and does not do its job (a tap)", 0, orbTaps[0])

        // The four slots around it do open Replace, by their positions.
        rule.onAllNodesWithContentDescription("Choose for this slot").assertCountEquals(4)
        rule.onAllNodesWithContentDescription("Choose for this slot")[2].performClick()
        assertEquals(listOf(2), slotTaps)
    }

    @Test
    fun orbPlaceIsAnOrdinarySlotWhileAiIsOff() {
        val slotTaps = mutableListOf<Int>()
        showDock(aiEnabled = false, editMode = true, orbTaps = IntArray(2), slotTaps = slotTaps)
        rule.onAllNodesWithContentDescription("Search").assertCountEquals(0)
        // Five slots; the middle one is slot 4.
        rule.onAllNodesWithContentDescription("Choose for this slot")[2].performClick()
        assertEquals(listOf(4), slotTaps)
    }

    @Test
    fun orbStillWorksOutsideEditMode() {
        val orbTaps = IntArray(2)
        showDock(aiEnabled = true, editMode = false, orbTaps = orbTaps, slotTaps = mutableListOf())
        rule.onNodeWithContentDescription("Search").performClick()
        assertEquals(1, orbTaps[0])
        assertTrue("no toast outside edit mode", ShadowToast.getLatestToast() == null)
    }

    // --- Item actions and the wallpaper sheet ---

    @Test
    fun itemRemoveIsSeparatedFromTheMovesByAtLeast16dp() {
        var removed = 0
        val moved = mutableListOf<Int>()
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Column {
                    ItemEditActions(
                        targets = listOf(MoveTarget(1, "Your apps 2"), MoveTarget(2, "Your apps 3")),
                        onMove = { moved += it },
                        onRemove = { removed++ },
                    )
                }
            }
        }
        val remove = rule.onNodeWithTag(ItemRemoveTag).getUnclippedBoundsInRoot()
        val lastMove = rule.onNodeWithTag(ItemMoveTag + 2).getUnclippedBoundsInRoot()
        val firstMove = rule.onNodeWithTag(ItemMoveTag + 1).getUnclippedBoundsInRoot()
        assertTrue("Remove is below the moves", remove.top > lastMove.bottom)
        assertTrue("Remove is 16dp clear", remove.top - lastMove.bottom >= 16.dp)
        assertTrue("the moves are 16dp apart", lastMove.top - firstMove.bottom >= 16.dp)
        rule.onNodeWithText("Move to Your apps 3").performClick()
        assertEquals(listOf(2), moved)
        assertEquals(0, removed)
        rule.onNodeWithTag(ItemRemoveTag).performClick()
        assertEquals(1, removed)
    }

    @Test
    fun wallpaperChooseWithoutAPickerToastsAndKeepsTheSheet() {
        var dismissed = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                WallpaperSheet(
                    onDismiss = { dismissed++ },
                    applyDotField = { Result.success(Unit) },
                    startPicker = { _, _ -> false },
                )
            }
        }
        rule.onNodeWithTag(WallpaperChooseTag).performClick()
        rule.waitForIdle()
        assertEquals("No wallpaper picker found on this phone", ShadowToast.getTextOfLatestToast())
        assertEquals("the sheet stays open", 0, dismissed)
    }

    @Test
    fun wallpaperDotFieldAppliesAndCloses() {
        var dismissed = 0
        var applied = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                WallpaperSheet(
                    onDismiss = { dismissed++ },
                    applyDotField = { applied++; Result.success(Unit) },
                    startPicker = { _, _ -> true },
                )
            }
        }
        rule.onNodeWithTag(WallpaperDotFieldTag).performClick()
        rule.waitForIdle()
        assertEquals(1, applied)
        assertEquals(1, dismissed)
    }

    @Test
    fun wallpaperDotFieldFailureToastsAndKeepsTheSheet() {
        var dismissed = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                WallpaperSheet(
                    onDismiss = { dismissed++ },
                    applyDotField = { Result.failure(IllegalStateException("no")) },
                )
            }
        }
        rule.onNodeWithTag(WallpaperDotFieldTag).performClick()
        rule.waitForIdle()
        assertEquals("Couldn't set the wallpaper", ShadowToast.getTextOfLatestToast())
        assertEquals(0, dismissed)
    }

    @Test
    fun theWallpaperPickerIntentIsSetWallpaperAndANotFoundIsCaught() {
        var sent: android.content.Intent? = null
        assertTrue(startWallpaperPicker { sent = it })
        assertEquals(android.content.Intent.ACTION_SET_WALLPAPER, sent?.action)
        assertFalse(startWallpaperPicker { throw android.content.ActivityNotFoundException() })
    }

    @Test
    fun replaceSheetOffersNoFolderRow() {
        showReplace()
        rule.onAllNodesWithText("A folder").assertCountEquals(0)
        rule.onAllNodesWithText("Or put here").assertCountEquals(0)
    }

    @Test
    fun itemSheetClosesWhenEditModeEnds() {
        var editing by mutableStateOf(true)
        var forgotten = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                ItemEditSheetHost(
                    editMode = editing,
                    title = "Clock",
                    targets = listOf(MoveTarget(1, "Your apps 2")),
                    onMove = {},
                    onRemove = {},
                    onDismiss = { forgotten++ },
                )
            }
        }
        rule.onNodeWithTag(ItemRemoveTag).assertIsDisplayed()
        rule.runOnIdle { editing = false }
        rule.waitForIdle()
        rule.onAllNodesWithTag(ItemRemoveTag).assertCountEquals(0)
        assertTrue("the item is forgotten", forgotten >= 1)
    }
}
