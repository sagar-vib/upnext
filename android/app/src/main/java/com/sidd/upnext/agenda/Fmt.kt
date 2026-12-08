package com.sidd.upnext.agenda

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

/** The Mac app's wording, with the device's time and date formats. */
class Fmt(
    private val zone: ZoneId,
    private val timeFormat: DateTimeFormatter,
    private val weekdayFormat: DateTimeFormatter,
    private val shortDateFormat: DateTimeFormatter,
) {
    fun time(instant: Instant): String = timeFormat.format(instant.atZone(zone))

    /** "9:30 PM - 9:55 PM (25 min)" or "All day". */
    fun range(event: Event): String {
        if(event.isAllDay) return "All day"
        val span = "${time(event.start)} - ${time(event.end)}"
        val length = Duration.between(event.start, event.end)
        return if(length > Duration.ZERO) "$span (${duration(length)})" else span
    }

    /** "Today", "Tomorrow" or the weekday of [day], for a day [offset] days from today. */
    fun dayTitle(offset: Int, day: ZonedDateTime): String = when(offset) {
        0 -> "Today"
        1 -> "Tomorrow"
        else -> weekdayFormat.format(day)
    }

    /** "Fri, Nov 20". */
    fun shortDate(day: ZonedDateTime): String = shortDateFormat.format(day)

    /** "5 min", "1 hr 20 min". */
    fun duration(length: Duration): String {
        val minutes = wholeMinutes(length)
        if(minutes < 60) return "$minutes min"
        val hours = minutes / 60
        val rest = minutes % 60
        return if(rest == 0L) "$hours hr" else "$hours hr $rest min"
    }

    /** Your reply, shown after a listed meeting's time: "Not responded" or "Maybe". */
    fun reply(reply: Reply?): String? = when(reply) {
        Reply.Pending -> "Not responded"
        Reply.Tentative -> "Maybe"
        null -> null
    }

    /** Where a meeting joins the one before it: "Back to back" or "Overlaps 15 min". */
    fun joinLabel(overlap: Duration): String =
        if(overlap > Duration.ZERO) "Overlaps ${duration(overlap)}" else "Back to back"

    /** Top meeting label: "In 12 min", "Now · 18 min left", "Tomorrow, 9:00 AM". */
    fun relative(event: Event, now: Instant, workDay: WorkDay): String {
        if(event.isOngoing(now)) return "Now · ${duration(Duration.between(now, event.end))} left"
        val until = Duration.between(now, event.start)
        if(until < Duration.ofMinutes(1)) return "Starting now"
        if(event.countsDown(now, workDay)) return "In ${duration(until)}"
        val offset = workDay.offset(event.start, now)
        return "${dayTitle(offset, workDay.start(event.start))}, ${time(event.start)}"
    }

    private fun wholeMinutes(length: Duration): Long = maxOf(1L, ceil(length.toMillis() / 60_000.0).toLong())

    companion object {
        /** US English with a 12-hour clock, for tests. */
        fun english(zone: ZoneId): Fmt = Fmt(
            zone,
            DateTimeFormatter.ofPattern("h:mm a", Locale.US),
            DateTimeFormatter.ofPattern("EEEE", Locale.US),
            DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US),
        )
    }
}
