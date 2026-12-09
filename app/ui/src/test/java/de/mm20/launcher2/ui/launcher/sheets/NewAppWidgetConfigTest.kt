package de.mm20.launcher2.ui.launcher.sheets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** What a phone widget picked in the Widgets sheet starts as, so it looks as it does in the stock launcher. */
class NewAppWidgetConfigTest {
    @Test
    fun aNewPhoneWidgetFillsTheCardKeepsItsOwnColoursAndDrawsNoInnerCard() {
        val config = newAppWidgetConfig(widgetId = 42, minHeightDp = 110)
        assertEquals(42, config.widgetId)
        assertEquals(110, config.height)
        assertNull("no fixed width: it fills the card", config.width)
        assertFalse("its own colours, not the launcher's", config.themeColors)
        assertFalse("no card inside the Glass card", config.background)
    }
}
