package dev.plainly.launcher.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class RichTextTest {
    private fun doc(text: String, bold: List<Span> = emptyList(), headings: List<Int> = emptyList()) = Doc(text, bold, headings)

    @Test fun boldMovesWithTextTypedBeforeIt() {
        val d = doc("ab cd", bold = listOf(Span(3, 5)))
        assertEquals(listOf(Span(4, 6)), d.typed("xab cd", cursor = 1, bold = false).doc.bold)
    }

    @Test fun typingFollowsTheBoldSwitch() {
        val d = doc("ab", bold = listOf(Span(0, 2)))
        assertEquals(listOf(Span(0, 3)), d.typed("abc", 3, bold = true).doc.bold)
        assertEquals(listOf(Span(0, 2)), d.typed("abc", 3, bold = false).doc.bold)
    }

    @Test fun repeatedLettersUseTheCursorToTellWhatWasTyped() {
        // "a" typed in front of a bold "a": the new one is the first.
        val d = doc("a", bold = listOf(Span(0, 1)))
        assertEquals(listOf(Span(1, 2)), d.typed("aa", 1, bold = false).doc.bold)
    }

    @Test fun deletingBoldTextShrinksIt() {
        val d = doc("abcd", bold = listOf(Span(1, 4)))
        assertEquals(listOf(Span(1, 3)), d.typed("abd", 2, bold = false).doc.bold)
        assertEquals(emptyList<Span>(), d.typed("a", 1, bold = false).doc.bold)
    }

    @Test fun boldButtonTogglesASelection() {
        val on = doc("abcd").toggleBold(1, 3)
        assertEquals(listOf(Span(1, 3)), on.bold)
        assertEquals(emptyList<Span>(), on.toggleBold(1, 3).bold)
        assertEquals(listOf(Span(0, 4)), on.toggleBold(0, 4).bold)
    }

    @Test fun aHeadingIsItsWholeLineAndEnterLeavesIt() {
        val d = doc("T\nHead").toggleHeading(4, 4)
        assertEquals(listOf(2), d.headings)
        val next = d.typed("T\nHead\n", 7, bold = false).doc
        assertEquals(listOf(2), next.headings)
        assertEquals(emptyList<Int>(), next.toggleHeading(3, 3).headings)
    }

    @Test fun headingsMoveDownAndGoWhenJoinedToTheLineAbove() {
        val d = doc("T\nHead", headings = listOf(2))
        assertEquals(listOf(3), d.typed("T\n\nHead", 3, bold = false).doc.headings)
        assertEquals(listOf(4), d.typed("Txx\nHead", 3, bold = false).doc.headings)
        assertEquals(emptyList<Int>(), d.typed("THead", 1, bold = false).doc.headings)
    }

    @Test fun listsContinueOnEnterAndStopOnAnEmptyItem() {
        val first = doc("• milk").typed("• milk\n", 7, bold = false)
        assertEquals("• milk\n• ", first.doc.text)
        assertEquals(9, first.start)
        val end = first.doc.typed("• milk\n• \n", 10, bold = false)
        assertEquals("• milk\n", end.doc.text)
        assertEquals(7, end.start)
    }

    @Test fun afterATickedItemComesAnUntickedOne() {
        assertEquals("◉ milk\n○ ", doc("◉ milk").typed("◉ milk\n", 7, bold = false).doc.text)
    }

    @Test fun backspaceOverAMarkerRemovesAllOfIt() {
        val e = doc("a\n○ ").typed("a\n○", 3, bold = false)
        assertEquals("a\n", e.doc.text)
        assertEquals(2, e.start)
    }

    @Test fun listButtonsTurnLinesIntoItemsAndBack() {
        val on = doc("a\nb").toggleList(CHECK, 0, 3)
        assertEquals("○ a\n○ b", on.doc.text)
        assertEquals(0 to 7, on.start to on.end)
        assertEquals("• a\n• b", on.doc.toggleList(BULLET, 0, 7).doc.text)
        assertEquals("a\nb", on.doc.toggleList(CHECK, 0, 7).doc.text)
    }

    @Test fun tickingKeepsEverythingElse() {
        val d = doc("○ milk", bold = listOf(Span(2, 6)))
        val ticked = d.tick(3)
        assertEquals("◉ milk", ticked.text)
        assertEquals(d.bold, ticked.bold)
        assertEquals("○ milk", ticked.tick(0).text)
        assertEquals(doc("plain"), doc("plain").tick(0))
    }

    @Test fun badRangesFromAFileAreRepaired() {
        val d = doc("ab\ncd", bold = listOf(Span(-3, 1), Span(4, 99), Span(3, 2)), headings = listOf(1, 3, 50)).repaired()
        assertEquals(listOf(Span(0, 1), Span(4, 5)), d.bold)
        assertEquals(listOf(3), d.headings)
    }

    @Test fun undoAndRedo() {
        val a = Edit(doc("a"), 1, 1)
        val b = Edit(doc("ab"), 2, 2)
        val c = Edit(doc("ab c"), 4, 4)
        val h = UndoHistory()
        h.record(a, at = 0)
        h.record(b, at = 5000)
        assertEquals(b, h.undo(c))
        assertEquals(a, h.undo(b))
        assertEquals(null, h.undo(a))
        assertEquals(b, h.redo(a))
        assertEquals(c, h.redo(b))
    }

    @Test fun quickTypingIsOneUndoStep() {
        val h = UndoHistory()
        h.record(Edit(doc(""), 0, 0), at = 0)
        h.record(Edit(doc("a"), 1, 1), at = 200)
        assertEquals("", h.undo(Edit(doc("ab"), 2, 2))!!.doc.text)
    }
}
