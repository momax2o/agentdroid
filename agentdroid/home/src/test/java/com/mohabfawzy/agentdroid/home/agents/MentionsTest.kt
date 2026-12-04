package com.mohabfawzy.agentdroid.home.agents

import com.mohabfawzy.agentdroid.home.seams.AgentStatus
import com.mohabfawzy.agentdroid.home.seams.AgentSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class MentionsTest {
    private fun agent(id: String, name: String) = AgentSummary(id, name, null, AgentStatus.Idle, 0L)

    private val agents = listOf(
        agent("dev-id", "Dev"),
        agent("chief-id", "Chief of Staff"),
        agent("chief2-id", "Chief"),
    )

    @Test
    fun parsesLeadingMention() {
        assertEquals("dev-id" to "ship it", Mentions.parse("@Dev ship it", agents))
    }

    @Test
    fun mentionIsCaseInsensitiveByName() {
        assertEquals("dev-id" to "ship it", Mentions.parse("@dEV ship it", agents))
    }

    @Test
    fun longestNameWins() {
        assertEquals("chief-id" to "plan the week", Mentions.parse("@chief of staff plan the week", agents))
        assertEquals("chief2-id" to "hello", Mentions.parse("@Chief hello", agents))
    }

    @Test
    fun mentionMustEndAtAWordBoundary() {
        assertEquals(null to "@Devious ship it", Mentions.parse("@Devious ship it", agents))
    }

    @Test
    fun mentionAloneLeavesAnEmptyBody() {
        assertEquals("dev-id" to "", Mentions.parse("@Dev", agents))
    }

    @Test
    fun unknownMentionKeepsText() {
        assertEquals(null to "@Nobody do x", Mentions.parse("@Nobody do x", agents))
    }

    @Test
    fun noMentionIsBroadcast() {
        assertEquals(null to "ship it", Mentions.parse("ship it", agents))
    }

    @Test
    fun aMentionInTheMiddleIsNotAddressing() {
        assertEquals(null to "tell @Dev to ship", Mentions.parse("tell @Dev to ship", agents))
    }
}
