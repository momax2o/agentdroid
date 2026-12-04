package com.mohabfawzy.agentdroid.ui.home

import android.text.format.DateFormat
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.home.R as HomeR
import com.mohabfawzy.agentdroid.home.seams.PinnedChatCard
import com.mohabfawzy.agentdroid.home.today.DayTimeline
import com.mohabfawzy.agentdroid.home.today.Greeting
import com.mohabfawzy.agentdroid.home.today.GreetingLine
import com.mohabfawzy.agentdroid.home.today.PlainClockHeader
import com.mohabfawzy.agentdroid.home.today.StatusLine
import com.mohabfawzy.agentdroid.home.today.TimeText
import com.mohabfawzy.agentdroid.home.today.TimelineCard
import com.mohabfawzy.agentdroid.home.today.WaitingCard
import com.mohabfawzy.agentdroid.home.today.WaitingPill
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.launcher.widgets.music.MusicWidget as MusicWidgetContent
import de.mm20.launcher2.ui.locals.LocalGridSettings
import de.mm20.launcher2.ui.locals.LocalMeasurementSystem
import de.mm20.launcher2.ui.utils.formatTemperature
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.koin.compose.koinInject

/** Side padding of Today, and the gap between its cards. */
private val TodaySidePadding = 20.dp
private val TodayCardGap = 12.dp

/** The favorites grid of plain Today: 4 columns by 2 rows (R14). */
private const val FavoriteColumns = 4
private const val FavoriteRows = 2

/**
 * The page's own cards, found by position. Every card registers its coordinates with
 * `onPlaced`; [isEmptyAt] then says whether a touch (in page-local coordinates, the
 * space `Modifier.homeEmptySpaceGestures` reports) landed on none of them. The
 * coordinates are read when the touch happens, so they follow the scroll.
 */
internal class TodayHitMap {
    /** The page's own coordinates: the origin of every touch offset. Set by Home. */
    var page: LayoutCoordinates? = null

    private val cards = HashMap<String, LayoutCoordinates>()

    fun register(key: String, coordinates: LayoutCoordinates) {
        cards[key] = coordinates
    }

    fun unregister(key: String) {
        cards.remove(key)
    }

    fun isEmptyAt(offset: Offset): Boolean {
        val origin = page?.takeIf { it.isAttached } ?: return true
        val rects = cards.values.filter { it.isAttached }.map { origin.localBoundingBoxOf(it, clipBounds = false) }
        return isEmptyAtToday(offset, rects)
    }
}

/** True when [offset] is on none of the [cards] (all in the same, page-local, coordinates). */
internal fun isEmptyAtToday(offset: Offset, cards: List<Rect>): Boolean = cards.none { it.contains(offset) }

/** Home provides the map its empty-space gestures read; the default is a map nobody reads. */
internal val LocalTodayHits = compositionLocalOf { TodayHitMap() }

/** Registers the card's coordinates under [key] while it is composed. */
@Composable
internal fun Modifier.todayCard(key: String): Modifier {
    val hits = LocalTodayHits.current
    DisposableEffect(hits, key) { onDispose { hits.unregister(key) } }
    return onPlaced { hits.register(key, it) }
}

/** [gap] of space above the item, unless the item takes no space at all. */
private fun Modifier.gapAbove(gap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    if (placeable.height == 0) {
        layout(placeable.width, 0) {}
    } else {
        val g = gap.roundToPx()
        layout(placeable.width, placeable.height + g) { placeable.place(0, g) }
    }
}

/** What Today draws that lives outside the Glass cards: the live parts, injected so tests need no Koin. */
@Immutable
internal class TodaySlots(
    /** The now-playing card's content. */
    val media: @Composable (Modifier) -> Unit,
    /** The widget stack [stackId]. */
    val stack: @Composable (stackId: String, Modifier) -> Unit,
    /** One favorite in the grid. */
    val favorite: @Composable (SavableSearchable) -> Unit,
    /** The pinned chat card (Plan 5; draws nothing until then). */
    val pinnedChat: @Composable (Modifier) -> Unit,
)

@Immutable
internal class TodayActions(
    val openWaiting: (String?) -> Unit,
    val turnOnCalendar: () -> Unit,
)

/** "Wednesday, 4 December", in the order and words of the locale. */
internal fun formatDate(date: LocalDate, locale: Locale): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
    return DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/**
 * Today (R12 to R17) with Claude features on, or the plain form with them off.
 *
 * - **On:** greeting (with the stale line), status line, timeline, waiting card, the
 *   now-playing card, one slot per widget stack, the pinned chat.
 * - **Off:** the Doto clock, date and weather, status line, the waiting pill when Duet
 *   items wait, the favorites grid (4x2), the stacks, the pinned chat.
 *
 * The page scrolls with [scroll] (Home reads its edges from it). A card has 12dp
 * above it and takes none when it draws nothing. Every card registers with the
 * [LocalTodayHits] map, so a long-press or double tap on a card never counts as
 * empty space.
 */
@Composable
internal fun TodayContent(
    state: TodayState,
    date: LocalDate,
    staleMinutes: Int?,
    scroll: ScrollState,
    actions: TodayActions,
    slots: TodaySlots,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val measurementSystem = LocalMeasurementSystem.current
    val context = LocalContext.current
    val statusText = statusLineText(state.battery, resources)
    val waitingCount = state.waiting.items.size
    val openWaiting = remember(actions) { { actions.openWaiting(null) } }

    Column(
        modifier
            .verticalScroll(scroll)
            .padding(horizontal = TodaySidePadding, vertical = TodayCardGap),
    ) {
        if (state.aiEnabled) {
            val greeting = remember(state.now, waitingCount, state.events) {
                Greeting.build(state.now, waitingCount, state.events)
            }
            GreetingLine(
                model = greeting,
                is24h = state.is24h,
                staleMinutes = staleMinutes,
                onOpenWaiting = if (waitingCount > 0) openWaiting else null,
            )
            StatusLine(statusText, Modifier.padding(top = 4.dp))
            val timeline = remember(state.now, state.events, state.hasCalendarAccess) {
                if (state.hasCalendarAccess) DayTimeline.build(state.now, state.events) else null
            }
            TimelineCard(
                model = timeline,
                is24h = state.is24h,
                hasCalendarAccess = state.hasCalendarAccess,
                onTurnOn = actions.turnOnCalendar,
                modifier = Modifier.gapAbove(TodayCardGap).todayCard("timeline"),
            )
            WaitingCard(
                snapshot = state.waiting,
                onOpen = actions.openWaiting,
                modifier = Modifier.gapAbove(TodayCardGap).todayCard("waiting"),
            )
            // R15: the media card, unless Today already holds a music widget in a stack.
            if (state.playing && !state.todayHasMusicWidget) {
                slots.media(Modifier.gapAbove(TodayCardGap).todayCard("media"))
            }
        } else {
            val weather = state.weather?.let { formatTemperature(context, it.temperature.toFloat(), measurementSystem) }
            val dateText = formatDate(date, locale)
            PlainClockHeader(
                time = TimeText.time(state.now, state.is24h),
                dateAndWeather = if (weather != null) {
                    resources.getString(HomeR.string.home_date_weather, dateText, weather)
                } else {
                    dateText
                },
            )
            StatusLine(statusText, Modifier.padding(top = 4.dp))
            WaitingPill(
                count = waitingCount,
                onOpen = openWaiting,
                modifier = Modifier.gapAbove(TodayCardGap).todayCard("waiting"),
            )
            if (state.favorites.isNotEmpty()) {
                FavoritesGrid(
                    items = state.favorites,
                    cell = slots.favorite,
                    modifier = Modifier.gapAbove(TodayCardGap).todayCard("favorites"),
                )
            }
        }

        for (stackId in state.stackIds) {
            key(stackId) {
                slots.stack(stackId, Modifier.gapAbove(TodayCardGap).todayCard("stack:$stackId"))
            }
        }
        slots.pinnedChat(Modifier.gapAbove(TodayCardGap).todayCard("pinned"))
    }
}

/** Up to 8 favorites in a 4 by 2 grid; the cells share the width evenly. */
@Composable
private fun FavoritesGrid(
    items: List<SavableSearchable>,
    cell: @Composable (SavableSearchable) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = items.take(FavoriteColumns * FavoriteRows)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in shown.chunked(FavoriteColumns)) {
            Row(Modifier.fillMaxWidth()) {
                for (item in row) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { cell(item) }
                }
                repeat(FavoriteColumns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Today. [scroll] is Home's own `todayScroll`: the page attaches it to its column, so
 * the swipe-down (shade) and swipe-up (drawer) edge logic reads the real page.
 */
@Composable
fun TodayPage(scroll: ScrollState, editMode: Boolean, modifier: Modifier) {
    val vm: TodayVM = viewModel(factory = TodayVM.Factory)
    // R16, R17: the receivers live only while Home is resumed.
    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { vm.onPause() }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    if (!state.loaded) {
        Box(modifier.verticalScroll(scroll))
        return
    }

    val context = LocalContext.current
    val pinnedChat: PinnedChatCard = koinInject()
    val actions = remember(vm, context) {
        TodayActions(
            openWaiting = vm::openWaiting,
            turnOnCalendar = { context.findActivity()?.let(vm::requestCalendarAccess) },
        )
    }
    val slots = remember(editMode, pinnedChat) {
        TodaySlots(
            media = { modifier -> NowPlayingCard(modifier) },
            stack = { stackId, modifier -> WidgetStackSlot(stackId, editMode, StackPlacement.Today, modifier) },
            favorite = { item -> FavoriteCell(item) },
            pinnedChat = { modifier -> pinnedChat.Content(modifier) },
        )
    }
    // Recomposed with the state, which changes at least once a minute while resumed.
    val date = remember(state.now) { LocalDate.now() }
    val stale = staleMinutes(state.waiting.staleSinceMillis, System.currentTimeMillis())
    TodayContent(
        state = state,
        date = date,
        staleMinutes = stale,
        scroll = scroll,
        actions = actions,
        slots = slots,
        modifier = modifier,
    )
}

/** The now-playing card: upstream's music widget (with a transient config) in a Glass card. */
@Composable
private fun NowPlayingCard(modifier: Modifier) {
    GlassCard(modifier) { MusicWidgetContent(TransientMusicWidget) }
}

/** A favorite as upstream draws it in a grid: icon and label. */
@Composable
private fun FavoriteCell(item: SavableSearchable) {
    val settings = LocalGridSettings.current
    val grid = remember(settings) { settings.copy(columnCount = FavoriteColumns, iconSize = 48, showLabels = true) }
    CompositionLocalProvider(LocalGridSettings provides grid) {
        GridItem(item = item, showLabels = true)
    }
}

/** The activity behind [this], looking through any [android.content.ContextWrapper]s. */
internal fun android.content.Context.findActivity(): AppCompatActivity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is AppCompatActivity) return c
        c = c.baseContext
    }
    return null
}
