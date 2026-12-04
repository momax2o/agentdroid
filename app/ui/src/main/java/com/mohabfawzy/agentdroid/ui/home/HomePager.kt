package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.glass.controls.GlassIconButton
import com.mohabfawzy.agentdroid.glass.controls.PageDots
import com.mohabfawzy.agentdroid.glass.icons.GlassIcons
import com.mohabfawzy.agentdroid.ui.home.edit.LocalHomeDrag
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.mohabfawzy.agentdroid.home.R as HomeR

/** Test tag of the bottom chrome (fade, page dots, Apps button and dock). */
internal const val HomeChromeTag = "home_chrome"

/** The chrome counts as gone once Agents covers this much of the screen. */
private const val ChromeGoneAt = 0.999f

/** The mockup's `.fade`: 70dp from clear to near-black above the bottom chrome. */
private val FadeHeight = 70.dp
private val FadeColor = Color(0xFF040404).copy(alpha = 0.85f)

/** Home's pager, and what Home asks of it. */
@Stable
class HomePagerController(val pagerState: PagerState) {
    /** Scrolls back to the Home page. */
    suspend fun goHome(homeIndex: Int) {
        pagerState.animateScrollToPage(homeIndex)
    }

    /**
     * How much of page [index] is on screen, 0 to 1. Reads scroll state, so call
     * it only from a draw-phase block (graphicsLayer) or a derivedStateOf.
     */
    fun pageFractionVisible(index: Int): Float {
        val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
        return (1f - abs(position - index)).coerceIn(0f, 1f)
    }
}

@Composable
fun rememberHomePagerController(initialPage: Int, pageCount: () -> Int): HomePagerController {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = pageCount)
    return remember(pagerState) { HomePagerController(pagerState) }
}

/**
 * The pager itself: one page per [pages] entry, keyed by the page's String key
 * (F10: keys must survive state saving), with the neighbours kept composed.
 * The page order follows [LocalLayoutDirection], so right-to-left mirrors it.
 *
 * While an item is dragged (`LocalHomeDrag`) every page is kept composed: the drag's gesture
 * lives on the item's own page, so that page must outlive any number of edge flips (Task 7).
 */
@Composable
fun HomePagerContent(
    pages: List<HomePage>,
    controller: HomePagerController,
    modifier: Modifier = Modifier,
    pageContent: @Composable (page: HomePage) -> Unit,
) {
    val dragging = LocalHomeDrag.current?.dragging == true
    HorizontalPager(
        state = controller.pagerState,
        modifier = modifier.fillMaxSize(),
        beyondViewportPageCount = if (dragging) (pages.size - 1).coerceAtLeast(1) else 1,
        key = { pages[it].ref.key },
    ) { index ->
        pageContent(pages[index])
    }
}

/**
 * Home's root: the pager, then the bottom chrome over it, then the named slots
 * later tasks fill, in this z-order:
 *
 * 1. the pager, inside [pagerHost] (edit mode wraps it; it is told the insets and how much
 *    of the bottom the chrome covers, so its bars stay clear of both)
 * 2. the bottom chrome: fade, page dots with the Apps-and-search button, [dock]
 * 3. [sheetHosts] (Task 6's sheets)
 * 4. [undoHost] (the Undo toast; it is told how far to stay clear of the bottom)
 * 5. [aiOverlay] (Plan 4)
 *
 * The chrome fades out as the Agents page comes into view (alpha in the draw
 * phase) and is left out entirely once Agents fills the screen, so it neither
 * draws nor takes touches nor shows up in semantics there. Pages other than
 * Agents get the chrome's height as bottom padding, so they scroll clear of it.
 */
@Composable
internal fun HomeShell(
    pages: List<HomePage>,
    controller: HomePagerController,
    insets: PaddingValues,
    onOpenDrawer: () -> Unit,
    pageContent: @Composable (page: HomePage, contentPadding: PaddingValues) -> Unit,
    dock: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    pagerHost: @Composable (pager: @Composable () -> Unit, insets: PaddingValues, bottomClearance: Dp) -> Unit =
        { pager, _, _ -> pager() },
    sheetHosts: @Composable BoxScope.() -> Unit = {},
    undoHost: @Composable BoxScope.(bottomClearance: Dp) -> Unit = {},
    aiOverlay: @Composable BoxScope.() -> Unit = {},
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()
    var chromeHeight by remember { mutableIntStateOf(0) }

    val agentsIndex = pages.indexOfFirst { it.ref.kind == PageKind.Agents }
    val chromeGone by remember(controller, agentsIndex) {
        derivedStateOf { agentsIndex >= 0 && controller.pageFractionVisible(agentsIndex) >= ChromeGoneAt }
    }
    val currentPage by remember(controller) { derivedStateOf { controller.pagerState.currentPage } }

    val start = insets.calculateStartPadding(layoutDirection)
    val end = insets.calculateEndPadding(layoutDirection)
    val top = insets.calculateTopPadding()
    val insetBottom = insets.calculateBottomPadding()
    val chromeBottom = max(with(density) { chromeHeight.toDp() }, insetBottom)
    // While editing, the pager sits between the edit bars (which keep clear of the status bar
    // and of the chrome), so the pages need no top or bottom padding of their own.
    val pagePadding =
        if (editing) PaddingValues(start = start, end = end)
        else PaddingValues(start = start, top = top, end = end, bottom = chromeBottom)
    // Agents has no chrome: its Tell bar sits on the system insets (and the keyboard).
    val agentsPadding =
        if (editing) PaddingValues(start = start, end = end)
        else PaddingValues(start = start, top = top, end = end, bottom = insetBottom)

    Box(modifier.fillMaxSize()) {
        // 1. The pager.
        pagerHost({
            HomePagerContent(pages, controller) { page ->
                pageContent(page, if (page.ref.kind == PageKind.Agents) agentsPadding else pagePadding)
            }
        }, insets, chromeBottom)

        // 2. The bottom chrome.
        if (!chromeGone) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .testTag(HomeChromeTag)
                    .onSizeChanged { chromeHeight = it.height }
                    .graphicsLayer {
                        alpha = if (agentsIndex < 0) 1f else 1f - controller.pageFractionVisible(agentsIndex)
                    }
                    .drawBehind {
                        val fade = FadeHeight.toPx()
                        // Drawn above the chrome's own bounds: the fade takes no layout space.
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, FadeColor),
                                startY = -fade,
                                endY = 0f,
                            ),
                            topLeft = Offset(0f, -fade),
                            size = Size(size.width, fade),
                        )
                        drawRect(FadeColor)
                    }
                    .navigationBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    PageDots(
                        pageCount = pages.size,
                        currentPage = currentPage,
                        pageLabels = pages.map { it.label },
                        onSelectPage = { page -> scope.launch { controller.pagerState.animateScrollToPage(page) } },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 56.dp),
                    )
                    GlassIconButton(
                        icon = GlassIcons.Up,
                        contentDescription = stringResource(HomeR.string.home_open_drawer),
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp),
                    )
                }
                dock()
            }
        }

        // 3. Sheet hosts (Task 6).
        sheetHosts()
        // 4. The Undo host: above the dock on every page, so given the chrome's height
        //    (kept from the last time the chrome was on screen, so it also clears the
        //    place of the dock on Agents).
        undoHost(chromeBottom)
        // 5. The AI overlay (Plan 4).
        aiOverlay()
    }
}
