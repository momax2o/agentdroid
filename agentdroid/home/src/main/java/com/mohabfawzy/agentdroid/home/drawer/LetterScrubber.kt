package com.mohabfawzy.agentdroid.home.drawer

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme

/** The test tag of the strip. */
const val LetterScrubberTag = "letter_scrubber"

/** The scrubber strip is a 48dp target. */
private val StripWidth = 48.dp

/** A letter never gets less than 16dp of height. */
private val MinLetterHeight = 16.dp

/**
 * Large text is capped at 1.2x here: 26 letters at 2x would be 832dp tall. The scrubber is
 * a pointer shortcut hidden from TalkBack, and the letter headers (headings) are
 * the readable, scalable way to navigate.
 */
// 1.0: the real Host Grotesk line is ~1.3x its size, so 16sp at 1.2x overflowed a slot.
private const val MaxFontScale = 1.0f

/**
 * The A-Z strip on the trailing edge of the drawer. Press or drag on a letter to
 * jump: [onLetter] is called when the finger lands on a different letter than the
 * last call. The strip is hidden from TalkBack (R25): the headers are headings.
 *
 * On a strip too short for every letter at 16dp (a phone in landscape) it draws only as many
 * letters as fit, spread evenly, but a finger still reaches every letter: the strip maps the
 * touch across all of them.
 *
 * Set in the Glass text face (Host Grotesk), not Doto, because it is a control
 * (F30): [selected] is bold and the primary text colour, never red.
 *
 * @param letters only the letters that have apps, in display order.
 */
@Composable
fun LetterScrubber(
    letters: List<String>,
    selected: String?,
    onLetter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (letters.isEmpty()) return
    val colors = GlassTheme.colors
    val base = GlassTheme.typography.body
    val plain = remember(base, colors) {
        base.copy(color = colors.dotoText, lineHeight = base.fontSize)
    }
    val chosen = remember(base, colors) {
        base.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold, lineHeight = base.fontSize)
    }
    val density = LocalDensity.current
    val capped = remember(density) {
        if (density.fontScale <= MaxFontScale) density else Density(density.density, MaxFontScale)
    }

    CompositionLocalProvider(LocalDensity provides capped) {
        BoxWithConstraints(
            modifier = modifier
                .width(StripWidth)
                .fillMaxHeight()
                .clipToBounds()
                .testTag(LetterScrubberTag)
                .clearAndSetSemantics {},
        ) {
            // How many letters are drawn: all of them, or what fits at 16dp when the strip is short.
            val shown = remember(letters, maxHeight) {
                val fit = (maxHeight / MinLetterHeight).toInt().coerceAtLeast(1)
                if (fit >= letters.size) letters else List(fit) { letters[it * letters.size / fit] }
            }
            val slot = maxOf(MinLetterHeight, maxHeight / shown.size)
            val slotPx = with(LocalDensity.current) { slot.toPx() }
            // The selected letter, or the drawn one standing in for it when it is not drawn.
            val highlighted = remember(letters, shown, selected) {
                val at = letters.indexOf(selected)
                if (at < 0 || shown.size == letters.size) selected else shown[at * shown.size / letters.size]
            }
            val currentLetters by rememberUpdatedState(letters)
            val currentShownCount by rememberUpdatedState(shown.size)
            val currentOnLetter by rememberUpdatedState(onLetter)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(slotPx) {
                        awaitEachGesture {
                            var last: String? = null
                            fun touch(y: Float) {
                                val list = currentLetters
                                // Across the whole strip, so a short strip still reaches every letter.
                                val at = (y / (slotPx * currentShownCount) * list.size).toInt()
                                val letter = list[at.coerceIn(0, list.lastIndex)]
                                if (letter != last) {
                                    last = letter
                                    currentOnLetter(letter)
                                }
                            }
                            val down = awaitFirstDown()
                            down.consume()
                            touch(down.position.y)
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { change ->
                                    if (change.pressed) {
                                        touch(change.position.y)
                                        change.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
            ) {
                for (letter in shown) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(slot),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = letter,
                            style = if (letter == highlighted) chosen else plain,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
