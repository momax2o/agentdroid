package com.mohabfawzy.agentdroid.ui.artifacts

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtifactSessionTest {
    private fun signedIn(cookies: String?) = CookieArtifactSession { cookies }.isSignedIn()

    @Test
    fun signedInOnlyWhenTheSessionCookieNameIsPresent() {
        assertTrue(signedIn("a=1; sessionKey=x"))
        assertTrue(signedIn("sessionKey=x"))
        assertTrue(signedIn("a=1;sessionKey=x"))
        assertFalse(signedIn(null))
        assertFalse(signedIn(""))
        assertFalse(signedIn("sessionKeyOld=1"))
        assertFalse(signedIn("a=1; xsessionKey=1"))
    }
}
