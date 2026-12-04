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
