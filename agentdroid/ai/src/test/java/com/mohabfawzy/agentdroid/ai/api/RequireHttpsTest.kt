package com.mohabfawzy.agentdroid.ai.api

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class RequireHttpsTest {
    @Test
    fun requireHttpsAcceptsHttps() {
        requireHttps("https://api.anthropic.com/v1/messages")
    }

    @Test
    fun requireHttpsRejectsHttp() {
        for (url in listOf("http://api.anthropic.com/v1/messages", "ftp://x", "//api.anthropic.com", "", " https://x", "https:/x")) {
            assertThrows(url, IllegalArgumentException::class.java) { requireHttps(url) }
        }
    }

    @Test
    fun theRefusalDoesNotEchoTheUrl() {
        val error = assertThrows(IllegalArgumentException::class.java) { requireHttps("http://secret-host.example/") }
        assertFalse(error.message.orEmpty().contains("secret-host"))
    }
}
