package com.mohabfawzy.agentdroid.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5a F3: a held action commits only while Home is resumed and the keyguard is unlocked. */
class HomeCanCommitTest {
    @Test
    fun commitsOnlyWhenResumedAndUnlocked() {
        assertTrue(homeCanCommit(resumed = true, keyguardLocked = false))
        assertFalse(homeCanCommit(resumed = false, keyguardLocked = false))
        assertFalse(homeCanCommit(resumed = true, keyguardLocked = true))
        assertFalse(homeCanCommit(resumed = false, keyguardLocked = true))
    }
}
