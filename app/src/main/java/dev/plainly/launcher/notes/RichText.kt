package dev.plainly.launcher.notes

import kotlinx.serialization.Serializable

const val BULLET = "• "
const val CHECK = "○ "
const val CHECKED = "◉ "
private val MARKERS = listOf(BULLET, CHECK, CHECKED)

fun markerOf(line: String) = MARKERS.firstOrNull { line.startsWith(it) }

@Serializable
data class Span(val start: Int, val end: Int)

/** Plain text, with bold ranges and the starts of heading lines kept beside it. */
data class Doc(val text: String, val bold: List<Span> = emptyList(), val headings: List<Int> = emptyList()) {
    private fun flags() = BooleanArray(text.length).also { flags ->
        bold.forEach { for (i in maxOf(it.start, 0) until minOf(it.end, text.length)) flags[i] = true }
    }

    private fun startsLine(at: Int) = at == 0 || (at in 1..text.length && text[at - 1] == '\n')

    /** Ranges from a file may be anything. */
    fun repaired() = Doc(text, spans(flags()), headings.filter(::startsLine).distinct().sorted())

    fun lineStart(at: Int) = text.lastIndexOf('\n', at - 1) + 1

    fun lineEnd(at: Int) = text.indexOf('\n', at).let { if (it < 0) text.length else it }

    /** Starts of the lines a selection touches. */
    private fun lines(start: Int, end: Int): List<Int> =
        generateSequence(lineStart(start)) { lineEnd(it) + 1 }.takeWhile { it <= maxOf(end, start) && it <= text.length }.toList()

    fun isBold(at: Int) = bold.any { at >= it.start && at < it.end }

    fun splice(from: Int, to: Int, insert: String, insertBold: Boolean = false): Doc {
        val flags = flags()
        val next = text.substring(0, from) + insert + text.substring(to)
        val nextFlags = BooleanArray(next.length) {
            when {
                it < from -> flags[it]
                it < from + insert.length -> insertBold
                else -> flags[it - insert.length + to - from]
            }
        }
        val moved = headings.mapNotNull { h ->
            when {
                h < from -> h
                // Enter at the front of a heading pushes it down.
                h == from -> h + insert.lastIndexOf('\n') + 1
                h < to -> null
                else -> h - to + from + insert.length
            }
        }
        val doc = Doc(next, spans(nextFlags))
        return doc.copy(headings = moved.filter(doc::startsLine).distinct().sorted())
    }

    /** What the keyboard made of the text. The cursor tells which of two equal letters is the new one. */
    fun typed(new: String, cursor: Int, bold: Boolean): Edit {
        val suffix = text.commonSuffixWith(new).length.coerceAtMost(new.length - cursor)
        val from = text.commonPrefixWith(new).length.coerceAtMost(minOf(text.length, new.length) - suffix)
        val to = text.length - suffix
        val insert = new.substring(from, new.length - suffix)
        val next = splice(from, to, insert, bold)
        val line = lineStart(from)
        if (insert == "\n" && from == to) {
            val marker = markerOf(text.substring(line, from)) ?: return Edit(next, cursor, cursor)
            // Enter on an empty item ends the list.
            if (from - line == marker.length) return next.splice(line, from + 1, "").let { Edit(it, line, line) }
            val follow = if (marker == CHECKED) CHECK else marker
            return (from + 1 + follow.length).let { Edit(next.splice(from + 1, from + 1, follow), it, it) }
        }
        // Backspace over a marker's space takes the marker too.
        if (insert.isEmpty() && to - from == 1 && from == line + 1 && markerOf(text.substring(line)) != null) {
            return Edit(next.splice(line, from, ""), line, line)
        }
        return Edit(next, cursor, cursor)
    }

    fun toggleBold(start: Int, end: Int): Doc {
        val flags = flags()
        val on = !(start until end).all { flags[it] }
        for (i in start until end) flags[i] = on
        return copy(bold = spans(flags))
    }

    fun toggleHeading(start: Int, end: Int): Doc {
        val touched = lines(start, end)
        return copy(
            headings = if (headings.containsAll(touched)) headings - touched.toSet()
            else (headings + touched).distinct().sorted(),
        )
    }

    /** [marker] is [BULLET] or [CHECK]. */
    fun toggleList(marker: String, start: Int, end: Int): Edit {
        fun matches(found: String?) = found == marker || (marker == CHECK && found == CHECKED)
        val touched = lines(start, end)
        val remove = touched.all { matches(markerOf(text.substring(it))) }
        val insert = if (remove) "" else marker
        var edit = Edit(this, start, end)
        touched.reversed().forEach { line ->
            val found = markerOf(text.substring(line))
            if (!remove && matches(found)) return@forEach
            val old = found?.length ?: 0
            fun move(at: Int) = when {
                at < line || (at == line && start != end) -> at
                at < line + old -> line + insert.length
                else -> at - old + insert.length
            }
            edit = Edit(edit.doc.splice(line, line + old, insert), move(edit.start), move(edit.end))
        }
        return edit
    }

    /** Ticks or unticks the item on the line at [at]. */
    fun tick(at: Int): Doc {
        val line = lineStart(at)
        val other = when (markerOf(text.substring(line))) {
            CHECK -> CHECKED
            CHECKED -> CHECK
            else -> return this
        }
        return copy(text = text.replaceRange(line, line + other.length, other))
    }
}

private fun spans(flags: BooleanArray): List<Span> {
    val result = mutableListOf<Span>()
    var start = -1
    for (i in 0..flags.size) {
        val on = i < flags.size && flags[i]
        if (on && start < 0) start = i
        if (!on && start >= 0) {
            result += Span(start, i)
            start = -1
        }
    }
    return result
}

/** A note's text and where its cursor or selection is. */
data class Edit(val doc: Doc, val start: Int, val end: Int)

class UndoHistory {
    private val past = ArrayDeque<Edit>()
    private val future = ArrayDeque<Edit>()
    private var lastTyped = Long.MIN_VALUE / 2

    /** Call with the state before a change. Letters typed close together are one step. */
    fun record(before: Edit, at: Long, typing: Boolean = true) {
        future.clear()
        if (!typing || at - lastTyped > 800) past.addLast(before)
        if (past.size > 100) past.removeFirst()
        lastTyped = if (typing) at else Long.MIN_VALUE / 2
    }

    fun undo(now: Edit) = step(now, past, future)

    fun redo(now: Edit) = step(now, future, past)

    private fun step(now: Edit, from: ArrayDeque<Edit>, to: ArrayDeque<Edit>): Edit? {
        val target = from.removeLastOrNull() ?: return null
        to.addLast(now)
        lastTyped = Long.MIN_VALUE / 2
        return target
    }
}
