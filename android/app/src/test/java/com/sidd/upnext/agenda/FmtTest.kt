package com.sidd.upnext.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class FmtTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now: Instant = LocalDateTime.of(2026, 12, 3, 10, 0).atZone(zone).toInstant()
    private val workDay = WorkDay(4, zone)
    private val fmt = Fmt.english(zone)

    private fun event(start: Long, end: Long, allDay: Boolean = false) =
        Event("e", 1, "e", now.plus(Duration.ofMinutes(start)), now.plus(Duration.ofMinutes(end)), allDay, 0, false)

    @Test
    fun durations() {
        assertEquals("1 min", fmt.duration(Duration.ofSeconds(5)))
        assertEquals("1 min", fmt.duration(Duration.ZERO))
        assertEquals("25 min", fmt.duration(Duration.ofSeconds(24 * 60 + 1)))
        assertEquals("1 hr", fmt.duration(Duration.ofMinutes(60)))
        assertEquals("1 hr 20 min", fmt.duration(Duration.ofMinutes(80)))
        assertEquals("Back to back", fmt.joinLabel(Duration.ZERO))
        assertEquals("Overlaps 15 min", fmt.joinLabel(Duration.ofMinutes(15)))
    }

    @Test
    fun ranges() {
        assertEquals("10:30 AM - 11:00 AM (30 min)", fmt.range(event(30, 60)))
        assertEquals("10:30 AM - 10:30 AM", fmt.range(event(30, 30)))
        assertEquals("All day", fmt.range(event(0, 1440, allDay = true)))
    }

    @Test
    fun relativeLabels() {
        assertEquals("Now · 20 min left", fmt.relative(event(-10, 20), now, workDay))
        assertEquals("Starting now", fmt.relative(event(0, 30), now.minusSeconds(30), workDay))
        assertEquals("In 2 hr", fmt.relative(event(120, 150), now, workDay))
        assertEquals("In 13 hr", fmt.relative(event(13 * 60, 14 * 60), now, workDay))
        assertEquals("Tomorrow, 9:00 AM", fmt.relative(event(23 * 60, 24 * 60), now, workDay))
        assertEquals("Sunday, 10:00 AM", fmt.relative(event(3 * 24 * 60, 3 * 24 * 60 + 30), now, workDay))
    }

    @Test
    fun placeLeavesOutABareMeetingLink() {
        fun place(location: String?) = Event("e", 1, "e", now, now, false, 0, false, location = location).place
        assertEquals("Board room 2", place(" Board room 2 "))
        assertNull(place("https://us02web.zoom.us/j/81234567890?pwd=abc"))
        assertEquals("Zoom: https://us02web.zoom.us/j/1", place("Zoom: https://us02web.zoom.us/j/1"))
        assertNull(place(""))
        assertNull(place(null))
    }
}
