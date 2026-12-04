package com.mohabfawzy.agentdroid.home.agents

import com.mohabfawzy.agentdroid.home.seams.AgentSummary

/** Reads "@Name rest" from the Tell bar. Pure, so it is tested without a screen. */
object Mentions {
    /**
     * Splits a leading "@name" off [text]: "@Dev ship it" gives ("dev-id", "ship it").
     *
     * The match is by agent name, ignoring case, and must end at a space or at the end of the
     * text ("@Devious" is not "@Dev"). When two names both fit, the longer wins, so
     * "@Chief of Staff plan" does not go to an agent called "Chief". Anything else (no mention,
     * an unknown name, a mention in the middle) is left whole with a null ID: it is a broadcast
     * and the text keeps its "@".
     */
    fun parse(text: String, agents: List<AgentSummary>): Pair<String?, String> {
        val trimmed = text.trim()
        if (!trimmed.startsWith('@')) return null to trimmed
        val rest = trimmed.substring(1)
        val match = agents
            .filter { it.name.isNotEmpty() && rest.startsWith(it.name, ignoreCase = true) }
            .filter { rest.length == it.name.length || rest[it.name.length].isWhitespace() }
            .maxByOrNull { it.name.length }
            ?: return null to trimmed
        return match.id to rest.substring(match.name.length).trim()
    }
}
