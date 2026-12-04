package com.mohabfawzy.agentdroid.ui.drawer

import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable

/**
 * The drawer's profile tabs (F32). Personal is the A-Z list itself, so the tabs
 * after it are the other visible profiles, in their order:
 *
 * | visible profiles          | tabs            |
 * |---------------------------|-----------------|
 * | Personal                  | none            |
 * | Personal, Work            | Work            |
 * | Personal, Work, Private   | Work, Private   |
 */
fun drawerProfileTabs(visible: List<Profile>): List<Profile> =
    visible.filter { it.type != Profile.Type.Personal }

/**
 * The tab that is selected. [selectedIndex] is upstream's stored selection: an
 * index into [visible] (so it counts Personal), or -1 for none yet. It maps to
 * the profile at that index when that profile has a tab; otherwise (nothing
 * chosen, Personal, a profile that went away) to the first tab. Null with no
 * tabs.
 *
 * With Personal, Work, Private: stored 1 is Work (tab 0) and stored 2 is Private
 * (tab 1); stored -1 or 0 is Work.
 */
fun drawerSelectedTab(tabs: List<Profile>, visible: List<Profile>, selectedIndex: Int): Profile? {
    val chosen = visible.getOrNull(selectedIndex)
    return tabs.firstOrNull { it.type == chosen?.type } ?: tabs.firstOrNull()
}

/**
 * The apps under [tab]: Work's apps for the Work tab and Private's for the Private
 * tab, never the other's. Null for no tab or for Personal (its apps are the A-Z
 * list, not a tab).
 */
fun <T> drawerTabApps(tab: Profile?, work: T, private: T): T? = when (tab?.type) {
    Profile.Type.Work -> work
    Profile.Type.Private -> private
    else -> null
}

/**
 * FOR NOW, filtered for privacy: only apps of the Personal profile. An app from Work
 * or Private never shows in a row that is always on screen, so a locked or quiet
 * profile cannot leak through it (those apps stay behind their tabs, which honour
 * the lock). An app of an unknown profile, or any non-app item, is left out.
 */
fun drawerForNow(items: List<SavableSearchable>, profiles: List<Profile>): List<SavableSearchable> {
    val personal = profiles.firstOrNull { it.type == Profile.Type.Personal }?.userHandle ?: return emptyList()
    return items.filter { it is Application && it.user == personal }
}
