package com.mohabfawzy.agentdroid.home.seams

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

data class PinnedArtifact(val id: String, val title: String, val url: String)

/** Plan 5 implements this. */
interface ArtifactSource {
    val pinned: Flow<List<PinnedArtifact>>
    val canPin: Boolean
    suspend fun unpin(id: String)
}

/** Nothing pinned, and nothing can be. */
object NoArtifactSource : ArtifactSource {
    override val pinned: Flow<List<PinnedArtifact>> = flowOf(emptyList())
    override val canPin: Boolean = false
    override suspend fun unpin(id: String) = Unit
}

/** Plan 5 draws the live web view. */
interface ArtifactSurface {
    @Composable
    fun Content(artifact: PinnedArtifact, pageVisible: Boolean, modifier: Modifier)
}

/**
 * The default surface: title, host and "Open in browser" (ACTION_VIEW).
 * Plan 3 Task 8 fills the body in place.
 */
object BrowserArtifactSurface : ArtifactSurface {
    @Composable
    override fun Content(artifact: PinnedArtifact, pageVisible: Boolean, modifier: Modifier) {
        Box(modifier)
    }
}
