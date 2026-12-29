package dev.plainly.launcher.calendar

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract.Instances
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.plainly.launcher.ui.PlainlyTheme
import dev.plainly.launcher.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class CalendarTest {
    @get:Rule val compose = createComposeRule()

    private val here = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 12, 29)

    private fun at(text: String, zone: ZoneId = here) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private fun event(title: String, begin: String, end: String, zone: ZoneId = here, place: String = "") =
        Event(title.hashCode().toLong(), title, at(begin, zone), at(end, zone), false, place)
    private fun wholeDay(title: String, first: String, after: String) =
        Event(1, title, at("${first}T00:00", ZoneOffset.UTC), at("${after}T00:00", ZoneOffset.UTC), true, "")

    /** Kept in UTC, so read in the phone's own time it would start a day early or late. */
    @Test fun aWholeDayIsTheSameDayEverywhere() {
        listOf("America/Los_Angeles", "Asia/Kolkata", "Pacific/Auckland").forEach { place ->
            val on = wholeDay("Birthday", "2026-12-29", "2026-12-30").days(ZoneId.of(place))
            assertEquals(today..today, on)
        }
    }

    @Test fun anEventIsOnEveryDayItTouchesButNotTheMidnightItEnds() {
        assertEquals(today..today, event("Party", "2026-12-29T20:00", "2026-12-30T00:00").days(here))
        assertEquals(today..today.plusDays(1), event("Night train", "2026-12-29T22:00", "2026-12-30T07:00").days(here))
        assertEquals(today..today, event("Reminder", "2026-12-29T22:00", "2026-12-29T22:00").days(here))
        val long = byDay(listOf(wholeDay("Lease", "1990-01-01", "2090-01-01")), today, today.plusDays(1), here)
        assertEquals(setOf(today, today.plusDays(1)), long.keys)
    }

    @Test fun homeShowsWhatIsStillToCome() {
        val events = listOf(
            event("Breakfast", "2026-12-29T08:00", "2026-12-29T09:00"), wholeDay("Holiday", "2026-12-29", "2026-12-30"),
            event("Lunch", "2026-12-29T12:00", "2026-12-29T13:00"), event("Dentist", "2026-12-29T15:00", "2026-12-29T15:30"),
            event("Flight", "2026-12-30T06:00", "2026-12-30T09:00"),
        )
        val noon = at("2026-12-29T12:10")
        assertEquals(listOf("Holiday", "Lunch", "Dentist"), leftToday(events, noon, here).map { it.title })
        assertEquals("Dentist", nextEvent(events, noon)?.title)
        assertEquals("Flight", nextEvent(events, at("2026-12-29T16:00"))?.title)
        assertEquals(null, nextEvent(events, at("2026-12-29T05:00"))?.title.takeIf { it == "Holiday" })
        val weekly = event("Dentist", "2027-01-05T15:00", "2027-01-05T15:30")
        assertEquals(listOf(events[3]), findEvents(events + weekly, " dent "))
    }

    @Test fun wholeDaysComeFirst() {
        val day = byDay(listOf(event("Lunch", "2026-12-29T12:00", "2026-12-29T13:00"), wholeDay("Holiday", "2026-12-29", "2026-12-30")), today, today, here)
        assertEquals(listOf("Holiday", "Lunch"), day[today]!!.map { it.title })
    }

    @Test fun theMonthStartsOnTheRightWeekday() {
        // 1 December 2026 is a Tuesday.
        assertEquals(1, monthGrid(YearMonth.of(2026, 12), DayOfWeek.MONDAY)[0].count { it == null })
        assertEquals(2, monthGrid(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)[0].count { it == null })
        YearMonth.of(2026, 1).let { start -> (0L..60L).forEach { assertTrue(monthGrid(start.plusMonths(it), DayOfWeek.SUNDAY).size <= 6) } }
    }

    class FakeCalendars : ContentProvider() {
        var asked: Uri? = null
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, sort: String?): Cursor {
            asked = uri
            return MatrixCursor(columns).apply {
                newRow().add(Instances.EVENT_ID, 7L).add(Instances.TITLE, null).add(Instances.BEGIN, 10L).add(Instances.END, 20L).add(Instances.ALL_DAY, 0)
            }
        }
        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?) = error("only reads")
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = error("only reads")
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = error("only reads")
    }

    @Test fun eventsAreReadFromThePhone() {
        val calendars = Robolectric.buildContentProvider(FakeCalendars::class.java).create("com.android.calendar").get()
        val found = loadEvents(ApplicationProvider.getApplicationContext(), today, today, ZoneOffset.UTC)
        assertEquals(listOf(Event(7, "No title", 10, 20, false, "")), found)
        assertEquals(listOf("${at("2026-12-28T00:00", ZoneOffset.UTC)}", "${at("2026-12-31T00:00", ZoneOffset.UTC)}"), calendars.asked!!.pathSegments.takeLast(2))
    }

    private val opened = mutableListOf<String>()
    private val added = mutableListOf<LocalDate>()

    private fun show(mode: ThemeMode = ThemeMode.LIGHT) {
        val events = listOf(
            event("Dentist", "2026-12-29T09:30", "2026-12-29T10:00", place = "High Street 4"), wholeDay("Mia's birthday", "2026-12-29", "2026-12-30"),
            event("Dinner", "2026-12-31T19:00", "2026-12-31T22:00"), event("Back to work", "2027-01-04T09:00", "2027-01-04T10:00"),
        )
        compose.setContent {
            PlainlyTheme(mode) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    CalendarScreen(today, 0, { _, _ -> events }, { opened += it.title }, { added += it })
                }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String) = File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use {
        compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }

    @Test fun aDayShowsWhatIsOnAndOpensIt() {
        show()
        shot("calendar")
        compose.onNodeWithText("December 2026").assertIsDisplayed()
        compose.onNodeWithText("Mia's birthday").assertIsDisplayed()
        compose.onNodeWithText("Dentist").performClick()
        compose.onNodeWithContentDescription("Thursday 31 December, 1 event").performClick()
        compose.onNodeWithText("Dinner").assertIsDisplayed()
        compose.onNodeWithText("Dentist").assertDoesNotExist()
        compose.onNodeWithContentDescription("New event").performClick()
        compose.onNodeWithContentDescription("Wednesday 30 December").performClick()
        compose.onNodeWithText("Nothing planned").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("Dentist"), opened); assertEquals(listOf(LocalDate.of(2026, 12, 31)), added) }
    }

    @Test fun swipingChangesTheMonthAndTodayComesBack() {
        show(ThemeMode.DARK)
        shot("calendar-dark")
        compose.onNodeWithContentDescription("Tuesday 15 December").performTouchInput { swipe(center, center - androidx.compose.ui.geometry.Offset(600f, 0f), 150) }
        compose.waitForIdle()
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        compose.onNodeWithText("Friday 1 January").assertIsDisplayed()
        compose.onNodeWithText("Today").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("December 2026").assertIsDisplayed()
        compose.onNodeWithText("Dentist").assertIsDisplayed()
    }
}
