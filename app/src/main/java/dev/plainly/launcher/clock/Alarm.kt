package dev.plainly.launcher.clock

import dev.plainly.launcher.ui.t
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@Serializable
data class Alarm(
    val id: Int, val hour: Int, val minute: Int,
    /** Monday is 1. None: it rings once. */
    val days: Set<Int> = emptySet(),
    val label: String = "", val on: Boolean = true,
    /** Null: the phone's own alarm sound. */
    val sound: String? = null, val soundName: String? = null,
    val rising: Boolean = true, val vibrate: Boolean = true,
    /** Minutes. */
    val snooze: Int = 10,
    /** The one day it stays quiet, as days since 1970. */
    val skipped: Long? = null,
    /** When it rings again after a snooze. */
    val snoozed: Long? = null,
) {
    val time: LocalTime get() = LocalTime.of(hour, minute)

    private fun regular(after: Instant, zone: ZoneId): Instant? {
        if (!on) return null
        val today = after.atZone(zone).toLocalDate()
        // Two weeks covers a weekly alarm whose next day is skipped.
        return (0L..14L).asSequence().map(today::plusDays)
            .filter { (days.isEmpty() || it.dayOfWeek.value in days) && it.toEpochDay() != skipped }
            .map { it.atTime(time).atZone(zone).toInstant() }.firstOrNull { it.isAfter(after) }
    }

    fun next(after: Instant, zone: ZoneId): Instant? =
        listOfNotNull(snoozed?.let(Instant::ofEpochMilli)?.takeIf { it.isAfter(after) }, regular(after, zone)).minOrNull()

    fun skipNext(now: Instant, zone: ZoneId) =
        copy(skipped = copy(skipped = null).regular(now, zone)?.atZone(zone)?.toLocalDate()?.toEpochDay())

    /** What is left of it once it has rung at [at]. */
    fun rung(at: Instant, zone: ZoneId) = copy(
        on = on && (days.isNotEmpty() || snoozed == at.toEpochMilli()),
        snoozed = snoozed?.takeIf { it > at.toEpochMilli() },
        skipped = skipped?.takeIf { it > at.atZone(zone).toLocalDate().toEpochDay() },
    )
}

fun nextRing(alarms: List<Alarm>, after: Instant, zone: ZoneId): Instant? = alarms.mapNotNull { it.next(after, zone) }.minOrNull()

fun dueAt(alarms: List<Alarm>, at: Instant, zone: ZoneId) = alarms.filter { it.next(at.minusMillis(1), zone) == at }

/** "7" is 7:00 and "730" is 7:30. [pm] is null on a 24-hour phone. */
fun typedAlarm(digits: String, pm: Boolean?): LocalTime? {
    if (digits.isEmpty()) return null
    val hour = (if (digits.length <= 2) digits else digits.dropLast(2)).toInt()
    val minute = if (digits.length <= 2) 0 else digits.takeLast(2).toInt()
    if (minute > 59) return null
    if (pm == null) return if (hour <= 23) LocalTime.of(hour, minute) else null
    return if (hour in 1..12) LocalTime.of(hour % 12 + if (pm) 12 else 0, minute) else null
}

fun untilLabel(left: Duration): String {
    if (left.seconds < 60) return t("in less than a minute")
    // Rounded up, so 7:00 is "in 5 min" from 6:55 and some seconds.
    val minutes = (left.seconds + 59) / 60
    val days = minutes / 1440
    val hours = minutes / 60 % 24
    return t("in %s", when {
        days > 0 -> (if (days == 1L) t("1 day") else t("%s days", days)) + if (hours > 0) " " + t("%s h", hours) else ""
        hours > 0 -> t("%s h", hours) + if (minutes % 60 > 0) " " + t("%s min", minutes % 60) else ""
        else -> t("%s min", minutes)
    })
}

fun dayName(day: Int, style: TextStyle = TextStyle.SHORT): String = DayOfWeek.of(day).getDisplayName(style, Locale.getDefault())

fun daysLabel(days: Set<Int>) = when (days) {
    emptySet<Int>() -> t("Once")
    (1..7).toSet() -> t("Every day")
    (1..5).toSet() -> t("Weekdays")
    setOf(6, 7) -> t("Weekends")
    else -> days.sorted().joinToString(", ") { dayName(it) }
}

@Serializable
data class Bedtime(
    val on: Boolean = false, val hour: Int = 22, val minute: Int = 30, val wakeHour: Int = 7, val wakeMinute: Int = 0,
    /** Do Not Disturb through the night. */
    val quiet: Boolean = false,
    /** Plainly is dark through the night. */
    val dark: Boolean = true,
) {
    private fun on(day: LocalDate, zone: ZoneId): Pair<Instant, Instant> {
        val start = day.atTime(hour, minute)
        val wake = LocalTime.of(wakeHour, wakeMinute)
        return start.atZone(zone).toInstant() to
            (if (wake > start.toLocalTime()) day else day.plusDays(1)).atTime(wake).atZone(zone).toInstant()
    }

    private fun around(now: Instant, zone: ZoneId) = now.atZone(zone).toLocalDate().let { today -> (-1L..1L).map { on(today.plusDays(it), zone) } }

    /** When the night that [now] is part of began. */
    fun nightAt(now: Instant, zone: ZoneId): Instant? =
        if (!on) null else around(now, zone).firstOrNull { (start, end) -> !now.isBefore(start) && now.isBefore(end) }?.first

    fun nextEdge(now: Instant, zone: ZoneId): Instant? =
        if (!on) null else around(now, zone).flatMap { it.toList() }.filter { it.isAfter(now) }.minOrNull()
}
