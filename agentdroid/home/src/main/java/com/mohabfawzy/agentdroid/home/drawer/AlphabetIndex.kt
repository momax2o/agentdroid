package com.mohabfawzy.agentdroid.home.drawer

import java.text.Normalizer
import java.util.Locale
import kotlin.math.ceil

/**
 * One letter of the drawer's A-Z list.
 *
 * @property headerItemIndex where the letter header sits among the lazy list's items.
 * @property itemRange which entries of the input list belong here.
 */
data class AlphabetSection(
    val letter: String,
    val headerItemIndex: Int,
    val itemRange: IntRange,
)

/** Groups app labels under their first letter. Pure: no Android, no state. */
object AlphabetIndex {
    /** The section for anything that is not a letter. */
    const val Other = "#"

    /**
     * The first letter of [label], accents stripped, upper case. Anything that
     * is not a letter (digits, symbols, blank) is [Other]. A letter from another
     * script keeps its own letter, so an Arabic app lands under its Arabic letter.
     */
    fun key(label: String): String {
        val first = label.trimStart().codePointAtOrNull() ?: return Other
        // NFD splits "É" into "E" and a combining accent; keep the base letter only.
        val base = Normalizer.normalize(String(Character.toChars(first)), Normalizer.Form.NFD)
            .let { if (it.isEmpty()) first else it.codePointAt(0) }
        if (!Character.isLetter(base)) return Other
        val upper = String(Character.toChars(base)).uppercase(Locale.ROOT)
        // "ß" becomes "SS": a section is one letter.
        return String(Character.toChars(upper.codePointAt(0)))
    }

    /**
     * Puts the entries with the same [key] next to each other, keeping the
     * given order inside a letter. [build] needs its input grouped this way.
     */
    fun <T> sortedForSections(items: List<T>, label: (T) -> String): List<T> =
        items.map { key(label(it)) to it }.sortedBy { it.first }.map { it.second }

    /**
     * The sections of [labels], in input order with [Other] moved last. Each
     * section is a header item followed by `ceil(n / columns)` row items, and the
     * first header sits at [firstItemIndex] (1 when a For now block comes first).
     *
     * [labels] must be grouped by [key] (see [sortedForSections]).
     */
    fun build(labels: List<String>, columns: Int, firstItemIndex: Int): List<AlphabetSection> {
        val perRow = columns.coerceAtLeast(1)
        val runs = ArrayList<Pair<String, IntRange>>()
        var start = 0
        while (start < labels.size) {
            val letter = key(labels[start])
            var end = start
            while (end + 1 < labels.size && key(labels[end + 1]) == letter) end++
            require(runs.none { it.first == letter }) { "labels are not grouped: $letter appears twice" }
            runs += letter to (start..end)
            start = end + 1
        }
        val ordered = runs.filter { it.first != Other } + runs.filter { it.first == Other }

        var next = firstItemIndex
        return ordered.map { (letter, range) ->
            val rows = ceil((range.last - range.first + 1) / perRow.toFloat()).toInt()
            AlphabetSection(letter, headerItemIndex = next, itemRange = range).also {
                next += 1 + rows
            }
        }
    }

    /**
     * The letter whose section holds list item [itemIndex]: the last header at or
     * before it. Null before the first header (the For now block).
     */
    fun letterAt(sections: List<AlphabetSection>, itemIndex: Int): String? =
        sections.lastOrNull { it.headerItemIndex <= itemIndex }?.letter

    private fun String.codePointAtOrNull(): Int? = if (isEmpty()) null else codePointAt(0)
}
