package com.sidd.upnext.agenda

import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** How much room free time between meetings leaves, by its color: red, amber or green. */
enum class Urgency {
    Tight, Short, Roomy;

    companion object {
        fun of(length: Duration): Urgency {
            val minutes = ceil(length.toMillis() / 60_000.0)
            return when {
                minutes < 15 -> Tight
                minutes < 30 -> Short
                else -> Roomy
            }
        }
    }
}

/** A meeting as the widget lists it. [reply] is "Not responded" or "Maybe", shown after the time. */
data class Line(val event: Event, val time: String, val isOngoing: Boolean, val reply: String? = null)

/** The current or next meeting, on the top card. */
data class Featured(val line: Line, val label: String)

/** One row of the list under the top card, drawn like the Mac dropdown's. */
sealed interface Item {
    data class Day(val title: String, val subtitle: String) : Item

    /** Meetings with no free time between them, drawn with one continuous bar. */
    data class Run(val color: Int, val parts: List<Part>) : Item {
        /** Starts with a label because it continues the top card's meeting. */
        val continuesAbove: Boolean get() = parts.firstOrNull() is Part.Join
    }

    /** Free time before the next meeting, e.g. "30 min". */
    data class Gap(val text: String, val urgency: Urgency) : Item

    /** Below the timeline, with a dimmed bar: declined meetings, then all-day events. */
    data class Aside(val line: Line) : Item
}

sealed interface Part {
    /** Where a meeting joins the one before it: "Back to back" or "Overlaps 15 min". */
    data class Join(val text: String) : Part
    data class Meeting(val line: Line) : Part
}

data class Screen(val featured: Featured?, val items: List<Item>) {
    /** True when the list starts by continuing the top card's bar, as when the next meeting follows straight on. */
    val listJoinsTopMeeting: Boolean
        get() = featured != null && (items.firstOrNull() as? Item.Run)?.continuesAbove == true

    /** Meetings after the top one, in order, for the medium widget. */
    val laterLines: List<Line>
        get() = items.filterIsInstance<Item.Run>().flatMap { run -> run.parts.filterIsInstance<Part.Meeting>().map { it.line } }
}

/** A day of the list, from the work day starting at [start]. */
data class DaySection(
    val start: ZonedDateTime,
    val offset: Int,
    val isFirst: Boolean,
    val events: List<Event>,
    /** The top card's meeting when it's on this day, so the timeline starts from it. */
    val topMeeting: Event?,
) {
    /**
     * The day as a timeline: meetings with no free time between them share one bar, with a "Back
     * to back" or "Overlaps" label where each joins the ones before. Free time gets a gap row. A
     * meeting that touches or overlaps the top card's meeting begins with a label too, continuing
     * that bar, even one that started first (the meeting on now, once the next one takes the
     * card). Below the timeline: meetings on now that end before the top card's starts, declined
     * meetings, then all-day events.
     */
    fun items(now: Instant, fmt: Fmt): List<Item> {
        val items = mutableListOf<Item>()
        title(fmt)?.let { items += Item.Day(it, subtitle(fmt)) }
        var run = mutableListOf<Part>()
        // The time the current run covers, which starts as the top card's meeting.
        var covered = topMeeting?.let { Span(it.start, it.end) }
        for(event in events.filter { it.isBusy && !endsBeforeTopMeeting(it) }) {
            val span = covered
            if(span != null && event.start <= span.end && event.end >= span.start) {
                run += Part.Join(fmt.joinLabel(Duration.between(maxOf(span.start, event.start), minOf(span.end, event.end))))
                covered = Span(minOf(span.start, event.start), maxOf(span.end, event.end))
            } else {
                if(run.isNotEmpty()) {
                    items += run.toRun()
                    run = mutableListOf()
                }
                if(span != null) {
                    val gap = Duration.between(span.end, event.start)
                    items += Item.Gap(fmt.duration(gap), Urgency.of(gap))
                }
                covered = Span(event.start, event.end)
            }
            run += Part.Meeting(fmt.line(event, now))
        }
        if(run.isNotEmpty()) items += run.toRun()
        val finishing = events.filter { it.isBusy && endsBeforeTopMeeting(it) }
        val declined = events.filter { !it.isAllDay && !it.isBusy }
        return items + (finishing + declined + events.filter { it.isAllDay }).map { Item.Aside(fmt.line(it, now)) }
    }

    /** On now but over before the top card's meeting starts, so it isn't part of what follows. */
    private fun endsBeforeTopMeeting(event: Event): Boolean = topMeeting != null && event.end < topMeeting.start

    /** Nil for today, which the top card already stands for. */
    private fun title(fmt: Fmt): String? = when {
        !isFirst -> fmt.dayTitle(offset, start)
        offset == 0 -> null
        else -> "Upcoming"
    }

    private fun subtitle(fmt: Fmt): String =
        if(isFirst && offset == 1) "Tomorrow · ${fmt.shortDate(start)}" else fmt.shortDate(start)

    private data class Span(val start: Instant, val end: Instant)

    private fun List<Part>.toRun(): Item.Run =
        Item.Run(filterIsInstance<Part.Meeting>().first().line.event.color, this)
}

fun Fmt.line(event: Event, now: Instant): Line = Line(event, range(event), event.isBusy && event.isOngoing(now), reply(event.reply))

/**
 * The events to show and what the widget makes of them at any moment, following the Mac app's
 * rules for the top card and the list under it.
 */
class Agenda(
    events: List<Event>,
    filters: Filters,
    /** Event ID to the meeting's end, for meetings marked done. */
    private val done: Map<String, Instant>,
    val workDay: WorkDay,
    private val dayRange: Int,
) {
    val events: List<Event> = events
        .filter(filters::includes)
        .sortedWith(chronological)
        .distinctBy { it.dedupeKey }

    fun isActive(event: Event, now: Instant): Boolean = event.isBusy && event.end > now && event.id !in done

    fun featured(now: Instant): Event? = focus(events.filter { isActive(it, now) }, now)

    /** Meetings marked done that haven't reached their scheduled end, to offer a restore. */
    fun doneEvents(now: Instant): List<Event> = events.filter { it.id in done && it.end > now }

    fun sections(now: Instant, featured: Event?): List<DaySection> {
        val today = workDay.start(now)
        val sections = mutableListOf<DaySection>()
        for(offset in 0 until dayRange) {
            val day = today.plusDays(offset.toLong())
            val dayStart = day.toInstant()
            val dayEnd = day.plusDays(1).toInstant()
            // All-day events belong to calendar dates, which run midnight to midnight.
            val date = day.toLocalDate()
            val dateStart = date.atStartOfDay(workDay.zone).toInstant()
            val dateEnd = date.plusDays(1).atStartOfDay(workDay.zone).toInstant()
            val onDay = events.filter { event ->
                event.id != featured?.id && event.id !in done && if(event.isAllDay) {
                    event.start < dateEnd && event.end > dateStart
                } else {
                    event.start < dayEnd && event.end > dayStart && event.end > now
                }
            }
            if(onDay.isEmpty()) continue
            val featuredOnDay = featured != null && featured.start < dayEnd && featured.end > dayStart
            sections += DaySection(
                start = day,
                offset = offset,
                isFirst = sections.isEmpty(),
                events = onDay,
                topMeeting = if(featuredOnDay) featured else null,
            )
        }
        return sections
    }

    fun screen(now: Instant, fmt: Fmt): Screen {
        val featured = featured(now)
        return Screen(
            featured = featured?.let { Featured(fmt.line(it, now), fmt.relative(it, now, workDay)) },
            items = sections(now, featured).flatMap { it.items(now, fmt) },
        )
    }

    /**
     * When the widget next looks different: every minute while the top card counts down, and
     * otherwise the next time a meeting takes the card, starts or ends, or a new day begins.
     */
    fun nextRefresh(now: Instant): Instant {
        val nextMinute = now.truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofMinutes(1))
        if(featured(now)?.countsDown(now, workDay) == true) return nextMinute
        val changes = events.filter { !it.isAllDay }.flatMap {
            listOf(it.start.minus(Duration.ofHours(6)), it.start.minus(Duration.ofMinutes(10)), it.start, it.end)
        } + workDay.start(now).plusDays(1).toInstant()
        val next = changes.filter { it > now }.minOrNull() ?: nextMinute
        return maxOf(nextMinute, minOf(next, now.plus(Duration.ofHours(1))))
    }

    companion object {
        /** The ongoing meeting, unless the next one starts within 10 minutes. */
        fun focus(candidates: List<Event>, now: Instant): Event? {
            val ongoing = candidates.filter { it.start <= now }.maxByOrNull { it.start }
            val next = candidates.firstOrNull { it.start > now }
            if(ongoing == null) return next
            if(next == null || Duration.between(now, next.start) > Duration.ofMinutes(10)) return ongoing
            return next
        }

        private val chronological: Comparator<Event> = compareBy<Event> { it.start }
            .thenByDescending { it.isAllDay }
            .thenBy { it.title }
            .thenByDescending { it.meeting != null }
    }
}
