package com.mohabfawzy.agentdroid.home.artifacts

import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.PinnedArtifactEntry
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What pinning did. [Refused] means the link or the title was not usable, and nothing was written. */
sealed interface PinResult {
    data class Pinned(val id: String) : PinResult
    data class Updated(val id: String) : PinResult
    data object Refused : PinResult
}

/** The pinned list, kept in Agentdroid's settings file. */
class PrefsArtifactSource(
    private val prefs: AgentdroidPrefs,
    private val clock: () -> Long,
    private val newId: () -> String,
) : ArtifactSource {
    override val pinned: Flow<List<PinnedArtifact>> =
        prefs.artifacts.map { list -> list.map { PinnedArtifact(it.id, it.title, it.url) } }

    override val canPin: Boolean = true

    /**
     * Pins [url] under [title]. A link that is already pinned (compared after normalising) keeps its
     * tab and position and takes the new title.
     */
    suspend fun pin(title: String, url: String): PinResult {
        val normalized = ArtifactUrls.normalize(url) ?: return PinResult.Refused
        val cleanTitle = title.trim().take(ArtifactUrls.MaxTitleLength)
        if (cleanTitle.isEmpty()) return PinResult.Refused
        var result: PinResult = PinResult.Refused
        prefs.updateArtifacts { list ->
            val at = list.indexOfFirst { ArtifactUrls.normalize(it.url) == normalized }
            if (at >= 0) {
                result = PinResult.Updated(list[at].id)
                list.toMutableList().also { it[at] = list[at].copy(title = cleanTitle) }
            } else {
                val id = newId()
                result = PinResult.Pinned(id)
                list + PinnedArtifactEntry(id, cleanTitle, normalized, clock())
            }
        }
        return result
    }

    override suspend fun unpin(id: String) {
        prefs.updateArtifacts { list -> list.filterNot { it.id == id } }
    }
}
