package dev.remindly

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class TimingTest {
    private val zone = ZoneId.of("Europe/Sofia")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun reminder() = Reminder(title = "Test", anchor = 100_000, zone = zone.id, generation = 1)

    @Test fun creationValidation() {
        assertNotNull(Timing.validate(" ", 200, 100, Repeat.NONE, 0))
        assertNotNull(Timing.validate("A", 100, 100, Repeat.NONE, 0))
        assertNotNull(Timing.validate("A", 200, 100, Repeat.WEEKDAYS, 0))
        assertNull(Timing.validate("A", 200, 100, Repeat.WEEKDAYS, 1))
    }
    @Test fun snoozeDuration() {
        assertEquals(1_501_000L, Timing.snooze(1000, 25))
        assertThrows(IllegalArgumentException::class.java) { Timing.snooze(0, 0) }
    }
    @Test fun customDurationValidation() {
        assertEquals(1563L, Timing.durationMinutes("1", "2", "3"))
        assertNull(Timing.durationMinutes("0", "0", "0"))
        assertNull(Timing.durationMinutes("1", "24", "0"))
        assertNull(Timing.durationMinutes("bad", "0", "0"))
    }
    @Test fun repeatedSnoozesPreserveOriginalAndRejectStaleDelivery() {
        var r = reminder()
        repeat(10000) {
            val ringing = Transitions.claim(r, r.generation, r.next, 60)!!
            assertNull(Transitions.claim(ringing, r.generation, r.next, 60))
            r = Transitions.snooze(ringing, r.next + 600000, r.next)!!
        }
        assertEquals(10000L, r.snoozes)
        assertEquals(100000L, r.original)
        assertNull(Transitions.claim(r, 1, r.next, 60))
        assertEquals(10001L, r.generation)
    }
    @Test fun timeoutAutomaticallySnoozes() {
        val r = Transitions.claim(reminder(), 1, 100000, 60)!!
        assertNull(Transitions.timeout(r, 159999, 10))
        val next = Transitions.timeout(r, 160000, 10)!!
        assertEquals(760000L, next.next)
        assertEquals("scheduled", next.state)
        assertEquals(1L, next.snoozes)
    }
    @Test fun disabledAndDuplicateCannotRing() {
        val r = reminder()
        assertNull(Transitions.claim(r.copy(enabled = false), 1, r.next, 60))
        val ringing = Transitions.claim(r, 1, r.next, 60)!!
        assertNull(Transitions.claim(ringing, 1, r.next, 60))
        val rescheduled = Transitions.snooze(ringing, r.next + 1000, r.next)!!
        assertNull(Transitions.claim(rescheduled, 1, rescheduled.next, 60))
    }
    @Test fun monthlyClampsAndReturnsToAnchorDay() {
        val base = at("2025-01-31T09:00")
        val feb = Timing.next(base, base, zone, Repeat.MONTHLY, 0)!!
        assertEquals(at("2025-02-28T09:00"), feb)
        assertEquals(at("2025-03-31T09:00"), Timing.next(base, feb, zone, Repeat.MONTHLY, 0))
    }
    @Test fun dailyAcrossDstAndWeekdays() {
        val base = at("2025-03-29T09:00")
        val next = Timing.next(base, base, zone, Repeat.DAILY, 0)!!
        assertEquals(at("2025-03-30T09:00"), next)
        assertEquals(23 * 3600000L, next - base)
        assertEquals(at("2025-03-31T09:00"), Timing.next(base, base, zone, Repeat.WEEKDAYS, 1))
    }
    @Test fun weeklyAndOneTime() {
        val base = at("2025-10-25T09:00")
        assertEquals(at("2025-11-01T09:00"), Timing.next(base, base, zone, Repeat.WEEKLY, 0))
        assertNull(Timing.next(base, base, zone, Repeat.NONE, 0))
    }
    @Test fun nonexistentLocalTimeMovesForwardThroughGap() {
        val base = at("2025-03-29T03:30")
        assertEquals(at("2025-03-30T04:30"), Timing.next(base, base, zone, Repeat.DAILY, 0))
    }
}
