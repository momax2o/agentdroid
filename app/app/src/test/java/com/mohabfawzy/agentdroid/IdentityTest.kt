package com.mohabfawzy.agentdroid

import de.mm20.launcher2.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityTest {
    @Test
    fun applicationIdIsAgentdroid() {
        assertTrue(BuildConfig.APPLICATION_ID.startsWith("com.mohabfawzy.agentdroid"))
    }

    @Test
    fun applicationIdMatchesBuildTypeExactly() {
        val expected = when (BuildConfig.BUILD_TYPE) {
            "debug" -> "com.mohabfawzy.agentdroid.debug"
            "release" -> "com.mohabfawzy.agentdroid"
            "benchmark" -> "com.mohabfawzy.agentdroid.benchmark"
            else -> error("Unexpected build type ${BuildConfig.BUILD_TYPE}")
        }
        assertEquals(expected, BuildConfig.APPLICATION_ID)
    }

    @Test
    fun versionIsPoc() {
        assertEquals("0.1.0", BuildConfig.VERSION_NAME.substringBefore('-'))
        assertEquals(1, BuildConfig.VERSION_CODE)
    }
}
