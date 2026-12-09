package com.mohabfawzy.agentdroid.ui.ai

import com.mohabfawzy.agentdroid.home.seams.OrbController
import com.mohabfawzy.agentdroid.home.seams.SearchOrbController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class OrbSelectionTest {
    @Test
    fun aiOffNeverBuildsClaudesController() {
        var built = 0
        val orb = selectOrb(aiEnabled = false) { built++; error("must not be built while AI is off") }
        assertEquals(0, built)
        assertSame(SearchOrbController, orb)
    }

    @Test
    fun aiOnBuildsItOnce() {
        var built = 0
        val claude = object : OrbController by SearchOrbController {}
        val orb = selectOrb(aiEnabled = true) { built++; claude }
        assertEquals(1, built)
        assertSame(claude, orb)
    }

    @Test
    fun turningAiOnLaterBuildsItThen() {
        var built = 0
        val claude = object : OrbController by SearchOrbController {}
        val factory = { built++; claude as OrbController }
        selectOrb(aiEnabled = false, factory)
        assertEquals(0, built)
        assertSame(claude, selectOrb(aiEnabled = true, factory))
        assertEquals(1, built)
    }
}
