package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class TactiQWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TactiQGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        TactiQWidgetUpdateWorker.ensurePeriodicUpdate(context)
        TactiQWidgetUpdateWorker.enqueueImmediateRefresh(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        TactiQWidgetUpdateWorker.ensurePeriodicUpdate(context)
        TactiQWidgetUpdateWorker.enqueueImmediateRefresh(context)
    }
}
