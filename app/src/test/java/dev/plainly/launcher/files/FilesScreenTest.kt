package dev.plainly.launcher.files

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class FilesScreenTest {
    @get:Rule(order = 0) val temp = TemporaryFolder()
    @get:Rule(order = 1) val compose = createComposeRule()
    private val opened = mutableListOf<String>()

    @Before fun fill() {
        File(temp.root, "Documents").mkdirs(); File(temp.root, "Download").mkdirs()
        File(temp.root, "Download/letter.pdf").writeText("x".repeat(2000)); File(temp.root, "notes.txt").writeText("hello")
    }

    private fun show() {
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    FilesScreen(listOf(Place("Phone", temp.root)), onOpen = { opened += it.name }, onShare = {}, onChanged = {}, onExit = {})
                }
            }
        }
        waitFor("Download")
    }

    private fun waitFor(text: String) = compose.waitUntil(5000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun hold(text: String) = compose.onNodeWithText(text).performTouchInput { longClick() }
    private fun save(name: String) {
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun renamingIsReadyToTypeAtTheEndOfTheName() {
        show()
        hold("notes.txt")
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Rename").performClick()
        val field = compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(
            androidx.compose.ui.text.TextRange("notes.txt".length),
            field.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange],
        )
    }

    @Test fun browseAndOpen() {
        show(); save("files")
        compose.onNodeWithText("Download").performClick()
        waitFor("letter.pdf")
        compose.onNodeWithText("letter.pdf").performClick()
        compose.runOnIdle { assertEquals(listOf("letter.pdf"), opened) }
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("notes.txt")
    }

    @Test fun moveAFile() {
        show()
        hold("notes.txt")
        compose.onNodeWithContentDescription("Move").performClick()
        compose.onNodeWithText("Documents").performClick()
        compose.onNodeWithText("Move here").performClick()
        waitFor("notes.txt")
        assertTrue(File(temp.root, "Documents/notes.txt").exists())
        assertFalse(File(temp.root, "notes.txt").exists())
    }

    @Test fun deletingAsksFirst() {
        show()
        hold("notes.txt")
        compose.onNodeWithContentDescription("Delete").performClick()
        assertTrue(File(temp.root, "notes.txt").exists())
        compose.onNodeWithText("Delete forever").performClick()
        compose.waitUntil(5000) { !File(temp.root, "notes.txt").exists() }
    }

    @Test fun newFolderSearchAndStorage() {
        show()
        compose.onNodeWithContentDescription("New folder").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Trips")
        compose.onNodeWithText("Save").performClick()
        waitFor("Trips")
        // The bar shows the work until it is done.
        compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Search").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("letter")
        waitFor("letter.pdf")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("What's using storage").performClick()
        waitFor("Documents")
        waitFor("letter.pdf")
        save("files-storage")
    }
}
