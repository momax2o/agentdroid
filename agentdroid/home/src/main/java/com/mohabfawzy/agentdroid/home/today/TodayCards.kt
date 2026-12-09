package com.mohabfawzy.agentdroid.home.today

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.controls.GlassButton
import com.mohabfawzy.agentdroid.glass.controls.GlassButtonStyle
import com.mohabfawzy.agentdroid.glass.controls.NeedsYouBadge
import com.mohabfawzy.agentdroid.glass.surface.GlassCard
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.seams.WaitingItem
import com.mohabfawzy.agentdroid.home.seams.WaitingSnapshot
import java.time.LocalTime

// ---------------------------------------------------------------------------------------------
// Greeting
// ---------------------------------------------------------------------------------------------

internal enum class ChipKind { Waiting, Free }

internal data class ChipSpan(val kind: ChipKind, val start: Int, val end: Int)

/** The greeting as plain text, plus where its two chips sit in it. */
internal data class GreetingRendering(val text: String, val chips: List<ChipSpan>)

private const val NoBreakSpace = ' '

// Private-use markers that fence a chip's text while the sentence is formatted.
private const val WaitingOpen = ''
private const val WaitingClose = ''
private const val FreeOpen = ''
private const val FreeClose = ''

private fun fenced(open: Char, close: Char, text: String) = "$open$NoBreakSpace$text$NoBreakSpace$close"

/**
 * "Morning. 4 things need you, and you're free 10-2." The waiting count and the free
 * time are chips: [GreetingRendering.chips] says where they sit.
 */
internal fun renderGreeting(model: GreetingModel, is24h: Boolean, res: Resources): GreetingRendering {
    val salutation = res.getString(
        when (model.salutation) {
            Salutation.Morning -> R.string.home_greeting_morning
            Salutation.Afternoon -> R.string.home_greeting_afternoon
            Salutation.Evening -> R.string.home_greeting_evening
            Salutation.Night -> R.string.home_greeting_night
        },
    )
    val clauses = model.clauses.map { clause ->
        when (clause) {
            is DayClause.Waiting -> {
                val count = res.getQuantityString(R.plurals.home_waiting_count, clause.count, clause.count)
                res.getQuantityString(
                    R.plurals.home_greeting_waiting,
                    clause.count,
                    fenced(WaitingOpen, WaitingClose, count),
                )
            }
            is DayClause.Free -> res.getString(
                R.string.home_greeting_free,
                fenced(FreeOpen, FreeClose, TimeText.compactRange(clause.from, clause.to, is24h)),
            )
            is DayClause.Next -> res.getString(
                R.string.home_greeting_next,
                clause.title,
                TimeText.time(clause.at, is24h),
            )
            is DayClause.Now -> res.getString(
                R.string.home_greeting_now,
                clause.title,
                TimeText.time(clause.until, is24h),
            )
            DayClause.Clear -> res.getString(R.string.home_greeting_clear)
        }
    }
    // The first clause starts a sentence after "Evening." (clauses are lowercase so
    // they can also follow ", and"). Scripts without case, like Arabic, are unchanged.
    val locale = res.configuration.locales[0]
    val first = clauses[0].replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    val raw = if (clauses.size >= 2) {
        res.getString(R.string.home_greeting_two, salutation, first, clauses[1])
    } else {
        res.getString(R.string.home_greeting_one, salutation, first)
    }
    return unfence(raw)
}

private fun unfence(raw: String): GreetingRendering {
    val out = StringBuilder(raw.length)
    val chips = ArrayList<ChipSpan>(2)
    var openAt = -1
    var kind = ChipKind.Waiting
    for (c in raw) {
        when (c) {
            WaitingOpen, FreeOpen -> {
                openAt = out.length
                kind = if (c == WaitingOpen) ChipKind.Waiting else ChipKind.Free
            }
            WaitingClose, FreeClose -> if (openAt >= 0) {
                chips += ChipSpan(kind, openAt, out.length)
                openAt = -1
            }
            else -> out.append(c)
        }
    }
    return GreetingRendering(out.toString(), chips)
}

/** A chip's outline in the text layout, found once per layout. */
internal class ChipPath(val kind: ChipKind, val path: Path)

internal fun chipPaths(layout: TextLayoutResult, chips: List<ChipSpan>): Array<ChipPath> =
    Array(chips.size) { i -> ChipPath(chips[i].kind, layout.getPathForRange(chips[i].start, chips[i].end)) }

/**
 * Today's greeting, 24sp, with the waiting count as a red chip (black bold text) and
 * the free time as a soft outlined chip.
 *
 * With [onOpenWaiting] the whole line is one button, at least 48dp tall, that opens what
 * is waiting (R13); without it the line is plain text. The text wraps at any font
 * scale: it has no line limit and never ellipsizes. [staleMinutes] adds a meta line
 * "updated 12 min ago" below it.
 *
 * The chips are drawn behind the text from the layout's `getPathForRange` paths, which
 * are found once per layout; the draw itself allocates nothing.
 */
@Composable
fun GreetingLine(
    model: GreetingModel,
    is24h: Boolean,
    staleMinutes: Int?,
    onOpenWaiting: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = GlassTheme.colors
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    val rendering = remember(model, is24h, resources, configuration) { renderGreeting(model, is24h, resources) }
    val annotated = remember(rendering, colors) {
        buildAnnotatedString {
            append(rendering.text)
            for (chip in rendering.chips) {
                if (chip.kind == ChipKind.Waiting) {
                    addStyle(
                        SpanStyle(color = colors.onNeedsYou, fontWeight = FontWeight.Bold),
                        chip.start,
                        chip.end,
                    )
                }
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // The layout lags the text by a frame: only use one that was laid out for this very text.
    val current = layout?.takeIf { it.layoutInput.text.text == rendering.text }
    val paths = remember(current, rendering) { current?.let { chipPaths(it, rendering.chips) } }

    val density = LocalDensity.current
    val fill = remember(density, colors) {
        Paint().apply {
            isAntiAlias = true
            style = PaintingStyle.Fill
            color = colors.needsYou
            pathEffect = PathEffect.cornerPathEffect(with(density) { 8.dp.toPx() })
        }
    }
    val outline = remember(density, colors) {
        Paint().apply {
            isAntiAlias = true
            style = PaintingStyle.Stroke
            strokeWidth = with(density) { 1.dp.toPx() }
            color = colors.outlineStrong
            pathEffect = PathEffect.cornerPathEffect(with(density) { 8.dp.toPx() })
        }
    }

    val openLabel = stringResource(R.string.home_waiting_open)
    Column(modifier) {
        val textModifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (onOpenWaiting != null) GlassTheme.spacing.touchTarget else 0.dp)
            .let {
                if (onOpenWaiting != null) {
                    it.clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpenWaiting)
                } else {
                    it
                }
            }
        Box(textModifier, contentAlignment = Alignment.CenterStart) {
            BasicText(
                text = annotated,
                style = GlassTheme.typography.greeting,
                onTextLayout = { layout = it },
                modifier = Modifier.drawBehind {
                    val chipPaths = paths ?: return@drawBehind
                    drawIntoCanvas { canvas ->
                        for (i in chipPaths.indices) {
                            val chip = chipPaths[i]
                            canvas.drawPath(chip.path, if (chip.kind == ChipKind.Waiting) fill else outline)
                        }
                    }
                },
            )
        }
        if (staleMinutes != null) {
            BasicText(
                text = LocalResources.current.getQuantityString(R.plurals.home_waiting_stale, staleMinutes, staleMinutes),
                style = GlassTheme.typography.meta,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Timeline
// ---------------------------------------------------------------------------------------------

private val TrackHeight = 16.dp
private val DotColor = Color.White.copy(alpha = 0.10f)
private val TimelineHours = intArrayOf(8, 12, 16, 20)

/** Everything the track draws, built once per size in `drawWithCache`. */
private class TrackGeometry(
    val width: Float,
    val height: Float,
    val dots: Path,
    val lefts: FloatArray,
    val rights: FloatArray,
    val isMeeting: BooleanArray,
    val freeLabels: Array<TextLayoutResult?>,
    val corner: CornerRadius,
    val outline: Stroke,
    val meetingColor: Color,
    val outlineColor: Color,
    val labelColor: Color,
    val nowLeft: Float,
    val nowWidth: Float,
    val pastLeft: Float,
    val pastRight: Float,
    val futureLeft: Float,
    val futureRight: Float,
)

private fun DrawScope.drawTrack(g: TrackGeometry, alpha: Float) {
    drawPath(g.dots, color = DotColor.copy(alpha = DotColor.alpha * alpha))
    for (i in g.lefts.indices) {
        val left = g.lefts[i]
        val width = g.rights[i] - left
        if (g.isMeeting[i]) {
            drawRoundRect(
                color = g.meetingColor.copy(alpha = alpha),
                topLeft = Offset(left, 0f),
                size = Size(width, g.height),
                cornerRadius = g.corner,
            )
        } else {
            drawRoundRect(
                color = g.outlineColor.copy(alpha = g.outlineColor.alpha * alpha),
                topLeft = Offset(left, 0f),
                size = Size(width, g.height),
                cornerRadius = g.corner,
                style = g.outline,
            )
            val label = g.freeLabels[i]
            if (label != null) {
                drawText(
                    textLayoutResult = label,
                    color = g.labelColor,
                    topLeft = Offset(left + (width - label.size.width) / 2f, (g.height - label.size.height) / 2f),
                    alpha = alpha,
                )
            }
        }
    }
}

@Composable
private fun TimelineTrack(model: TimelineModel, modifier: Modifier = Modifier) {
    val colors = GlassTheme.colors
    val measurer = rememberTextMeasurer()
    val metaStyle = GlassTheme.typography.meta
    val freeWord = stringResource(R.string.home_timeline_free)
    Box(
        modifier
            .fillMaxWidth()
            .height(TrackHeight)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val rtl = layoutDirection == LayoutDirection.Rtl
                val from = model.start.toSecondOfDay()
                val span = (model.end.toSecondOfDay() - from).coerceAtLeast(1).toFloat()
                fun xOf(t: LocalTime): Float {
                    val f = ((t.toSecondOfDay() - from) / span).coerceIn(0f, 1f)
                    return if (rtl) w * (1f - f) else w * f
                }

                val n = model.segments.size
                val lefts = FloatArray(n)
                val rights = FloatArray(n)
                val meeting = BooleanArray(n)
                val labels = arrayOfNulls<TextLayoutResult>(n)
                val minWidth = 3.dp.toPx()
                for (i in 0 until n) {
                    val seg = model.segments[i]
                    val a = xOf(seg.from)
                    val b = xOf(seg.to)
                    lefts[i] = minOf(a, b)
                    rights[i] = maxOf(maxOf(a, b), lefts[i] + minWidth)
                    meeting[i] = seg is Segment.Meeting
                    if (seg is Segment.Free) {
                        val text = measurer.measure(freeWord, metaStyle, maxLines = 1)
                        // The track is 16dp: a larger font would spill out of it.
                        if (text.size.width + 8.dp.toPx() <= rights[i] - lefts[i] && text.size.height <= h * 1.5f) {
                            labels[i] = text
                        }
                    }
                }

                val dots = Path()
                val dotRadius = 1.dp.toPx()
                val step = 8.dp.toPx()
                var cx = step / 2f
                while (cx < w) {
                    dots.addOval(Rect(cx - dotRadius, h / 2f - dotRadius, cx + dotRadius, h / 2f + dotRadius))
                    cx += step
                }

                val nowX = xOf(model.now)
                val nowWidth = 2.dp.toPx()
                val geometry = TrackGeometry(
                    width = w,
                    height = h,
                    dots = dots,
                    lefts = lefts,
                    rights = rights,
                    isMeeting = meeting,
                    freeLabels = labels,
                    corner = CornerRadius(6.dp.toPx()),
                    outline = Stroke(width = 1.dp.toPx()),
                    meetingColor = colors.textPrimary,
                    outlineColor = colors.outlineStrong,
                    labelColor = colors.textMeta,
                    nowLeft = nowX - nowWidth / 2f,
                    nowWidth = nowWidth,
                    pastLeft = if (rtl) nowX else 0f,
                    pastRight = if (rtl) w else nowX,
                    futureLeft = if (rtl) 0f else nowX,
                    futureRight = if (rtl) nowX else w,
                )
                onDrawBehind {
                    // Past time is dimmed to half; the now line is white, never red (R12).
                    clipRect(geometry.pastLeft, 0f, geometry.pastRight, geometry.height) { drawTrack(geometry, 0.5f) }
                    clipRect(geometry.futureLeft, 0f, geometry.futureRight, geometry.height) { drawTrack(geometry, 1f) }
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(geometry.nowLeft, 0f),
                        size = Size(geometry.nowWidth, geometry.height),
                    )
                }
            },
    )
}

/** The hour labels under the track, each centred on its hour; the order mirrors in RTL. */
@Composable
private fun HourLabels(model: TimelineModel, is24h: Boolean, modifier: Modifier = Modifier) {
    val visible = remember(model.start, model.end) {
        TimelineHours.filter { it * 60 >= model.start.hour * 60 + model.start.minute && it * 60 <= model.end.hour * 60 + model.end.minute }
    }
    val from = model.start.hour * 60 + model.start.minute
    val span = (model.end.hour * 60 + model.end.minute - from).coerceAtLeast(1).toFloat()
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            for (hour in visible) {
                BasicText(TimeText.hourLabel(hour, is24h), style = GlassTheme.typography.meta, maxLines = 1)
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            val rtl = layoutDirection == LayoutDirection.Rtl
            placeables.forEachIndexed { i, p ->
                val f = (visible[i] * 60 - from) / span
                val centre = (if (rtl) 1f - f else f) * width
                p.place((centre - p.width / 2f).toInt().coerceIn(0, (width - p.width).coerceAtLeast(0)), 0)
            }
        }
    }
}

/** "Next: Design review at 11:00", "Now: ... until ...", or "Nothing else today". */
internal fun timelineSentence(clause: DayClause, is24h: Boolean, res: Resources): String = when (clause) {
    is DayClause.Next -> res.getString(R.string.home_timeline_next, clause.title, TimeText.time(clause.at, is24h))
    is DayClause.Now -> res.getString(R.string.home_timeline_now, clause.title, TimeText.time(clause.until, is24h))
    else -> res.getString(R.string.home_timeline_done)
}

/** What a screen reader says for the track: the sentence, then each meeting with its times. */
internal fun timelineDescription(model: TimelineModel, is24h: Boolean, res: Resources): String =
    buildString {
        append(timelineSentence(model.sentence, is24h, res))
        for (segment in model.segments) {
            if (segment is Segment.Meeting) {
                append(". ")
                append(
                    res.getString(
                        R.string.home_timeline_meeting_a11y,
                        segment.titles.joinToString(", "),
                        TimeText.time(segment.from, is24h),
                        TimeText.time(segment.to, is24h),
                    ),
                )
            }
        }
    }

/**
 * Today's events as shapes on a line (R12): meetings filled, free blocks outlined with
 * "free", past time dimmed, a white now line, hours 8, 12, 16 and 20 below, then one
 * sentence. Without calendar access it offers to turn it on. [model] null draws only the title.
 */
@Composable
fun TimelineCard(
    model: TimelineModel?,
    is24h: Boolean,
    hasCalendarAccess: Boolean,
    onTurnOn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val res = LocalResources.current
    GlassCard(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = stringResource(R.string.home_timeline_title),
                style = GlassTheme.typography.title,
                modifier = Modifier.weight(1f, fill = false),
            )
            val next = model?.nextInMinutes
            if (hasCalendarAccess && next != null) {
                Spacer(Modifier.width(12.dp))
                BasicText(
                    text = stringResource(R.string.home_timeline_next_in, TimeText.duration(next)),
                    style = GlassTheme.typography.meta,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (!hasCalendarAccess) {
            BasicText(stringResource(R.string.home_timeline_no_access), style = GlassTheme.typography.meta)
            Spacer(Modifier.height(8.dp))
            GlassButton(
                text = stringResource(R.string.home_timeline_turn_on),
                onClick = onTurnOn,
                style = GlassButtonStyle.Secondary,
            )
        } else if (model != null) {
            val description = remember(model, is24h, res) { timelineDescription(model, is24h, res) }
            Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
                TimelineTrack(model)
                Spacer(Modifier.height(4.dp))
                HourLabels(model, is24h)
            }
            Spacer(Modifier.height(8.dp))
            // The track's description already holds the sentence: say it once.
            BasicText(
                text = timelineSentence(model.sentence, is24h, res),
                style = GlassTheme.typography.body,
                modifier = Modifier.semantics { invisibleToUser() },
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Waiting
// ---------------------------------------------------------------------------------------------

/** How many waiting items the card lists before "See all". */
private const val WaitingRows = 3

/**
 * What is waiting on you: up to three items with their source tags, then "See all N".
 * Draws nothing when nothing waits. Source tags are grey (the grayscale rule); the one
 * red thing is the count chip.
 */
@Composable
fun WaitingCard(snapshot: WaitingSnapshot, onOpen: (String?) -> Unit, modifier: Modifier = Modifier) {
    val items = snapshot.items
    if (items.isEmpty()) return
    val res = LocalResources.current
    GlassCard(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = stringResource(R.string.home_waiting_title),
                style = GlassTheme.typography.title,
                modifier = Modifier.weight(1f),
            )
            NeedsYouBadge(
                count = items.size,
                contentDescription = res.getQuantityString(R.plurals.home_waiting_count, items.size, items.size),
            )
        }
        for (item in items.take(WaitingRows)) {
            WaitingRow(item, onClick = { onOpen(item.id) })
        }
        if (items.size > WaitingRows) {
            Spacer(Modifier.height(4.dp))
            GlassButton(
                text = stringResource(R.string.home_waiting_see_all, items.size),
                onClick = { onOpen(null) },
                style = GlassButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WaitingRow(item: WaitingItem, onClick: () -> Unit) {
    val colors = GlassTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GlassTheme.spacing.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = item.sourceLabel,
            style = GlassTheme.typography.meta.copy(color = colors.textSecondary),
            modifier = Modifier
                .border(1.dp, colors.chipOutline, GlassTheme.shapes.pill)
                .padding(horizontal = 10.dp, vertical = 2.dp),
        )
        Column(Modifier.weight(1f)) {
            BasicText(text = item.title, style = GlassTheme.typography.body)
            if (item.subtitle != null) {
                BasicText(text = item.subtitle, style = GlassTheme.typography.meta)
            }
        }
    }
}

/**
 * The waiting chip on plain Today: "3 things need you", black bold on red, one button
 * (at least 48dp) that opens what is waiting.
 */
@Composable
fun WaitingPill(count: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val colors = GlassTheme.colors
    val res = LocalResources.current
    val text = res.getQuantityString(
        R.plurals.home_greeting_waiting,
        count,
        res.getQuantityString(R.plurals.home_waiting_count, count, count),
    )
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = GlassTheme.spacing.touchTarget)
            .clickable(onClickLabel = stringResource(R.string.home_waiting_open), role = Role.Button, onClick = onOpen),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .background(colors.needsYou, GlassTheme.shapes.pill)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            BasicText(
                text = text,
                style = GlassTheme.typography.chip.copy(color = colors.onNeedsYou, fontWeight = FontWeight.Bold),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Plain Today
// ---------------------------------------------------------------------------------------------

/** The largest font scale the clock grows with: 80sp at 2x would not fit a phone. */
private const val ClockMaxFontScale = 1.2f

/** The large Doto clock and "Wednesday, 4 December · 18°" (plain Today, R14). */
@Composable
fun PlainClockHeader(time: String, dateAndWeather: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Column(modifier.fillMaxWidth()) {
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, minOf(density.fontScale, ClockMaxFontScale)),
        ) {
            BasicText(text = time, style = GlassTheme.typography.clock, maxLines = 1, softWrap = false)
        }
        BasicText(text = dateAndWeather, style = GlassTheme.typography.body)
    }
}

/** One meta line (the battery), or nothing when [text] is null. */
@Composable
fun StatusLine(text: String?, modifier: Modifier = Modifier) {
    if (text == null) return
    BasicText(text = text, style = GlassTheme.typography.meta, modifier = modifier)
}
