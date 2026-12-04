package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class FolderTest {
    @get:Rule
    val rule = createComposeRule()

    private fun items(count: Int): List<@Composable () -> Unit> =
        List(count) { i -> { Box(Modifier.size(48.dp).testTag("item_$i")) } }

    @Test
    fun folderIconHasA11yLabel() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                FolderIcon(
                    label = "Work",
                    appCount = 3,
                    previews = items(3),
                    onClick = { clicks++ },
                )
            }
        }
        rule.onNodeWithContentDescription("Folder Work, 3 apps").assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun folderIconWithOneAppUsesTheSingularForm() {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                FolderIcon(label = "Work", appCount = 1, previews = items(1), onClick = {})
            }
        }
        rule.onNodeWithContentDescription("Folder Work, 1 app").assertExists()
    }

    @Test
    fun renameFieldOnlyInEditMode() {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                FolderSheet(
                    label = "Work",
                    editMode = false,
                    onRename = {},
                    onDismiss = {},
                    items = items(2),
                )
            }
        }
        rule.onAllNodesWithTag(FolderRenameTag).assertCountEquals(0)
        rule.onNodeWithText("Work").assertIsDisplayed()
        rule.onNodeWithTag("item_0").assertIsDisplayed()
        rule.onNodeWithTag("item_1").assertIsDisplayed()
    }

    @Test
    fun editModeShowsRenameFieldAndCommitsOnDone() {
        val renamed = mutableListOf<String>()
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                FolderSheet(
                    label = "Work",
                    editMode = true,
                    onRename = { renamed += it },
                    onDismiss = {},
                    items = items(1),
                )
            }
        }
        rule.onNodeWithTag(FolderRenameTag).assertIsDisplayed()
        rule.onNodeWithTag(FolderRenameTag).performTextClearance()
        rule.onNodeWithTag(FolderRenameTag).performTextInput("Play")
        rule.onNodeWithTag(FolderRenameTag).performImeAction()
        rule.runOnIdle { assertEquals(listOf("Play"), renamed) }
    }

    @Test
    fun blankNameIsNotCommitted() {
        val renamed = mutableListOf<String>()
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                FolderSheet("Work", editMode = true, onRename = { renamed += it }, onDismiss = {}, items = items(1))
            }
        }
        rule.onNodeWithTag(FolderRenameTag).performTextClearance()
        rule.onNodeWithTag(FolderRenameTag).performImeAction()
        rule.runOnIdle { assertEquals(emptyList<String>(), renamed) }
    }
}
