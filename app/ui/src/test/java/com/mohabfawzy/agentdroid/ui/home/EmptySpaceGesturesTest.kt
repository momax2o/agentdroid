package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.scaffold.homeTapGestures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmptySpaceGesturesTest {
    @get:Rule
    val rule = createComposeRule()

    private var longPresses = 0
    private var doubleTaps = 0
    private var taps = 0

    private fun Modifier.gestures(isEmptyAt: (Offset) -> Boolean = { true }, onLongPress: () -> Unit = { longPresses++ }) =
        homeEmptySpaceGestures(
            isEmptyAt = isEmptyAt,
            onLongPress = onLongPress,
            onDoubleTap = { doubleTaps++ },
            onTap = { taps++ },
        )

    @Test
    fun longPressOnEmptyEntersEdit() {
        lateinit var edit: EditModeController
        var locks = 0
        rule.setContent {
            val scope = rememberCoroutineScope()
            edit = remember { EditModeController(scope, lock = { locks++ }, unlock = {}) }
            Box(Modifier.size(300.dp).testTag("page").gestures(onLongPress = edit::enter))
        }
        rule.onNodeWithTag("page").performTouchInput { longClick(center) }
        rule.runOnIdle {
            assertTrue(edit.active)
            assertEquals(1, locks)
            assertEquals(0, doubleTaps)
            assertEquals(0, taps)
        }
    }

    @Test
    fun longPressOnItemDoesNot() {
        rule.setContent {
            // The top half holds an item: only the bottom half is empty.
            val half = with(LocalDensity.current) { 150.dp.toPx() }
            Box(Modifier.size(300.dp).testTag("page").gestures(isEmptyAt = { it.y >= half }))
        }
        rule.onNodeWithTag("page").performTouchInput { longClick(Offset(centerX, 10f)) }
        rule.runOnIdle { assertEquals(0, longPresses) }
        // The same press on the empty half does reach it.
        rule.onNodeWithTag("page").performTouchInput { longClick(Offset(centerX, height - 10f)) }
        rule.runOnIdle { assertEquals(1, longPresses) }
    }

    @Test
    fun doubleTapOnEmptyCallsLock() {
        rule.setContent {
            Box(Modifier.size(300.dp).testTag("page").gestures())
        }
        rule.onNodeWithTag("page").performTouchInput { doubleClick(center) }
        rule.runOnIdle {
            assertEquals(1, doubleTaps)
            assertEquals(0, longPresses)
            assertEquals(0, taps)
        }
    }

    @Test
    fun tapOnClickableChildIsNotDoubleTap() {
        var clicks = 0
        rule.setContent {
            Box(Modifier.size(300.dp).gestures()) {
                Box(
                    Modifier
                        .size(100.dp)
                        .align(Alignment.Center)
                        .testTag("child")
                        .clickable { clicks++ },
                )
            }
        }
        rule.onNodeWithTag("child").performTouchInput { doubleClick(center) }
        rule.runOnIdle {
            assertEquals(2, clicks)
            assertEquals(0, doubleTaps)
            assertEquals(0, taps)
        }
    }

    /**
     * F7: on the phone the scaffold wraps the home component in its own
     * detectTapGestures, which consumes every down. Home opts out of that
     * detector, so the Final-pass detector below still sees the gesture.
     */
    @Test
    fun detectorFiresUnderTheScaffoldWhenHomeOwnsTaps() {
        var ancestor = 0
        rule.setContent {
            ScaffoldLike(handlesTapGestures = true, onAncestorGesture = { ancestor++ }) {
                Box(Modifier.fillMaxSize().testTag("page").gestures())
            }
        }
        rule.onNodeWithTag("page").performTouchInput { longClick(center) }
        rule.runOnIdle { assertEquals(1, longPresses) }
        rule.onNodeWithTag("page").performTouchInput { doubleClick(center) }
        rule.runOnIdle {
            assertEquals(1, doubleTaps)
            assertEquals("the scaffold's own detector is gone", 0, ancestor)
        }
    }

    /** Why F7 exists: under the scaffold's own detector the gesture never arrives. */
    @Test
    fun scaffoldDetectorStarvesTheDetectorWhenItKeepsTaps() {
        var ancestor = 0
        rule.setContent {
            ScaffoldLike(handlesTapGestures = false, onAncestorGesture = { ancestor++ }) {
                Box(Modifier.fillMaxSize().testTag("page").gestures())
            }
        }
        rule.onNodeWithTag("page").performTouchInput { longClick(center) }
        rule.runOnIdle {
            assertEquals(0, longPresses)
            assertEquals(1, ancestor)
        }
    }

    @Test
    fun homeComponentOwnsItsTaps() {
        val home = HomeComponent()
        assertTrue(home.handlesTapGestures)
        assertFalse(home.showSearchBar)
        assertFalse(home.drawBackground)
        assertTrue(home.hasIme)
    }

    /** The scaffold's home wrapper, through the same modifier the scaffold uses. */
    @Composable
    private fun ScaffoldLike(
        handlesTapGestures: Boolean,
        onAncestorGesture: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        val component = remember(handlesTapGestures) {
            object : ScaffoldComponent() {
                override val handlesTapGestures = handlesTapGestures

                @Composable
                override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
                }
            }
        }
        Box(
            Modifier
                .size(300.dp)
                .homeTapGestures(component, Unit) {
                    detectTapGestures(
                        onDoubleTap = { onAncestorGesture() },
                        onLongPress = { onAncestorGesture() },
                        onTap = {},
                    )
                },
        ) {
            content()
        }
    }
}
