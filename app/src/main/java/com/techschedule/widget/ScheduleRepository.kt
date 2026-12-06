package com.techschedule.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class BellSlot(
    val number: Int,
    var start: String,
    var end: String
)

data class LessonItem(
    val id: String,
    var lessonNumber: Int,
    var subject: String,
    var shortName: String,
    var room: String,
    var icon: String,
    var cancelled: Boolean = false
)

data class ResolvedLesson(
    val lesson: LessonItem,
    val bell: BellSlot,
    val startMin: Int,
    val endMin: Int
)

data class TimelineState(
    val statusKicker: String,
    val hero: ResolvedLesson?,
    val countdownLabel: String,
    val progressPercent: Int,
    val rightTitle: String,
    val rightDayLabel: String,
    val upcoming: List<ResolvedLesson>
)

data class ParsedChangeItem(
    val day: String,
    val lessonNumber: Int,
    val action: String,
    val subject: String,
    val shortName: String,
    val icon: String,
    val room: String
)

data class WidgetElementTransform(
    var scale: Float = 1.0f,
    var offsetX: Float = 0.0f,
    var offsetY: Float = 0.0f
)

object ScheduleRepository {

    private const val PREFS_NAME = "tech_schedule_prefs"
    private const val KEY_SCHEDULE_JSON = "schedule_json_v1"

    val DAY_KEYS = listOf("mon", "tue", "wed", "thu", "fri")

    val DAY_SHORT = mapOf(
        "mon" to "Пн",
        "tue" to "Вт",
        "wed" to "Ср",
        "thu" to "Чт",
        "fri" to "Пт"
    )

    val DAY_FULL = mapOf(
        "mon" to "Понедельник",
        "tue" to "Вторник",
        "wed" to "Среда",
        "thu" to "Четверг",
        "fri" to "Пятница"
    )

    val ELEMENT_KEYS = listOf(
        "status",
        "heroIcon",
        "heroTitle",
        "heroTime",
        "countdown",
        "progress",
        "rightHeader",
        "rightList"
    )

    val ELEMENT_LABELS = mapOf(
        "status" to "Статус (верх слева)",
        "heroIcon" to "Иконка урока",
        "heroTitle" to "Название и кабинет",
        "heroTime" to "Время урока",
        "countdown" to "Обратный отсчёт",
        "progress" to "Шкала прогресса",
        "rightHeader" to "Заголовок справа",
        "rightList" to "Список уроков"
    )

    val ICON_OPTIONS = listOf(
        "math" to "Математика",
        "physics" to "Физика",
        "informatics" to "Информатика",
        "russian" to "Русский язык",
        "literature" to "Литература",
        "english" to "Английский",
        "history" to "История",
        "social" to "Обществознание",
        "geography" to "География",
        "biology" to "Биология",
        "chemistry" to "Химия",
        "pe" to "Физкультура",
        "obzr" to "ОБЗР",
        "project" to "Проект",
        "general" to "Общий"
    )

    fun getApiBaseUrl(context: Context): String {
        return try {
            context.assets.open("api_config.json").bufferedReader().use {
                JSONObject(it.readText()).optString("apiBaseUrl", "").trim().trimEnd('/')
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun todayKey(): String {
        val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return when (dow) {
            Calendar.TUESDAY -> "tue"
            Calendar.WEDNESDAY -> "wed"
            Calendar.THURSDAY -> "thu"
            Calendar.FRIDAY -> "fri"
            else -> "mon"
        }
    }

    fun nextSchoolDay(dayKey: String): String {
        val idx = DAY_KEYS.indexOf(dayKey)
        if (idx == -1) return "mon"
        return DAY_KEYS[(idx + 1) % DAY_KEYS.size]
    }

    fun loadJson(context: Context): JSONObject {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cached = prefs.getString(KEY_SCHEDULE_JSON, null)
        if (!cached.isNullOrBlank()) {
            try {
                return JSONObject(cached)
            } catch (_: Exception) {
            }
        }
        val raw = context.assets.open("default_schedule.json").bufferedReader().use { it.readText() }
        val obj = JSONObject(raw)
        prefs.edit().putString(KEY_SCHEDULE_JSON, obj.toString()).apply()
        return obj
    }

    fun saveJson(context: Context, json: JSONObject) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCHEDULE_JSON, json.toString())
            .apply()
    }

    fun resetToDefault(context: Context) {
        val raw = context.assets.open("default_schedule.json").bufferedReader().use { it.readText() }
        val obj = JSONObject(raw)
        saveJson(context, obj)
    }

    fun getGlassOpacity(root: JSONObject): Float {
        val app = root.optJSONObject("appearance") ?: return 0.56f
        return app.optDouble("glassOpacity", 0.56).toFloat().coerceIn(0.15f, 0.95f)
    }

    fun getMaxUpcomingCount(root: JSONObject): Int {
        val app = root.optJSONObject("appearance") ?: return 4
        return app.optInt("maxUpcomingCount", 4).coerceIn(1, 10)
    }

    fun showLessonNumbers(root: JSONObject): Boolean {
        val app = root.optJSONObject("appearance") ?: return false
        return app.optBoolean("showLessonNumber", false)
    }

    fun getLeftCardStyle(root: JSONObject): String {
        val app = root.optJSONObject("appearance") ?: return "charcoal"
        return app.optString("leftCardStyle", "charcoal")
    }

    fun getFontScale(root: JSONObject): Float {
        val app = root.optJSONObject("appearance") ?: return 1.0f
        return app.optDouble("fontScale", 1.0).toFloat().coerceIn(0.75f, 1.50f)
    }

    fun getElementTransform(root: JSONObject, key: String): WidgetElementTransform {
        val app = root.optJSONObject("appearance") ?: return WidgetElementTransform()
        val transforms = app.optJSONObject("transforms") ?: return WidgetElementTransform()
        val obj = transforms.optJSONObject(key) ?: return WidgetElementTransform()
        return WidgetElementTransform(
            scale = obj.optDouble("scale", 1.0).toFloat().coerceIn(0.6f, 1.8f),
            offsetX = obj.optDouble("offsetX", 0.0).toFloat().coerceIn(-60f, 60f),
            offsetY = obj.optDouble("offsetY", 0.0).toFloat().coerceIn(-60f, 60f)
        )
    }

    fun updateElementTransform(context: Context, key: String, mutator: (WidgetElementTransform) -> Unit) {
        val root = loadJson(context)
        val app = root.optJSONObject("appearance") ?: JSONObject().also { root.put("appearance", it) }
        val transforms = app.optJSONObject("transforms") ?: JSONObject().also { app.put("transforms", it) }
        val current = getElementTransform(root, key)
        mutator(current)
        val itemObj = JSONObject().apply {
            put("scale", current.scale.toDouble())
            put("offsetX", current.offsetX.toDouble())
            put("offsetY", current.offsetY.toDouble())
        }
        transforms.put(key, itemObj)
        saveJson(context, root)
    }

    fun resetAllTransforms(context: Context) {
        val root = loadJson(context)
        val app = root.optJSONObject("appearance") ?: return
        app.remove("transforms")
        saveJson(context, root)
    }

    fun updateAppearance(context: Context, mutator: (JSONObject) -> Unit) {
        val root = loadJson(context)
        val app = root.optJSONObject("appearance") ?: JSONObject().also { root.put("appearance", it) }
        mutator(app)
        saveJson(context, root)
    }

    fun getBells(root: JSONObject): List<BellSlot> {
        val arr = root.optJSONArray("bells") ?: return emptyList()
        val list = mutableListOf<BellSlot>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                BellSlot(
                    number = o.optInt("number", i + 1),
                    start = o.optString("start", "08:10"),
                    end = o.optString("end", "08:50")
                )
            )
        }
        return list.sortedBy { it.number }
    }

    fun updateBell(context: Context, number: Int, start: String, end: String) {
        val root = loadJson(context)
        val arr = root.optJSONArray("bells") ?: return
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optInt("number") == number) {
                o.put("start", start)
                o.put("end", end)
                break
            }
        }
        saveJson(context, root)
    }

    fun getDayLessons(root: JSONObject, dayKey: String, includeCancelled: Boolean = false): List<LessonItem> {
        val schedule = root.optJSONObject("schedule") ?: return emptyList()
        val arr = schedule.optJSONArray(dayKey) ?: return emptyList()
        val list = mutableListOf<LessonItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val cancelled = o.optBoolean("cancelled", false)
            if (!includeCancelled && cancelled) continue
            list.add(
                LessonItem(
                    id = o.optString("id", "$dayKey-$i"),
                    lessonNumber = o.optInt("lessonNumber", i + 1),
                    subject = o.optString("subject", "Предмет"),
                    shortName = o.optString("shortName", o.optString("subject", "Предмет").take(26)),
                    room = o.optString("room", ""),
                    icon = o.optString("icon", "general"),
                    cancelled = cancelled
                )
            )
        }
        return list.sortedBy { it.lessonNumber }
    }

    fun upsertLesson(context: Context, dayKey: String, lesson: LessonItem) {
        val root = loadJson(context)
        val schedule = root.optJSONObject("schedule") ?: JSONObject().also { root.put("schedule", it) }
        val arr = schedule.optJSONArray(dayKey) ?: JSONArray().also { schedule.put(dayKey, it) }

        var foundIdx = -1
        for (i in 0 until arr.length()) {
            if (arr.getJSONObject(i).optString("id") == lesson.id) {
                foundIdx = i
                break
            }
        }

        val obj = JSONObject().apply {
            put("id", lesson.id)
            put("lessonNumber", lesson.lessonNumber)
            put("subject", lesson.subject)
            put("shortName", lesson.shortName.ifBlank { lesson.subject.take(26) })
            put("room", lesson.room)
            put("icon", lesson.icon)
            put("cancelled", lesson.cancelled)
        }

        if (foundIdx >= 0) {
            arr.put(foundIdx, obj)
        } else {
            arr.put(obj)
        }
        saveJson(context, root)
    }

    fun deleteLesson(context: Context, dayKey: String, lessonId: String) {
        val root = loadJson(context)
        val schedule = root.optJSONObject("schedule") ?: return
        val arr = schedule.optJSONArray(dayKey) ?: return
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.optString("id") != lessonId) {
                next.put(item)
            }
        }
        schedule.put(dayKey, next)
        saveJson(context, root)
    }

    fun setLessonCancelled(context: Context, dayKey: String, lessonId: String, cancelled: Boolean) {
        val root = loadJson(context)
        val schedule = root.optJSONObject("schedule") ?: return
        val arr = schedule.optJSONArray(dayKey) ?: return
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.optString("id") == lessonId) {
                item.put("cancelled", cancelled)
                break
            }
        }
        saveJson(context, root)
    }

    fun restoreAllForDay(context: Context, dayKey: String) {
        val root = loadJson(context)
        val schedule = root.optJSONObject("schedule") ?: return
        val arr = schedule.optJSONArray(dayKey) ?: return
        for (i in 0 until arr.length()) {
            arr.getJSONObject(i).put("cancelled", false)
        }
        saveJson(context, root)
    }

    fun toMin(hhmm: String): Int {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun formatDuration(mins: Int): String {
        val safe = mins.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return if (h > 0) "${h} ч ${m} мин" else "${m} мин"
    }

    fun computeTimeline(context: Context, dayKeyOverride: String? = null, nowMinOverride: Int? = null): TimelineState {
        val root = loadJson(context)
        val maxUpcoming = getMaxUpcomingCount(root)
        val bells = getBells(root).associateBy { it.number }

        val cal = Calendar.getInstance()
        val nowMin = nowMinOverride ?: (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE))
        val dayKey = dayKeyOverride ?: todayKey()

        val activeLessons = getDayLessons(root, dayKey, includeCancelled = false).mapNotNull { l ->
            val b = bells[l.lessonNumber] ?: return@mapNotNull null
            ResolvedLesson(l, b, toMin(b.start), toMin(b.end))
        }.sortedBy { it.startMin }

        val nextDay = nextSchoolDay(dayKey)
        val nextDayLessons = getDayLessons(root, nextDay, includeCancelled = false).mapNotNull { l ->
            val b = bells[l.lessonNumber] ?: return@mapNotNull null
            ResolvedLesson(l, b, toMin(b.start), toMin(b.end))
        }.sortedBy { it.startMin }

        if (activeLessons.isEmpty()) {
            return TimelineState(
                statusKicker = "Нет уроков",
                hero = null,
                countdownLabel = "Свободный день",
                progressPercent = 0,
                rightTitle = "Завтра",
                rightDayLabel = DAY_SHORT[nextDay] ?: "Пн",
                upcoming = nextDayLessons.take(maxUpcoming)
            )
        }

        val current = activeLessons.firstOrNull { nowMin in it.startMin until it.endMin }
        if (current != null) {
            val total = (current.endMin - current.startMin).coerceAtLeast(1)
            val elapsed = (nowMin - current.startMin).coerceIn(0, total)
            val pct = ((elapsed * 100f) / total).toInt().coerceIn(0, 100)
            val left = current.endMin - nowMin
            val rest = activeLessons.filter { it.startMin > current.startMin }
            val showTomorrow = rest.isEmpty()
            return TimelineState(
                statusKicker = "Идёт ${current.lesson.lessonNumber} урок",
                hero = current,
                countdownLabel = "Осталось ${formatDuration(left)}",
                progressPercent = pct,
                rightTitle = if (showTomorrow) "Завтра" else "Далее сегодня",
                rightDayLabel = if (showTomorrow) (DAY_SHORT[nextDay] ?: "Пн") else (DAY_SHORT[dayKey] ?: ""),
                upcoming = if (showTomorrow) nextDayLessons.take(maxUpcoming) else rest.take(maxUpcoming)
            )
        }

        val nextToday = activeLessons.firstOrNull { it.startMin > nowMin }
        if (nextToday != null) {
            val prevToday = activeLessons.lastOrNull { it.endMin <= nowMin }
            val waitMins = nextToday.startMin - nowMin
            val pct = if (prevToday != null) {
                val span = (nextToday.startMin - prevToday.endMin).coerceAtLeast(1)
                (((nowMin - prevToday.endMin) * 100f) / span).toInt().coerceIn(0, 100)
            } else {
                0
            }
            val restAfterNext = activeLessons.filter { it.startMin > nextToday.startMin }
            return TimelineState(
                statusKicker = if (prevToday != null) "Перемена" else "Следующий",
                hero = nextToday,
                countdownLabel = "Через ${formatDuration(waitMins)}",
                progressPercent = pct,
                rightTitle = "Далее сегодня",
                rightDayLabel = DAY_SHORT[dayKey] ?: "",
                upcoming = restAfterNext.take(maxUpcoming)
            )
        }

        return TimelineState(
            statusKicker = "Уроки закончились",
            hero = null,
            countdownLabel = "На сегодня всё",
            progressPercent = 100,
            rightTitle = "Завтра",
            rightDayLabel = DAY_SHORT[nextDay] ?: "Пн",
            upcoming = nextDayLessons.take(maxUpcoming)
        )
    }

    fun inferIconKey(subject: String): String {
        val s = subject.lowercase(Locale.getDefault())
        return when {
            s.contains("алгебр") || s.contains("геометр") || s.contains("матем") || s.contains("вероятн") -> "math"
            s.contains("физик") -> "physics"
            s.contains("информ") || s.contains("програм") || s.contains("икт") -> "informatics"
            s.contains("русск") -> "russian"
            s.contains("литер") -> "literature"
            s.contains("англ") || s.contains("иностр") -> "english"
            s.contains("истор") -> "history"
            s.contains("обществ") || s.contains("право") || s.contains("эконом") -> "social"
            s.contains("географ") -> "geography"
            s.contains("биолог") -> "biology"
            s.contains("хими") -> "chemistry"
            s.contains("физкульт") || s.contains("физическ") || s.contains("фк") -> "pe"
            s.contains("обж") || s.contains("обзр") || s.contains("безопас") -> "obzr"
            s.contains("проект") -> "project"
            else -> "general"
        }
    }

    fun iconResFor(key: String): Int {
        return when (key) {
            "math" -> R.drawable.ic_subj_math
            "physics" -> R.drawable.ic_subj_physics
            "informatics" -> R.drawable.ic_subj_informatics
            "russian" -> R.drawable.ic_subj_russian
            "literature" -> R.drawable.ic_subj_literature
            "english" -> R.drawable.ic_subj_english
            "history" -> R.drawable.ic_subj_history
            "social" -> R.drawable.ic_subj_social
            "geography" -> R.drawable.ic_subj_geography
            "biology" -> R.drawable.ic_subj_biology
            "chemistry" -> R.drawable.ic_subj_chemistry
            "pe" -> R.drawable.ic_subj_pe
            "obzr" -> R.drawable.ic_subj_obzr
            "project" -> R.drawable.ic_subj_project
            else -> R.drawable.ic_subj_default
        }
    }

    fun parseTextToChanges(dayKey: String, mode: String, rawText: String): List<ParsedChangeItem> {
        val tokens = rawText
            .split("
", ",", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val result = mutableListOf<ParsedChangeItem>()
        tokens.forEachIndexed { idx, token ->
            val lower = token.lowercase(Locale.getDefault())
            val isCancel = lower.contains("снят") || lower.contains("отмен") || lower.contains("нет урока")
            val numMatch = Regex("^(\d{1,2})\s*[).:-]?\s*(.+)$").find(token)
            val lessonNum = numMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 10) ?: (idx + 1).coerceIn(1, 10)
            var body = numMatch?.groupValues?.get(2)?.trim() ?: token

            var room = ""
            val roomMatch = Regex("(?:каб\.?|ауд\.?)\s*([0-9а-яА-Яa-zA-Z-]+)", RegexOption.IGNORE_CASE).find(body)
            if (roomMatch != null) {
                room = roomMatch.groupValues[1]
                body = body.replace(roomMatch.value, "").trim().trimEnd(',', '.', '-')
            }

            val cleanSubj = body.ifBlank { "Предмет" }
            result.add(
                ParsedChangeItem(
                    day = dayKey,
                    lessonNumber = lessonNum,
                    action = if (isCancel) "cancel" else "set",
                    subject = cleanSubj,
                    shortName = cleanSubj.take(26),
                    icon = inferIconKey(cleanSubj),
                    room = room
                )
            )
        }
        return result
    }

    fun applyParsedChanges(context: Context, targetDay: String, mode: String, items: List<ParsedChangeItem>) {
        if (items.isEmpty()) return
        val root = loadJson(context)
        val schedule = root.optJSONObject("schedule") ?: JSONObject().also { root.put("schedule", it) }

        if (mode == "list") {
            val nextArr = JSONArray()
            items.forEachIndexed { idx, item ->
                val num = if (item.lessonNumber in 1..10) item.lessonNumber else (idx + 1)
                val obj = JSONObject().apply {
                    put("id", "$targetDay-${System.currentTimeMillis()}-$idx")
                    put("lessonNumber", num)
                    put("subject", item.subject)
                    put("shortName", item.shortName.ifBlank { item.subject.take(26) })
                    put("room", item.room)
                    put("icon", item.icon.ifBlank { inferIconKey(item.subject) })
                    put("cancelled", item.action == "cancel")
                }
                nextArr.put(obj)
            }
            schedule.put(targetDay, nextArr)
            saveJson(context, root)
            return
        }

        items.forEachIndexed { idx, change ->
            val dKey = if (DAY_KEYS.contains(change.day)) change.day else targetDay
            val arr = schedule.optJSONArray(dKey) ?: JSONArray().also { schedule.put(dKey, it) }
            var matchedIndex = -1
            for (i in 0 until arr.length()) {
                if (arr.getJSONObject(i).optInt("lessonNumber") == change.lessonNumber) {
                    matchedIndex = i
                    break
                }
            }
            if (change.action == "cancel") {
                if (matchedIndex >= 0) {
                    arr.getJSONObject(matchedIndex).put("cancelled", true)
                }
            } else {
                val existingId = if (matchedIndex >= 0) arr.getJSONObject(matchedIndex).optString("id") else "$dKey-${System.currentTimeMillis()}-$idx"
                val obj = JSONObject().apply {
                    put("id", existingId)
                    put("lessonNumber", change.lessonNumber)
                    put("subject", change.subject)
                    put("shortName", change.shortName.ifBlank { change.subject.take(26) })
                    put("room", change.room)
                    put("icon", change.icon.ifBlank { inferIconKey(change.subject) })
                    put("cancelled", false)
                }
                if (matchedIndex >= 0) {
                    arr.put(matchedIndex, obj)
                } else {
                    arr.put(obj)
                }
            }
        }
        saveJson(context, root)
    }
}
