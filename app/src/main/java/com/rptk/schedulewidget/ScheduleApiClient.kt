package com.rptk.schedulewidget

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LessonItem(
    val lessonFrom: Int,
    val lessonTo: Int,
    val subject: String,
    val teacher: String,
    val room: String,
    val pairLabel: String,
    val lessonsLabel: String,
    val time: String
)

data class ScheduleResponse(
    val campus: String,
    val group: String,
    val availableGroups: List<String>,
    val date: String,
    val dayName: String,
    val status: String,
    val lessons: List<LessonItem>
)

object ScheduleApiClient {
    private const val BASE_URL = "https://rptk-schedule-api.vercel.app/"

    suspend fun loadSchedule(campus: String, group: String?, mode: String = "auto"): ScheduleResponse =
        withContext(Dispatchers.IO) {
            val encodedCampus = URLEncoder.encode(campus.trim(), "UTF-8")
            val groupPart = if (!group.isNullOrBlank()) {
                "&group=" + URLEncoder.encode(group.trim(), "UTF-8")
            } else {
                ""
            }
            val encodedMode = URLEncoder.encode(mode.trim(), "UTF-8")
            val fullUrl = "$BASE_URL?campus=$encodedCampus$groupPart&mode=$encodedMode"

            val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Accept", "application/json")
            }

            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawJson = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

                if (code !in 200..299) {
                    throw IOException("HTTP $code: $rawJson")
                }

                val root = JSONObject(rawJson)
                val groupsJson = root.optJSONArray("availableGroups")
                val groupsList = mutableListOf<String>()
                if (groupsJson != null) {
                    for (i in 0 until groupsJson.length()) {
                        val g = groupsJson.optString(i).trim()
                        if (g.isNotEmpty()) groupsList.add(g)
                    }
                }

                val scheduleObj = root.optJSONObject("schedule") ?: JSONObject()
                val lessonsJson = scheduleObj.optJSONArray("lessons")
                val lessonsList = mutableListOf<LessonItem>()
                if (lessonsJson != null) {
                    for (i in 0 until lessonsJson.length()) {
                        val item = lessonsJson.optJSONObject(i) ?: continue
                        lessonsList.add(
                            LessonItem(
                                lessonFrom = item.optInt("lessonFrom", 1),
                                lessonTo = item.optInt("lessonTo", 1),
                                subject = item.optString("subject", ""),
                                teacher = item.optString("teacher", ""),
                                room = item.optString("room", ""),
                                pairLabel = item.optString("pairLabel", ""),
                                lessonsLabel = item.optString("lessonsLabel", ""),
                                time = item.optString("time", "")
                            )
                        )
                    }
                }

                ScheduleResponse(
                    campus = root.optString("campus", campus),
                    group = root.optString("group", group ?: ""),
                    availableGroups = groupsList,
                    date = scheduleObj.optString("date", ""),
                    dayName = scheduleObj.optString("dayName", ""),
                    status = scheduleObj.optString("status", ""),
                    lessons = lessonsList
                )
            } finally {
                conn.disconnect()
            }
        }
}
