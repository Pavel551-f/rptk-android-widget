package com.rptk.schedulewidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class ScheduleWidgetProvider : AppWidgetProvider() {

    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Main + job)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ScheduleWidgetProvider::class.java)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?.takeIf { it.isNotEmpty() }
                ?: manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateSingleWidget(context, manager, id)
                }
            }
        }
    }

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

        // Сначала рисуем базовый или кэшированный вид, чтобы карточка не была пустой
        val cachedSubject = prefs.getString("cache_subject_${campus}_$group", null)
        if (!cachedSubject.isNullOrBlank()) {
            applyCachedViews(views, prefs, campus, group, campusName)
        } else {
            views.setTextViewText(R.id.tvWidgetMeta, "$campusName • ${group.uppercase()}")
            views.setTextViewText(R.id.tvWidgetSubject, "Обновление...")
            views.setTextViewText(R.id.tvWidgetList, "Загрузка расписания...")
        }
        appWidgetManager.updateAppWidget(appWidgetId, views)

        val pendingResult = goAsync()

        scope.launch {
            try {
                val data = withTimeout(7_000L) {
                    withContext(Dispatchers.IO) {
                        ScheduleApiClient.loadSchedule(campus, group, "auto")
                    }
                }
                val lessons = data.lessons

                if (lessons.isEmpty()) {
                    val roomText = data.dayName.ifBlank { "Сегодня" }
                    val subjectText = data.status.ifBlank { "Занятий нет" }
                    val metaText = "${data.date.ifBlank { campusName }} • ${group.uppercase()}"
                    val listText = data.status.ifBlank { "Пар нет" }

                    views.setTextViewText(R.id.tvWidgetRoom, roomText)
                    views.setTextViewText(R.id.tvWidgetPairBadge, "")
                    views.setTextViewText(R.id.tvWidgetSubject, subjectText)
                    views.setTextViewText(R.id.tvWidgetLessonNum, "—")
                    views.setTextViewText(R.id.tvWidgetNext, "Нет пар")
                    views.setTextViewText(R.id.tvWidgetMeta, metaText)
                    views.setTextViewText(R.id.tvWidgetList, listText)

                    saveCache(
                        prefs, campus, group,
                        roomText, "", subjectText, "—", "Нет пар", metaText, listText
                    )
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

                    val metaText = "${data.date.ifBlank { campusName }} • ${group.uppercase()}"

                    views.setTextViewText(R.id.tvWidgetRoom, roomLabel)
                    views.setTextViewText(R.id.tvWidgetPairBadge, badgeLabel)
                    views.setTextViewText(R.id.tvWidgetSubject, first.subject)
                    views.setTextViewText(R.id.tvWidgetLessonNum, numLabel)
                    views.setTextViewText(R.id.tvWidgetNext, nextText)
                    views.setTextViewText(R.id.tvWidgetMeta, metaText)
                    views.setTextViewText(R.id.tvWidgetList, listLines)

                    saveCache(
                        prefs, campus, group,
                        roomLabel, badgeLabel, first.subject, numLabel, nextText, metaText, listLines
                    )
                }
            } catch (_: Exception) {
                if (cachedSubject.isNullOrBlank()) {
                    views.setTextViewText(R.id.tvWidgetRoom, campusName)
                    views.setTextViewText(R.id.tvWidgetPairBadge, "")
                    views.setTextViewText(R.id.tvWidgetSubject, "Нет сети")
                    views.setTextViewText(R.id.tvWidgetLessonNum, "!")
                    views.setTextViewText(R.id.tvWidgetNext, "Нажмите для входа")
                    views.setTextViewText(R.id.tvWidgetMeta, "$campusName • ${group.uppercase()}")
                    views.setTextViewText(R.id.tvWidgetList, "Не удалось загрузить расписание")
                } else {
                    applyCachedViews(views, prefs, campus, group, campusName)
                }
            } finally {
                appWidgetManager.updateAppWidget(appWidgetId, views)
                pendingResult.finish()
            }
        }
    }

    private fun saveCache(
        prefs: android.content.SharedPreferences,
        campus: String,
        group: String,
        room: String,
        badge: String,
        subject: String,
        num: String,
        next: String,
        meta: String,
        list: String
    ) {
        val prefix = "cache_${campus}_$group"
        prefs.edit()
            .putString("${prefix}_room", room)
            .putString("${prefix}_badge", badge)
            .putString("${prefix}_subject", subject)
            .putString("${prefix}_num", num)
            .putString("${prefix}_next", next)
            .putString("${prefix}_meta", meta)
            .putString("${prefix}_list", list)
            .apply()
    }

    private fun applyCachedViews(
        views: RemoteViews,
        prefs: android.content.SharedPreferences,
        campus: String,
        group: String,
        campusName: String
    ) {
        val prefix = "cache_${campus}_$group"
        views.setTextViewText(R.id.tvWidgetRoom, prefs.getString("${prefix}_room", campusName) ?: campusName)
        views.setTextViewText(R.id.tvWidgetPairBadge, prefs.getString("${prefix}_badge", "") ?: "")
        views.setTextViewText(R.id.tvWidgetSubject, prefs.getString("${prefix}_subject", "Загрузка...") ?: "Загрузка...")
        views.setTextViewText(R.id.tvWidgetLessonNum, prefs.getString("${prefix}_num", "—") ?: "—")
        views.setTextViewText(R.id.tvWidgetNext, prefs.getString("${prefix}_next", "—") ?: "—")
        views.setTextViewText(R.id.tvWidgetMeta, prefs.getString("${prefix}_meta", "$campusName • ${group.uppercase()}") ?: "$campusName • ${group.uppercase()}")
        views.setTextViewText(R.id.tvWidgetList, prefs.getString("${prefix}_list", "") ?: "")
    }
}
