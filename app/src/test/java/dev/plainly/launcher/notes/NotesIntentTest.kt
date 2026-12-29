package dev.plainly.launcher.notes

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.PlainlyApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What other apps, and home, can ask Notes to do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class NotesIntentTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<PlainlyApp>()
    @Before fun switchedOn() = BuiltIn.NOTES.set(app, true)
    private fun open(intent: Intent) = ActivityScenario.launch<NotesActivity>(intent.setClass(app, NotesActivity::class.java))
    private fun waitFor(text: String) = compose.waitUntil(5000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun sharedTextBecomesANoteOnce() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Soup").putExtra(Intent.EXTRA_TEXT, "Leeks\r\nSalt")
        open(send).use {
            waitFor("Leeks")
            assertEquals(listOf("Soup\nLeeks\nSalt"), app.state.notes.map { it.text })
            // Turning the phone must not make a second one.
            it.recreate()
            compose.waitForIdle()
            assertEquals(1, app.state.notes.size)
        }
    }

    @Test fun nothingSharedMakesNoNote() {
        assertNull(sharedNote(null, "  ", 1))
        assertEquals("Hello", sharedNote("Hello", "Hello", 1)?.text)
        assertEquals(MAX_SHARED, sharedNote(null, "x".repeat(MAX_SHARED * 2), 1)?.text?.length)
    }

    @Test fun homeOpensOneNote() {
        app.state.changeNotes(listOf(Note(5, "Packing\nJacket", 5), Note(6, "Other", 6)))
        open(NotesActivity.open(app, 5)).use {
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Note text").assertTextContains("Jacket", substring = true)
        }
    }

    @Test fun aLockedNoteStaysShutWhenAskedForFromOutside() {
        app.state.changeNotes(listOf(Note(5, "Secret\nJacket", 5, locked = true)))
        open(NotesActivity.open(app, 5)).use {
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Note text").assertDoesNotExist()
            compose.onNodeWithText("Jacket", substring = true).assertDoesNotExist()
        }
    }

    @Test fun aTextFileIsShownAndKeptOnlyWhenAsked() {
        val uri = Uri.parse("content://other.app/letter.txt")
        shadowOf(app.contentResolver).registerInputStream(uri, "Dear Ann\nSee you".byteInputStream())
        open(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/plain")).use {
            waitFor("Dear Ann")
            shadowOf(app.contentResolver).registerInputStream(uri, "Dear Ann\nSee you".byteInputStream())
            it.recreate()
            waitFor("Dear Ann")
            assertTrue(app.state.notes.isEmpty())
            compose.onNodeWithText("Keep as a note").performClick()
            compose.waitForIdle()
            assertEquals("letter.txt\nDear Ann\nSee you", app.state.notes.single().text)
        }
    }
}
