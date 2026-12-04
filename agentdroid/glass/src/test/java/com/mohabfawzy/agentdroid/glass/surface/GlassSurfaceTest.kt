package com.mohabfawzy.agentdroid.glass.surface

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GlassSurfaceTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun glassCardClickHasLabel() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassCard(
                    onClick = { clicks++ },
                    onClickLabel = "Open",
                    modifier = Modifier.testTag("card"),
                ) { Box(Modifier.size(40.dp)) }
            }
        }
        val node = rule.onNodeWithTag("card")
        node.performClick()
        assertEquals(1, clicks)
        val label = node.fetchSemanticsNode().config[SemanticsActions.OnClick].label
        assertEquals("Open", label)
    }

    @Test
    fun glassCardWithoutClickIsNotClickable() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassCard(modifier = Modifier.testTag("card")) { Box(Modifier.size(40.dp)) }
            }
        }
        val config = rule.onNodeWithTag("card").fetchSemanticsNode().config
        assertFalse(config.contains(SemanticsActions.OnClick))
        assertTrue(rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun dismissibleHandleIsA48dpButton() {
        var dismissed = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                SheetHandle(onDismissRequest = { dismissed++ })
            }
        }
        val handle = rule.onNodeWithContentDescription("Close")
        handle.assertWidthIsAtLeast(48.dp)
        handle.assertHeightIsAtLeast(48.dp)
        handle.assertIsEnabled()
        val role = handle.fetchSemanticsNode().config[SemanticsProperties.Role]
        assertEquals(androidx.compose.ui.semantics.Role.Button, role)
        handle.performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun decorativeHandleHasNoAction() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                SheetHandle(onDismissRequest = null, modifier = Modifier.testTag("handle"))
            }
        }
        assertTrue(rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun sheetPutsHandleBeforeContent() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                GlassSheet(onDismissRequest = {}) {
                    Box(Modifier.size(40.dp).testTag("content"))
                }
            }
        }
        val handleTop = rule.onNode(hasContentDescription("Close")).fetchSemanticsNode().boundsInRoot.top
        val contentTop = rule.onNodeWithTag("content").fetchSemanticsNode().boundsInRoot.top
        assertTrue("handle $handleTop must sit above content $contentTop", handleTop < contentTop)
    }

    @Test
    fun iconTileDefaultsTo64dp() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                IconTile(modifier = Modifier.testTag("tile")) { Box(Modifier.size(10.dp)) }
            }
        }
        rule.onNodeWithTag("tile").assertWidthIsEqualTo(64.dp)
        rule.onNodeWithTag("tile").assertHeightIsEqualTo(64.dp)
    }
}
