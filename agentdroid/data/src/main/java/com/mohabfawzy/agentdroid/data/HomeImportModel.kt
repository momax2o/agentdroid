package com.mohabfawzy.agentdroid.data

/** What a home-screen screenshot showed in one cell. Pure data: no layout decisions are made here. */
enum class DetectedKind { App, Folder, Widget, Shortcut }

/**
 * One thing read from a screenshot. [label] is null when the name could not be read; [row] and [col]
 * (0-based, from the top left of the icon grid) are null when the position could not be read.
 * [guess] is true when the reader was not sure of the name.
 */
data class DetectedItem(
    val kind: DetectedKind,
    val label: String?,
    val row: Int? = null,
    val col: Int? = null,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val guess: Boolean = false,
)

/** One home page: the icon grid's size as read ([columns] and [rows] null when not read) and what is on it. */
data class DetectedPage(val columns: Int?, val rows: Int?, val items: List<DetectedItem>)

/** A folder opened in a screenshot: its name and the app names inside. */
data class DetectedFolder(val name: String, val apps: List<String>)

/**
 * Everything Claude read from the screenshots. [dock] is null when no dock was visible, which is
 * different from an empty dock. [imageCount] is how many images were sent.
 */
data class DetectedHome(
    val pages: List<DetectedPage>,
    val dock: List<DetectedItem>?,
    val folders: List<DetectedFolder>,
    val imageCount: Int,
)

/** One picked screenshot, in memory only. The bytes never appear in [toString]. */
class ImportImage(val mediaType: String, val bytes: ByteArray) {
    override fun toString(): String = "ImportImage($mediaType, ${bytes.size} bytes)"
}
