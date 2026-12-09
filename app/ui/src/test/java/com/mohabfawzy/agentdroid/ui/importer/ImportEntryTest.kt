package com.mohabfawzy.agentdroid.ui.importer

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.data.AgentdroidData
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.ui.home.FakeAgentdroidStore
import com.mohabfawzy.agentdroid.ui.home.edit.HomeSettingsSheet
import com.mohabfawzy.agentdroid.ui.home.edit.SettingsImportTag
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
class ImportEntryTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theHomeSettingsSheetOpensTheImportScreenAndSendsNothingItself() {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                HomeSettingsSheet(
                    prefs = AgentdroidPrefs(FakeAgentdroidStore(AgentdroidData())),
                    openKeyboard = false,
                    onOpenKeyboardChange = {},
                    onAllSettings = {},
                    onDismiss = {},
                )
            }
        }
        rule.waitForIdle()
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        assertNull("opening the sheet starts nothing", shadowOf(app).nextStartedActivity)

        rule.onNodeWithTag(SettingsImportTag).performScrollTo().performClick()

        val started = shadowOf(app).nextStartedActivity
        assertEquals(HomeImportActivity::class.java.name, started.component?.className)
    }
}
