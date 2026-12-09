package de.mm20.launcher2.ui.settings.about

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class MadeByCategoryTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = shadowOf(ApplicationProvider.getApplicationContext<Application>())

    @Test
    fun showsNameAndEmail() {
        rule.setContent { MadeByCategory() }
        rule.onNodeWithText("Made by Mohab Fawzy").assertIsDisplayed()
        rule.onNodeWithText("Agentdroid").assertIsDisplayed()
        rule.onNodeWithText("Email").assertIsDisplayed()
        rule.onNodeWithText("hello@fawzyismail.com").assertIsDisplayed()
        rule.onAllNodesWithText("ko-fi.com/mohabfismail").assertCountEquals(0)
    }

    @Test
    fun supportShowsSponsorMeNotUpstream() {
        rule.setContent { SupportCategory() }
        rule.onNodeWithText("Sponsor me").assertIsDisplayed()
        rule.onNodeWithText("ko-fi.com/mohabfismail").assertIsDisplayed()
        rule.onAllNodesWithText("GitHub Sponsors").assertCountEquals(0)
    }

    @Test
    fun emailOpensSendTo() {
        rule.setContent { MadeByCategory() }
        rule.onNodeWithText("Email").performClick()
        val intent = app.nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("mailto:hello@fawzyismail.com", intent.data.toString())
    }

    @Test
    fun sponsorMeOpensKofi() {
        rule.setContent { SupportCategory() }
        rule.onNodeWithText("Sponsor me").performClick()
        val intent = app.nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://ko-fi.com/mohabfismail", intent.data.toString())
    }

    @Test
    fun madeByRowIsNotClickable() {
        rule.setContent { MadeByCategory() }
        rule.onNodeWithText("Made by Mohab Fawzy").performClick()
        assertNull(app.nextStartedActivity)
    }
}
