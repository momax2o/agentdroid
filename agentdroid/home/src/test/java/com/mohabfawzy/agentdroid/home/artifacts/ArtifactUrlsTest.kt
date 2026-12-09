package com.mohabfawzy.agentdroid.home.artifacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtifactUrlsTest {
    @Test
    fun normalizeLowercasesHostDropsFragmentAndTrailingSlash() {
        assertEquals(
            "https://claude.ai/public/artifacts/abc",
            ArtifactUrls.normalize("https://Claude.AI/public/artifacts/abc/#x"),
        )
    }

    @Test
    fun normalizeRefusesNonHttpsAndCredentials() {
        assertNull(ArtifactUrls.normalize("http://claude.ai/x"))
        assertNull(ArtifactUrls.normalize("javascript:alert(1)"))
        assertNull(ArtifactUrls.normalize("https://u@claude.ai/x"))
        assertNull(ArtifactUrls.normalize("https://claude.ai\\evil.com/x"))
    }

    @Test
    fun firstHttpsLinkFindsTheLinkInsideSharedText() {
        assertEquals(
            "https://claude.ai/public/artifacts/abc",
            ArtifactUrls.firstHttpsLink(
                "Check out this artifact I made: https://claude.ai/public/artifacts/abc (via Claude)",
            ),
        )
        assertEquals("https://claude.ai/x", ArtifactUrls.firstHttpsLink("see https://claude.ai/x."))
        assertEquals("https://claude.ai/x", ArtifactUrls.firstHttpsLink("(https://claude.ai/x),"))
        assertNull(ArtifactUrls.firstHttpsLink("no link here"))
    }

    @Test
    fun titleFallsBackSubjectThenLeadingTextThenHost() {
        val url = "https://claude.ai/public/artifacts/abc"
        assertEquals("Budget", ArtifactUrls.titleFrom("Budget", "anything $url", url))
        assertEquals(
            "Check out this",
            ArtifactUrls.titleFrom(null, "Check out this: $url", url),
        )
        assertEquals("claude.ai", ArtifactUrls.titleFrom(" ", url, url))
    }

    @Test
    fun isClaudeHostAcceptsOnlyClaudeHosts() {
        assertTrue(ArtifactUrls.isClaudeHost("claude.ai"))
        assertTrue(ArtifactUrls.isClaudeHost("Www.Claude.AI"))
        assertTrue(ArtifactUrls.isClaudeHost("abc.claudeusercontent.com"))
        assertTrue(ArtifactUrls.isClaudeHost("x.anthropic.com"))
        assertTrue(ArtifactUrls.isClaudeHost("foo.claude.site"))
        assertFalse(ArtifactUrls.isClaudeHost("evil-claude.ai"))
        assertFalse(ArtifactUrls.isClaudeHost("claude.ai.evil.com"))
    }
}
