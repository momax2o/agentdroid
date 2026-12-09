package com.mohabfawzy.agentdroid.glass.orb

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class OrbCell { Off, Ring, Core }

/** A square dot grid: `.` off, `o` ring, `R` core. */
class OrbPattern(val rows: List<String>) {
    val size: Int = rows.size

    init {
        require(rows.all { it.length == rows.size }) { "an orb pattern is square" }
    }

    fun cell(row: Int, col: Int): OrbCell = when (rows[row][col]) {
        'R' -> OrbCell.Core
        'o' -> OrbCell.Ring
        else -> OrbCell.Off
    }

    fun count(cell: OrbCell): Int {
        var n = 0
        for (r in 0 until size) for (c in 0 until size) if (cell(r, c) == cell) n++
        return n
    }
}

/**
 * [breakout] marks the dock orb that rises out of the dock: it sits on a near-solid black disc and its
 * core breathes in dim red (see [OrbBreakout]); the other sizes keep the white core.
 */
enum class OrbSize(val pattern: OrbPattern, val defaultDiameter: Dp, val breakout: Boolean = false) {
    /** 7x7, the dock orb. */
    Dock(
        OrbPattern(
            listOf(
                ".ooooo.",
                "ooRRRoo",
                "oRRRRRo",
                "oRRRRRo",
                "oRRRRRo",
                "ooRRRoo",
                ".ooooo.",
            ),
        ),
        72.dp,
    ),

    /** 13x13, the large orb. */
    Large(
        OrbPattern(
            listOf(
                "....ooooo....",
                "...ooooooo...",
                "..ooRRRRRoo..",
                ".ooRRRRRRRoo.",
                "ooRRRRRRRRRoo",
                "ooRRRRRRRRRoo",
                "ooRRRRRRRRRoo",
                "ooRRRRRRRRRoo",
                "ooRRRRRRRRRoo",
                ".ooRRRRRRRoo.",
                "..ooRRRRRoo..",
                "...ooooooo...",
                "....ooooo....",
            ),
        ),
        240.dp,
    ),

    /** 9x9, the break-out dock orb: 96dp, so the extra size adds detail instead of fatter dots. */
    Breakout(
        OrbPattern(
            listOf(
                "...ooo...",
                "..ooooo..",
                ".ooRRRoo.",
                "ooRRRRRoo",
                "ooRRRRRoo",
                "ooRRRRRoo",
                ".ooRRRoo.",
                "..ooooo..",
                "...ooo...",
            ),
        ),
        96.dp,
        breakout = true,
    ),
}
