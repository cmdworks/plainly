package dev.plainly.launcher.clock

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class AlarmRulesTest {
    private val london = ZoneId.of("Europe/London")
    private fun at(text: String, zone: ZoneId = london) = LocalDateTime.parse(text).atZone(zone).toInstant()

    @Test fun onceRingsTodayOrTomorrow() {
        val alarm = Alarm(1, 7, 30)
        assertEquals(at("2026-12-28T07:30"), alarm.next(at("2026-12-28T06:00"), london))
        assertEquals(at("2026-12-29T07:30"), alarm.next(at("2026-12-28T07:30"), london))
        assertNull(alarm.copy(on = false).next(at("2026-12-28T06:00"), london))
    }

    @Test fun repeatsOnItsDays() {
        // 28 December 2026 is a Monday.
        val alarm = Alarm(1, 7, 30, days = setOf(1, 5))
        assertEquals(at("2027-01-01T07:30"), alarm.next(at("2026-12-28T08:00"), london))
        val weekly = Alarm(1, 7, 30, days = setOf(1))
        assertEquals(at("2027-01-04T07:30"), weekly.next(at("2026-12-28T07:30"), london))
    }

    @Test fun skippingLeavesOutOneDay() {
        val alarm = Alarm(1, 7, 30, days = (1..7).toSet()).skipNext(at("2026-12-28T06:00"), london)
        assertEquals(at("2026-12-29T07:30"), alarm.next(at("2026-12-28T06:00"), london))
        assertNull(alarm.rung(at("2026-12-29T07:30"), london).skipped)
        // A weekly alarm that is skipped rings a week later.
        val weekly = Alarm(1, 7, 30, days = setOf(1)).skipNext(at("2026-12-28T06:00"), london)
        assertEquals(at("2027-01-04T07:30"), weekly.next(at("2026-12-28T06:00"), london))
    }

    @Test fun snoozeRingsEvenAfterAOnceAlarmIsDone() {
        val rung = Alarm(1, 7, 30).rung(at("2026-12-28T07:30"), london)
        assertFalse(rung.on)
        val snoozed = rung.copy(snoozed = at("2026-12-28T07:40").toEpochMilli())
        assertEquals(at("2026-12-28T07:40"), snoozed.next(at("2026-12-28T07:31"), london))
        assertNull(snoozed.rung(at("2026-12-28T07:40"), london).next(at("2026-12-28T07:40"), london))
    }

    @Test fun aRepeatingAlarmStaysOn() {
        assertTrue(Alarm(1, 7, 30, days = setOf(1)).rung(at("2026-12-28T07:30"), london).on)
    }

    @Test fun clockChanges() {
        // 28 March 2027: 01:00 becomes 02:00, so 01:30 doesn't exist. It must still ring.
        assertEquals(at("2027-03-28T02:30"), Alarm(1, 1, 30).next(at("2027-03-28T00:00"), london))
        // 31 October 2027: 01:30 happens twice. It rings once.
        val first = Alarm(1, 1, 30).next(at("2027-10-31T00:00"), london)!!
        assertEquals(LocalDate.of(2027, 11, 1), Alarm(1, 1, 30).next(first, london)!!.atZone(london).toLocalDate())
    }

    @Test fun whichAreDue() {
        val seven = Alarm(1, 7, 0); val also = Alarm(2, 7, 0, days = setOf(1)); val later = Alarm(3, 8, 0)
        val planned = nextRing(listOf(seven, also, later), at("2026-12-28T06:00"), london)!!
        assertEquals(at("2026-12-28T07:00"), planned)
        assertEquals(listOf(seven, also), dueAt(listOf(seven, also, later), planned, london))
    }

    @Test fun typedTimes() {
        assertEquals(LocalTime.of(7, 0), typedAlarm("7", null))
        assertEquals(LocalTime.of(12, 0), typedAlarm("12", null))
        assertEquals(LocalTime.of(7, 30), typedAlarm("730", null))
        assertEquals(LocalTime.of(19, 30), typedAlarm("730", pm = true))
        assertEquals(LocalTime.of(0, 15), typedAlarm("1215", pm = false))
        assertEquals(LocalTime.of(12, 15), typedAlarm("1215", pm = true))
        assertEquals(LocalTime.of(0, 0), typedAlarm("0", null))
        listOf("", "25", "760", "2400").forEach { assertNull(it, typedAlarm(it, null)) }
        assertNull(typedAlarm("13", pm = true))
    }

    @Test fun words() {
        assertEquals("in 7 h 20 min", untilLabel(Duration.ofMinutes(440)))
        assertEquals("in less than a minute", untilLabel(Duration.ofSeconds(20)))
        assertEquals("in 5 min", untilLabel(Duration.ofSeconds(281)))
        assertEquals("in 2 days 3 h", untilLabel(Duration.ofHours(51)))
        assertEquals("in 1 day", untilLabel(Duration.ofHours(24)))
        assertEquals("Weekdays", daysLabel(setOf(1, 2, 3, 4, 5)))
        assertEquals("Weekends", daysLabel(setOf(6, 7)))
        assertEquals("Every day", daysLabel((1..7).toSet()))
        assertEquals("Mon, Wed", daysLabel(setOf(3, 1)))
        assertEquals("Once", daysLabel(emptySet()))
    }

    @Test fun nights() {
        val bed = Bedtime(true, 22, 30, 7, 0)
        assertEquals(at("2026-12-28T22:30"), bed.nightAt(at("2026-12-29T03:00"), london))
        assertEquals(at("2026-12-28T22:30"), bed.nightAt(at("2026-12-28T22:30"), london))
        assertNull(bed.nightAt(at("2026-12-29T07:00"), london))
        assertNull(bed.copy(on = false).nightAt(at("2026-12-29T03:00"), london))
        assertEquals(at("2026-12-29T07:00"), bed.nextEdge(at("2026-12-29T03:00"), london))
        assertEquals(at("2026-12-29T22:30"), bed.nextEdge(at("2026-12-29T07:00"), london))
        // Bed after midnight.
        val late = Bedtime(true, 1, 0, 9, 0)
        assertEquals(at("2026-12-29T01:00"), late.nightAt(at("2026-12-29T02:00"), london))
        assertNull(late.nightAt(at("2026-12-29T00:30"), london))
    }

    @Test fun timesElsewhere() {
        val now = at("2026-12-28T20:00")
        assertEquals("9 h ahead, tomorrow", differenceLabel(ZoneId.of("Asia/Tokyo"), london, now))
        assertEquals("5 h 30 min ahead, tomorrow", differenceLabel(ZoneId.of("Asia/Kolkata"), london, now))
        assertEquals("5 h behind", differenceLabel(ZoneId.of("America/New_York"), london, now))
        assertEquals("Same time", differenceLabel(ZoneId.of("Europe/Lisbon"), london, now))
        assertEquals("8 h behind, yesterday", differenceLabel(ZoneId.of("America/Los_Angeles"), london, at("2026-12-28T02:00")))
    }
}
