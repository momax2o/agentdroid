package com.mohabfawzy.agentdroid.glass.gallery

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassGalleryTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test(timeout = 20_000)
    fun galleryRendersEverySection() {
        composeTestRule.setContent { GlassGallery() }
        for (text in listOf("Doto", "Host Grotesk", "Primary", "Secondary", "Danger")) {
            composeTestRule.onNodeWithText(text).assertExists()
        }
        composeTestRule.onNodeWithContentDescription("Close").assertExists()
        // Two sizes, each with needsYou on and off.
        composeTestRule.onAllNodesWithContentDescription("Orb").assertCountEquals(4)
    }
}
