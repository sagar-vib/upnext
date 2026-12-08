package com.sidd.upnext

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.util.SizeF
import android.widget.LinearLayout
import com.sidd.upnext.widget.Refresher
import com.sidd.upnext.widget.UpnextWidgetReceiver
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * Debug builds only. Shows the widget at a small, a wide and a tall size, hosted like a launcher
 * would, for CI to screenshot. With the "seed" extra, first fills a local calendar with sample
 * meetings around now. Needs `adb shell appwidget grantbind --package com.sidd.upnext`.
 */
class PreviewActivity : Activity() {
    private lateinit var host: AppWidgetHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(intent.getBooleanExtra("seed", false)) SampleCalendar.seed(this)
        host = AppWidgetHost(this, HOST_ID)
        host.deleteHost()
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, UpnextWidgetReceiver::class.java)
        val info = manager.installedProviders.first { it.provider == provider }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(56, 82, 115))
            val margin = dp(16)
            setPadding(margin, dp(36), margin, margin)
        }
        for((width, height) in listOf(170 to 170, 370 to 180, 370 to 400)) {
            val id = host.allocateAppWidgetId()
            check(manager.bindAppWidgetIdIfAllowed(id, provider)) { "Run: adb shell appwidget grantbind --package $packageName" }
            val view = host.createView(this, id, info)
            if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.updateAppWidgetSize(Bundle(), listOf(SizeF(width.toFloat(), height.toFloat())))
            } else {
                @Suppress("DEPRECATION")
                view.updateAppWidgetSize(null, width, height, width, height)
            }
            column.addView(view, LinearLayout.LayoutParams(dp(width), dp(height)).apply { bottomMargin = dp(12) })
        }
        setContentView(column)
        Refresher.refreshInBackground(this)
    }

    override fun onStart() {
        super.onStart()
        host.startListening()
    }

    override fun onStop() {
        host.stopListening()
        super.onStop()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val HOST_ID = 4242
    }
}

/** Sample meetings, minutes from now, covering what the widget draws. */
private object SampleCalendar {
    private const val ACCOUNT = "upnext@example.com"

    fun seed(context: Context) {
        val resolver = context.contentResolver
        resolver.delete(asSyncAdapter(Calendars.CONTENT_URI), "${Calendars.ACCOUNT_NAME} = ?", arrayOf(ACCOUNT))
        val work = calendar(resolver, "Work", 0xFF039BE5.toInt())
        val personal = calendar(resolver, "Personal", 0xFF33B679.toInt())
        val now = Instant.now().truncatedTo(ChronoUnit.MINUTES)
        fun at(minutes: Long) = now.plus(Duration.ofMinutes(minutes))

        event(resolver, personal, "Hiring sync", at(-30), at(15))
        event(resolver, work, "Design review", at(-20), at(25), location = "Board room 2", description = "https://us02web.zoom.us/j/81234567890?pwd=abc")
        event(resolver, personal, "1:1 with Priya", at(25), at(55), description = "Join with Google Meet: https://meet.google.com/abc-defg-hij")
        val planning = event(resolver, work, "Sprint planning", at(70), at(130))
        event(resolver, work, "Standup", at(135), at(150))
        event(resolver, work, "Vendor call", at(140), at(170), location = "https://teams.microsoft.com/l/meetup-join/19%3ameeting_abc")
        val lunch = event(resolver, personal, "Team lunch", at(200), at(260))
        event(resolver, work, "Roadmap sync", at(320), at(380))
        event(resolver, work, "Out of office", at(400), at(900))
        allDay(resolver, personal, "Release week", LocalDate.now(ZoneId.systemDefault()))
        val tomorrow = LocalDate.now(ZoneId.systemDefault()).plusDays(1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant()
        event(resolver, work, "Quarterly review", tomorrow, tomorrow.plus(Duration.ofHours(1)))

        // The calendar owner's own replies: declined, and not yet answered.
        reply(resolver, lunch, Attendees.ATTENDEE_STATUS_DECLINED)
        reply(resolver, planning, Attendees.ATTENDEE_STATUS_INVITED)
    }

    private fun reply(resolver: ContentResolver, event: Long, status: Int) {
        resolver.insert(Attendees.CONTENT_URI, ContentValues().apply {
            put(Attendees.EVENT_ID, event)
            put(Attendees.ATTENDEE_EMAIL, ACCOUNT)
            put(Attendees.ATTENDEE_RELATIONSHIP, Attendees.RELATIONSHIP_ATTENDEE)
            put(Attendees.ATTENDEE_TYPE, Attendees.TYPE_REQUIRED)
            put(Attendees.ATTENDEE_STATUS, status)
        })
    }

    private fun calendar(resolver: ContentResolver, name: String, color: Int): Long {
        val uri = resolver.insert(asSyncAdapter(Calendars.CONTENT_URI), ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, ACCOUNT)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, name)
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, color)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, ACCOUNT)
            put(Calendars.CALENDAR_TIME_ZONE, ZoneId.systemDefault().id)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
        })
        return checkNotNull(uri).lastPathSegment!!.toLong()
    }

    private fun event(
        resolver: ContentResolver,
        calendar: Long,
        title: String,
        start: Instant,
        end: Instant,
        location: String? = null,
        description: String? = null,
    ): Long = insertEvent(resolver, ContentValues().apply {
        put(Events.CALENDAR_ID, calendar)
        put(Events.TITLE, title)
        put(Events.DTSTART, start.toEpochMilli())
        put(Events.DTEND, end.toEpochMilli())
        put(Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
        put(Events.EVENT_LOCATION, location)
        put(Events.DESCRIPTION, description)
    })

    private fun allDay(resolver: ContentResolver, calendar: Long, title: String, date: LocalDate) {
        insertEvent(resolver, ContentValues().apply {
            put(Events.CALENDAR_ID, calendar)
            put(Events.TITLE, title)
            put(Events.ALL_DAY, 1)
            put(Events.DTSTART, date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            put(Events.DTEND, date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            put(Events.EVENT_TIMEZONE, "UTC")
        })
    }

    private fun insertEvent(resolver: ContentResolver, values: ContentValues): Long =
        checkNotNull(resolver.insert(Events.CONTENT_URI, values)).lastPathSegment!!.toLong()

    private fun asSyncAdapter(uri: Uri): Uri = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()
}
