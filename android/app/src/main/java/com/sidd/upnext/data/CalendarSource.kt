package com.sidd.upnext.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import com.sidd.upnext.agenda.Agenda
import com.sidd.upnext.agenda.Event
import com.sidd.upnext.agenda.MeetingLinks
import com.sidd.upnext.agenda.Reply
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

data class CalendarInfo(val id: Long, val name: String, val account: String) {
    /** "Work · sidd@company.com", or just the name when it's the account itself. */
    val label: String get() = if(name == account || account.isEmpty()) name else "$name · $account"
}

/** Reads the calendars synced to this phone through Android's calendar provider. */
class CalendarSource(private val context: Context) {
    val hasAccess: Boolean
        get() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun calendars(): List<CalendarInfo> =
        query(Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME), null) {
            CalendarInfo(it.getLong(0), it.getString(1).orEmpty(), it.getString(2).orEmpty())
        }.sortedWith(compareBy({ it.account.lowercase() }, { it.name.lowercase() }))

    /** Occurrences overlapping [from] to [to], with all-day events on this phone's dates. */
    fun events(from: Instant, to: Instant, hiddenCalendars: Set<Long>, zone: ZoneId): List<Event> {
        // All-day events are stored at midnight UTC, so look a day either side and trim once they're converted.
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.minus(Duration.ofDays(1)).toEpochMilli())
            ContentUris.appendId(it, to.plus(Duration.ofDays(1)).toEpochMilli())
        }.build()
        val selection = hiddenCalendars.takeIf { it.isNotEmpty() }?.joinToString(",", "${Instances.CALENDAR_ID} NOT IN (", ")")
        return query(uri, PROJECTION, selection) { event(it, zone) }.filter { it.start < to && it.end > from }
    }

    private fun event(cursor: Cursor, zone: ZoneId): Event {
        val eventId = cursor.getLong(EVENT_ID)
        val begin = cursor.getLong(BEGIN)
        val end = cursor.getLong(END)
        val isAllDay = cursor.getInt(ALL_DAY) == 1
        val status = cursor.getInt(SELF_STATUS)
        val location = cursor.getString(LOCATION)
        fun time(millis: Long): Instant = if(isAllDay) {
            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(zone).toInstant()
        } else {
            Instant.ofEpochMilli(millis)
        }
        return Event(
            id = "$eventId|$begin",
            eventId = eventId,
            title = cursor.getString(TITLE)?.trim().orEmpty().ifEmpty { "(No title)" },
            start = time(begin),
            end = time(end),
            isAllDay = isAllDay,
            color = cursor.getInt(COLOR) or OPAQUE,
            isDeclined = status == Attendees.ATTENDEE_STATUS_DECLINED,
            isCanceled = cursor.getInt(STATUS) == Events.STATUS_CANCELED,
            // Android's calendar provider has no conference link field, so Meet links are found
            // only when the invite puts them in the location or description.
            meeting = MeetingLinks.detect(null, location, cursor.getString(DESCRIPTION)),
            reply = when(status) {
                Attendees.ATTENDEE_STATUS_INVITED -> Reply.Pending
                Attendees.ATTENDEE_STATUS_TENTATIVE -> Reply.Tentative
                else -> null
            },
            location = location,
        )
    }

    private fun <T> query(uri: Uri, projection: Array<String>, selection: String?, map: (Cursor) -> T): List<T> =
        try {
            context.contentResolver.query(uri, projection, selection, null, null)?.use { cursor ->
                buildList { while(cursor.moveToNext()) add(map(cursor)) }
            }.orEmpty()
        } catch(denied: SecurityException) {
            // Calendar access was taken away.
            emptyList()
        }

    private companion object {
        val PROJECTION = arrayOf(
            Instances.EVENT_ID,
            Instances.BEGIN,
            Instances.END,
            Instances.ALL_DAY,
            Instances.TITLE,
            Instances.DISPLAY_COLOR,
            Instances.SELF_ATTENDEE_STATUS,
            Instances.STATUS,
            Instances.EVENT_LOCATION,
            Instances.DESCRIPTION,
        )
        const val EVENT_ID = 0
        const val BEGIN = 1
        const val END = 2
        const val ALL_DAY = 3
        const val TITLE = 4
        const val COLOR = 5
        const val SELF_STATUS = 6
        const val STATUS = 7
        const val LOCATION = 8
        const val DESCRIPTION = 9
        const val OPAQUE = 0xFF000000.toInt()
    }
}

/** The agenda for the days the widget shows, as of [now], or null without calendar access. */
fun loadAgenda(context: Context, now: Instant): Agenda? {
    val source = CalendarSource(context)
    if(!source.hasAccess) return null
    val settings = Settings(context)
    val zone = ZoneId.systemDefault()
    val workDay = settings.workDay(zone)
    val today = workDay.start(now)
    val events = source.events(today.toInstant(), today.plusDays(settings.dayRange.toLong()).toInstant(), settings.hiddenCalendars, zone)
    return Agenda(events, settings.filters, settings.done(now), workDay, settings.dayRange)
}
