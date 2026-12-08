package com.sidd.upnext.agenda

import java.time.Duration
import java.time.Instant

/** One occurrence of a calendar event. */
data class Event(
    /** Unique per occurrence: the event's ID and start, so each instance of a repeating meeting differs. */
    val id: String,
    val eventId: Long,
    val title: String,
    val start: Instant,
    val end: Instant,
    val isAllDay: Boolean,
    /** ARGB. */
    val color: Int,
    val isDeclined: Boolean,
    val isCanceled: Boolean = false,
    val meeting: MeetingLink? = null,
    /** Your reply while the invite is still open. */
    val reply: Reply? = null,
    val location: String? = null,
) {
    /** Takes up time on the timeline: not all-day, not declined. */
    val isBusy: Boolean get() = !isAllDay && !isDeclined

    /** The location, unless it's only the meeting link, shown under the top card's Join as on the Mac. */
    val place: String? get() = location?.trim()?.takeUnless { it.isEmpty() || urlOnly.matches(it) }

    val dedupeKey: String get() = "$title|${start.toEpochMilli()}|${end.toEpochMilli()}"

    fun isOngoing(now: Instant): Boolean = !isAllDay && start <= now && now < end

    /** The top card counts down to it ("In 2 hr 5 min") rather than naming its day and time. */
    fun countsDown(now: Instant, workDay: WorkDay): Boolean =
        isOngoing(now) || Duration.between(now, start) < Duration.ofHours(6) || workDay.offset(start, now) == 0
}

/** Your reply to an invite that's still open, shown after the meeting's time in the list. */
enum class Reply { Pending, Tentative }

private val urlOnly = Regex("""^https?://\S+$""")

/** Which events to show: titles match as a whole, ignoring case and surrounding spaces. */
data class Filters(
    val hiddenTitles: Set<String> = emptySet(),
    val includeDeclined: Boolean = true,
    val includeAllDay: Boolean = true,
) {
    fun includes(event: Event): Boolean =
        !event.isCanceled &&
            titleKey(event.title) !in hiddenTitles &&
            (includeDeclined || !event.isDeclined) &&
            (includeAllDay || !event.isAllDay)

    companion object {
        fun titleKey(title: String): String = title.trim().lowercase()

        /** One title per line, as typed in settings. */
        fun hiddenTitles(text: String): Set<String> = text.lines().map(::titleKey).filter { it.isNotEmpty() }.toSet()
    }
}
