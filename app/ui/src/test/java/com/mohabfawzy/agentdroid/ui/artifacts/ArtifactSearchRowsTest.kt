package com.mohabfawzy.agentdroid.ui.artifacts

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtifactSearchRowsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun artifact(id: String, title: String) =
        PinnedArtifact(id, title, "https://claude.ai/public/artifacts/$id")

    @Test
    fun matchesTitleWordPrefixFirstThenContains() {
        val mybudget = artifact("a", "Mybudget")
        val budgetPlan = artifact("b", "Budget plan")
        val planBudget = artifact("c", "Plan budget")
        assertEquals(
            listOf(budgetPlan, planBudget, mybudget),
            matchArtifacts("bud", listOf(mybudget, budgetPlan, planBudget)),
        )
    }

    @Test
    fun blankQueryMatchesNothing() {
        assertTrue(matchArtifacts("   ", listOf(artifact("a", "Budget"))).isEmpty())
    }

    @Test
    fun matchingIgnoresCaseAndAccents() {
        val resume = artifact("r", "Résumé plan")
        assertEquals(listOf(resume), matchArtifacts("RESUME", listOf(resume)))
    }

    @Test
    fun limitCapsTheRows() {
        val pinned = listOf(artifact("1", "Alpha"), artifact("2", "Beta"), artifact("3", "Gamma"))
        assertEquals(2, matchArtifacts("a", pinned, limit = 2).size)
    }

    @Test
    fun selectionHoldsTheRequestUntilConsumed() {
        val selection = ArtifactSelection()
        assertNull(selection.selected.value)
        selection.select("b")
        assertEquals("b", selection.selected.value)
        selection.consume()
        assertNull(selection.selected.value)
    }

    @Test
    fun tappingARowPicksThatArtifact() {
        var picked: PinnedArtifact? = null
        val pinned = listOf(artifact("a", "Budget plan"))
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                LazyColumn { artifactSearchItems("bud", pinned) { picked = it } }
            }
        }
        rule.onNodeWithTag(artifactRowTag("a")).performClick()
        assertEquals("a", picked?.id)
    }

    @Test
    fun rowShowsTheHostNeverTheFullUrl() {
        val pinned = listOf(artifact("a", "Budget plan"))
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                LazyColumn { artifactSearchItems("bud", pinned) {} }
            }
        }
        rule.onNodeWithTag(artifactRowTag("a")).assertTextEquals("Budget plan", "claude.ai")
        rule.onAllNodesWithText("https://", substring = true).assertCountEquals(0)
    }
}
