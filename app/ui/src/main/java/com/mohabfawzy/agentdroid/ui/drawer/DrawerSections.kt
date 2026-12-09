package com.mohabfawzy.agentdroid.ui.drawer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.DrawerView
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R as HomeR
import com.mohabfawzy.agentdroid.home.drawer.AlphabetIndex
import com.mohabfawzy.agentdroid.home.drawer.AlphabetSection
import com.mohabfawzy.agentdroid.home.drawer.LetterScrubber
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.launcher.search.common.grid.GridItem
import de.mm20.launcher2.ui.locals.LocalGridSettings
import kotlinx.coroutines.launch
import kotlin.math.ceil

/** Lazy item key of the For now block (item 0 when there is one). */
const val ForNowKey = "for-now"

/** How many apps the For now row holds. */
private const val ForNowCount = 4

/**
 * Room the list keeps free on its trailing edge (its `contentPadding`) so no icon
 * sits under the scrubber. The list is inset 8dp inside the search column, so
 * 8dp + 44dp clears the 48dp strip. [withTrailingGutter] adds it.
 */
val DrawerScrubberGutter = 44.dp

/** These insets plus [extra] on the trailing edge: the right in Ltr, the left in Rtl. */
fun PaddingValues.withTrailingGutter(extra: Dp = DrawerScrubberGutter): PaddingValues = object : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) =
        this@withTrailingGutter.calculateLeftPadding(layoutDirection) +
            if (layoutDirection == LayoutDirection.Rtl) extra else 0.dp

    override fun calculateRightPadding(layoutDirection: LayoutDirection) =
        this@withTrailingGutter.calculateRightPadding(layoutDirection) +
            if (layoutDirection == LayoutDirection.Ltr) extra else 0.dp

    override fun calculateTopPadding() = this@withTrailingGutter.calculateTopPadding()
    override fun calculateBottomPadding() = this@withTrailingGutter.calculateBottomPadding()
}

/**
 * The drawer when the search is empty, top down: the "FOR NOW" block, then each
 * letter's header and rows of apps (R25). Item 0 is the For now block; it is left
 * out when [forNow] is empty, so build [sections] with `firstItemIndex = 1` or 0
 * to match.
 *
 * Stateless: the caller owns the lists, and the list's trailing `contentPadding`
 * ([withTrailingGutter]) that keeps icons clear of the scrubber. [apps] must be grouped by letter, in the
 * order [sections] were built from (see `AlphabetIndex.sortedForSections`).
 *
 * @param view the owner's drawer view. Grid and Dense draw [itemContent] in `columns` per row
 *   (the caller sizes the icons, see [forDrawerView]); List draws [listContent], one per row.
 *   The For now block is the same row of icons in every view.
 * @param itemContent draws one app as an icon. Upstream's `GridItem` by default; the
 *   `Application` is also the key the item's menu works on.
 * @param listContent draws one app as a list row. Upstream's `ListItem` by default, with at most
 *   one app's details (the long-press menu) open, tracked by [detailsKey] and [onDetailsKey].
 */
fun LazyListScope.DrawerSections(
    forNow: List<SavableSearchable>,
    apps: List<Application>,
    sections: List<AlphabetSection>,
    columns: Int,
    view: DrawerView = DrawerView.Grid,
    detailsKey: String? = null,
    onDetailsKey: (String?) -> Unit = {},
    itemContent: @Composable (SavableSearchable) -> Unit = { item ->
        GridItem(item = item, showLabels = LocalGridSettings.current.showLabels)
    },
    listContent: @Composable (Application) -> Unit = { app -> DrawerListItem(app, detailsKey, onDetailsKey) },
) {
    // The list view is one app per row whatever `columns` says; its sections are built with 1.
    val perRow = if (view == DrawerView.List) 1 else columns.coerceAtLeast(1)

    if (forNow.isNotEmpty()) {
        item(key = ForNowKey, contentType = "for-now") {
            ForNowBlock(forNow.take(ForNowCount), itemContent)
        }
    }

    for (section in sections) {
        val letter = section.letter
        item(key = "letter-$letter", contentType = "letter") {
            SectionLabel(text = letter)
        }
        val count = section.itemRange.last - section.itemRange.first + 1
        val rows = ceil(count / perRow.toFloat()).toInt()
        items(rows, key = { "row-$letter-$it" }, contentType = { "row" }) { row ->
            val from = section.itemRange.first + row * perRow
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
            ) {
                for (column in 0 until perRow) {
                    val index = from + column
                    Box(modifier = Modifier.weight(1f)) {
                        if (index <= section.itemRange.last) {
                            if (view == DrawerView.List) listContent(apps[index]) else itemContent(apps[index])
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForNowBlock(items: List<SavableSearchable>, itemContent: @Composable (SavableSearchable) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val label = stringResource(HomeR.string.drawer_for_now)
    Column {
        SectionLabel(text = remember(label, locale) { label.uppercase(locale) })
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        ) {
            for (item in items) {
                Box(modifier = Modifier.weight(1f)) { itemContent(item) }
            }
            // A short row keeps the cells the width of the rows below.
            for (empty in items.size until ForNowCount) Box(modifier = Modifier.weight(1f))
        }
    }
}

/** A Doto label that TalkBack announces as a heading: it navigates the drawer by these. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = GlassTheme.typography.label,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
            .semantics { heading() },
    )
}

/**
 * The letter scrubber, laid over the drawer's list on the trailing edge (the left
 * edge in right-to-left). Its selected letter follows [state]; a press or drag
 * calls `scrollToItem` on the letter's header.
 *
 * @param contentPadding the list's insets (status bar, search bar), so the strip
 *   stays inside the visible list.
 */
@Composable
fun DrawerScrubberOverlay(
    state: LazyListState,
    sections: List<AlphabetSection>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    if (sections.isEmpty()) return
    val letters = remember(sections) { sections.map { it.letter } }
    // Read the scroll position only here: the strip recomposes when the letter changes.
    val selected by remember(sections) {
        derivedStateOf { AlphabetIndex.letterAt(sections, state.firstVisibleItemIndex) }
    }
    val scope = rememberCoroutineScope()
    // A box with no pointer input: touches outside the strip fall through to the list.
    Box(modifier = modifier.fillMaxSize().padding(contentPadding)) {
        LetterScrubber(
            letters = letters,
            selected = selected,
            onLetter = { letter ->
                sections.firstOrNull { it.letter == letter }?.let { section ->
                    scope.launch { state.scrollToItem(section.headerItemIndex) }
                }
            },
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}
