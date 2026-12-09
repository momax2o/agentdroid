package com.mohabfawzy.agentdroid.home.importer

import java.text.Normalizer

/** What [AppMatcher.match] found for one name. */
sealed interface AppMatch {
    data class Exact(val app: InstalledApp) : AppMatch
    data class Near(val app: InstalledApp) : AppMatch
    data object Ambiguous : AppMatch
    data object None : AppMatch
}

/**
 * Matches names read from a screenshot to installed apps. Case, accents, spaces and punctuation
 * are ignored. A name that is a small spelling slip away from exactly one app is a [AppMatch.Near]
 * match; two apps with the same name, or two equally close ones, are never guessed between.
 */
class AppMatcher(apps: List<InstalledApp>) {
    private val byName: Map<String, List<InstalledApp>> = apps.groupBy { normalize(it.label) }.filterKeys { it.isNotEmpty() }

    fun match(name: String): AppMatch {
        val wanted = normalize(name)
        if (wanted.isEmpty()) return AppMatch.None

        byName[wanted]?.let { same ->
            val distinct = same.distinctBy { it.key }
            return if (distinct.size == 1) AppMatch.Exact(distinct.single()) else AppMatch.Ambiguous
        }

        val allowed = allowedSlips(wanted.length)
        if (allowed == 0) return AppMatch.None
        var best = Int.MAX_VALUE
        var bestApps = emptyList<InstalledApp>()
        for ((candidate, apps) in byName) {
            val d = editDistance(wanted, candidate, allowed)
            if (d > allowed) continue
            if (d < best) {
                best = d
                bestApps = apps
            } else if (d == best) {
                bestApps = bestApps + apps
            }
        }
        val distinct = bestApps.distinctBy { it.key }
        return when {
            distinct.isEmpty() -> AppMatch.None
            distinct.size == 1 -> AppMatch.Near(distinct.single())
            else -> AppMatch.Ambiguous
        }
    }

    private fun allowedSlips(length: Int) = when {
        length < 4 -> 0
        length < 8 -> 1
        else -> 2
    }

    companion object {
        fun normalize(text: String): String =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
                .filter { it.isLetterOrDigit() }

        /** Optimal string alignment distance (a swap of two neighbours costs one); stops early past [limit]. */
        internal fun editDistance(a: String, b: String, limit: Int): Int {
            if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
            var prev2 = IntArray(b.length + 1)
            var prev = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val cur = IntArray(b.length + 1)
                cur[0] = i
                for (j in 1..b.length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, prev2[j - 2] + 1)
                    cur[j] = v
                }
                prev2 = prev
                prev = cur
            }
            return prev[b.length]
        }
    }
}
