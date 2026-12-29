package dev.plainly.launcher.notes

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class NotesScreenTest {
    @get:Rule val compose = createComposeRule()

    private var notes by mutableStateOf(emptyList<Note>())
    private var asked = 0
    private var allow = false
    private val shared = mutableListOf<String>()
    private val picks = mutableListOf<Long>()

    private fun show(vararg start: Note) {
        notes = start.toList()
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) {
                Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                    NotesScreen(
                        notes, photos = File("missing"), onChange = { notes = it },
                        onUnlock = { done -> asked++; if (allow) done() },
                        onShare = { shared += it }, onPickPhoto = { picks += it },
                    )
                }
            }
        }
    }

    private fun editor() = compose.onNodeWithContentDescription("Note text")
    private fun more(action: String) {
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText(action).performClick()
    }
    private fun shot(name: String) {
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun aNewNoteIsSavedAsItIsTyped() {
        show()
        compose.onNodeWithContentDescription("New note").performClick()
        editor().performTextInput("Call mum")
        compose.runOnIdle { assertEquals(listOf("Call mum"), notes.map { it.text }) }
        compose.onNodeWithContentDescription("Done").performClick()
        compose.onNodeWithText("Call mum").assertIsDisplayed()
    }

    @Test fun anEmptyNoteIsNotKept() {
        show()
        compose.onNodeWithContentDescription("New note").performClick()
        compose.onNodeWithContentDescription("Done").performClick()
        compose.runOnIdle { assertEquals(emptyList<Note>(), notes) }
    }

    @Test fun deletedNotesCanBeRestored() {
        show(Note(1, "Old", 1))
        compose.onNodeWithText("Old").performClick()
        more("Delete")
        compose.runOnIdle { assertNotNull(notes.single().deleted) }
        compose.onNodeWithText("Old").assertDoesNotExist()
        compose.onNodeWithText("Recently deleted").performClick()
        compose.onNodeWithText("Old").performClick()
        compose.onNodeWithText("Restore").performClick()
        compose.runOnIdle { assertEquals(null, notes.single().deleted) }
    }

    @Test fun deletingForeverAsksFirst() {
        show(Note(1, "Old", 1, deleted = System.currentTimeMillis()))
        compose.onNodeWithText("Recently deleted").performClick()
        compose.onNodeWithText("Old").performClick()
        compose.onNodeWithText("Delete forever").performClick()
        compose.runOnIdle { assertEquals(1, notes.size) }
        compose.onAllNodesWithText("Delete forever").onLast().performClick()
        compose.runOnIdle { assertEquals(emptyList<Note>(), notes) }
    }

    @Test fun formattingButtonsAndUndo() {
        show(Note(1, "Shopping\nmilk", 1))
        compose.onNodeWithText("Shopping").performClick()
        editor().performTextInputSelection(TextRange(13))
        compose.onNodeWithContentDescription("Checklist").performClick()
        compose.runOnIdle { assertEquals("Shopping\n○ milk", notes.single().text) }
        editor().performTextInput("\neggs")
        compose.runOnIdle { assertEquals("Shopping\n○ milk\neggs", notes.single().text) }
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.runOnIdle { assertEquals("Shopping\n○ milk", notes.single().text) }
        compose.onNodeWithContentDescription("Redo").performClick()
        compose.runOnIdle { assertEquals("Shopping\n○ milk\neggs", notes.single().text) }
        editor().performTextInputSelection(TextRange(0, 8))
        compose.onNodeWithContentDescription("Bold").performClick()
        compose.runOnIdle { assertEquals(listOf(Span(0, 8)), notes.single().bold) }
    }

    @Test fun tappingACircleTicksIt() {
        show(Note(1, "○ milk", 1))
        compose.onNodeWithText("milk", substring = true).performClick()
        editor().performTouchInput { click(Offset(12f, 24f)) }
        compose.runOnIdle { assertEquals("◉ milk", notes.single().text) }
    }

    @Test fun pinAndMoveToAFolder() {
        show(Note(1, "First", 1), Note(2, "Second", 2))
        compose.onNodeWithText("First").performClick()
        more("Pin")
        more("Move to folder")
        compose.onNodeWithText("New folder").performTextInput("Work")
        compose.onNodeWithText("Create").performClick()
        compose.runOnIdle {
            val first = notes.first { it.id == 1L }
            assertEquals(true, first.pinned); assertEquals("Work", first.folder)
        }
        compose.onNodeWithContentDescription("Done").performClick()
        compose.onAllNodesWithText("Work").onFirst().performClick()
        compose.onNodeWithText("Second").assertDoesNotExist()
        compose.onNodeWithText("First").assertIsDisplayed()
    }

    @Test fun aLockedNoteStaysShutWithoutTheFingerprint() {
        show(Note(1, "Bank\npin 1234", 1, locked = true))
        compose.onNodeWithText("pin 1234", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Bank").performClick()
        compose.runOnIdle { assertEquals(1, asked) }
        editor().assertDoesNotExist()
        allow = true
        compose.onNodeWithText("Bank").performClick()
        editor().assertIsDisplayed()
    }

    @Test fun lockingNeedsAWorkingScreenLockFirst() {
        show(Note(1, "Bank", 1))
        compose.onNodeWithText("Bank").performClick()
        more("Lock")
        compose.runOnIdle { assertEquals(false, notes.single().locked) }
        allow = true
        more("Lock")
        compose.runOnIdle { assertEquals(true, notes.single().locked) }
    }

    @Test fun shareAndPhoto() {
        show(Note(7, "Trip", 1))
        compose.onNodeWithText("Trip").performClick()
        more("Share")
        compose.onNodeWithContentDescription("Add photo").performClick()
        compose.runOnIdle { assertEquals(listOf("Trip"), shared); assertEquals(listOf(7L), picks) }
    }

    @Test fun looks() {
        val now = System.currentTimeMillis()
        show(
            Note(1, "Weekend trip\nPacking\n○ Passport\n◉ Charger\n○ Rain jacket\n• Train leaves at 9:10", now, headings = listOf(13), bold = listOf(Span(65, 69)), pinned = true),
            Note(2, "Shopping\nMilk, eggs, bread", now - 90_000, folder = "Home"),
            Note(3, "Bank details\nx", now - 9_000_000, locked = true, folder = "Work"),
        )
        compose.waitForIdle(); shot("notes-list")
        compose.onNodeWithText("Weekend trip").performClick()
        compose.waitForIdle(); shot("notes-editor")
    }
}
