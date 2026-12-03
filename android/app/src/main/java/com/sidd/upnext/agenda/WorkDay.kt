package com.sidd.upnext.agenda

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * A day that starts at [startHour] instead of midnight, so meetings in the small hours (12:30 AM
 * when working with US Eastern time, say) belong to the day they're part of.
 */
data class WorkDay(val startHour: Int, val zone: ZoneId) {
    /** Start of the work day containing [instant]: with a 4 AM start, Tuesday 1 AM is in the day that began Monday 4 AM. */
    fun start(containing: Instant): ZonedDateTime =
        containing.atZone(zone).minusHours(startHour.toLong()).toLocalDate().atTime(startHour, 0).atZone(zone)

    /** 0 for the same work day as [now], 1 for the next one, and so on. */
    fun offset(of: Instant, from: Instant): Int =
        ChronoUnit.DAYS.between(start(from).toLocalDate(), start(of).toLocalDate()).toInt()
}
