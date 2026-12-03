package com.sidd.upnext

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.text.InputType
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.EditTextPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.color.DynamicColors
import com.sidd.upnext.data.CalendarSource
import com.sidd.upnext.data.Settings
import com.sidd.upnext.data.loadAgenda
import com.sidd.upnext.widget.Refresher
import com.sidd.upnext.widget.UpnextWidgetReceiver
import java.time.Instant

/** Upnext's only screen: calendar access, what the widget shows, and meetings marked done. */
class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Settings(this).appearance.applyNightMode()
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        // Opened while adding a widget: keep the widget whatever happens here.
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if(widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        }
        if(savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(android.R.id.content, SettingsFragment()).commit()
        }
    }
}

class SettingsFragment : PreferenceFragmentCompat(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val requestAccess = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        showState()
        Refresher.refreshInBackground(requireContext())
    }

    private val prefs: SharedPreferences get() = preferenceManager.sharedPreferences!!

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings, rootKey)
        findPreference<EditTextPreference>(Settings.KEY_HIDDEN_TITLES)?.apply {
            setOnBindEditTextListener {
                it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                it.isSingleLine = false
            }
            summaryProvider = Preference.SummaryProvider<EditTextPreference> { pref ->
                pref.text.orEmpty().lines().map(String::trim).filter(String::isNotEmpty).joinToString(", ").ifEmpty { "None" }
            }
        }
        findPreference<Preference>(KEY_ACCESS)?.setOnPreferenceClickListener {
            askForAccess()
            true
        }
        findPreference<Preference>(KEY_ADD_WIDGET)?.setOnPreferenceClickListener {
            addWidget()
            true
        }
        if(!CalendarSource(requireContext()).hasAccess && !prefs.getBoolean(KEY_ASKED, false)) {
            askForAccess()
        }
    }

    override fun onResume() {
        super.onResume()
        prefs.registerOnSharedPreferenceChangeListener(this)
        showState()
    }

    override fun onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if(key == KEY_ASKED) return
        if(key == Settings.KEY_APPEARANCE) Settings(requireContext()).appearance.applyNightMode()
        showState()
        Refresher.refreshInBackground(requireContext())
    }

    /** Everything that depends on calendar access: the access row, the calendars, and meetings marked done. */
    private fun showState() {
        val context = requireContext()
        val source = CalendarSource(context)
        findPreference<Preference>(KEY_ACCESS)?.isVisible = !source.hasAccess

        findPreference<MultiSelectListPreference>(Settings.KEY_HIDDEN_CALENDARS)?.apply {
            val calendars = if(source.hasAccess) source.calendars() else emptyList()
            entries = calendars.map { it.label }.toTypedArray()
            entryValues = calendars.map { it.id.toString() }.toTypedArray()
            isEnabled = calendars.isNotEmpty()
            val hidden = calendars.filter { it.id.toString() in values }.map { it.label }
            summary = if(hidden.isEmpty()) "None" else hidden.joinToString(", ")
        }

        findPreference<PreferenceCategory>(KEY_DONE)?.apply {
            removeAll()
            val now = Instant.now()
            val done = loadAgenda(context, now)?.doneEvents(now).orEmpty()
            for(event in done) {
                addPreference(Preference(context).apply {
                    title = event.title
                    summary = "Tap to bring it back to the widget"
                    isIconSpaceReserved = false
                    setOnPreferenceClickListener {
                        Settings(context).restore(event.id)
                        showState()
                        Refresher.refreshInBackground(context)
                        true
                    }
                })
            }
            isVisible = done.isNotEmpty()
        }
    }

    /** Asks once in Android's dialog. After a refusal, Android stops asking, so this opens Upnext's system settings. */
    private fun askForAccess() {
        if(prefs.getBoolean(KEY_ASKED, false) && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)) {
            startActivity(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", requireContext().packageName, null)))
        } else {
            prefs.edit().putBoolean(KEY_ASKED, true).apply()
            requestAccess.launch(Manifest.permission.READ_CALENDAR)
        }
    }

    private fun addWidget() {
        val context = requireContext()
        val manager = AppWidgetManager.getInstance(context)
        if(manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(ComponentName(context, UpnextWidgetReceiver::class.java), null, null)
        } else {
            Toast.makeText(context, "Long-press the home screen, tap Widgets, then find Upnext.", Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val KEY_ACCESS = "access"
        const val KEY_ADD_WIDGET = "addWidget"
        const val KEY_DONE = "done"
        const val KEY_ASKED = "askedForAccess"
    }
}
