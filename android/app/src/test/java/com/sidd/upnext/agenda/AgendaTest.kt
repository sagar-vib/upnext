package com.sidd.upnext.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** The Mac app's scenarios, on the Android port. "Now" is Thursday Dec 3 2026, 10:00 AM in India. */
class AgendaTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now: Instant = LocalDateTime.of(2026, 12, 3, 10, 0).atZone(zone).toInstant()
    private val workDay = WorkDay(4, zone)
    private val fmt = Fmt.english(zone)

    private fun at(minutes: Long): Instant = now.plus(Duration.ofMinutes(minutes))

    /** A meeting from [start] to [end], in minutes from now. */
    private fun meeting(
        title: String,
        start: Long,
        end: Long,
        declined: Boolean = false,
        link: MeetingLink? = null,
        id: String = title,
        reply: Reply? = null,
    ) = Event(id, 1, title, at(start), at(end), isAllDay = false, color = 0xFF039BE5.toInt(), isDeclined = declined, meeting = link, reply = reply)

    /** An all-day event on the date [days] from today. */
    private fun allDay(title: String, days: Long = 0): Event {
        val date = now.atZone(zone).toLocalDate().plusDays(days)
        return Event(title, 2, title, date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant(), isAllDay = true, color = 0xFF33B679.toInt(), isDeclined = false)
    }

    private fun agenda(
        vararg events: Event,
        filters: Filters = Filters(),
        done: Map<String, Instant> = emptyMap(),
        dayRange: Int = 2,
    ) = Agenda(events.toList(), filters, done, workDay, dayRange)

    private fun titles(items: List<Item>): List<String> = items.map { row ->
        when(row) {
            is Item.Day -> "day:${row.title}"
            is Item.Run -> row.parts.joinToString(" | ", prefix = if(row.continuesAbove) "run^:" else "run:") { part ->
                when(part) {
                    is Part.Join -> part.text
                    is Part.Meeting -> part.line.event.title
                }
            }
            is Item.Gap -> "gap:${row.text}:${row.urgency}"
            is Item.Aside -> "aside:${row.line.event.title}"
        }
    }

    @Test
    fun topCardShowsTheOngoingMeetingUntilTheNextIsTenMinutesAway() {
        val agenda = agenda(meeting("A", -10, 20), meeting("B", 25, 55))
        assertEquals("A", agenda.featured(now)?.title)
        assertEquals("A", agenda.featured(at(14))?.title)
        assertEquals("B", agenda.featured(at(15))?.title)
    }

    @Test
    fun timelineJoinsBackToBackAndOverlappingMeetingsAndColorsGaps() {
        val agenda = agenda(
            meeting("A", -10, 20),
            meeting("B", 20, 50),
            meeting("C", 60, 90),
            meeting("D", 80, 120),
            meeting("E", 140, 170),
            meeting("F", 220, 250),
        )
        val screen = agenda.screen(now, fmt)
        assertEquals("A", screen.featured?.line?.event?.title)
        assertEquals("Now · 20 min left", screen.featured?.label)
        assertEquals(
            listOf(
                "run^:Back to back | B",
                "gap:10 min:Tight",
                "run:C | Overlaps 10 min | D",
                "gap:20 min:Short",
                "run:E",
                "gap:50 min:Roomy",
                "run:F",
            ),
            titles(screen.items),
        )
        assertEquals(listOf("B", "C", "D", "E", "F"), screen.laterLines.map { it.event.title })
    }

    @Test
    fun theMeetingOnNowStaysWithTheTopCardOnceTheNextTakesIt() {
        // A ends as B starts, C follows B. Six minutes before B, B has the card.
        val screen = agenda(meeting("A", -24, 6), meeting("B", 6, 36), meeting("C", 36, 51)).screen(now, fmt)
        assertEquals("B", screen.featured?.line?.event?.title)
        assertEquals("A meets B back to back", listOf("run^:Back to back | A | Back to back | C"), titles(screen.items))
        val a = (screen.items[0] as Item.Run).parts.filterIsInstance<Part.Meeting>().first().line
        assertTrue("A is highlighted, with its checkmark", a.isOngoing)

        assertEquals(
            "A overlaps B by the 10 minutes they share",
            listOf("run^:Overlaps 10 min | A | Back to back | C"),
            titles(agenda(meeting("A", -24, 16), meeting("B", 6, 36), meeting("C", 36, 51)).screen(now, fmt).items),
        )
        assertEquals(
            "X overlaps Y for Y's 30 minutes, not from X's start",
            listOf("run^:Overlaps 30 min | X"),
            titles(agenda(meeting("X", -20, 40), meeting("Y", -5, 25)).screen(now, fmt).items),
        )
        assertEquals(
            "A ends before B starts, so it waits below the timeline instead of joining B's bar",
            listOf("run^:Back to back | C", "aside:A"),
            titles(agenda(meeting("A", -24, 2), meeting("B", 6, 36), meeting("C", 36, 51)).screen(now, fmt).items),
        )
    }

    @Test
    fun theListContinuesTheTopCardsBarOnlyWhenTheNextMeetingFollowsStraightOn() {
        val straightOn = agenda(meeting("A", 20, 50), meeting("B", 50, 80)).screen(now, fmt)
        assertEquals("A", straightOn.featured?.line?.event?.title)
        assertTrue("B starts as A ends", straightOn.listJoinsTopMeeting)

        val gap = agenda(meeting("A", 20, 50), meeting("B", 55, 80)).screen(now, fmt)
        assertFalse("Five minutes between them", gap.listJoinsTopMeeting)

        assertFalse("Nothing after the top card", agenda(meeting("A", 20, 50)).screen(now, fmt).listJoinsTopMeeting)
    }

    @Test
    fun listedMeetingsShowYourOpenReply() {
        val screen = agenda(
            meeting("A", 20, 50),
            meeting("B", 60, 90, reply = Reply.Pending),
            meeting("C", 100, 130, reply = Reply.Tentative),
        ).screen(now, fmt)
        val lines = screen.laterLines.associate { it.event.title to it.reply }
        assertEquals("Not responded", lines["B"])
        assertEquals("Maybe", lines["C"])
        assertNull("The top card shows only the time", screen.featured?.line?.reply)
    }

    @Test
    fun declinedMeetingsGoBelowTheTimelineBeforeAllDayEvents() {
        val agenda = agenda(allDay("Release week"), meeting("Lunch", 30, 60, declined = true), meeting("A", 90, 120))
        val screen = agenda.screen(now, fmt)
        assertEquals("A", screen.featured?.line?.event?.title)
        assertEquals("the declined meeting never takes the top card", listOf("aside:Lunch", "aside:Release week"), titles(screen.items))
        assertFalse(agenda.isActive(agenda.events.first { it.title == "Lunch" }, now))

        val hidden = agenda(allDay("Release week"), meeting("Lunch", 30, 60, declined = true), filters = Filters(includeDeclined = false, includeAllDay = false))
        assertTrue(hidden.events.isEmpty())
    }

    @Test
    fun hiddenTitlesMatchTheWholeTitleIgnoringCaseAndSpaces() {
        val filters = Filters(hiddenTitles = Filters.hiddenTitles("Out of office\n\n  Focus time "))
        val agenda = agenda(
            meeting(" out of OFFICE ", 0, 600),
            meeting("Focus Time", 30, 90),
            meeting("Out of office party", 120, 180),
            filters = filters,
        )
        assertEquals(listOf("Out of office party"), agenda.events.map { it.title })
    }

    @Test
    fun markingDoneMovesTheTopCardOnUntilTheMeetingsEnd() {
        val a = meeting("A", -10, 30)
        val done = mapOf(a.id to a.end)
        val agenda = agenda(a, meeting("B", 45, 75), done = done)
        val screen = agenda.screen(now, fmt)
        assertEquals("B", screen.featured?.line?.event?.title)
        assertEquals("In 45 min", screen.featured?.label)
        assertTrue("A is gone from the list", screen.items.isEmpty())
        assertEquals(listOf("A"), agenda.doneEvents(now).map { it.title })
        assertTrue("restore is offered only until A's scheduled end", agenda.doneEvents(at(30)).isEmpty())
    }

    @Test
    fun laterDaysGetHeaders() {
        val tomorrow = 24 * 60L
        val screen = agenda(meeting("A", 30, 60), meeting("B", 90, 120), meeting("Planning", tomorrow, tomorrow + 60), allDay("Holiday", 1)).screen(now, fmt)
        assertEquals(listOf("gap:30 min:Roomy", "run:B", "day:Tomorrow", "run:Planning", "aside:Holiday"), titles(screen.items))
        assertEquals("Fri, Dec 4", (screen.items[2] as Item.Day).subtitle)

        val onlyTomorrow = agenda(meeting("Planning", tomorrow, tomorrow + 60), meeting("Review", tomorrow + 90, tomorrow + 120)).screen(now, fmt)
        assertEquals("Tomorrow, 10:00 AM", onlyTomorrow.featured?.label)
        assertEquals(listOf("day:Upcoming", "gap:30 min:Roomy", "run:Review"), titles(onlyTomorrow.items))
        assertEquals("Tomorrow · Fri, Dec 4", (onlyTomorrow.items[0] as Item.Day).subtitle)

        assertTrue("one day shows only today", agenda(meeting("Planning", tomorrow, tomorrow + 60), dayRange = 1).screen(now, fmt).items.isEmpty())
    }

    @Test
    fun smallHoursBelongToThePreviousWorkDay() {
        val lateNight = LocalDateTime.of(2026, 12, 4, 1, 0).atZone(zone).toInstant()
        assertEquals(0, workDay.offset(lateNight, now))
        assertEquals(1, workDay.offset(lateNight.plus(Duration.ofHours(3)), now))
        assertEquals(LocalDateTime.of(2026, 12, 3, 4, 0), workDay.start(lateNight).toLocalDateTime())
    }

    @Test
    fun duplicatesAcrossCalendarsShowOnce() {
        val agenda = agenda(meeting("Sync", 30, 60, id = "1|x"), meeting("Sync", 30, 60, id = "2|x"))
        assertEquals(1, agenda.events.size)
    }

    @Test
    fun endedAndCanceledMeetingsAreLeftOut() {
        val canceled = meeting("Canceled", 30, 60).copy(isCanceled = true)
        val agenda = agenda(meeting("Earlier", -90, -30), canceled)
        val screen = agenda.screen(now, fmt)
        assertNull(screen.featured)
        assertTrue(screen.items.isEmpty())
    }

    @Test
    fun gapUrgencyRoundsUpToWholeMinutes() {
        assertEquals(Urgency.Tight, Urgency.of(Duration.ofMinutes(14)))
        assertEquals(Urgency.Short, Urgency.of(Duration.ofSeconds(14 * 60 + 1)))
        assertEquals(Urgency.Short, Urgency.of(Duration.ofMinutes(29)))
        assertEquals(Urgency.Roomy, Urgency.of(Duration.ofMinutes(30)))
    }

    @Test
    fun refreshesEveryMinuteWhileTheTopCardCountsDown() {
        val agenda = agenda(meeting("A", 30, 60))
        assertEquals(at(1), agenda.nextRefresh(now.plusSeconds(5)))

        // 3:30 AM: today's 3 PM meeting is still "Tomorrow, 3:00 PM" until the work day starts at 4.
        val early = LocalDateTime.of(2026, 12, 3, 3, 30).atZone(zone).toInstant()
        val afternoon = LocalDateTime.of(2026, 12, 3, 15, 0).atZone(zone).toInstant()
        val later = Agenda(listOf(Event("P", 1, "P", afternoon, afternoon.plus(Duration.ofHours(1)), false, 0, false)), Filters(), emptyMap(), workDay, 2)
        assertEquals("Tomorrow, 3:00 PM", later.screen(early, fmt).featured?.label)
        assertEquals(LocalDateTime.of(2026, 12, 3, 4, 0).atZone(zone).toInstant(), later.nextRefresh(early))

        assertEquals("at most an hour apart", at(60), agenda(meeting("Far", 2 * 24 * 60, 2 * 24 * 60 + 30), dayRange = 3).nextRefresh(now))
    }
}
