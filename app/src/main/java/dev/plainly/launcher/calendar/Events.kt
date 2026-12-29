package dev.plainly.launcher.calendar

import dev.plainly.launcher.ui.t
import android.provider.CalendarContract
import android.content.Intent
import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/** One time an event happens; a repeating one has many. */
data class Event(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val place: String)

/** The first and last day it touches. */
fun Event.days(zone: ZoneId): ClosedRange<LocalDate> {
    // Android keeps whole days in UTC, wherever the phone is.
    val at = if (allDay) ZoneOffset.UTC else zone
    fun day(time: Long) = Instant.ofEpochMilli(time).atZone(at).toLocalDate()
    // One that ends at midnight isn't on the day that starts then.
    return day(begin)..day(maxOf(begin, end - 1))
}

/** What is on each day from [from] to [to], whole days first. */
fun byDay(events: List<Event>, from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, List<Event>> {
    val days = mutableMapOf<LocalDate, MutableList<Event>>()
    events.sortedWith(compareByDescending<Event> { it.allDay }.thenBy { it.begin }.thenBy { it.title }).forEach { event ->
        val on = event.days(zone)
        var day = maxOf(on.start, from)
        while (day <= minOf(on.endInclusive, to)) {
            days.getOrPut(day) { mutableListOf() } += event
            day = day.plusDays(1)
        }
    }
    return days
}

/** The next event with a time of its own that starts within a day of [now]. */
fun nextEvent(events: List<Event>, now: Long) =
    events.filter { !it.allDay && it.begin > now && it.begin < now + 24 * 3_600_000 }.minByOrNull { it.begin }

/** What is still to come or going on today, whole days first. */
fun leftToday(events: List<Event>, now: Long, zone: ZoneId): List<Event> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return byDay(events, today, today, zone)[today].orEmpty().filter { it.allDay || it.end > now || it.begin >= now }
}

/** Each event once, at its next time. */
fun findEvents(events: List<Event>, query: String) =
    events.filter { it.title.contains(query.trim(), ignoreCase = true) }.sortedBy { it.begin }.distinctBy { it.id }

/** Opens it in the phone's calendar app. */
fun Event.view(): Intent = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(Events.CONTENT_URI, id))
    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)

/** The days of [month] in rows of seven, with nulls before the first. */
fun monthGrid(month: YearMonth, weekStart: DayOfWeek): List<List<LocalDate?>> {
    val before = (month.atDay(1).dayOfWeek.value - weekStart.value + 7) % 7
    return (List(before) { null } + (1..month.lengthOfMonth()).map(month::atDay)).chunked(7)
}

/** Everything in the calendars that are switched on in the phone's own calendar app. */
fun loadEvents(context: Context, from: LocalDate, to: LocalDate, zone: ZoneId): List<Event> {
    // A day more on both sides: whole days are kept in UTC.
    val uri = Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        ContentUris.appendId(it, to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli())
    }.build()
    val columns = arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION)
    val wanted = "${Instances.VISIBLE} = 1 AND (${Instances.STATUS} IS NULL OR ${Instances.STATUS} != ${Events.STATUS_CANCELED})"
    return context.contentResolver.query(uri, columns, wanted, null, null)?.use { rows ->
        buildList {
            while (rows.moveToNext()) add(
                Event(
                    rows.getLong(0), rows.getString(1)?.trim().orEmpty().ifEmpty { t("No title") }, rows.getLong(2), rows.getLong(3),
                    rows.getInt(4) == 1, rows.getString(5)?.trim().orEmpty(),
                ),
            )
        }
    }.orEmpty()
}
