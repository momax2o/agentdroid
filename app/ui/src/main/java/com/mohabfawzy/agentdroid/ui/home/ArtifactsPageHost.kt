package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.mohabfawzy.agentdroid.home.artifacts.ArtifactsPage
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSurface
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSelection
import org.koin.compose.koinInject

/**
 * The Artifacts page: reads the [ArtifactSource] and [ArtifactSurface] from Koin and holds Unpin
 * on Home's undo queue. [pageVisible] goes to the surface, so a live surface can stop work when
 * the page is off screen. Koin binds the pinned-artifact source (PrefsArtifactSource) and the
 * surface. A search tap that asks for an artifact is handed over through [ArtifactSelection].
 */
@Composable
fun ArtifactsPageHost(pageVisible: Boolean, modifier: Modifier) {
    val selection = koinInject<ArtifactSelection>()
    val requested by selection.selected.collectAsState()
    ArtifactsPage(
        source = koinInject<ArtifactSource>(),
        surface = koinInject<ArtifactSurface>(),
        queue = LocalUndoQueue.current,
        undoTimeoutMillis = LocalUndoTimeoutMillis.current,
        pageVisible = pageVisible,
        modifier = modifier,
        requestedId = requested,
        onRequestConsumed = selection::consume,
    )
}
