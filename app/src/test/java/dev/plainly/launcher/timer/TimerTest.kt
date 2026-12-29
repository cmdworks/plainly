package dev.plainly.launcher.timer

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.BuiltIn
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class TimerTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val notices get() = shadowOf(context.getSystemService(NotificationManager::class.java))

    @Before fun ready() {
        BuiltIn.TIMER.set(context, true)
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        dev.plainly.launcher.clock.Alarms.set(context, emptyList())
        dev.plainly.launcher.clock.Nights.set(context, dev.plainly.launcher.clock.Bedtime())
        Timers.list(context).forEach { Timers.remove(context, it.id) }
        Timers.set(context, Stopwatch())
    }

    @Test fun digitsFillFromTheRight() {
        assertEquals(0L, typedTime(""))
        assertEquals(90_000L, typedTime("130"))
        assertEquals(90_000L, typedTime("90"))
        assertEquals(3_723_000L, typedTime("10203"))
        assertEquals("01h 02m 03s", typedLabel("10203"))
    }

    @Test fun pausingKeepsWhatIsLeft() {
        val running = Countdown().start(60_000, now = 1000)
        assertEquals(50_000, running.left(11_000))
        val paused = running.pause(11_000)
        assertFalse(paused.running); assertEquals(50_000, paused.left(99_000))
        assertEquals(149_000L, paused.resume(99_000).end)
        assertEquals(0, running.left(500_000))
    }

    @Test fun stopwatchAddsUpAcrossPauses() {
        val s = Stopwatch().start(1000).lap(3000).stop(4000).start(10_000)
        assertEquals(5000, s.passed(12_000))
        assertEquals(listOf(2000L), s.laps)
        // The phone restarted: its clock began again, so only the counted part is kept.
        assertEquals(3000, s.afterRestart(now = 500).passed(700))
    }

    @Test fun aRunningTimerSetsAnAlarmAndANotification() {
        val timer = Timers.start(context, 60_000)
        assertEquals(1, alarms.size)
        assertTrue(notices.allNotifications.single().extras.getBoolean("android.chronometerCountDown"))
        Timers.put(context, timer.pause(System.currentTimeMillis()))
        assertEquals(0, alarms.size)
        assertEquals(0, notices.size())
    }

    @Test fun whenTimeIsUpItRingsUntilStopped() {
        val timer = Timers.start(context, 60_000)
        fun tell(action: String) = TimerReceiver().onReceive(context, Intent(action).putExtra(TimerReceiver.ID, timer.id))
        tell(TimerReceiver.RING)
        val ring = notices.allNotifications.single()
        assertTrue(ring.flags and android.app.Notification.FLAG_INSISTENT != 0)
        assertTrue(Timers.list(context).single().ringing)
        tell(TimerReceiver.STOP)
        assertEquals(0, notices.size())
        assertEquals(emptyList<Countdown>(), Timers.list(context))
    }

    @Test fun severalTimersDontDisturbEachOther() {
        val tea = Timers.start(context, 180_000)
        val rice = Timers.start(context, 600_000)
        assertEquals(2, alarms.size)
        assertEquals(2, notices.size())
        TimerReceiver().onReceive(context, Intent(TimerReceiver.RING).putExtra(TimerReceiver.ID, tea.id))
        assertEquals(listOf(true, false), Timers.list(context).map { it.ringing })
        Timers.remove(context, tea.id)
        assertEquals(rice.id, Timers.list(context).single().id)
        assertEquals(1, alarms.size)
        assertEquals(listOf(600_000L, 180_000L), Timers.lengths(context))
    }

    @Test fun aMinuteMore() {
        val timer = Countdown().start(60_000, now = 0).longer(60_000)
        assertEquals(110_000, timer.left(10_000))
        assertEquals(120_000, timer.total)
    }

    @Test fun lapsShowTheirOwnLength() {
        assertEquals(listOf(5L, 3L, 7L), lapLengths(listOf(5, 8, 15)))
        assertEquals("Lap 1\t5\t5\nLap 2\t3\t8", lapsText(listOf(5, 8)) { "$it" })
    }

    @Test fun theScreen() {
        ActivityScenario.launch<TimerActivity>(Intent(context, TimerActivity::class.java).putExtra(TimerActivity.TAB, "TIMER")).use {
            compose.onNodeWithContentDescription("Start").assertIsNotEnabled()
            listOf("1", "3", "0").forEach { compose.onNodeWithText(it).performClick() }
            compose.onNodeWithText("00h 01m 30s").assertIsDisplayed()
            save("timer")
            compose.onNodeWithContentDescription("Start").performClick()
            save("timer-on")
            compose.onNodeWithContentDescription("Pause").performClick()
            assertFalse(Timers.list(context).single().running)
            compose.onNodeWithContentDescription("New timer").performClick()
            compose.onNodeWithText("5 min").performClick()
            compose.onNodeWithContentDescription("Pause 5 min").assertIsDisplayed()
            save("timers")
            Timers.list(context).forEach { t -> Timers.remove(context, t.id) }
            compose.onNodeWithText("Stopwatch").performClick()
            compose.onNodeWithContentDescription("Start").performClick()
            compose.onNodeWithText("Lap").performClick()
            compose.onNodeWithText("Lap 1").assertExists()
            save("stopwatch")
            compose.onNodeWithContentDescription("Stop").performClick()
            compose.onNodeWithText("Reset").performClick()
            assertEquals(Stopwatch(), Timers.stopwatch(context))
        }
    }

    private fun save(name: String) {
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
