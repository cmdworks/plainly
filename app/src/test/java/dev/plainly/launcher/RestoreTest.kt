package dev.plainly.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.apps.AppEntry
import dev.plainly.launcher.backup.Backup
import dev.plainly.launcher.backup.readBackupFile
import dev.plainly.launcher.notes.Note
import dev.plainly.launcher.gesture.Gesture
import dev.plainly.launcher.gesture.GestureAction
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class RestoreTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<PlainlyApp>()

    @Before fun welcomed() {
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
    }

    private fun settings() = ActivityScenario.launch<MainActivity>(
        Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
    )

    private val installed = listOf(AppEntry("a", "a.Main", "A"))
    private fun file(text: String) = Uri.fromFile(File(app.cacheDir, "backup.json").apply { writeText(text) })

    private val saved = Backup(
        layout = HomeLayout(pages = listOf(listOf("a/a.Main", "gone/G"))),
        gestures = mapOf("DOUBLE_TAP" to "none"), theme = "DARK", wallpaper = false,
        builtIns = listOf("CALCULATOR"),
    )

    private fun waitFor(text: String) = compose.waitUntil(5000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun settingsOffersBothDirections() {
        settings().use {
            compose.onNodeWithText("Back up to a file").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Restore from a file").performScrollTo().assertIsDisplayed()
        }
    }

    @Test fun restoreAsksFirstThenReplaces() {
        settings().use { screen ->
            screen.onActivity { it.readBackup(file(saved.encode()), installed) }
            waitFor("Replace your home")
            compose.onNodeWithText("Replace your home screen and settings?", substring = true).assertIsDisplayed()
            assertEquals(ThemeMode.SYSTEM, app.state.theme)
            compose.onNodeWithText("Restore").performClick()
            compose.waitForIdle()
            assertEquals(listOf(listOf("a/a.Main")), app.state.layout.pages)
            assertEquals(ThemeMode.DARK, app.state.theme)
            assertEquals(false, app.state.wallpaper)
            assertEquals(GestureAction.None, app.state.action(Gesture.DOUBLE_TAP))
            assertEquals(true, BuiltIn.CALCULATOR.isOn(app))
            assertEquals(false, BuiltIn.GALLERY.isOn(app))
        }
    }

    @Test fun aWrongFileChangesNothing() {
        settings().use { screen ->
            screen.onActivity { it.readBackup(file("not a backup"), installed) }
            waitFor("That isn't")
            compose.onNodeWithText("That isn't a Plainly backup.").assertIsDisplayed()
        }
    }

    @Test fun whatIsBackedUpCanBeRead() {
        app.state.update(HomeLayout(pages = listOf(listOf("a/a.Main"))))
        app.state.chooseTheme(ThemeMode.LIGHT)
        val target = File(app.cacheDir, "out.json")
        settings().use { screen -> screen.onActivity { it.writeBackup(Uri.fromFile(target)) }; waitFor("Backup saved") }
        val read = target.inputStream().use { readBackupFile(it, File(app.cacheDir, "staged")) } as Backup.Read.Ok
        assertEquals(listOf(listOf("a/a.Main")), read.backup.layout.pages)
        assertEquals("LIGHT", read.backup.theme)
    }

    @Test fun lockedNotesAreOnlyBackedUpIfChosen() {
        app.state.changeNotes(listOf(Note(1, "open", 1), Note(2, "secret", 2, locked = true)))
        settings().use {
            compose.onNodeWithText("Back up to a file").performScrollTo().performClick()
            compose.onNodeWithText("Leave out").assertIsDisplayed()
            compose.onNodeWithText("Include").assertIsDisplayed()
        }
        assertEquals(listOf("open"), app.state.snapshot(emptySet(), withLocked = false).notes.map { it.text })
        assertEquals(2, app.state.snapshot(emptySet(), withLocked = true).notes.size)
    }

    @Test fun notePhotosComeBackAfterARestore() {
        val photo = File(app.state.notePhotos, "1-5.jpg").apply { parentFile!!.mkdirs(); writeText("picture") }
        app.state.changeNotes(listOf(Note(1, "trip", 1, photos = listOf("1-5.jpg"))))
        val target = File(app.cacheDir, "photos.zip")
        settings().use { screen ->
            screen.onActivity { it.writeBackup(Uri.fromFile(target)) }
            waitFor("Backup saved")
            compose.onNodeWithText("OK").performClick()
            photo.delete()
            app.state.changeNotes(emptyList())
            screen.onActivity { it.readBackup(Uri.fromFile(target), installed) }
            waitFor("Replace your home")
            compose.onNodeWithText("Restore").performClick()
            compose.waitForIdle()
        }
        assertEquals("picture", photo.readText())
        assertEquals(listOf("trip"), app.state.notes.map { it.text })
    }
}
