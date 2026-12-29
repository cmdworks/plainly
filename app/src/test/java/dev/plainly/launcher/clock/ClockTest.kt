package dev.plainly.launcher.clock

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import android.os.Vibrator
import android.provider.AlarmClock
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.BuiltIn
import dev.plainly.launcher.timer.TimerActivity
import dev.plainly.launcher.timer.askedAlarm
import dev.plainly.launcher.timer.digitsFor
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ClockTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val notices get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val zone = ZoneId.systemDefault()
    private val all = (1..7).toSet()

    @Before fun ready() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        BuiltIn.TIMER.set(context, true)
        Alarms.set(context, emptyList())
        Nights.set(context, Bedtime())
        World.set(context, emptyList())
        while (shadowOf(context).nextStartedService != null) Unit
    }

    /** An alarm that is due in [minutes] from now. */
    private fun soon(id: Int, minutes: Long, days: Set<Int> = all) =
        Instant.now().plusSeconds(minutes * 60).atZone(zone).let { Alarm(id, it.hour, it.minute, days) }

    @Test fun androidHoldsOnlyTheNextAlarm() {
        Alarms.set(context, listOf(soon(1, 120), soon(2, 60)))
        assertEquals(Alarms.next(context)!!.toEpochMilli(), alarms.single().triggerAtMs)
        assertNotNull(alarms.single().alarmClockInfo)
        Alarms.switch(context, Alarms.list(context)[1], false)
        assertEquals(Alarms.list(context)[0].next(Instant.now(), zone)!!.toEpochMilli(), alarms.single().triggerAtMs)
        Alarms.set(context, emptyList())
        assertEquals(0, alarms.size)
    }

    @Test fun withoutExactTimeItIsStillPlanned() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        Alarms.set(context, listOf(soon(1, 60)))
        assertEquals(1, alarms.size)
    }

    @Test fun switchedOffTheClockIsQuiet() {
        Alarms.set(context, listOf(soon(1, 60)))
        BuiltIn.TIMER.set(context, false)
        assertEquals(0, alarms.size)
        assertEquals(1, Alarms.list(context).size)
        BuiltIn.TIMER.set(context, true)
        assertEquals(1, alarms.size)
    }

    @Test fun whenDueItRingsAndPlansTheNextDay() {
        Alarms.set(context, listOf(soon(1, 60), soon(2, 60, days = emptySet())))
        val due = Alarms.next(context)!!
        Alarms.refresh(context, due)
        assertArrayEquals(intArrayOf(1, 2), shadowOf(context).nextStartedService.getIntArrayExtra("ids"))
        assertEquals(listOf(true, false), Alarms.list(context).map { it.on })
        // Called again in the same moment, by the app opening: nothing twice.
        Alarms.refresh(context, due)
        assertNull(shadowOf(context).nextStartedService)
    }

    @Test fun afterALongTimeOffItSaysWhatWasMissed() {
        Alarms.set(context, listOf(soon(1, 60).copy(label = "Work")))
        Alarms.refresh(context, Alarms.next(context)!!.plusSeconds(3600))
        assertNull(shadowOf(context).nextStartedService)
        assertEquals("Missed alarm", notices.allNotifications.single().extras.getString("android.title"))
    }

    @Test fun afterAShortRestartItStillRings() {
        Alarms.set(context, listOf(soon(1, 60)))
        Alarms.refresh(context, Alarms.next(context)!!.plusSeconds(240))
        assertNotNull(shadowOf(context).nextStartedService)
    }

    @Test fun ringingCanBeSnoozedAndStopped() {
        Alarms.set(context, listOf(soon(1, 60).copy(label = "Work", snooze = 5)))
        fun started(action: String) = Intent(context, Ringer::class.java).setAction(action).putExtra("ids", intArrayOf(1))
        val service = Robolectric.buildService(Ringer::class.java, started("start")).create().startCommand(0, 1)
        assertEquals(listOf("Work"), Ringer.now.map { it.label })
        val notice = shadowOf(service.get()).lastForegroundNotification
        assertEquals(listOf("Snooze", "Stop"), notice.actions.map { it.title.toString() })
        assertNotNull(notice.fullScreenIntent)
        service.withIntent(started("snooze")).startCommand(0, 2)
        val again = Alarms.list(context).single().snoozed!! - System.currentTimeMillis()
        assertTrue("$again", again in 280_000..301_000)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
        assertTrue(Ringer.now.isEmpty())
    }

    @Test fun vibrationGoesOnWhenTheScreenTurnsOff() {
        val vibrator = context.getSystemService(Vibrator::class.java)
        /** Android ends every app's vibration as the screen turns off. */
        fun screenOff() {
            vibrator.cancel()
            context.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        }
        fun ring(vibrate: Boolean): ServiceController<Ringer> {
            Alarms.set(context, listOf(soon(1, 60).copy(vibrate = vibrate)))
            return Robolectric.buildService(Ringer::class.java, Intent(context, Ringer::class.java).setAction("start").putExtra("ids", intArrayOf(1)))
                .create().startCommand(0, 1)
        }
        val service = ring(true)
        assertTrue(shadowOf(vibrator).isVibrating)
        screenOff()
        assertTrue(shadowOf(vibrator).isVibrating)
        service.destroy()
        screenOff()
        assertFalse(shadowOf(vibrator).isVibrating)
        val still = ring(false)
        screenOff()
        assertFalse(shadowOf(vibrator).isVibrating)
        still.destroy()
    }

    @Test fun theRingScreenComesBackWhenTheScreenTurnsOff() {
        Alarms.set(context, listOf(soon(1, 60)))
        val service = Robolectric.buildService(Ringer::class.java, Intent(context, Ringer::class.java).setAction("start").putExtra("ids", intArrayOf(1)))
            .create().startCommand(0, 1)
        /** Android opens the ring screen only for a notice it hasn't seen, so each one needs its own number. */
        fun newNoticeAfterScreenOff(): Boolean {
            val before = shadowOf(service.get()).lastForegroundNotificationId
            context.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            return shadowOf(service.get()).lastForegroundNotificationId != before
        }
        assertTrue(newNoticeAfterScreenOff())
        assertTrue(newNoticeAfterScreenOff())
        // Already in front, it is still there when the screen comes on.
        val screen = Robolectric.buildActivity(RingActivity::class.java).setup()
        assertFalse(newNoticeAfterScreenOff())
        // Left for another app.
        screen.userLeaving().pause().stop()
        assertTrue(newNoticeAfterScreenOff())
        service.destroy()
        screen.destroy()
    }

    @Test fun aBackupWithAWrongTimeDoesNoHarm() {
        Alarms.set(context, listOf(Alarm(1, 99, 0), Alarm(2, 7, 0), Alarm(3, 7, 0, days = setOf(9))))
        assertEquals(listOf(2), Alarms.list(context).map { it.id })
        World.set(context, listOf(City("Nowhere", "", "Nope/Nowhere"), City("Tokyo", "Japan", "Asia/Tokyo")))
        assertEquals(listOf("Tokyo"), World.cities(context).map { it.name })
    }

    @Test fun bedtimeIsDarkRemindsAndWakes() {
        val now = Instant.now()
        val start = now.minusSeconds(300).atZone(zone)
        val end = now.plusSeconds(3600).atZone(zone)
        Nights.set(context, Bedtime(true, start.hour, start.minute, end.hour, end.minute))
        assertTrue(Nights.dark)
        assertEquals(0, notices.size())
        Nights.refresh(context, remind = true)
        assertEquals("Time for bed", notices.allNotifications.single().extras.getString("android.title"))
        Nights.refresh(context, now = now.plusSeconds(3700))
        assertFalse(Nights.dark)
    }

    @Test fun doNotDisturbOnlyEndsWhatItBegan() {
        val manager = context.getSystemService(NotificationManager::class.java)
        notices.setNotificationPolicyAccessGranted(true)
        manager.notificationPolicy = NotificationManager.Policy(NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS, 0, 0)
        val now = Instant.now()
        val start = now.minusSeconds(300).atZone(zone); val end = now.plusSeconds(3600).atZone(zone)
        val bed = Bedtime(true, start.hour, start.minute, end.hour, end.minute, quiet = true)
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        Nights.set(context, bed)
        assertNotEquals(NotificationManager.INTERRUPTION_FILTER_ALL, manager.currentInterruptionFilter)
        // Turned off by hand in the night: it stays off.
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        Nights.refresh(context)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, manager.currentInterruptionFilter)
        Nights.set(context, bed.copy(on = false))
        // On before the night began: not ours to end.
        manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        Nights.set(context, bed)
        Nights.set(context, bed.copy(on = false))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, manager.currentInterruptionFilter)
    }

    @Test fun citiesAreFound() {
        val cities = allCities()
        listOf("Mumbai" to "Asia/Kolkata", "Tokyo" to "Asia/Tokyo", "London" to "Europe/London", "San Francisco" to "America/Los_Angeles").forEach { (name, zone) ->
            assertEquals(name, zone, cities.firstOrNull { it.name == name }?.zone)
        }
        assertTrue(matches(City("São Paulo", "Brazil", "x"), "sao"))
        assertTrue(matches(City("New York", "United States", "x"), "york"))
        assertFalse(matches(City("New York", "United States", "x"), "ork"))
        assertEquals("1 h 15 min later", movedLabel(5)); assertEquals("2 h earlier", movedLabel(-8))
    }

    @Test fun otherAppsCanAsk() {
        val alarm = askedAlarm(
            Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, 6).putExtra(AlarmClock.EXTRA_MINUTES, 45)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Run").putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, arrayListOf(1, 2)),
        )!!
        assertEquals(setOf(7, 1), alarm.days); assertEquals("Run", alarm.label)
        assertNull(askedAlarm(Intent(AlarmClock.ACTION_SET_ALARM)))
        assertEquals("130", digitsFor(90)); assertEquals("", digitsFor(0))
    }

    private fun open(tab: String, check: () -> Unit) = ActivityScenario.launch<TimerActivity>(
        Intent(context, TimerActivity::class.java).putExtra(TimerActivity.TAB, tab),
    ).use { check() }

    @Test fun makingAndChangingAnAlarm() = open("ALARM") {
        shot("alarm-none")
        compose.onNodeWithContentDescription("New alarm").performClick()
        compose.onNodeWithContentDescription("Save").assertIsNotEnabled()
        listOf("7", "3", "0").forEach { compose.onNode(hasText(it) and hasClickAction()).performClick() }
        compose.onNodeWithContentDescription("Monday").performClick()
        compose.waitForIdle(); shot("alarm-new")
        compose.onNodeWithContentDescription("Save").performClick()
        assertEquals(Alarm(1, 7, 30, setOf(1)), Alarms.list(context).single())
        Alarms.put(context, Alarm(2, 9, 0, setOf(6, 7), label = "Weekend", on = false))
        compose.waitForIdle(); shot("alarm-list")
        compose.onNodeWithContentDescription("Alarm 7:30 AM", useUnmergedTree = true).performClick()
        assertFalse(Alarms.list(context).first().on)
        compose.onNodeWithContentDescription("Alarm 7:30 AM", useUnmergedTree = true).performClick()
        compose.onAllNodesWithText("7:30 AM").onLast().performClick()
        compose.onNodeWithText("Skip the next one").performScrollTo().performClick()
        assertNotNull(Alarms.list(context).first().skipped)
        shot("alarm-details")
        compose.onNodeWithText("15 min").performScrollTo().performClick()
        assertEquals(15, Alarms.list(context).first().snooze)
        compose.onNodeWithContentDescription("Delete alarm").performClick()
        assertEquals(listOf(2), Alarms.list(context).map { it.id })
        compose.onNodeWithText("Bedtime").performClick()
        compose.onNodeWithText("Go to bed").assertIsDisplayed()
        shot("bedtime")
    }

    @Test fun missingRightsAreSaid() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        open("ALARM") {
            compose.onNodeWithText("Open the switch").assertDoesNotExist()
            Alarms.set(context, listOf(soon(1, 60)))
            compose.onNodeWithText("Open the switch").assertIsDisplayed()
        }
    }

    @Test fun world() = open("WORLD") {
        World.set(context, listOf(City("Tokyo", "Japan", "Asia/Tokyo"), City("Mumbai", "India", "Asia/Kolkata"), City("New York", "United States", "America/New_York")))
        compose.onNodeWithText("Tokyo").assertIsDisplayed()
        shot("world")
        compose.onNodeWithContentDescription("More for Tokyo").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("Tokyo").assertDoesNotExist()
    }

    @Test fun theNightClockDraws() {
        Alarms.set(context, listOf(soon(1, 60)))
        val bitmap = Bitmap.createBitmap(1688, 780, Bitmap.Config.ARGB_8888)
        NightFace(context).apply { layout(0, 0, 1688, 780) }.draw(android.graphics.Canvas(bitmap))
        save("night-clock", bitmap)
    }

    private fun shot(name: String) = save(name, compose.onRoot().captureToImage().asAndroidBitmap())

    private fun save(name: String, bitmap: Bitmap) {
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
