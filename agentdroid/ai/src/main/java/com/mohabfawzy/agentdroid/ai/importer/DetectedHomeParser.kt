package com.mohabfawzy.agentdroid.ai.importer

import com.mohabfawzy.agentdroid.data.DetectedFolder
import com.mohabfawzy.agentdroid.data.DetectedHome
import com.mohabfawzy.agentdroid.data.DetectedItem
import com.mohabfawzy.agentdroid.data.DetectedKind
import com.mohabfawzy.agentdroid.data.DetectedPage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Turns Claude's reply into [DetectedHome], trusting nothing: anything outside the schema is dropped
 * (a position out of range becomes "not read", an unknown kind is skipped), never repaired by guessing.
 * Nothing about the reply is logged, and a parse failure carries no text.
 */
internal object DetectedHomeParser {
    private const val MAX_ITEMS_PER_PAGE = 60
    private const val MAX_SPAN = 6
    private const val MAX_POSITION = 30
    private val json = Json { isLenient = true }

    fun parse(reply: String, imageCount: Int): DetectedHome? {
        val root = try {
            val start = reply.indexOf('{')
            val end = reply.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            json.parseToJsonElement(reply.substring(start, end + 1)) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return null

        val screens = (root["screens"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        val pages = mutableListOf<DetectedPage>()
        val folders = mutableListOf<DetectedFolder>()
        var dock: List<DetectedItem>? = null

        for (screen in screens) {
            when (screen.string("type")) {
                "home_page" -> {
                    val grid = screen["grid"] as? JsonObject
                    val items = (screen["items"] as? JsonArray).orEmpty().mapNotNull { item(it, withPosition = true) }.take(MAX_ITEMS_PER_PAGE)
                    pages += DetectedPage(grid?.positive("columns"), grid?.positive("rows"), items)
                    val seenDock = (screen["dock"] as? JsonArray)?.mapNotNull { item(it, withPosition = false) }?.take(MAX_ITEMS_PER_PAGE)
                    if (seenDock != null && seenDock.size >= (dock?.size ?: -1)) dock = seenDock
                }
                "folder" -> {
                    val name = screen.string("name")?.trim().orEmpty()
                    val apps = (screen["apps"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim() }
                        .filter { it.isNotEmpty() }
                    if (name.isNotEmpty() && apps.isNotEmpty()) folders += DetectedFolder(name, apps)
                }
            }
        }
        if (pages.isEmpty() && folders.isEmpty() && dock == null) return null
        return DetectedHome(pages, dock, folders, imageCount)
    }

    private fun item(element: JsonElement, withPosition: Boolean): DetectedItem? {
        val obj = element as? JsonObject ?: return null
        val kind = when (obj.string("kind")) {
            "app" -> DetectedKind.App
            "folder" -> DetectedKind.Folder
            "widget" -> DetectedKind.Widget
            "shortcut" -> DetectedKind.Shortcut
            else -> return null
        }
        val row = if (withPosition) obj.position("row") else null
        val col = if (withPosition) obj.position("col") else null
        return DetectedItem(
            kind = kind,
            label = obj.string("label")?.trim()?.takeIf { it.isNotEmpty() },
            row = row,
            col = col,
            spanX = obj.positive("span_x")?.coerceAtMost(MAX_SPAN) ?: 1,
            spanY = obj.positive("span_y")?.coerceAtMost(MAX_SPAN) ?: 1,
            guess = (obj["unsure"] as? JsonPrimitive)?.booleanOrNull == true,
        )
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.contentOrNull

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull

    private fun JsonObject.positive(key: String): Int? = int(key)?.takeIf { it >= 1 }

    private fun JsonObject.position(key: String): Int? = int(key)?.takeIf { it in 0 until MAX_POSITION }
}
