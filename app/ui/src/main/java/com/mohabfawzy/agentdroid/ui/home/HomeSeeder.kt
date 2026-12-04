package com.mohabfawzy.agentdroid.ui.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.home.layout.AppKeys
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.HomeSeed
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WeatherWidget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.flow.first
import java.util.UUID

/** How many of the dock's places the phone's default apps fill (R8): dialler, messages, camera, browser. */
private const val DefaultDockApps = 4

/** An installed main-profile app, by its key and its name. */
internal data class SeedApp(val key: String, val label: String)

/** What an intent resolved to: a package and an activity class. */
internal data class ComponentRef(val packageName: String, val className: String)

/**
 * The first-run layout (spec 8.1). Runs once, while the layout is not yet
 * [HomeLayout.seeded]:
 *
 * - **Dock:** the phone's defaults for dialling, messaging, the camera and the
 *   browser ([defaultApps]), each mapped to a main-profile app; those with no
 *   app are skipped and the rest move up. With a dock of 5, the fifth place
 *   takes the first favourite that isn't already in the dock (R8).
 * - **Grid:** favourites first, then every other app by name, up to one page.
 * - **Today:** a Weather and a Music widget in Today's stack, if that stack has
 *   no widgets yet (R3).
 *
 * F9: hidden apps ([hiddenKeys], found the way the drawer finds them) are never
 * placed anywhere. Nothing is seeded until the app list has loaded, so an empty
 * list never produces an empty "seeded" layout.
 */
internal class HomeSeeder(
    private val prefs: AgentdroidPrefs,
    private val widgets: WidgetRepository,
    private val defaultApps: () -> List<ComponentRef>,
    private val favoriteKeys: suspend () -> List<String>,
    private val hiddenKeys: suspend () -> Set<String>,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val newWidgetId: () -> UUID = { UUID.randomUUID() },
) {
    /** Seeds the layout if it has not been seeded. True when it did. */
    suspend fun seedIfNeeded(apps: List<SeedApp>): Boolean {
        if (apps.isEmpty()) return false
        if (prefs.layout.first().seeded) return false

        val hidden = hiddenKeys()
        val visible = apps.filter { AppKeys.isMainProfile(it.key) && it.key !in hidden }
        val byKey = visible.associateBy { it.key }
        val dockSize = prefs.settings.first().dockSize

        val favorites = favoriteKeys().filter { it in byKey }
        val defaults = defaultApps()
            .mapNotNull { ref -> appFor(ref, byKey, visible) }
            .distinct()
        // R8: a fifth slot takes the first favourite that isn't already used.
        val fifth = if (dockSize > DefaultDockApps) favorites.firstOrNull { it !in defaults } else null
        val dockKeys = (defaults.take(DefaultDockApps) + listOfNotNull(fifth)).take(dockSize)
        val gridCandidates = favorites +
            visible.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }).map { it.key }

        val todayStack = WidgetScreenTarget.Default.id
        if (widgets.get(todayStack).first().isEmpty()) {
            widgets.create(WeatherWidget(newWidgetId()), position = 0, parentId = todayStack)
            widgets.create(MusicWidget(newWidgetId()), position = 1, parentId = todayStack)
        }

        val plan = HomeSeed.plan(
            dockKeys = dockKeys,
            gridCandidates = gridCandidates,
            todayStackIds = listOf(todayStack.toString()),
            size = GridSize(),
            newId = newId,
        )
        var seeded = false
        prefs.updateLayout { current ->
            if (current.seeded) current else plan.also { seeded = true }
        }
        return seeded
    }

    /**
     * The exact launcher activity when the app lists it; else any app of the
     * same package (a browser resolves to its intent dispatcher, not to the
     * activity its icon starts).
     */
    private fun appFor(ref: ComponentRef, byKey: Map<String, SeedApp>, visible: List<SeedApp>): String? =
        byKey["app://${ref.packageName}:${ref.className}"]?.key
            ?: visible.firstOrNull { AppKeys.packageName(it.key) == ref.packageName }?.key
}

/**
 * The activities the phone would use for dialling, messaging, the camera and the
 * browser, in dock order. A chooser (several apps and no default) resolves to the
 * system's own package, which no launcher entry has, so it maps to nothing.
 */
internal fun resolveDefaultDockApps(context: Context): List<ComponentRef> {
    val pm = context.packageManager
    val intents = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
        Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://")),
    )
    return intents.mapNotNull { intent ->
        pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
            ?.let { ComponentRef(it.packageName, it.name) }
    }
}
