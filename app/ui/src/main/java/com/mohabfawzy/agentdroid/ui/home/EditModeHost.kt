package com.mohabfawzy.agentdroid.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassMotion
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.ui.EditBottomBar
import com.mohabfawzy.agentdroid.home.ui.EditTopBar
import com.mohabfawzy.agentdroid.ui.home.edit.DragLayer
import com.mohabfawzy.agentdroid.ui.home.edit.HomeDragState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.mohabfawzy.agentdroid.home.R as HomeR

/**
 * Whether Home is being edited. Entering locks the scaffold (no drawer, no
 * gestures, search bar hidden); leaving unlocks it. [lock] and [unlock] are the
 * scaffold's `lock(hideSearchBar = true)` / `unlock()`, which suspend, so they
 * run in [scope].
 */
@Stable
class EditModeController(
    private val scope: CoroutineScope,
    private val lock: suspend () -> Unit,
    private val unlock: suspend () -> Unit,
    initiallyActive: Boolean = false,
) {
    var active: Boolean by mutableStateOf(initiallyActive)
        private set

    init {
        // Restored while editing: lock again. The scaffold saves its own lock, so this is
        // normally a repeat, but it keeps the two in step whatever the scaffold restored.
        if (initiallyActive) scope.launch { lock() }
    }

    fun enter() {
        if (active) return
        active = true
        scope.launch { lock() }
    }

    fun exit() {
        if (!active) return
        active = false
        scope.launch { unlock() }
    }
}

/**
 * An [EditModeController] that survives recreation (font scale, dark mode, locale): it
 * saves [EditModeController.active] and, when it comes back active, locks the scaffold
 * again, so edit chrome, Back handling and the scaffold's saved lock always agree.
 */
@Composable
fun rememberEditModeController(
    scope: CoroutineScope,
    lock: suspend () -> Unit,
    unlock: suspend () -> Unit,
): EditModeController {
    val currentLock by rememberUpdatedState(lock)
    val currentUnlock by rememberUpdatedState(unlock)
    return rememberSaveable(
        saver = Saver<EditModeController, Boolean>(
            save = { it.active },
            restore = {
                EditModeController(scope, { currentLock() }, { currentUnlock() }, initiallyActive = it)
            },
        ),
    ) {
        EditModeController(scope, { currentLock() }, { currentUnlock() })
    }
}

/**
 * Where the Undo toast sits: above the edit bottom bar and its hint while editing (the
 * bar's measured height already includes Home's own chrome clearance), else above Home's chrome.
 */
internal fun undoClearance(editing: Boolean, editBarHeight: Dp, chromeBottom: Dp): Dp =
    if (editing && editBarHeight > 0.dp) editBarHeight else chromeBottom

/** The pager's scale in edit mode: Home shrinks so you can see what you are changing. */
internal const val EditPagerScale = 0.86f

private val EditPagerShape = RoundedCornerShape(28.dp)

/** The mockup's `.shrunk` outline: 1dp, white at 18%. */
private val EditPagerOutline = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))

/**
 * Edit mode around Home's pager: [content] (the pager) shrinks, and the edit chrome
 * appears around it. Stateful wrapper over [EditModeContent] for [controller].
 *
 * The four bottom-bar lambdas are the seams for the sheets (Widgets, Pages, Settings,
 * Wallpaper). [drag] is Home's drag and drop (Task 7): while an item is dragged the top bar
 * is its remove zone, and the [DragLayer] draws the lifted item. [insets] and
 * [bottomClearance] keep the bars clear of the status bar and of Home's own bottom chrome
 * (dots and dock).
 */
@Composable
fun EditModeHost(
    controller: EditModeController,
    modifier: Modifier = Modifier,
    onWallpaper: () -> Unit = {},
    onWidgets: () -> Unit = {},
    onPages: () -> Unit = {},
    onSettings: () -> Unit = {},
    removeZoneActive: Boolean = false,
    drag: HomeDragState? = null,
    insets: PaddingValues = PaddingValues(0.dp),
    bottomClearance: Dp = 0.dp,
    onBottomBarHeight: (Dp) -> Unit = {},
    content: @Composable () -> Unit,
) {
    EditModeContent(
        active = controller.active,
        onDone = controller::exit,
        removeZoneActive = removeZoneActive,
        drag = drag,
        onWallpaper = onWallpaper,
        onWidgets = onWidgets,
        onPages = onPages,
        onSettings = onSettings,
        modifier = modifier,
        insets = insets,
        bottomClearance = bottomClearance,
        onBottomBarHeight = onBottomBarHeight,
        pager = content,
    )
}

/**
 * The edit-mode layout, free of the controller: the top bar, the pager in the space
 * between (drawn at 0.86 with a 28dp clip and a 1dp outline while [active]), then the
 * bottom bar and its hint, then [bottomClearance] for Home's own chrome.
 *
 * Back leaves edit mode through [onDone]. In launcher mode the home button reaches
 * the same handler: while the scaffold is locked, `LauncherScaffold` forwards it to
 * `onBackPressedDispatcher` (R30), and `finishOnBack = true` keeps the scaffold's own
 * predictive-back handler off Home, so this one is the only one.
 *
 * The pager stays at one place in the tree, so its pages keep their state when edit
 * mode comes and goes. The scale is read only in the layer block, so animating it
 * recomposes nothing; the shape and outline are constants.
 *
 * **Dragging ([drag]):** the top bar turns into the remove zone while an item is lifted
 * ([removeZoneActive] forces it too), and registers as the Remove target; the pager registers
 * its drawn (shrunk) bounds, for the page under the finger and the edge flip. The [DragLayer]
 * sits over everything here, and while a drag is live this whole layout is raised above its
 * siblings (Home's bottom chrome), so an item dragged from or to the dock is drawn over it.
 */
@Composable
internal fun EditModeContent(
    active: Boolean,
    onDone: () -> Unit,
    removeZoneActive: Boolean,
    onWallpaper: () -> Unit,
    onWidgets: () -> Unit,
    onPages: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    drag: HomeDragState? = null,
    insets: PaddingValues = PaddingValues(0.dp),
    bottomClearance: Dp = 0.dp,
    onBottomBarHeight: (Dp) -> Unit = {},
    pager: @Composable () -> Unit,
) {
    BackHandler(enabled = active, onBack = onDone)
    val dragging = drag?.dragging == true

    val reduceMotion = GlassTheme.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (active) EditPagerScale else 1f,
        animationSpec = GlassMotion.spatial(reduceMotion),
        label = "editPagerScale",
    )

    Box(modifier.fillMaxSize().zIndex(if (dragging) 1f else 0f)) {
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = active,
                enter = expandVertically(GlassMotion.spatial(reduceMotion)) + fadeIn(GlassMotion.fade(reduceMotion)),
                exit = shrinkVertically(GlassMotion.spatial(reduceMotion)) + fadeOut(GlassMotion.fade(reduceMotion)),
            ) {
                EditTopBar(
                    onDone = onDone,
                    removeZoneActive = removeZoneActive || dragging,
                    // The status bar above the bar is part of the zone: a generous target.
                    modifier = Modifier
                        .then(if (drag != null) Modifier.onPlaced { drag.removeZone = it } else Modifier)
                        .padding(top = insets.calculateTopPadding()),
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = scale
                            scaleX = s
                            scaleY = s
                            shape = EditPagerShape
                            clip = s < 1f
                        }
                        .then(if (drag != null) Modifier.onPlaced { drag.pager = it } else Modifier)
                        .then(if (active) Modifier.border(EditPagerOutline, EditPagerShape) else Modifier),
                ) {
                    pager()
                }
            }

            AnimatedVisibility(
                visible = active,
                enter = expandVertically(GlassMotion.spatial(reduceMotion)) + fadeIn(GlassMotion.fade(reduceMotion)),
                exit = shrinkVertically(GlassMotion.spatial(reduceMotion)) + fadeOut(GlassMotion.fade(reduceMotion)),
            ) {
                val density = LocalDensity.current
                Column(
                    Modifier
                        .onSizeChanged { onBottomBarHeight(with(density) { it.height.toDp() }) }
                        .padding(bottom = bottomClearance),
                ) {
                    EditBottomBar(
                        onWallpaper = onWallpaper,
                        onWidgets = onWidgets,
                        onPages = onPages,
                        onSettings = onSettings,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    BasicText(
                        text = stringResource(HomeR.string.home_edit_hint),
                        style = GlassTheme.typography.meta.copy(
                            color = GlassTheme.colors.textSecondary,
                            textAlign = TextAlign.Center,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (active && drag != null) DragLayer(drag)
    }
}
