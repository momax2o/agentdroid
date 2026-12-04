package com.mohabfawzy.agentdroid.ai.api

data class SseEvent(val event: String?, val data: String)

/**
 * Line-by-line Server-Sent Events parser. Feed it each line without its line break;
 * a blank line that ends an event with data returns that event, anything else returns null.
 *
 * `event:` sets the type, each `data:` line appends (several are joined with `\n`), one
 * leading space after the colon is dropped, and lines starting with `:` are comments.
 */
class SseParser {
    private var event: String? = null
    private val data = StringBuilder()
    private var hasData = false

    fun feed(line: String): SseEvent? {
        val text = line.removeSuffix("\r")
        if (text.isEmpty()) {
            val dispatched = if (hasData) SseEvent(event, data.toString()) else null
            event = null
            data.setLength(0)
            hasData = false
            return dispatched
        }
        if (text.startsWith(":")) return null

        val colon = text.indexOf(':')
        val field = if (colon < 0) text else text.substring(0, colon)
        val value = if (colon < 0) "" else text.substring(colon + 1).removePrefix(" ")
        when (field) {
            "event" -> event = value
            "data" -> {
                if (hasData) data.append('\n')
                data.append(value)
                hasData = true
            }
        }
        return null
    }
}
