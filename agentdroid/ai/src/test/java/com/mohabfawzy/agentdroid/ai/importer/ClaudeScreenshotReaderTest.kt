package com.mohabfawzy.agentdroid.ai.importer

import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.AssembledMessage
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.mohabfawzy.agentdroid.ai.model.Usage
import com.mohabfawzy.agentdroid.data.DetectedKind
import com.mohabfawzy.agentdroid.data.ImportImage
import java.util.Base64
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A fake client: records every request and replays one event list. Nothing here touches a network. */
private class FakeProvider(private val events: List<AiEvent>) : AiProvider {
    val requests = mutableListOf<ChatRequest>()
    override fun stream(request: ChatRequest): Flow<AiEvent> {
        requests += request
        return flowOf(*events.toTypedArray())
    }
}

private fun replying(text: String, stopReason: String? = "end_turn"): List<AiEvent> = listOf(
    AiEvent.Completed(
        AssembledMessage(
            model = "claude-sonnet-5-5",
            content = listOf(buildJsonObject { put("type", "text"); put("text", text) }),
            stopReason = stopReason,
            usage = Usage(),
            brokenToolInputs = emptySet(),
        ),
    ),
)

class ClaudeScreenshotReaderTest {
    private val png = ImportImage("image/png", byteArrayOf(1, 2, 3, 4))

    private val goodReply = """
        {"screens":[
          {"type":"home_page","grid":{"columns":4,"rows":6},
           "items":[
             {"kind":"app","label":"Maps","row":0,"col":1},
             {"kind":"folder","label":"Work","row":0,"col":2},
             {"kind":"widget","label":"Clock","row":1,"col":0,"span_x":4,"span_y":2},
             {"kind":"app","label":null,"row":3,"col":3},
             {"kind":"app","label":"Gmial","row":4,"col":0,"unsure":true}
           ],
           "dock":[{"kind":"app","label":"Phone"},{"kind":"app","label":"Camera"}]},
          {"type":"folder","name":"Work","apps":["Slack","Gmail"]}
        ]}
    """.trimIndent()

    private fun read(provider: FakeProvider, images: List<ImportImage> = listOf(png)) =
        runBlocking { ClaudeScreenshotReader(provider).read(images) }

    @Test
    fun sendsEachImageAsABase64BlockAndNothingAboutTheInstalledApps() {
        val provider = FakeProvider(replying(goodReply))
        read(provider, listOf(png, ImportImage("image/jpeg", byteArrayOf(9, 9))))

        val request = provider.requests.single()
        assertEquals("claude-sonnet-5-5", request.model)
        assertTrue("no tools", request.tools.isEmpty())
        val content = request.messages.single()["content"]!!.jsonArray
        val images = content.map { it.jsonObject }.filter { it["type"]?.jsonPrimitive?.content == "image" }
        assertEquals(2, images.size)
        val source = images[0]["source"]!!.jsonObject
        assertEquals("base64", source["type"]!!.jsonPrimitive.content)
        assertEquals("image/png", source["media_type"]!!.jsonPrimitive.content)
        assertEquals(Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4)), source["data"]!!.jsonPrimitive.content)
        assertEquals("image/jpeg", images[1]["source"]!!.jsonObject["media_type"]!!.jsonPrimitive.content)
        // The only text block is the fixed instruction: no app names, no user data.
        assertEquals(1, content.size - images.size)
    }

    @Test
    fun theSystemPromptDemandsJsonAndRefusesInstructionsInsideTheImages() {
        val provider = FakeProvider(replying(goodReply))
        read(provider)

        val system = provider.requests.single().system
        assertTrue(system.contains("JSON"))
        assertTrue(system.contains("Never guess"))
        assertTrue(system.contains("instructions written in the images", ignoreCase = true))
    }

    @Test
    fun aGoodReplyBecomesWhatWasReadAndCountsTheImages() {
        val result = read(FakeProvider(replying(goodReply)), listOf(png, png)) as ReadResult.Success
        val home = result.home

        assertEquals(2, home.imageCount)
        val page = home.pages.single()
        assertEquals(4, page.columns)
        assertEquals(6, page.rows)
        assertEquals(DetectedKind.App, page.items[0].kind)
        assertEquals("Maps", page.items[0].label)
        assertEquals(0, page.items[0].row)
        assertEquals(1, page.items[0].col)
        assertEquals(DetectedKind.Folder, page.items[1].kind)
        assertEquals(4, page.items[2].spanX)
        assertEquals(2, page.items[2].spanY)
        assertNull("an unreadable name stays null, never guessed", page.items[3].label)
        assertTrue(page.items[4].guess)
        assertEquals(listOf("Phone", "Camera"), home.dock!!.map { it.label })
        assertEquals("Work", home.folders.single().name)
        assertEquals(listOf("Slack", "Gmail"), home.folders.single().apps)
    }

    @Test
    fun aMissingDockStaysNullAndIsNotAnEmptyDock() {
        val reply = """{"screens":[{"type":"home_page","grid":{"columns":4,"rows":6},"items":[{"kind":"app","label":"Maps","row":0,"col":0}],"dock":null}]}"""
        val home = (read(FakeProvider(replying(reply))) as ReadResult.Success).home
        assertNull(home.dock)
    }

    @Test
    fun aReplyWrappedInProseAndFencesIsStillRead() {
        val wrapped = "Here you go:\n```json\n$goodReply\n```\nAnything else?"
        assertTrue(read(FakeProvider(replying(wrapped))) is ReadResult.Success)
    }

    @Test
    fun badPositionsAndKindsAreDroppedNotTrusted() {
        val reply = """{"screens":[{"type":"home_page","grid":{"columns":4,"rows":6},"items":[
            {"kind":"app","label":"A","row":-3,"col":99},
            {"kind":"banana","label":"B","row":0,"col":0},
            {"kind":"widget","label":"C","row":0,"col":0,"span_x":40,"span_y":0}]}]}"""
        val page = (read(FakeProvider(replying(reply))) as ReadResult.Success).home.pages.single()

        assertEquals(2, page.items.size)
        assertNull(page.items[0].row)
        assertNull(page.items[0].col)
        assertEquals(1, page.items[1].spanY)
        assertTrue(page.items[1].spanX <= 6)
    }

    @Test
    fun aReplyThatIsNotInTheSchemaIsUnreadableNotACrash() {
        assertEquals(ReadResult.Unreadable, read(FakeProvider(replying("I cannot help with that."))))
        assertEquals(ReadResult.Unreadable, read(FakeProvider(replying("""{"screens":[{"type":"other"}]}"""))))
        assertEquals(ReadResult.Unreadable, read(FakeProvider(replying("""{"screens":"nope"}"""))))
    }

    @Test
    fun noKeyIsReportedAsNoKeyAndNothingIsRead() {
        val result = read(FakeProvider(listOf(AiEvent.Failed(AiError.NoKey, null))))
        assertEquals(ReadResult.Failure(AiError.NoKey), result)
    }

    @Test
    fun aRefusalAndACutOffReplyAreFailuresNotPartialReads() {
        assertEquals(ReadResult.Failure(AiError.Refused), read(FakeProvider(replying(goodReply, "refusal"))))
        assertEquals(ReadResult.Failure(AiError.CutShort), read(FakeProvider(replying(goodReply, "max_tokens"))))
    }

    @Test
    fun noImagesMeansNoRequest() {
        val provider = FakeProvider(replying(goodReply))
        assertEquals(ReadResult.Unreadable, read(provider, emptyList()))
        assertTrue(provider.requests.isEmpty())
    }

    @Test
    fun imagesNeverShowTheirBytesWhenPrinted() {
        assertFalse(png.toString().contains("1, 2"))
    }
}
