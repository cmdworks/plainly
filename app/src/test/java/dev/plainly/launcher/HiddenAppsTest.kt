package dev.plainly.launcher

import dev.plainly.launcher.layout.homeLook
import dev.plainly.launcher.layout.IconSize
import dev.plainly.launcher.layout.HomeLook
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.backup.Backup
import dev.plainly.launcher.notes.Note
import dev.plainly.launcher.ui.Accent
import dev.plainly.launcher.ui.IconShape
import dev.plainly.launcher.ui.accent
import dev.plainly.launcher.ui.iconShape
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HiddenAppsTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<PlainlyApp>()

    @Before fun welcomed() {
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("welcomed", true).commit()
    }

    @Test fun settingsLeadsToTheList() {
        ActivityScenario.launch<MainActivity>(
            Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        ).use {
            compose.onNodeWithText("Hidden apps").performScrollTo().performClick()
            compose.onNodeWithText("Hidden apps stay on your phone but leave the app list and search.").assertExists()
        }
    }

    @Test fun hiddenAppsAreRememberedAndBackedUp() {
        app.state.hide("a/A", true)
        assertEquals(setOf("a/A"), LauncherState(app).hidden)
        val saved = (Backup.decode(app.state.snapshot(emptySet(), withLocked = true).encode()) as Backup.Read.Ok).backup
        assertEquals(listOf("a/A"), saved.hidden)
        app.state.hide("a/A", false)
        app.state.restore(saved, emptySet())
        assertEquals(setOf("a/A"), app.state.hidden)
    }

    @Test fun notesAreBackedUpAndRestoredAlongsideExistingOnes() {
        app.state.changeNotes(listOf(Note(1, "saved", 1)))
        val saved = (Backup.decode(app.state.snapshot(emptySet(), withLocked = true).encode()) as Backup.Read.Ok).backup
        app.state.changeNotes(listOf(Note(2, "written since", 2)))
        app.state.restore(saved, emptySet())
        assertEquals(listOf("written since", "saved"), app.state.notes.map { it.text })
    }

    @Test fun colourAndIconShapeAreRememberedAndBackedUp() {
        app.state.chooseAccent(Accent.SEA)
        app.state.chooseIconShape(IconShape.ROUND)
        val look = HomeLook(IconSize.LARGE, 5, names = false, oneColour = true)
        app.state.chooseHome(look)
        val saved = (Backup.decode(app.state.snapshot(emptySet(), withLocked = true).encode()) as Backup.Read.Ok).backup
        accent = Accent.EMBER
        homeLook = HomeLook()
        LauncherState(app)
        assertEquals(Accent.SEA, accent)
        assertEquals(look, homeLook)
        app.state.chooseHome(HomeLook())
        app.state.chooseAccent(Accent.EMBER)
        app.state.chooseIconShape(IconShape.LEAF)
        app.state.restore(saved, emptySet())
        assertEquals(Accent.SEA to IconShape.ROUND, accent to iconShape)
        assertEquals(look, homeLook)
        app.state.chooseHome(HomeLook())
        app.state.chooseAccent(Accent.EMBER)
        app.state.chooseIconShape(IconShape.LEAF)
    }

    @Test fun theClockChoiceIsRememberedAndBackedUp() {
        app.state.showClock(false)
        assertEquals(false, LauncherState(app).clock)
        val saved = (Backup.decode(app.state.snapshot(emptySet(), withLocked = true).encode()) as Backup.Read.Ok).backup
        app.state.showClock(true)
        app.state.restore(saved, emptySet())
        assertEquals(false, app.state.clock)
    }
}
