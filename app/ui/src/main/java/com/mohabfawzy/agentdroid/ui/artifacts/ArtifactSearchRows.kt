package com.mohabfawzy.agentdroid.ui.artifacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.artifacts.ArtifactUrls
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import java.text.Normalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val NonWordChars = Regex("[^\\p{L}\\p{N}]+")
private val CombiningMarks = Regex("\\p{Mn}+")
private const val DefaultRowLimit = 3

/** Lower-case, accent-free text, so "Resume" finds "Résumé". */
private fun fold(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(CombiningMarks, "").lowercase().trim()

/**
 * The pinned artifacts whose titles match [query]. A word of the title that starts with the query ranks
 * first, then a title that merely contains it; the pinned order is kept within each group. A blank query
 * matches nothing.
 */
fun matchArtifacts(query: String, pinned: List<PinnedArtifact>, limit: Int = DefaultRowLimit): List<PinnedArtifact> {
    val needle = fold(query)
    if (needle.isEmpty()) return emptyList()
    val wordPrefix = mutableListOf<PinnedArtifact>()
    val contains = mutableListOf<PinnedArtifact>()
    for (artifact in pinned) {
        val title = fold(artifact.title)
        val words = title.split(NonWordChars).filter { it.isNotEmpty() }
        when {
            words.any { it.startsWith(needle) } -> wordPrefix += artifact
            title.contains(needle) -> contains += artifact
        }
    }
    return (wordPrefix + contains).take(limit)
}

/**
 * The artifact the owner asked to see (a tap on a search row). Home moves to the Artifacts page for it,
 * and the page selects its tab and calls [consume].
 */
class ArtifactSelection {
    private val requested = MutableStateFlow<String?>(null)
    val selected: StateFlow<String?> = requested.asStateFlow()

    fun select(id: String) {
        requested.value = id
    }

    fun consume() {
        requested.value = null
    }
}

/** Test tag of one artifact's search row. */
fun artifactRowTag(artifactId: String) = "artifact_search_row_$artifactId"

/**
 * The artifact rows for [query], under the Ask row. Each shows its title and host, never the full link;
 * a tap calls [onPick] with that artifact.
 */
fun LazyListScope.artifactSearchItems(
    query: String,
    pinned: List<PinnedArtifact>,
    onPick: (PinnedArtifact) -> Unit,
) {
    items(matchArtifacts(query, pinned), key = { "artifact_${it.id}" }) { artifact ->
        ArtifactSearchRow(
            artifact = artifact,
            onClick = { onPick(artifact) },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).testTag(artifactRowTag(artifact.id)),
        )
    }
}

@Composable
private fun ArtifactSearchRow(artifact: PinnedArtifact, onClick: () -> Unit, modifier: Modifier) {
    val host = remember(artifact.url) { ArtifactUrls.hostOf(artifact.url) }
    GlassCard(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column {
            BasicText(text = artifact.title, style = GlassTheme.typography.body)
            BasicText(text = host.orEmpty(), style = GlassTheme.typography.meta)
        }
    }
}
