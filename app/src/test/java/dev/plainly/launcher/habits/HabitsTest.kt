package dev.plainly.launcher.habits

import android.app.AlarmManager
import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.PlainlyApp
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
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HabitsTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<PlainlyApp>()
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val notices get() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications
    /** A Thursday. */
    private val today = LocalDate.of(2026, 12, 31)
    private fun days(vararg back: Long) = back.map { today.minusDays(it).toEpochDay() }.toSet()

    @Before fun ready() {
        BuiltIn.HABITS.set(context, true)
        Habits.set(context, emptyList())
    }

    @Test fun aStreakIsNotLostBeforeTheDayIsOver() {
        assertEquals(3, Habit(1, "Walk", days(0, 1, 2, 4)).streak(today))
        assertEquals(2, Habit(1, "Walk", days(1, 2, 4)).streak(today))
        assertEquals(0, Habit(1, "Walk", days(2, 3)).streak(today))
    }

    @Test fun aReminderSkipsADayThatIsDone() {
        val walk = Habit(1, "Walk", remind = 18 * 60)
        assertEquals(today.atTime(18, 0), walk.next(today.atTime(9, 0)))
        assertEquals(today.plusDays(1).atTime(18, 0), walk.next(today.atTime(18, 0)))
        assertEquals(today.plusDays(1).atTime(18, 0), walk.ticked(today).next(today.atTime(9, 0)))
        assertNull(walk.copy(remind = null).next(today.atTime(9, 0)))
    }

    @Test fun onlyWhatIsNotDoneIsRemindedOf() {
        val walk = Habit(1, "Walk", remind = 18 * 60)
        Habits.set(context, listOf(walk, Habit(2, "Read", remind = 18 * 60), Habit(3, "Rest", remind = 21 * 60)), today.atTime(9, 0))
        assertEquals(today.atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), alarms.single().triggerAtMs)
        Habits.set(context, Habits.list(context).map { if (it.id == 1) it.ticked(today) else it }, today.atTime(10, 0))
        Habits.refresh(context, today.atTime(18, 0, 3))
        assertEquals("Read", shadowOf(notices.single()).contentTitle)
        assertEquals(today.atTime(21, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), alarms.single().triggerAtMs)
        BuiltIn.HABITS.set(context, false)
        assertEquals(0, alarms.size)
    }

    @Test fun yesterdaysReminderIsNotShownToday() {
        Habits.set(context, listOf(Habit(1, "Walk", remind = 18 * 60)), today.atTime(9, 0))
        Habits.refresh(context, today.plusDays(1).atTime(7, 0))
        assertEquals(0, notices.size)
    }

    @Test fun aBackupAddsAndLosesNothing() {
        val merged = mergeHabits(listOf(Habit(1, "Walk", setOf(1, 2))), listOf(Habit(1, "Read", setOf(5)), Habit(2, "Walk", setOf(2, 3)), Habit(3, "Odd", remind = 9999)))
        assertEquals(listOf(Habit(1, "Walk", setOf(1, 2, 3)), Habit(2, "Read", setOf(5)), Habit(3, "Odd")), merged)
    }

    @Test fun tickAddAndDelete() {
        var habits by mutableStateOf(listOf(Habit(1, "Walk", days(1, 2))))
        compose.setContent {
            PlainlyTheme(ThemeMode.LIGHT) { Surface(color = MaterialTheme.colorScheme.background) { HabitsScreen(habits, today) { habits = it } } }
        }
        compose.onNodeWithContentDescription("Walk, Friday").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Walk, Today").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("3 days in a row").assertExists()
        compose.onNodeWithContentDescription("New habit").performClick()
        compose.onNodeWithText("Drink water").performClick()
        compose.onNodeWithContentDescription("Save").performClick()
        compose.onNodeWithText("1 of 2 done today").assertExists()
        File("build/screens").mkdirs()
        File("build/screens/habits.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNodeWithContentDescription("Change Walk").performClick()
        compose.onNodeWithContentDescription("Delete habit").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.runOnIdle { assertEquals(listOf("Drink water"), habits.map { it.name }) }
    }
}
