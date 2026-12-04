package com.mohabfawzy.agentdroid.ui.drawer

import android.os.UserHandle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassFonts
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.drawer.AlphabetIndex
import com.mohabfawzy.agentdroid.home.drawer.LetterScrubberTag
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.launcher.search.apps.AppResults
import de.mm20.launcher2.ui.theme.LauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
 * The drawer's sections and scrubber on a 360x600dp box. Apps are fakes drawn by
 * an injected cell (no Koin, no icon service); the real `GridItem` is reached
 * only on a device (see the task report).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class DrawerSectionsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun fakeApp(label: String): Application = Proxy.newProxyInstance(
        Application::class.java.classLoader,
        arrayOf(Application::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getKey" -> "app://$label"
            "getLabel" -> label
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "fake $label"
            else -> null
        }
    } as Application

    private val alphabet = ('A'..'Z').map { "${it}pp" }

    /** One app per letter A to Z: 26 sections, far taller than the 600dp box. */
    private val everyLetter = alphabet.map(::fakeApp)

    /** Flipped by a test to mirror the drawer while it is on screen. */
    private val layoutDirection = mutableStateOf(LayoutDirection.Ltr)

    private fun setDrawer(
        apps: List<Application> = everyLetter,
        forNow: List<Application> = emptyList(),
        fontScale: Float = 1f,
        columns: Int = 4,
        onState: (LazyListState) -> Unit = {},
    ) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDirection.value,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                GlassTheme(reduceMotion = true) {
                    val state = rememberLazyListState()
                    onState(state)
                    val sorted = AlphabetIndex.sortedForSections(apps) { it.label }
                    val sections = AlphabetIndex.build(
                        sorted.map { it.label },
                        columns,
                        firstItemIndex = if (forNow.isEmpty()) 0 else 1,
                    )
                    Box(Modifier.size(width = 360.dp, height = 600.dp).testTag("root")) {
                        LazyColumn(state = state, contentPadding = PaddingValues().withTrailingGutter()) {
                            DrawerSections(
                                forNow = forNow,
                                apps = sorted,
                                sections = sections,
                                columns = columns,
                                itemContent = { item ->
                                    Box(Modifier.size(width = 70.dp, height = 60.dp).testTag("cell_${item.label}")) {
                                        Text(item.label)
                                    }
                                },
                            )
                        }
                        DrawerScrubberOverlay(state = state, sections = sections)
                    }
                }
            }
        }
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun headerOf(letter: String) = hasText(letter) and isHeading

    private fun scrubberLetter(letter: String) =
        hasText(letter) and hasAnyAncestor(hasTestTag(LetterScrubberTag))

    private fun SemanticsNodeInteraction.textStyle(): TextStyle {
        val results = mutableListOf<TextLayoutResult>()
        val ok = fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertTrue("no text layout", ok == true && results.isNotEmpty())
        return results.first().layoutInput.style
    }

    private fun scrubberNode(letter: String) =
        rule.onNode(scrubberLetter(letter), useUnmergedTree = true)

    // Sections --------------------------------------------------------------------

    @Test
    fun forNowRowFirst() {
        lateinit var state: LazyListState
        val forNow = listOf("Maps", "Clock", "Camera", "Chrome", "Zeta").map(::fakeApp)
        setDrawer(forNow = forNow, onState = { state = it })
        rule.waitForIdle()

        // Item 0 is the block, and the label sits in it.
        assertEquals(ForNowKey, state.layoutInfo.visibleItemsInfo.first().key)
        rule.onNodeWithText("FOR NOW").assertIsDisplayed()

        // Up to 4 apps in a row; the fifth is not drawn.
        for (label in listOf("Maps", "Clock", "Camera", "Chrome")) {
            rule.onNodeWithTag("cell_$label", useUnmergedTree = true).assertIsDisplayed()
        }
        rule.onAllNodesWithText("Zeta").assertCountEquals(0)

        // They are all above the first letter.
        val firstHeader = rule.onNode(headerOf("A")).getBoundsInRoot()
        val forNowBottom = rule.onNodeWithTag("cell_Chrome", useUnmergedTree = true).getBoundsInRoot().bottom
        assertTrue("For now ends at $forNowBottom, A starts at ${firstHeader.top}", forNowBottom <= firstHeader.top)
    }

    @Test
    fun forNowLeftOutWhenThereAreNone() {
        lateinit var state: LazyListState
        setDrawer(forNow = emptyList(), onState = { state = it })
        rule.waitForIdle()
        assertEquals("letter-A", state.layoutInfo.visibleItemsInfo.first().key)
        rule.onAllNodesWithText("FOR NOW").assertCountEquals(0)
    }

    @Test
    fun lettersAreHeadings() {
        setDrawer(apps = listOf("Alarm", "Maps", "Zoom").map(::fakeApp), forNow = listOf(fakeApp("Clock")))
        for (letter in listOf("A", "M", "Z")) {
            rule.onNode(headerOf(letter)).assertIsDisplayed()
        }
        // The apps themselves are not headings, and neither is a letter drawn without the flag.
        rule.onNode(hasText("Alarm") and isHeading).assertDoesNotExist()
        // TalkBack jumps by headings, so the For now label is one too.
        rule.onNode(hasText("FOR NOW") and isHeading).assertIsDisplayed()
    }

    @Test
    fun itemKeysAreStable() {
        lateinit var state: LazyListState
        setDrawer(apps = listOf("Alarm", "Apple", "Maps").map(::fakeApp), forNow = listOf(fakeApp("Clock")), onState = { state = it })
        rule.waitForIdle()
        val keys = state.layoutInfo.visibleItemsInfo.map { it.key }
        assertEquals(listOf(ForNowKey, "letter-A", "row-A-0", "letter-M", "row-M-0"), keys)
    }

    // Scrubber --------------------------------------------------------------------

    @Test
    fun scrubberJumpsToLetter() {
        lateinit var state: LazyListState
        setDrawer(onState = { state = it })
        rule.waitForIdle()
        // M starts far below the 600dp box.
        rule.onNode(headerOf("M")).assertDoesNotExist()

        scrubberNode("M").performClick()
        rule.waitForIdle()

        rule.onNode(headerOf("M")).assertIsDisplayed()
        assertEquals("letter-M", state.layoutInfo.visibleItemsInfo.first().key)
    }

    @Test
    fun scrubberDragFollowsTheFinger() {
        lateinit var state: LazyListState
        setDrawer(onState = { state = it })
        rule.waitForIdle()
        assertEquals("starts on A", "letter-A", state.layoutInfo.visibleItemsInfo.first().key)
        rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true).performTouchInput {
            down(Offset(width / 2f, 4f))
            moveTo(Offset(width / 2f, height - 4f))
            up()
        }
        rule.waitForIdle()
        // The bottom of the strip is Z, the end of the list.
        assertTrue(state.layoutInfo.visibleItemsInfo.any { it.key == "letter-Z" })
        rule.onNode(headerOf("Z")).assertIsDisplayed()
    }

    @Test
    fun scrubberListsOnlyLettersThatHaveApps() {
        setDrawer(apps = listOf("Alarm", "Maps", "1Password").map(::fakeApp))
        for (letter in listOf("A", "M", "#")) scrubberNode(letter).assertIsDisplayed()
        rule.onAllNodes(scrubberLetter("B"), useUnmergedTree = true).assertCountEquals(0)
        // "#" comes last.
        val order = listOf("A", "M", "#").map { scrubberNode(it).getBoundsInRoot().top }
        assertEquals(order.sorted(), order)
    }

    @Test
    fun scrubberSelectedIsWhiteNotRed() {
        setDrawer()
        scrubberNode("M").performClick()
        rule.waitForIdle()

        val selected = scrubberNode("M").textStyle()
        assertEquals(DefaultGlassColors.textPrimary, selected.color)
        assertEquals(Color(0xFFF2F2F2), selected.color)
        assertNotEquals(DefaultGlassColors.needsYou, selected.color)
        assertEquals(FontWeight.Bold, selected.fontWeight)

        // Everything else is the Doto grey, regular weight, and none of it is red.
        for (letter in listOf("A", "L", "N", "Z")) {
            val style = scrubberNode(letter).textStyle()
            assertEquals(DefaultGlassColors.dotoText, style.color)
            assertNotEquals(FontWeight.Bold, style.fontWeight)
        }
    }

    @Test
    fun scrubberIsHostGrotesk16spOrMore() {
        setDrawer()
        val style = scrubberNode("A").textStyle()
        // F30: a control, so not Doto.
        assertEquals(GlassFonts.hostGrotesk, style.fontFamily)
        assertNotEquals(GlassFonts.doto, style.fontFamily)
        assertTrue("font size ${style.fontSize}", style.fontSize >= 16.sp)
    }

    @Test
    fun scrubberStripIs48dpWideAndHiddenFromTalkBack() {
        setDrawer()
        val strip = rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true)
        assertEquals(48f, strip.getBoundsInRoot().width.value, 0.5f)
        // R25: clearAndSetSemantics {}: nothing of it is in the merged tree beneath it.
        rule.onAllNodes(scrubberLetter("M")).assertCountEquals(0)
    }

    @Test
    fun scrubberSurvivesTwoTimesFontScale() {
        setDrawer(fontScale = 2f)
        val strip = rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true).getBoundsInRoot()
        assertEquals(48f, strip.width.value, 0.5f)
        val boxes = alphabet.map { scrubberNode(it.take(1)).getBoundsInRoot() }
        // Every letter stays inside the strip and under the one above it.
        boxes.forEachIndexed { i, b ->
            assertTrue("letter $i leaves the strip", b.left >= strip.left - 0.5.dp && b.right <= strip.right + 0.5.dp)
            if (i > 0) assertTrue("letter $i overlaps the one above", b.top >= boxes[i - 1].bottom - 0.5.dp)
        }
        // The text itself fits its slot (a Text box is clipped to the slot, so look at the glyph lines).
        alphabet.forEachIndexed { i, label ->
            val results = mutableListOf<TextLayoutResult>()
            scrubberNode(label.take(1)).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val lineDp = with(rule.density) { results.first().multiParagraph.height.toDp() }
            assertTrue("letter $i is $lineDp tall in a ${boxes[i].height} slot", lineDp <= boxes[i].height + 0.5.dp)
        }
    }

    @Test
    fun scrubberOnTrailingEdgeInRtl() {
        setDrawer()
        val root = rule.onNodeWithTag("root").getBoundsInRoot()
        val ltr = rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true).getBoundsInRoot()
        assertEquals("Ltr: on the right edge", root.right.value, ltr.right.value, 0.5f)
        assertTrue("Ltr: not on the left", ltr.left > root.left + 100.dp)

        layoutDirection.value = LayoutDirection.Rtl
        rule.waitForIdle()
        val rtl = rule.onNodeWithTag(LetterScrubberTag, useUnmergedTree = true).getBoundsInRoot()
        assertEquals("Rtl: on the left edge", root.left.value, rtl.left.value, 0.5f)
        assertTrue("Rtl: not on the right", rtl.right < root.right - 100.dp)
    }

    // Profile tabs (F32) ----------------------------------------------------------

    private fun userHandle(id: Int): UserHandle =
        UserHandle::class.java.getMethod("of", Int::class.javaPrimitiveType).invoke(null, id) as UserHandle

    private fun profile(type: Profile.Type, id: Int) = Profile(type, userHandle(id), id.toLong())

    private val personal = profile(Profile.Type.Personal, 0)
    private val work = profile(Profile.Type.Work, 10)
    private val private = profile(Profile.Type.Private, 11)

    @Test
    fun personalIsNotATabButTheOthersAre() {
        assertEquals(listOf(work), drawerProfileTabs(listOf(personal, work)))
        assertEquals(listOf(work, private), drawerProfileTabs(listOf(personal, work, private)))
        assertEquals(emptyList<Profile>(), drawerProfileTabs(listOf(personal)))
    }

    @Test
    fun tabIndexMapsToProfileWithTwoProfiles() {
        val visible = listOf(personal, work)
        val tabs = drawerProfileTabs(visible)
        // Tab 0 is Work. Upstream's stored index counts Personal, so Work is stored as 1.
        assertEquals(work, drawerSelectedTab(tabs, visible, selectedIndex = 1))
        // Nothing chosen yet (-1), or Personal (0): Work, the first tab.
        assertEquals(work, drawerSelectedTab(tabs, visible, selectedIndex = -1))
        assertEquals(work, drawerSelectedTab(tabs, visible, selectedIndex = 0))
        assertEquals(work, drawerSelectedTab(tabs, visible, selectedIndex = 7))
    }

    @Test
    fun tabIndexMapsToProfileWithThreeProfiles() {
        val visible = listOf(personal, work, private)
        val tabs = drawerProfileTabs(visible)
        assertEquals(work, tabs[0])
        assertEquals(private, tabs[1])
        assertEquals(work, drawerSelectedTab(tabs, visible, selectedIndex = 1))
        assertEquals(private, drawerSelectedTab(tabs, visible, selectedIndex = 2))
        assertEquals(work, drawerSelectedTab(tabs, visible, selectedIndex = -1))
        assertEquals(work, drawerSelectedTab(tabs, visible, selectedIndex = 0))
        // A hidden Private Space leaves only Work, and a stored Private index falls back to it.
        val withoutPrivate = listOf(personal, work)
        assertEquals(work, drawerSelectedTab(drawerProfileTabs(withoutPrivate), withoutPrivate, selectedIndex = 2))
    }

    @Test
    fun workTabNeverShowsPrivateApps() {
        val workApps = listOf("W1")
        val privateApps = listOf("P1")
        assertEquals(workApps, drawerTabApps(work, workApps, privateApps))
        assertEquals(privateApps, drawerTabApps(private, workApps, privateApps))
        // With no tab (or Personal, which is the A-Z list) nothing from either profile.
        assertNull(drawerTabApps(null, workApps, privateApps))
        assertNull(drawerTabApps(personal, workApps, privateApps))
    }

    @Test
    fun workAndPrivateTabsStillShown() {
        val visible = listOf(personal, work, private)
        val tabs = drawerProfileTabs(visible)
        rule.setContent {
            LauncherTheme {
                LazyColumn {
                    // Upstream's own tab row, with no apps (so no Koin): the real composable.
                    AppResults(
                        profiles = tabs,
                        selectedProfile = drawerSelectedTab(tabs, visible, selectedIndex = 2),
                        alwaysShowProfileTabs = true,
                        apps = emptyList(),
                        selectedIndex = -1,
                        onSelect = {},
                        columns = 4,
                        reverse = false,
                        showList = false,
                    )
                }
            }
        }
        rule.onNodeWithText("Work").assertIsDisplayed()
        rule.onNodeWithText("Private").assertIsDisplayed()
        rule.onAllNodesWithText("Personal").assertCountEquals(0)
    }

    @Test
    fun workTabAloneStillShowsItsRow() {
        // Two profiles: upstream draws no tab row for a single tab, so the drawer asks for it.
        val visible = listOf(personal, work)
        val tabs = drawerProfileTabs(visible)
        rule.setContent {
            LauncherTheme {
                LazyColumn {
                    AppResults(
                        profiles = tabs,
                        selectedProfile = drawerSelectedTab(tabs, visible, selectedIndex = -1),
                        alwaysShowProfileTabs = true,
                        apps = emptyList(),
                        selectedIndex = -1,
                        onSelect = {},
                        columns = 4,
                        reverse = false,
                        showList = false,
                    )
                }
            }
        }
        rule.onNodeWithText("Work").assertIsDisplayed()
        rule.onAllNodesWithText("Private").assertCountEquals(0)
    }

    // Item menu (F34) -------------------------------------------------------------

    @Test
    fun addToHomeReplacesStar() {
        // In the drawer (an AddToHome is provided) the star is gone, favorites on or off.
        for (favoritesEnabled in listOf(true, false)) {
            val entry = appHomeMenuEntry(addToHome = true, favoritesEnabled = favoritesEnabled, onHome = false)
            assertEquals(AppHomeMenuEntry.AddToHome, entry)
            assertNotEquals(AppHomeMenuEntry.FavoritesStar, entry)
        }
        // An app already on Home says so instead of offering to add it again.
        assertEquals(AppHomeMenuEntry.OnHome, appHomeMenuEntry(addToHome = true, favoritesEnabled = true, onHome = true))
        // Outside the drawer upstream's star is untouched.
        assertEquals(AppHomeMenuEntry.FavoritesStar, appHomeMenuEntry(addToHome = false, favoritesEnabled = true, onHome = false))
        assertEquals(AppHomeMenuEntry.None, appHomeMenuEntry(addToHome = false, favoritesEnabled = false, onHome = false))
    }

    private fun appOf(label: String, user: UserHandle): Application = Proxy.newProxyInstance(
        Application::class.java.classLoader,
        arrayOf(Application::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getKey" -> "app://$label"
            "getLabel" -> label
            "getUser" -> user
            "equals" -> proxy === args?.get(0)
            "hashCode" -> System.identityHashCode(proxy)
            else -> null
        }
    } as Application

    @Test
    fun forNowNeverShowsAppsOfALockedPrivateProfile() {
        val mine = appOf("Mail", personal.userHandle)
        val secret = appOf("Secret", private.userHandle)
        val job = appOf("Slack", work.userHandle)
        val shown = drawerForNow(listOf(secret, mine, job), listOf(personal, work, private))
        assertEquals(listOf<Any>(mine), shown)
        // Nothing is known about the profiles yet: nothing is shown.
        assertEquals(emptyList<Any>(), drawerForNow(listOf(mine), emptyList()))
    }
}
