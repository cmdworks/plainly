package dev.plainly.launcher.notes

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.PlainlyApp
import dev.plainly.launcher.backup.Backup
import dev.plainly.launcher.clock.ClockReceiver
import dev.plainly.launcher.layout.HomeLayout
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class RemindersTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<PlainlyApp>()
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val notices get() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications
    private val now = System.currentTimeMillis()
    private val hour = 3_600_000L

    @Before fun ready() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        BuiltIn.NOTES.set(context, true)
    }

    private fun wake() = ClockReceiver().onReceive(context, Intent(ClockReceiver.REMIND))

    @Test fun androidHoldsTheNextReminderOnly() {
        context.state.changeNotes(listOf(Note(1, "Milk", 1, remind = now + 2 * hour), Note(2, "Bread", 1, remind = now + hour), Note(3, "Gone", 1, remind = now + 9, deleted = 5)))
        assertEquals(now + hour, alarms.single().triggerAtMs)
        context.state.changeNotes(listOf(Note(1, "Milk", 1)))
        assertEquals(0, alarms.size)
    }

    @Test fun switchedOffNotesRemindOfNothing() {
        context.state.changeNotes(listOf(Note(1, "Milk", 1, remind = now + hour)))
        BuiltIn.NOTES.set(context, false)
        assertEquals(0, alarms.size)
        BuiltIn.NOTES.set(context, true)
        assertEquals(1, alarms.size)
    }

    @Test fun aDueReminderIsShownOnceAndTheNextIsPlanned() {
        context.state.changeNotes(listOf(Note(1, "Milk\nTwo litres", 1, remind = now - 5), Note(2, "Bread", 1, remind = now + hour)))
        wake()
        val shown = shadowOf(notices.single())
        assertEquals("Milk", shown.contentTitle)
        assertEquals("Two litres", shown.contentText)
        assertEquals(listOf(null, now + hour), context.state.notes.map { it.remind })
        assertEquals(now + hour, alarms.single().triggerAtMs)
        wake()
        assertEquals(1, notices.size)
    }

    @Test fun aLockedNoteKeepsItsWordsToItself() {
        context.state.changeNotes(listOf(Note(1, "Secret\nplan", 1, remind = now - 5, locked = true)))
        wake()
        assertEquals("Locked note", shadowOf(notices.single()).contentTitle)
        assertEquals("Reminder", shadowOf(notices.single()).contentText)
    }

    @Test fun anOldBackupDoesNotRemindOfThePast() {
        val old = Backup(layout = HomeLayout(), notes = listOf(Note(1, "Old", 1, remind = now - hour), Note(2, "New", 1, remind = now + hour)))
        context.state.restore(old, emptySet())
        assertEquals(mapOf(1L to null, 2L to now + hour), context.state.notes.associate { it.id to it.remind })
    }

    @Test fun onlyTimesToComeAreOffered() {
        val names = { hour: Int -> remindChoices(LocalDateTime.of(2026, 12, 29, hour, 30)).map { it.first } }
        assertEquals(listOf("In an hour", "This evening", "Tomorrow morning"), names(10))
        assertEquals(listOf("In an hour", "Tomorrow morning"), names(20))
    }

    @Test fun aReminderIsSetFromTheNoteAndTakenAway() {
        var notes by mutableStateOf(listOf(Note(1, "Milk", 1)))
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) { Surface { NotesScreen(notes, File("missing"), { notes = it }, {}, {}, {}) } }
        }
        fun remind() {
            compose.onNodeWithContentDescription("More").performClick()
            compose.onNodeWithText("Remind me").performClick()
        }
        compose.onNodeWithText("Milk").performClick()
        remind()
        compose.onNodeWithText("In an hour").performClick()
        compose.runOnIdle { assertTrue(notes.single().remind!! > System.currentTimeMillis()) }
        compose.onNodeWithText("Reminder:", substring = true).assertExists()
        remind()
        compose.onNodeWithText("Remove reminder").performClick()
        compose.runOnIdle { assertNull(notes.single().remind) }
    }
}
