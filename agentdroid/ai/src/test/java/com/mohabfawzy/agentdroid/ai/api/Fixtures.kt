package com.mohabfawzy.agentdroid.ai.api

/** Loads a recorded stream from `src/test/resources/sse` and runs it through the parser and decoder. */
internal object Fixtures {
    fun lines(name: String): List<String> {
        val stream = Fixtures::class.java.getResourceAsStream("/sse/$name.sse")
            ?: error("missing fixture $name")
        return stream.use { it.readBytes().decodeToString().split("\n") }
    }

    fun sseEvents(name: String): List<SseEvent> {
        val parser = SseParser()
        return lines(name).mapNotNull { parser.feed(it) }
    }

    fun events(name: String): List<StreamEvent> = sseEvents(name).map(StreamEventDecoder::decode)

    /** Feeds every event of the fixture to a fresh assembler; returns it with the text deltas it reported. */
    fun assemble(name: String): Pair<MessageAssembler, List<String>> {
        val assembler = MessageAssembler()
        val deltas = events(name).mapNotNull(assembler::accept)
        return assembler to deltas
    }
}
