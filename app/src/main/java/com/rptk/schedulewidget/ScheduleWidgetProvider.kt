package com.rptk.schedulewidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val prefs = context.getSharedPreferences("rptk_prefs", Context.MODE_PRIVATE)
        val campus = prefs.getString("campus", "2")?.trim().orEmpty().ifEmpty { "2" }
        val group = prefs.getString("group", "420в")?.trim()?.uppercase().orEmpty().ifEmpty { "420В" }
        val campusName = if (campus == "1") "Солнечная" else "Шабулина"

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule)

            val openIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, pendingIntent)

            views.setTextViewText(R.id.tvWidgetRoom, campusName)
            views.setTextViewText(R.id.tvWidgetPairBadge, "ТЕСТ")
            views.setTextViewText(R.id.tvWidgetSubject, "РПТК Виджет")
            views.setTextViewText(R.id.tvWidgetLessonNum, "1")
            views.setTextViewText(R.id.tvWidgetNext, "Нажмите, чтобы открыть")
            views.setTextViewText(R.id.tvWidgetMeta, "$campusName • $group")
            views.setTextViewText(R.id.tvWidgetList, "Карточка отображается")

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
