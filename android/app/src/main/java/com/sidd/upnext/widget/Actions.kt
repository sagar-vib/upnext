package com.sidd.upnext.widget

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.glance.GlanceId
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import com.sidd.upnext.agenda.Event
import com.sidd.upnext.agenda.MeetingLink
import com.sidd.upnext.data.Settings
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Opens the meeting link in its app: Zoom, Meet, Teams, or the browser. */
internal fun join(meeting: MeetingLink): Action = actionStartActivity(view(Uri.parse(meeting.url)))

/** Opens the meeting in the phone's calendar app. */
internal fun openEvent(event: Event): Action {
    val intent = view(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, providerTime(event, event.start))
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, providerTime(event, event.end))
    return actionStartActivity(intent)
}

/** Opens the phone's calendar app at [time]. */
internal fun openCalendar(time: Instant): Action =
    actionStartActivity(view(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(time.toEpochMilli().toString()).build()))

internal fun markDone(event: Event): Action =
    actionRunCallback<MarkDoneAction>(actionParametersOf(MarkDoneAction.EventId to event.id, MarkDoneAction.EventEnd to event.end.toEpochMilli()))

/** Ends the meeting on the top card early, so the widget moves on to the next one. */
class MarkDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[EventId] ?: return
        val end = parameters[EventEnd] ?: return
        Settings(context).markDone(id, Instant.ofEpochMilli(end))
        Refresher.refresh(context)
    }

    companion object {
        val EventId = ActionParameters.Key<String>("eventId")
        val EventEnd = ActionParameters.Key<Long>("eventEnd")
    }
}

private fun view(uri: Uri): Intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** The calendar provider keeps all-day events at midnight UTC. */
private fun providerTime(event: Event, time: Instant): Long =
    if(event.isAllDay) {
        time.atZone(ZoneId.systemDefault()).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    } else {
        time.toEpochMilli()
    }
