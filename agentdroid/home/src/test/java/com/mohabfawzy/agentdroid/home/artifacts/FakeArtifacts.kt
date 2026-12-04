package com.mohabfawzy.agentdroid.home.artifacts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSurface
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Test-only [ArtifactSource]: it records every unpin. No fake data ships. */
class FakeArtifactSource(
    initial: List<PinnedArtifact> = emptyList(),
    override val canPin: Boolean = false,
) : ArtifactSource {
    val pinnedFlow = MutableStateFlow(initial)
    val unpins = mutableListOf<String>()
    var failUnpin = false

    override val pinned: Flow<List<PinnedArtifact>> get() = pinnedFlow

    override suspend fun unpin(id: String) {
        unpins += id
        if (failUnpin) error("unpin failed")
    }
}

/** Test-only [ArtifactSurface]: draws the artifact it was given and records what it was told. */
class RecordingSurface : ArtifactSurface {
    val shown = mutableListOf<String>()
    val visibility = mutableListOf<Boolean>()

    @Composable
    override fun Content(artifact: PinnedArtifact, pageVisible: Boolean, modifier: Modifier) {
        shown += artifact.id
        visibility += pageVisible
        Box(modifier.testTag(SurfaceTag)) { BasicText("surface:${artifact.id}") }
    }

    companion object {
        const val SurfaceTag = "test_surface"
    }
}

object TestArtifacts {
    val a = PinnedArtifact("a", "Budget sheet", "https://claude.ai/public/artifacts/abc")
    val b = PinnedArtifact("b", "Trip plan", "https://example.com/trip?token=secret")
    val c = PinnedArtifact("c", "Long titled artifact about the quarterly roadmap", "https://example.org/x")
    val all = listOf(a, b, c)
}
