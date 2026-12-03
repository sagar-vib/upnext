package com.sidd.upnext.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState

class UpnextWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(Sizes.all)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            // Refresher bumps the stamp, which redraws the widget with the model loaded for it.
            val stamp = currentState(Refresher.StampKey) ?: 0L
            val model = remember(stamp) { WidgetModel.forStamp(context, stamp) }
            AgendaContent(model)
        }
    }
}

class UpnextWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpnextWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        Refresher.refreshInBackground(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Refresher.stop(context)
    }
}
