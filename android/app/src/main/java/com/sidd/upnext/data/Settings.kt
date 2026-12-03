package com.sidd.upnext.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import com.sidd.upnext.R
import com.sidd.upnext.agenda.Filters
import com.sidd.upnext.agenda.WorkDay
import java.time.Instant
import java.time.ZoneId

enum class Appearance(val value: String) {
    System("system"), Light("light"), Dark("dark");

    /** For Upnext's own screens. The widget picks its colors itself. */
    fun applyNightMode() = AppCompatDelegate.setDefaultNightMode(
        when(this) {
            System -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            Light -> AppCompatDelegate.MODE_NIGHT_NO
            Dark -> AppCompatDelegate.MODE_NIGHT_YES
        }
    )

    companion object {
        fun of(value: String?): Appearance = entries.firstOrNull { it.value == value } ?: System
    }
}

/** Upnext's settings on this phone, as the settings screen saves them. Defaults live in res/values/defaults.xml. */
class Settings(private val context: Context) {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    /** Meeting ID to the meeting's end, for meetings marked done. Kept apart so they don't count as setting changes. */
    private val doneMarks = context.getSharedPreferences("done", Context.MODE_PRIVATE)

    val dayRange: Int get() = string(KEY_DAY_RANGE, R.string.default_day_range).toInt()

    val appearance: Appearance get() = Appearance.of(string(KEY_APPEARANCE, R.string.default_appearance))

    val hiddenCalendars: Set<Long>
        get() = prefs.getStringSet(KEY_HIDDEN_CALENDARS, null).orEmpty().mapNotNull(String::toLongOrNull).toSet()

    val filters: Filters
        get() = Filters(
            hiddenTitles = Filters.hiddenTitles(string(KEY_HIDDEN_TITLES, R.string.default_hidden_titles)),
            includeDeclined = bool(KEY_INCLUDE_DECLINED, R.bool.default_include_declined),
            includeAllDay = bool(KEY_INCLUDE_ALL_DAY, R.bool.default_include_all_day),
        )

    fun workDay(zone: ZoneId): WorkDay = WorkDay(string(KEY_DAY_START, R.string.default_day_start).toInt(), zone)

    /** Meetings marked done that haven't reached their scheduled end. Marks for ended meetings are dropped. */
    fun done(now: Instant): Map<String, Instant> {
        val marks = doneMarks.all.mapNotNull { (id, end) -> (end as? Long)?.let { id to Instant.ofEpochMilli(it) } }.toMap()
        val finished = marks.filterValues { it <= now }.keys
        if(finished.isNotEmpty()) {
            doneMarks.edit().apply { finished.forEach(::remove) }.apply()
        }
        return marks - finished
    }

    fun markDone(id: String, end: Instant) = doneMarks.edit().putLong(id, end.toEpochMilli()).apply()

    fun restore(id: String) = doneMarks.edit().remove(id).apply()

    private fun string(key: String, default: Int): String = prefs.getString(key, null) ?: context.getString(default)

    private fun bool(key: String, default: Int): Boolean = prefs.getBoolean(key, context.resources.getBoolean(default))

    companion object {
        const val KEY_DAY_RANGE = "dayRange"
        const val KEY_DAY_START = "dayStartHour"
        const val KEY_INCLUDE_DECLINED = "includeDeclined"
        const val KEY_INCLUDE_ALL_DAY = "includeAllDay"
        const val KEY_HIDDEN_TITLES = "hiddenTitles"
        const val KEY_HIDDEN_CALENDARS = "hiddenCalendars"
        const val KEY_APPEARANCE = "appearance"
    }
}
