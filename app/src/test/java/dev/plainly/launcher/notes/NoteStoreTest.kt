package dev.plainly.launcher.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

class NoteStoreTest {
    @get:Rule val dir = TemporaryFolder()

    private val file get() = File(dir.root, "notes.json")

    @Test fun savedNotesComeBack() {
        NoteStore(file).save(listOf(Note(1, "Milk\nEggs", 5)))
        assertEquals(listOf(Note(1, "Milk\nEggs", 5)), NoteStore(file).load())
    }

    @Test fun anUnreadableFileIsKeptAside() {
        file.writeText("not json")
        assertEquals(emptyList<Note>(), NoteStore(file).load())
        assertTrue(File(file.path + ".bad").exists())
    }

    @Test fun restoringAddsWithoutLosingNewerEdits() {
        val mine = listOf(Note(1, "newer", 10), Note(2, "only here", 1))
        val theirs = listOf(Note(1, "older", 5), Note(3, "from backup", 2))
        assertEquals(listOf("newer", "from backup", "only here"), mergeNotes(mine, theirs).map { it.text })
    }

    @Test fun searchLooksInTheWholeNote() {
        val notes = listOf(Note(1, "Shopping\nmilk", 1), Note(2, "Ideas", 2))
        assertEquals(listOf(1L), findNotes(notes, "MILK").map { it.id })
    }

    @Test fun notesFromBeforeStillLoad() {
        file.writeText("""[{"id":1,"text":"Old","edited":5}]""")
        assertEquals(listOf(Note(1, "Old", 5)), NoteStore(file).load())
    }

    private val day = 24 * 60 * 60 * 1000L

    @Test fun deletedNotesGoAfterThirtyDays() {
        val notes = listOf(Note(1, "a", 1, deleted = 0), Note(2, "b", 1, deleted = 2 * day), Note(3, "c", 1))
        assertEquals(listOf(2L, 3L), withoutExpired(notes, now = 31 * day).map { it.id })
    }

    @Test fun pinnedFirstThenNewest() {
        val notes = listOf(Note(1, "old", 1), Note(2, "new", 9), Note(3, "pinned", 0, pinned = true), Note(4, "gone", 99, deleted = 1))
        assertEquals(listOf(3L, 2L, 1L), notesIn(notes, NoteFilter.All).map { it.id })
        assertEquals(listOf(4L), notesIn(notes, NoteFilter.Deleted).map { it.id })
    }

    @Test fun foldersComeFromTheNotesInThem() {
        val notes = listOf(Note(1, "a", 1, folder = "Work"), Note(2, "b", 2), Note(3, "c", 3, folder = "Home", deleted = 1))
        assertEquals(listOf("Work"), folderNames(notes))
        assertEquals(listOf(1L), notesIn(notes, NoteFilter.Folder("Work")).map { it.id })
    }

    @Test fun lockedNotesAreOnlyFoundByTheirTitle() {
        val notes = listOf(Note(1, "Bank\npin 1234", 1, locked = true))
        assertEquals(1, findNotes(notes, "bank").size)
        assertEquals(0, findNotes(notes, "1234").size)
    }

    @Test fun notesAreGroupedByWhenTheyWereWritten() {
        val today = LocalDate.of(2026, 12, 27)
        fun on(day: LocalDate, id: Long, pinned: Boolean = false) =
            Note(id, "n$id", day.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), pinned = pinned)
        val notes = listOf(on(today, 1), on(today.minusDays(40), 2, pinned = true), on(today.minusDays(3), 3), on(today.minusDays(7), 4))
        assertEquals(
            listOf(NoteAge.PINNED to listOf(2L), NoteAge.TODAY to listOf(1L), NoteAge.WEEK to listOf(3L), NoteAge.OLDER to listOf(4L)),
            byAge(notes, today, ZoneOffset.UTC).map { (age, list) -> age to list.map { it.id } },
        )
    }
}
