package com.sidd.upnext.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.CalendarContract
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

/**
 * Keeps the widgets current: redraws them every minute while the top card counts down, when a
 * meeting starts, ends or takes the card, when the calendar changes, and after a reboot or a
 * clock or time zone change. The alarms don't wake the phone; one that falls due while the
 * screen is off goes off when it's next on.
 */
object Refresher {
    val StampKey = longPreferencesKey("model")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    /** Reloads the agenda, redraws every widget with it and schedules the next refresh. */
    suspend fun refresh(context: Context) {
        mutex.withLock {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, UpnextWidgetReceiver::class.java))
            if(ids.isEmpty()) {
                stop(context)
                return
            }
            val model = WidgetModel.load(context)
            schedule(context, model.nextRefresh)
            CalendarObserver.start(context)
            val manager = GlanceAppWidgetManager(context)
            val widget = UpnextWidget()
            for(appWidgetId in ids) {
                val id = manager.getGlanceIdBy(appWidgetId)
                updateAppWidgetState(context, id) { it[StampKey] = model.stamp }
                widget.update(context, id)
            }
        }
    }

    /** [refresh] off the main thread. A receiver passes its [pending] result to stay alive until it's done. */
    fun refreshInBackground(context: Context, pending: BroadcastReceiver.PendingResult? = null) {
        val app = context.applicationContext
        scope.launch {
            try {
                refresh(app)
            } finally {
                pending?.finish()
            }
        }
    }

    /** No widgets left: nothing to keep current. */
    fun stop(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tick(context))
        CalendarObserver.stop(context)
    }

    private fun schedule(context: Context, at: Instant) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val time = at.toEpochMilli()
        if(Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, time, tick(context))
        } else {
            alarms.setWindow(AlarmManager.RTC, time, Duration.ofMinutes(1).toMillis(), tick(context))
        }
    }

    private fun tick(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, RefreshReceiver::class.java).setAction(RefreshReceiver.ACTION_REFRESH),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Alarms, reboots, clock and time zone changes, and app updates. */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if(intent.action !in ACTIONS) return
        Refresher.refreshInBackground(context, goAsync())
    }

    companion object {
        const val ACTION_REFRESH = "com.sidd.upnext.action.REFRESH"

        private val ACTIONS = setOf(
            ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}

/** Runs when anything in the phone's calendars changes, then waits for the next change. */
class CalendarObserver(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        Refresher.refresh(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "calendar-changes"

        fun start(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val constraints = Constraints.Builder()
                .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                .setTriggerContentUpdateDelay(Duration.ofSeconds(2))
                .setTriggerContentMaxDelay(Duration.ofSeconds(10))
                .build()
            val request = OneTimeWorkRequestBuilder<CalendarObserver>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}
