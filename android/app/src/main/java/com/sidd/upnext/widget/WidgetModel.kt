package com.sidd.upnext.widget

import android.content.Context
import android.text.format.DateFormat
import com.sidd.upnext.agenda.Fmt
import com.sidd.upnext.agenda.Screen
import com.sidd.upnext.data.Appearance
import com.sidd.upnext.data.Settings
import com.sidd.upnext.data.loadAgenda
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What every widget shows, worked out once per refresh and shared by all of them and all their
 * sizes. Each widget's state holds the [stamp] of the model it should draw.
 */
data class WidgetModel(
    val stamp: Long,
    val loadedAt: Instant,
    /** Null without calendar access. */
    val screen: Screen?,
    val appearance: Appearance,
    val nextRefresh: Instant,
) {
    companion object {
        private var latest: WidgetModel? = null
        private var lastStamp = 0L

        /** The agenda as of now, under a new stamp. */
        @Synchronized
        fun load(context: Context): WidgetModel {
            lastStamp = maxOf(System.currentTimeMillis(), lastStamp + 1)
            return build(context, lastStamp)
        }

        /** The model for a widget's [stamp]: the latest, or loaded again in a new process or once it's a minute old. */
        @Synchronized
        fun forStamp(context: Context, stamp: Long): WidgetModel =
            latest?.takeIf { it.stamp == stamp && Duration.between(it.loadedAt, Instant.now()) < Duration.ofMinutes(1) }
                ?: build(context, stamp)

        private fun build(context: Context, stamp: Long): WidgetModel {
            val now = Instant.now()
            val agenda = loadAgenda(context, now)
            return WidgetModel(
                stamp = stamp,
                loadedAt = now,
                screen = agenda?.screen(now, deviceFmt(context)),
                appearance = Settings(context).appearance,
                nextRefresh = agenda?.nextRefresh(now) ?: now.plus(Duration.ofHours(1)),
            ).also { latest = it }
        }

        /** The Mac app's wording with this phone's clock and date formats. */
        private fun deviceFmt(context: Context): Fmt {
            val locale = Locale.getDefault()
            fun format(skeleton: String, fallback: String): DateTimeFormatter =
                runCatching { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale) }
                    .getOrElse { DateTimeFormatter.ofPattern(fallback, locale) }
            val clock = if(DateFormat.is24HourFormat(context)) format("Hm", "H:mm") else format("hm", "h:mm a")
            return Fmt(ZoneId.systemDefault(), clock, format("EEEE", "EEEE"), format("EEEMMMd", "EEE, MMM d"))
        }
    }
}
