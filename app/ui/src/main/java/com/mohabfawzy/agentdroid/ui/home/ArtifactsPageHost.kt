package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mohabfawzy.agentdroid.home.artifacts.ArtifactsPage
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSurface
import org.koin.compose.koinInject

/**
 * The Artifacts page: reads the [ArtifactSource] and [ArtifactSurface] from Koin and holds Unpin
 * on Home's undo queue. [pageVisible] goes to the surface, so a live surface can stop work when
 * the page is off screen. Today Koin binds the "nothing pinned" source and the browser surface,
 * so the page shows its empty state with the honest "Pinning isn't available" line.
 */
@Composable
fun ArtifactsPageHost(pageVisible: Boolean, modifier: Modifier) {
    ArtifactsPage(
        source = koinInject<ArtifactSource>(),
        surface = koinInject<ArtifactSurface>(),
        queue = LocalUndoQueue.current,
        undoTimeoutMillis = LocalUndoTimeoutMillis.current,
        pageVisible = pageVisible,
        modifier = modifier,
    )
}
