package com.rptk.schedulewidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScheduleWidgetProvider : AppWidgetProvider() {

    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Main + job)

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    private fun updateSingleWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val prefs = context.getSharedPreferences("rptk_prefs", Context.MODE_PRIVATE)
        val campus = prefs.getString("campus", "2") ?: "2"
        val group = prefs.getString("group", "420в") ?: "420в"
        val campusName = if (campus == "1") "Солнечная" else "Шабулина"

        val views = RemoteViews(context.packageName, R.layout.widget_schedule)

        val openIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widgetRoot, pendingIntent)
        views.setTextViewText(R.id.tvWidgetMeta, "$campusName • ${group.uppercase()}")
        appWidgetManager.updateAppWidget(appWidgetId, views)

        val pendingResult = goAsync()

        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    ScheduleApiClient.loadSchedule(campus, group, "auto")
                }
                val lessons = data.lessons

                if (lessons.isEmpty()) {
                    views.setTextViewText(R.id.tvWidgetRoom, data.dayName.ifBlank { "Сегодня" })
                    views.setTextViewText(R.id.tvWidgetPairBadge, "")
                    views.setTextViewText(
                        R.id.tvWidgetSubject,
                        data.status.ifBlank { "Занятий нет" }
                    )
                    views.setTextViewText(R.id.tvWidgetLessonNum, "—")
                    views.setTextViewText(R.id.tvWidgetNext, "Нет пар")
                    views.setTextViewText(R.id.tvWidgetMeta, "${data.date} • ${group.uppercase()}")
                    views.setTextViewText(R.id.tvWidgetList, data.status.ifBlank { "Пар нет" })
                } else {
                    val first = lessons[0]
                    val next = lessons.getOrNull(1)

                    val roomLabel = if (first.room.isNotBlank()) "каб. ${first.room}" else campusName
                    val badgeLabel = first.pairLabel.ifBlank { first.lessonsLabel }.uppercase()
                    val numLabel = if (first.lessonFrom == first.lessonTo) {
                        first.lessonFrom.toString()
                    } else {
                        "${first.lessonFrom}-${first.lessonTo}"
                    }

                    val nextText = if (next != null) {
                        val nextRoom = if (next.room.isNotBlank()) " (${next.room})" else ""
                        "${next.subject}$nextRoom"
                    } else {
                        "Конец дня"
                    }

                    val listLines = lessons.take(5).joinToString("\n") { item ->
                        val pfx = if (item.lessonFrom == item.lessonTo) {
                            "${item.lessonFrom}."
                        } else {
                            "${item.lessonFrom}-${item.lessonTo}."
                        }
                        val rm = if (item.room.isNotBlank()) " (${item.room})" else ""
                        "$pfx ${item.subject}$rm"
                    }

                    views.setTextViewText(R.id.tvWidgetRoom, roomLabel)
                    views.setTextViewText(R.id.tvWidgetPairBadge, badgeLabel)
                    views.setTextViewText(R.id.tvWidgetSubject, first.subject)
                    views.setTextViewText(R.id.tvWidgetLessonNum, numLabel)
                    views.setTextViewText(R.id.tvWidgetNext, nextText)
                    views.setTextViewText(R.id.tvWidgetMeta, "${data.date} • ${group.uppercase()}")
                    views.setTextViewText(R.id.tvWidgetList, listLines)
                }
            } catch (_: Exception) {
                views.setTextViewText(R.id.tvWidgetSubject, "Нет сети")
                views.setTextViewText(R.id.tvWidgetNext, "Проверьте интернет")
            } finally {
                appWidgetManager.updateAppWidget(appWidgetId, views)
                pendingResult.finish()
            }
        }
    }
}
