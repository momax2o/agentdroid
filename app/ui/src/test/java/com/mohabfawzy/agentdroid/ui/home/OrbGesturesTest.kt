package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class OrbGesturesTest {
    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<String>()

    private fun setOrb(parent: Modifier = Modifier) {
        rule.setContent {
            Box(parent) {
                Box(
                    Modifier
                        .size(56.dp)
                        .testTag("orb")
                        .orbGestures(
                            onTap = { events += "tap" },
                            onHoldStart = { events += "start" },
                            onHoldEnd = { events += "end:$it" },
                        ),
                )
            }
        }
    }

    @Test
    fun quickTapCallsOnTap() {
        setOrb()
        rule.onNodeWithTag("orb").performTouchInput { down(center); up() }
        assertEquals(listOf("tap"), events)
    }

    @Test
    fun holdCallsStartThenEndNotCancelled() {
        setOrb()
        rule.onNodeWithTag("orb").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        assertEquals(listOf("start", "end:false"), events)
    }

    @Test
    fun dragDown96dpCancels() {
        setOrb()
        rule.onNodeWithTag("orb").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, 100.dp.toPx()))
            up()
        }
        assertEquals(listOf("start", "end:true"), events)
    }

    @Test
    fun shortDragDownDoesNotCancel() {
        setOrb()
        rule.onNodeWithTag("orb").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, 60.dp.toPx()))
            up()
        }
        assertEquals(listOf("start", "end:false"), events)
    }

    @Test
    fun pointerCancelCancels() {
        setOrb()
        rule.onNodeWithTag("orb").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            cancel()
        }
        assertEquals(listOf("start", "end:true"), events)
    }

    @Test
    fun holdConsumesDragSoParentSeesNothing() {
        val consumedMoves = mutableListOf<Boolean>()
        setOrb(
            Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.type == PointerEventType.Move && "start" in events) {
                            consumedMoves += event.changes.all { it.isConsumed }
                        }
                    }
                }
            },
        )
        rule.onNodeWithTag("orb").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, 20f))
            moveBy(Offset(0f, 20f))
            up()
        }
        assertTrue("the parent should have seen moves", consumedMoves.isNotEmpty())
        assertTrue("every move after the hold started is consumed", consumedMoves.all { it })
    }

    /** F14: the real dock, under a parent that drags. A hold with movement must not move the parent. */
    @Test
    fun holdInTheDockUnderADraggingParentKeepsTheParentStill() {
        var parentDrag by mutableFloatStateOf(0f)
        val log = mutableListOf<String>()
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(
                    Modifier
                        .width(360.dp)
                        .draggable(
                            rememberDraggableState { parentDrag += it },
                            Orientation.Vertical,
                        ),
                ) {
                    HomeDock(
                        cells = DockLayout.arrange(4, aiEnabled = true),
                        orbMode = OrbMode.Idle,
                        orbDescription = "Claude",
                        needsYou = false,
                        breathKey = 0,
                        actions = HomeDockActions(
                            {}, {}, {}, {}, { log += "tap" }, { log += "start" }, { log += "end:$it" },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        slot = { Box(Modifier.size(48.dp)) },
                    )
                }
            }
        }
        rule.onAllNodesWithDescription("Claude")[0].performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, 30f))
            moveBy(Offset(0f, 30f))
            up()
        }
        assertEquals(listOf("start", "end:false"), log)
        assertEquals(0f, parentDrag, 0f)
        assertFalse(log.contains("tap"))
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithDescription(text: String) =
    onAllNodes(androidx.compose.ui.test.hasContentDescription(text))
