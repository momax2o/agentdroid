package com.mohabfawzy.agentdroid.ui.home

import androidx.datastore.core.DataStore
import com.mohabfawzy.agentdroid.data.AgentdroidData
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WeatherWidget
import de.mm20.launcher2.widgets.Widget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

/** A DataStore that lives in memory: a real file can be written only once on a Windows host. */
internal class FakeAgentdroidStore(initial: AgentdroidData = AgentdroidData()) : DataStore<AgentdroidData> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<AgentdroidData> = state
    override suspend fun updateData(transform: suspend (t: AgentdroidData) -> AgentdroidData): AgentdroidData {
        val next = transform(state.value)
        state.value = next
        return next
    }
}

private class FakeWidgets(initial: List<Widget> = emptyList()) : WidgetRepository {
    data class Created(val widget: Widget, val position: Int, val parentId: UUID?)

    val created = mutableListOf<Created>()
    private val stored = MutableStateFlow(initial)
    override fun get(parent: UUID?, limit: Int, offset: Int): Flow<List<Widget>> = stored
    override fun update(widget: Widget) = Unit
    override fun create(widget: Widget, position: Int, parentId: UUID?) {
        created += Created(widget, position, parentId)
        stored.value = stored.value + widget
    }

    override fun delete(widget: Widget) = Unit
    override fun set(widgets: List<Widget>, parentId: UUID?) = Unit
    override fun exists(type: String): Flow<Boolean> = MutableStateFlow(false)
    override fun count(type: String): Flow<Int> = MutableStateFlow(0)
    override suspend fun backup(toDir: File) = Unit
    override suspend fun restore(fromDir: File) = Unit
}

class HomeSeederTest {
    private fun key(pkg: String, cls: String = "$pkg.Main") = "app://$pkg:$cls"
    private fun app(pkg: String, label: String = pkg, cls: String = "$pkg.Main") = SeedApp(key(pkg, cls), label)

    private val dial = ComponentRef("dialer", "dialer.Main")
    private val sms = ComponentRef("sms", "sms.Main")
    private val camera = ComponentRef("camera", "camera.Main")
    private val browser = ComponentRef("browser", "browser.Main")

    private class Setup(
        val prefs: AgentdroidPrefs,
        val widgets: FakeWidgets,
        val seeder: HomeSeeder,
    )

    private var ids = 0

    private fun setup(
        defaults: List<ComponentRef> = emptyList(),
        favorites: List<String> = emptyList(),
        hidden: Set<String> = emptySet(),
        widgets: FakeWidgets = FakeWidgets(),
        layout: HomeLayout = HomeLayout(),
        dockSize: Int = 4,
    ): Setup {
        val prefs = AgentdroidPrefs(
            FakeAgentdroidStore(AgentdroidData(settings = HomeSettings(dockSize = dockSize), layout = layout)),
        )
        val seeder = HomeSeeder(
            prefs = prefs,
            widgets = widgets,
            defaultApps = { defaults },
            favoriteKeys = { favorites },
            hiddenKeys = { hidden },
            newId = { "e${ids++}" },
        )
        return Setup(prefs, widgets, seeder)
    }

    private fun HomeLayout.dockKeys() = dock.sortedBy { it.position }.map { (it.item as HomeItem.App).key }
    private fun HomeLayout.gridKeys() = grid.map { (it.item as HomeItem.App).key }

    private val phoneApps = listOf(
        app("dialer", "Phone"), app("sms", "Messages"), app("camera", "Camera"), app("browser", "Browser"),
        app("zulu", "Zulu"), app("alpha", "Alpha"), app("maps", "Maps"),
    )

    @Test
    fun dockGetsTheDefaultAppsInOrder() = runBlocking {
        val s = setup(defaults = listOf(dial, sms, camera, browser))
        assertTrue(s.seeder.seedIfNeeded(phoneApps))
        val layout = s.prefs.layout.first()
        assertTrue(layout.seeded)
        assertEquals(
            listOf(key("dialer"), key("sms"), key("camera"), key("browser")),
            layout.dockKeys(),
        )
        assertEquals(listOf(0, 1, 2, 3), layout.dock.map { it.position })
    }

    /** R8: with a dock of 5, the fifth slot takes the first favourite that isn't already used. */
    @Test
    fun aDockOfFiveTakesTheFirstUnusedFavouriteInItsFifthSlot() = runBlocking {
        val s = setup(
            defaults = listOf(dial, sms, camera, browser),
            // The dialler is a favourite too, but already in the dock: Maps is the first unused one.
            favorites = listOf(key("dialer"), key("maps"), key("alpha")),
            dockSize = 5,
        )
        s.seeder.seedIfNeeded(phoneApps)
        val layout = s.prefs.layout.first()
        assertEquals(
            listOf(key("dialer"), key("sms"), key("camera"), key("browser"), key("maps")),
            layout.dockKeys(),
        )
        assertEquals(listOf(0, 1, 2, 3, 4), layout.dock.map { it.position })
        assertFalse("a dock app is not on the grid too", key("maps") in layout.gridKeys())
    }

    @Test
    fun aDockOfFourTakesNoFavourite() = runBlocking {
        val s = setup(defaults = listOf(dial, sms, camera, browser), favorites = listOf(key("maps")), dockSize = 4)
        s.seeder.seedIfNeeded(phoneApps)
        assertEquals(
            listOf(key("dialer"), key("sms"), key("camera"), key("browser")),
            s.prefs.layout.first().dockKeys(),
        )
    }

    @Test
    fun aDockOfFiveSkipsAHiddenFavourite() = runBlocking {
        val s = setup(
            defaults = listOf(dial, sms, camera, browser),
            favorites = listOf(key("maps"), key("alpha")),
            hidden = setOf(key("maps")),
            dockSize = 5,
        )
        s.seeder.seedIfNeeded(phoneApps)
        assertEquals(key("alpha"), s.prefs.layout.first().dockKeys().last())
    }

    @Test
    fun aDefaultThatIsNotALauncherActivityMapsByPackage() = runBlocking {
        // A browser resolves to its intent dispatcher, not to the activity the launcher lists.
        val s = setup(defaults = listOf(ComponentRef("browser", "browser.IntentDispatcher")))
        s.seeder.seedIfNeeded(phoneApps)
        assertEquals(listOf(key("browser")), s.prefs.layout.first().dockKeys())
    }

    @Test
    fun aDefaultWithNoAppIsSkippedAndTheRestShiftUp() = runBlocking {
        // "android" is the system chooser: no launcher entry has that package.
        val s = setup(defaults = listOf(ComponentRef("android", "android.ResolverActivity"), sms, camera))
        s.seeder.seedIfNeeded(phoneApps)
        assertEquals(listOf(key("sms"), key("camera")), s.prefs.layout.first().dockKeys())
    }

    @Test
    fun twoIntentsOnTheSameAppFillOneSlot() = runBlocking {
        val s = setup(defaults = listOf(sms, sms, camera))
        s.seeder.seedIfNeeded(phoneApps)
        assertEquals(listOf(key("sms"), key("camera")), s.prefs.layout.first().dockKeys())
    }

    @Test
    fun gridTakesFavouritesFirstThenTheRestByLabelWithoutTheDock() = runBlocking {
        val s = setup(
            defaults = listOf(dial),
            favorites = listOf(key("maps"), key("dialer"), key("zulu")),
        )
        s.seeder.seedIfNeeded(phoneApps)
        // Favourites in their order (the dock's Phone is skipped), then Alpha, Browser, Camera, Messages.
        assertEquals(
            listOf(key("maps"), key("zulu"), key("alpha"), key("browser"), key("camera"), key("sms")),
            s.prefs.layout.first().gridKeys(),
        )
    }

    @Test
    fun favouritesFromOtherProfilesOrOldInstallsAreIgnored() = runBlocking {
        val s = setup(favorites = listOf("app://work.mail:work.mail.Main:10", key("gone"), key("maps")))
        s.seeder.seedIfNeeded(phoneApps)
        assertEquals(key("maps"), s.prefs.layout.first().gridKeys().first())
        assertFalse(s.prefs.layout.first().gridKeys().any { it.endsWith(":10") || it == key("gone") })
    }

    // F9: hidden apps never reach Home.
    @Test
    fun hiddenAppsAreNeverSeeded() = runBlocking {
        val s = setup(
            defaults = listOf(dial, sms),
            favorites = listOf(key("maps"), key("zulu")),
            hidden = setOf(key("sms"), key("maps"), key("alpha")),
        )
        s.seeder.seedIfNeeded(phoneApps)
        val layout = s.prefs.layout.first()
        val everything = layout.dockKeys() + layout.gridKeys()
        for (hidden in listOf(key("sms"), key("maps"), key("alpha"))) {
            assertFalse("$hidden is hidden but was seeded", hidden in everything)
        }
        assertEquals(listOf(key("dialer")), layout.dockKeys())
        assertTrue(key("zulu") in layout.gridKeys())
    }

    @Test
    fun aFullPageOfAppsIsSeededAtMost() = runBlocking {
        val many = (1..40).map { app("p$it", "App %02d".format(it)) }
        val s = setup()
        s.seeder.seedIfNeeded(many)
        val grid = s.prefs.layout.first().grid
        assertEquals(24, grid.size)
        assertTrue(grid.all { it.page == 0 })
        assertEquals(24, grid.map { it.x to it.y }.toSet().size)
    }

    @Test
    fun todayGetsWeatherThenMusicWhenItsStackIsEmpty() = runBlocking {
        val s = setup()
        s.seeder.seedIfNeeded(phoneApps)
        val target = WidgetScreenTarget.Default.id
        assertEquals(listOf(WeatherWidget::class.java, MusicWidget::class.java), s.widgets.created.map { it.widget::class.java })
        assertEquals(listOf(0, 1), s.widgets.created.map { it.position })
        assertTrue(s.widgets.created.all { it.parentId == target })
        assertEquals(listOf(target.toString()), s.prefs.layout.first().today)
    }

    @Test
    fun existingTodayWidgetsAreLeftAlone() = runBlocking {
        val widgets = FakeWidgets(listOf(MusicWidget(UUID.randomUUID())))
        val s = setup(widgets = widgets)
        s.seeder.seedIfNeeded(phoneApps)
        assertTrue(widgets.created.isEmpty())
        assertEquals(listOf(WidgetScreenTarget.Default.id.toString()), s.prefs.layout.first().today)
    }

    @Test
    fun seedsOnlyOnce() = runBlocking {
        val s = setup()
        assertTrue(s.seeder.seedIfNeeded(phoneApps))
        val before = s.prefs.layout.first()
        val createdBefore = s.widgets.created.size
        assertFalse(s.seeder.seedIfNeeded(phoneApps + app("newcomer")))
        assertEquals(before, s.prefs.layout.first())
        assertEquals(createdBefore, s.widgets.created.size)
    }

    @Test
    fun aLayoutTheUserAlreadyHasIsNeverOverwritten() = runBlocking {
        val mine = HomeLayout(seeded = true, today = listOf("mine"))
        val s = setup(layout = mine)
        assertFalse(s.seeder.seedIfNeeded(phoneApps))
        assertEquals(mine, s.prefs.layout.first())
        assertTrue(s.widgets.created.isEmpty())
    }

    @Test
    fun nothingIsSeededBeforeTheAppListHasLoaded() = runBlocking {
        val s = setup(defaults = listOf(dial))
        assertFalse(s.seeder.seedIfNeeded(emptyList()))
        assertFalse(s.prefs.layout.first().seeded)
        assertTrue(s.widgets.created.isEmpty())
    }
}
