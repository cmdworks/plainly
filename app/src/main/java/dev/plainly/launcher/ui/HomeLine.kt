package dev.plainly.launcher.ui

import dev.plainly.launcher.notes.CHECK
import dev.plainly.launcher.notes.Note
import dev.plainly.launcher.notes.markerOf
import java.time.LocalDateTime
import java.time.LocalTime

/** How much of the day is over, 0 to 1. */
fun dayPassed(time: LocalTime) = (time.hour * 60 + time.minute) / 1440f

/** The one line under the clock: the next alarm or event if it is within a day, else what is left on a pinned list. */
fun homeLine(
    now: LocalDateTime, alarm: LocalDateTime?, notes: List<Note>, event: Pair<String, LocalDateTime>? = null, clock: (LocalTime) -> String,
): String? {
    if (event != null && event.second.isAfter(now) && (alarm == null || !alarm.isAfter(now) || event.second.isBefore(alarm))) {
        val (title, at) = event
        return if (at.toLocalDate() == now.toLocalDate()) t("%s at %s", title, clock(at.toLocalTime()))
        else t("%s at %s tomorrow", title, clock(at.toLocalTime()))
    }
    if (alarm != null && alarm.isAfter(now) && alarm.isBefore(now.plusDays(1))) {
        return t(if (alarm.toLocalDate() == now.toLocalDate()) t("Alarm at %s") else t("Alarm at %s tomorrow"), clock(alarm.toLocalTime()))
    }
    return notes.filter { it.pinned && !it.locked && it.deleted == null }.firstNotNullOfOrNull { note ->
        val left = note.text.lines().count { markerOf(it) == CHECK }
        if (left == 0) null else t("%s, %s left", note.title, left)
    }
}
