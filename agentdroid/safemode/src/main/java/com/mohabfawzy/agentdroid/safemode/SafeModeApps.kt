package com.mohabfawzy.agentdroid.safemode

data class SafeModeApp(
    val label: String,
    val packageName: String,
    val profileLabel: String,
)

data class SafeModeSource(
    val profileLabel: String,
    val apps: List<SafeModeApp>,
)

/**
 * Merges the apps of every profile into one list sorted by label
 * (case-insensitive). The same app in two profiles appears twice; exact
 * duplicates within one profile appear once.
 */
fun safeModeApps(sources: List<SafeModeSource>): List<SafeModeApp> {
    return sources
        .flatMap { source -> source.apps.map { it.copy(profileLabel = source.profileLabel) } }
        .distinct()
        .sortedWith(
            compareBy<SafeModeApp, String>(String.CASE_INSENSITIVE_ORDER) { it.label }
                .thenBy { it.profileLabel }
                .thenBy { it.packageName }
        )
}

/**
 * Loads one [SafeModeSource] per profile without ever throwing, so the safe
 * mode screen (and its two buttons) always renders. A profile whose [load]
 * throws is skipped; if listing the profiles throws, the result is empty.
 */
fun <P> loadSafeModeSources(
    profiles: () -> List<P>,
    load: (P) -> SafeModeSource,
): List<SafeModeSource> {
    val all = try {
        profiles()
    } catch (e: Exception) {
        return emptyList()
    }
    return all.mapNotNull { profile ->
        try {
            load(profile)
        } catch (e: Exception) {
            null
        }
    }
}
