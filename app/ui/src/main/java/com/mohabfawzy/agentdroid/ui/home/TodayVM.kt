package com.mohabfawzy.agentdroid.ui.home

import android.content.Context
import android.content.res.Resources
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.home.seams.WaitingOrigin
import com.mohabfawzy.agentdroid.home.seams.WaitingSnapshot
import com.mohabfawzy.agentdroid.home.seams.WaitingSource
import com.mohabfawzy.agentdroid.home.today.TimedEvent
import de.mm20.launcher2.calendar.CalendarRepository
import de.mm20.launcher2.music.MusicService
import de.mm20.launcher2.music.PlaybackState
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.TimeFormat
import de.mm20.launcher2.preferences.ui.LocaleSettings
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.weather.Forecast
import de.mm20.launcher2.weather.WeatherRepository
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WidgetRepository
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.emitAll
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.mohabfawzy.agentdroid.home.R as HomeR
import java.util.UUID

/** Everything Today shows, as one value. [loaded] is false until the sources have answered once. */
data class TodayState(
    val aiEnabled: Boolean,
    val now: LocalTime,
    val is24h: Boolean,
    val events: List<TimedEvent>,
    val hasCalendarAccess: Boolean,
    val waiting: WaitingSnapshot,
    val battery: BatteryInfo?,
    val weather: Forecast?,
    val playing: Boolean,
    val todayHasMusicWidget: Boolean,
    val favorites: List<SavableSearchable>,
    val stackIds: List<String>,
    val loaded: Boolean = true,
) {
    companion object {
        /** What shows before the first answer; the page draws nothing for it. */
        val Loading = TodayState(
            aiEnabled = true,
            now = LocalTime.MIDNIGHT,
            is24h = true,
            events = emptyList(),
            hasCalendarAccess = false,
            waiting = WaitingSnapshot(emptyList(), null),
            battery = null,
            weather = null,
            playing = false,
            todayHasMusicWidget = false,
            favorites = emptyList(),
            stackIds = emptyList(),
            loaded = false,
        )
    }
}

/** R16: the battery line shows only while charging ("Charging · 64%") or at 15% or below ("Battery 12%"). */
fun statusLineText(battery: BatteryInfo?, res: Resources): String? = when {
    battery == null -> null
    battery.charging -> res.getString(HomeR.string.home_battery_charging, battery.percent)
    battery.percent <= LowBatteryPercent -> res.getString(HomeR.string.home_battery_low, battery.percent)
    else -> null
}

private const val LowBatteryPercent = 15

/** Whole minutes since the agent data went stale, at least 1; null when it is fresh. */
internal fun staleMinutes(staleSinceMillis: Long?, nowMillis: Long): Int? =
    staleSinceMillis?.let { ((nowMillis - it) / 60_000L).toInt().coerceAtLeast(1) }

/**
 * A calendar event as the times of [day] it covers. It is clipped to the day, and an
 * event with no length (a reminder) gets 15 minutes so that it still draws.
 */
internal fun timedEventOf(
    title: String,
    startMillis: Long?,
    endMillis: Long,
    day: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): TimedEvent? {
    val end = Instant.ofEpochMilli(endMillis).atZone(zone)
    val start = Instant.ofEpochMilli(startMillis ?: endMillis).atZone(zone)
    if (start.toLocalDate() > day || end.toLocalDate() < day) return null
    // Ended at or before the start of the day (a zero-length reminder aside): over, not today's.
    if (start != end && !end.toLocalTime().isAfter(LocalTime.MIDNIGHT) && end.toLocalDate() == day) return null
    val from = if (start.toLocalDate() < day) LocalTime.MIDNIGHT else start.toLocalTime().withSecond(0).withNano(0)
    val lastMinute = LocalTime.of(23, 59)
    var to = if (end.toLocalDate() > day) lastMinute else end.toLocalTime().withSecond(0).withNano(0)
    if (to <= from) to = minOf(from.plusMinutes(15), lastMinute)
    if (to <= from) return null
    return TimedEvent(title, from, to)
}

/** What [TodayVM] reads and does; Koin's implementation is [KoinTodaySources], tests bring fakes. */
internal interface TodaySources {
    val aiEnabled: Flow<Boolean>
    val now: Flow<LocalTime>
    val is24h: Flow<Boolean>
    val battery: Flow<BatteryInfo?>
    val events: Flow<List<TimedEvent>>
    val hasCalendarAccess: Flow<Boolean>
    val waiting: Flow<WaitingSnapshot>
    val weather: Flow<Forecast?>
    val playing: Flow<Boolean>
    val todayHasMusicWidget: Flow<Boolean>
    val favorites: Flow<List<SavableSearchable>>
    val stackIds: Flow<List<String>>

    /** Home is resumed: register the receivers, read the calendar again. */
    fun onResume()

    /** Home is paused: unregister the receivers. */
    fun onPause()

    fun openWaiting(itemId: String?)
    fun requestCalendarAccess(activity: AppCompatActivity)
}

/**
 * The state is a `combine` of the sources, shared while the page is collected
 * (`WhileSubscribed(5000)`). There is no timer in it: it changes only when a source does,
 * and `now` and the battery change only on broadcasts (R17).
 */
internal fun TodaySources.todayState(
    scope: kotlinx.coroutines.CoroutineScope,
    stopTimeoutMillis: Long = 5_000,
): StateFlow<TodayState> {
    val clock = combine(now, is24h, battery) { now, is24h, battery -> Triple(now, is24h, battery) }
    val calendar = combine(events, hasCalendarAccess) { events, access -> events to access }
    val extras = combine(weather, playing, todayHasMusicWidget, favorites, stackIds) { weather, playing, hasMusic, favorites, stacks ->
        Extras(weather, playing, hasMusic, favorites, stacks)
    }
    return combine(aiEnabled, waiting, clock, calendar, extras) { ai, waiting, clock, calendar, extras ->
        TodayState(
            aiEnabled = ai,
            now = clock.first,
            is24h = clock.second,
            events = calendar.first,
            hasCalendarAccess = calendar.second,
            waiting = waiting,
            battery = clock.third,
            weather = extras.weather,
            playing = extras.playing,
            todayHasMusicWidget = extras.hasMusic,
            favorites = extras.favorites,
            stackIds = extras.stackIds,
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis), TodayState.Loading)
}

private class Extras(
    val weather: Forecast?,
    val playing: Boolean,
    val hasMusic: Boolean,
    val favorites: List<SavableSearchable>,
    val stackIds: List<String>,
)

/**
 * Today's state. Time comes from broadcasts (R17), never a timer; the calendar is read
 * again on resume and when the date changes.
 */
class TodayVM internal constructor(private val sources: TodaySources) : ViewModel(), KoinComponent {
    val state: StateFlow<TodayState> = sources.todayState(viewModelScope)

    fun onResume() = sources.onResume()
    fun onPause() = sources.onPause()

    /** The greeting and the waiting card open the list. */
    fun openWaiting(itemId: String?) = sources.openWaiting(itemId)

    fun requestCalendarAccess(activity: AppCompatActivity) = sources.requestCalendarAccess(activity)

    companion object {
        val Factory = viewModelFactory { initializer { TodayVM(KoinTodaySources()) } }
    }
}

/** The widget behind the media card; no stored widget has this ID. */
internal val TransientMusicWidget = MusicWidget(UUID(0L, 0x4d55534943L))

@OptIn(ExperimentalCoroutinesApi::class)
internal class KoinTodaySources : TodaySources, KoinComponent {
    private val context: Context by inject()
    private val prefs: AgentdroidPrefs by inject()
    private val waitingSource: WaitingSource by inject()
    private val calendar: CalendarRepository by inject()
    private val weatherRepository: WeatherRepository by inject()
    private val music: MusicService by inject()
    private val permissions: PermissionsManager by inject()
    private val favoritesService: FavoritesService by inject()
    private val widgets: WidgetRepository by inject()
    private val localeSettings: LocaleSettings by inject()

    private val broadcasts = TodayBroadcasts(context)

    override val aiEnabled: Flow<Boolean> = prefs.aiEnabled

    override val now: Flow<LocalTime> = broadcasts.now
    override val battery: Flow<BatteryInfo?> = broadcasts.battery
    override val is24h: Flow<Boolean> = combine(localeSettings.timeFormat, broadcasts.is24hSystem) { format, system ->
        format == TimeFormat.TwentyFourHour || (format == TimeFormat.System && system)
    }.distinctUntilChanged()

    override val hasCalendarAccess: Flow<Boolean> = permissions.hasPermission(PermissionGroup.Calendar)

    /** The day's events: with Claude off Today has no timeline, so nothing is read. */
    override val events: Flow<List<TimedEvent>> = aiEnabled.flatMapLatest { ai ->
        if (!ai) flowOf(emptyList()) else broadcasts.refresh.flatMapLatest { dayEvents() }
    }

    private fun dayEvents(): Flow<List<TimedEvent>> = flow {
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone)
        val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        emitAll(
            calendar.findMany(from, to, emptyList(), excludeAllDayEvents = true).map { list ->
                list.filterNot { it.isTask }.mapNotNull { timedEventOf(it.label, it.startTime, it.endTime, day, zone) }
            },
        )
    }

    /** With Claude off only Duet approvals count, and nothing is ever stale. */
    override val waiting: Flow<WaitingSnapshot> = aiEnabled.flatMapLatest { ai ->
        waitingSource.snapshot.map { snapshot ->
            if (ai) snapshot else WaitingSnapshot(snapshot.items.filter { it.origin == WaitingOrigin.Duet }, null)
        }
    }.distinctUntilChanged()

    override val weather: Flow<Forecast?> =
        weatherRepository.getForecasts(1).map { it.firstOrNull() }.distinctUntilChanged()

    override val playing: Flow<Boolean> = aiEnabled.flatMapLatest { ai ->
        if (!ai) flowOf(false) else music.playbackState.map { it != PlaybackState.Stopped }.distinctUntilChanged()
    }

    override val stackIds: Flow<List<String>> = prefs.layout.map { it.today }.distinctUntilChanged()

    override val todayHasMusicWidget: Flow<Boolean> = stackIds.flatMapLatest { ids ->
        val parents = ids.mapNotNull { id -> runCatching { UUID.fromString(id) }.getOrNull() }
        if (parents.isEmpty()) {
            flowOf(false)
        } else {
            combine(parents.map { widgets.get(parent = it) }) { lists -> lists.any { list -> list.any { it is MusicWidget } } }
        }
    }.distinctUntilChanged()

    /** Claude off shows the 4x2 favorites grid; with Claude on nothing is queried. */
    override val favorites: Flow<List<SavableSearchable>> = aiEnabled.flatMapLatest { ai ->
        if (ai) flowOf(emptyList()) else favoritesService.getFavorites(limit = FavoritesShown)
    }

    override fun onResume() = broadcasts.start()

    override fun onPause() = broadcasts.stop()

    override fun openWaiting(itemId: String?) = waitingSource.open(itemId)

    override fun requestCalendarAccess(activity: AppCompatActivity) =
        permissions.requestPermission(activity, PermissionGroup.Calendar)

    private companion object {
        const val FavoritesShown = 8
    }
}
