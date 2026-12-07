package com.techschedule.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class BellSlot(val number: Int, val start: String, val end: String)

data class LessonItem(
    val id: String,
    val lessonNumber: Int,
    var subject: String,
    var shortName: String,
    var room: String,
    var icon: String,
    var cancelled: Boolean
)

data class ResolvedLesson(
    val lesson: LessonItem,
    val bell: BellSlot,
    val startMin: Int,
    val endMin: Int
)

data class TimelineResult(
    val statusKicker: String,
    val hero: ResolvedLesson?,
    val countdownLabel: String,
    val progressPercent: Int,
    val rightTitle: String,
    val rightDayLabel: String,
    val upcoming: List<ResolvedLesson>,
    val emptyHeroTitle: String = "На сегодня всё"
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
    var offsetX: Int = 0,
    var offsetY: Int = 0
)

object ScheduleRepository {
    private const val PREFS_NAME = "tech_schedule_prefs"
    private const val KEY_JSON = "schedule_json_v1"

    val DAY_KEYS = listOf("mon", "tue", "wed", "thu", "fri")
    val ALL_DAY_KEYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    val DAY_SHORT = mapOf(
        "mon" to "Пн",
        "tue" to "Вт",
        "wed" to "Ср",
        "thu" to "Чт",
        "fri" to "Пт",
        "sat" to "Сб",
        "sun" to "Вс"
    )
    val DAY_FULL = mapOf(
        "mon" to "Понедельник",
        "tue" to "Вторник",
        "wed" to "Среда",
        "thu" to "Четверг",
        "fri" to "Пятница",
        "sat" to "Суббота",
        "sun" to "Воскресенье"
    )

    val CUSTOMIZABLE_ELEMENTS = listOf(
        "status" to "Статус / День",
        "hero_icon" to "Иконка урока",
        "hero_title" to "Название и кабинет",
        "hero_time" to "Время и отсчёт",
        "hero_progress" to "Полоса прогресса",
        "right_header" to "Заголовок списка",
        "right_list" to "Список уроков"
    )

    val ICON_OPTIONS = listOf(
        "calculator" to "Калькулятор",
        "tower" to "Башня",
        "perolist" to "Перо и лист",
        "microscope" to "Микроскоп",
        "procent" to "Процент",
        "globus" to "Глобус",
        "lineika" to "Линейка",
        "noutbook" to "Ноутбук",
        "threebook" to "Стопка книг",
        "aptechka" to "Аптечка",
        "diplomat" to "Дипломат",
        "azbook" to "Азбука",
        "nuclear" to "Атом / АЭС",
        "football" to "Мяч",
        "probirka" to "Пробирка",
        "physics" to "Молния / Физика",
        "algebra" to "Формулы / Математика",
        "informatics" to "Код",
        "russian" to "Книга",
        "history" to "Часы / История",
        "pe" to "Спорт",
        "safety" to "Щит",
        "art" to "Палитра",
        "general" to "Стандартная"
    )

    fun loadJson(context: Context): JSONObject {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_JSON, null)
        if (!saved.isNullOrBlank()) {
            try {
                return JSONObject(saved)
            } catch (_: Exception) {
            }
        }
        val raw = context.assets.open("schedule.json").bufferedReader().use { it.readText() }
        return JSONObject(raw)
    }

    fun saveJson(context: Context, root: JSONObject) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_JSON, root.toString()).apply()
    }

    fun resetToDefault(context: Context) {
        val raw = context.assets.open("schedule.json").bufferedReader().use { it.readText() }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_JSON, raw).apply()
    }

    fun getAppearance(root: JSONObject): JSONObject {
        var app = root.optJSONObject("appearance")
        if (app == null) {
            app = JSONObject()
            root.put("appearance", app)
        }
        return app
    }

    fun getGlassOpacity(root: JSONObject): Double {
        return getAppearance(root).optDouble("glassOpacity", 0.56).coerceIn(0.15, 0.95)
    }

    fun getLeftCardStyle(root: JSONObject): String {
        return getAppearance(root).optString("leftCardStyle", "charcoal")
    }

    fun getMaxUpcomingCount(root: JSONObject): Int {
        return getAppearance(root).optInt("maxUpcomingCount", 4).coerceIn(1, 10)
    }

    fun showLessonNumbers(root: JSONObject): Boolean {
        return getAppearance(root).optBoolean("showLessonNumber", false)
    }

    fun getFontScale(root: JSONObject): Float {
        return getAppearance(root).optDouble("fontScale", 1.0).toFloat().coerceIn(0.75f, 1.45f)
    }

    fun setFontScale(root: JSONObject, scale: Float) {
        getAppearance(root).put("fontScale", scale.coerceIn(0.75f, 1.45f).toDouble())
    }

    fun getElementTransform(root: JSONObject, key: String): WidgetElementTransform {
        val app = getAppearance(root)
        val transforms = app.optJSONObject("elementTransforms") ?: return WidgetElementTransform()
        val item = transforms.optJSONObject(key) ?: return WidgetElementTransform()
        return WidgetElementTransform(
            scale = item.optDouble("scale", 1.0).toFloat().coerceIn(0.60f, 1.60f),
            offsetX = item.optInt("offsetX", 0).coerceIn(-80, 80),
            offsetY = item.optInt("offsetY", 0).coerceIn(-80, 80)
        )
    }

    fun setElementTransform(root: JSONObject, key: String, t: WidgetElementTransform) {
        val app = getAppearance(root)
        var transforms = app.optJSONObject("elementTransforms")
        if (transforms == null) {
            transforms = JSONObject()
            app.put("elementTransforms", transforms)
        }
        val item = JSONObject().apply {
            put("scale", t.scale.coerceIn(0.60f, 1.60f).toDouble())
            put("offsetX", t.offsetX.coerceIn(-80, 80))
            put("offsetY", t.offsetY.coerceIn(-80, 80))
        }
        transforms.put(key, item)
    }

    fun resetElementTransforms(root: JSONObject) {
        getAppearance(root).remove("elementTransforms")
    }

    fun updateAppearance(context: Context, updater: (JSONObject) -> Unit) {
        val root = loadJson(context)
        val app = getAppearance(root)
        updater(app)
        root.put("appearance", app)
        saveJson(context, root)
    }

    fun getBells(root: JSONObject): List<BellSlot> {
        val arr = root.optJSONArray("bells") ?: JSONArray()
        val list = mutableListOf<BellSlot>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(BellSlot(o.getInt("number"), o.getString("start"), o.getString("end")))
        }
        return list.sortedBy { it.number }
    }

    fun updateBell(context: Context, number: Int, start: String, end: String) {
        val root = loadJson(context)
        val arr = root.getJSONArray("bells")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getInt("number") == number) {
                o.put("start", start)
                o.put("end", end)
            }
        }
        saveJson(context, root)
    }

    fun getDayLessons(root: JSONObject, dayKey: String, includeCancelled: Boolean): List<LessonItem> {
        val sched = root.optJSONObject("schedule") ?: return emptyList()
        val arr = sched.optJSONArray(dayKey) ?: return emptyList()
        val out = mutableListOf<LessonItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val cancelled = o.optBoolean("cancelled", false)
            if (!includeCancelled && cancelled) continue
            val subj = o.getString("subject")
            val rawShort = o.optString("shortName", subj)
            val resolvedShort = if (rawShort.length < subj.length && subj.length <= 26) subj else rawShort
            out.add(
                LessonItem(
                    id = o.optString("id", "$dayKey-$i"),
                    lessonNumber = o.getInt("lessonNumber"),
                    subject = subj,
                    shortName = resolvedShort,
                    room = o.optString("room", ""),
                    icon = o.optString("icon", "general"),
                    cancelled = cancelled
                )
            )
        }
        return out.sortedBy { it.lessonNumber }
    }

    fun setLessonCancelled(context: Context, dayKey: String, lessonId: String, cancelled: Boolean) {
        val root = loadJson(context)
        val arr = root.getJSONObject("schedule").getJSONArray(dayKey)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == lessonId) {
                o.put("cancelled", cancelled)
            }
        }
        saveJson(context, root)
    }

    fun upsertLesson(context: Context, dayKey: String, item: LessonItem) {
        val root = loadJson(context)
        val sched = root.getJSONObject("schedule")
        val arr = sched.optJSONArray(dayKey) ?: JSONArray().also { sched.put(dayKey, it) }
        var found = false
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == item.id) {
                o.put("lessonNumber", item.lessonNumber)
                o.put("subject", item.subject)
                o.put("shortName", item.shortName)
                o.put("room", item.room)
                o.put("icon", item.icon)
                o.put("cancelled", item.cancelled)
                found = true
                break
            }
        }
        if (!found) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("lessonNumber", item.lessonNumber)
                put("subject", item.subject)
                put("shortName", item.shortName)
                put("room", item.room)
                put("icon", item.icon)
                put("cancelled", item.cancelled)
            }
            arr.put(obj)
        }
        saveJson(context, root)
    }

    fun deleteLesson(context: Context, dayKey: String, lessonId: String) {
        val root = loadJson(context)
        val sched = root.getJSONObject("schedule")
        val arr = sched.optJSONArray(dayKey) ?: return
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != lessonId) {
                next.put(o)
            }
        }
        sched.put(dayKey, next)
        saveJson(context, root)
    }

    fun restoreAllForDay(context: Context, dayKey: String) {
        val root = loadJson(context)
        val arr = root.getJSONObject("schedule").optJSONArray(dayKey) ?: return
        for (i in 0 until arr.length()) {
            arr.getJSONObject(i).put("cancelled", false)
        }
        saveJson(context, root)
    }

    fun getApiBaseUrl(context: Context): String {
        val current = loadJson(context).optString("apiBaseUrl", "").trim()
        if (current.isNotBlank()) return current.trimEnd('/')
        return try {
            val raw = context.assets.open("schedule.json").bufferedReader().use { it.readText() }
            JSONObject(raw).optString("apiBaseUrl", "").trim().trimEnd('/')
        } catch (_: Exception) {
            ""
        }
    }

    fun parseTextToChanges(dayKey: String, mode: String, text: String): List<ParsedChangeItem> {
        val lines = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { !it.matches(Regex("^\\d{1,2}\\.\\d{1,2}(\\.\\d{2,4})?$")) }

        val result = mutableListOf<ParsedChangeItem>()
        var autoNum = 1
        lines.take(10).forEach { rawLine ->
            val explicitNumMatch = Regex("^(\\d+)[.)\\s-]+").find(rawLine)
            val explicitNum = explicitNumMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
            var cleaned = rawLine.replace(Regex("^\\d+[.)\\s-]+"), "").trim()
            if (cleaned.contains("/")) {
                val parts = cleaned.split("/")
                val techPart = parts.firstOrNull { p ->
                    val low = p.lowercase()
                    low.contains("тех") || low.contains("все")
                }
                if (!techPart.isNullOrBlank()) {
                    cleaned = techPart.trim()
                }
            }
            if (cleaned.isNotEmpty()) {
                val low = cleaned.lowercase()
                val isCancel = mode == "changes" && (low.contains("нет") || low.contains("отмен") || cleaned == "-" || cleaned == "—")
                val cleanSubj = cleaned.replace(Regex("(?i)(урок\\s+)?(снят|отмена|нет\\s+урока)"), "").trim().ifEmpty { cleaned }
                val shortStr = cleanSubj
                    .replace(Regex("\\([^)]*\\)"), "")
                    .trim()
                    .ifEmpty { cleanSubj }
                    .take(26)
                val targetNum = (explicitNum ?: autoNum).coerceIn(1, 10)
                result.add(
                    ParsedChangeItem(
                        day = dayKey,
                        lessonNumber = targetNum,
                        action = if (isCancel) "cancel" else "set",
                        subject = cleanSubj,
                        shortName = shortStr,
                        icon = inferIconKey(cleanSubj),
                        room = ""
                    )
                )
                autoNum++
            }
        }
        return result
    }

    fun applyParsedChanges(context: Context, dayKey: String, mode: String, changes: List<ParsedChangeItem>) {
        if (changes.isEmpty()) return
        if (mode == "list") {
            val activeItems = changes
                .filter { it.action != "cancel" && it.subject.isNotBlank() }
                .sortedBy { it.lessonNumber }
                .mapIndexed { idx, ch ->
                    LessonItem(
                        id = "$dayKey-${System.currentTimeMillis()}-$idx",
                        lessonNumber = ch.lessonNumber.coerceIn(1, 10),
                        subject = ch.subject,
                        shortName = ch.shortName.ifBlank { ch.subject.take(26) },
                        room = ch.room,
                        icon = ch.icon.ifBlank { inferIconKey(ch.subject) },
                        cancelled = false
                    )
                }
            replaceDayWithLessons(context, dayKey, activeItems)
            return
        }

        val root = loadJson(context)
        val sched = root.getJSONObject("schedule")
        changes.forEach { ch ->
            val d = if (DAY_KEYS.contains(ch.day)) ch.day else dayKey
            val arr = sched.optJSONArray(d) ?: JSONArray().also { sched.put(d, it) }
            var foundIdx = -1
            for (i in 0 until arr.length()) {
                if (arr.getJSONObject(i).optInt("lessonNumber") == ch.lessonNumber) {
                    foundIdx = i
                    break
                }
            }
            when (ch.action) {
                "cancel" -> if (foundIdx >= 0) {
                    arr.getJSONObject(foundIdx).put("cancelled", true)
                }
                "restore" -> if (foundIdx >= 0) {
                    arr.getJSONObject(foundIdx).put("cancelled", false)
                }
                else -> {
                    if (ch.subject.isNotBlank()) {
                        val iconKey = ch.icon.ifBlank { inferIconKey(ch.subject) }
                        val shortVal = ch.shortName.ifBlank { ch.subject.take(26) }
                        if (foundIdx >= 0) {
                            val existing = arr.getJSONObject(foundIdx)
                            existing.put("subject", ch.subject)
                            existing.put("shortName", shortVal)
                            if (ch.room.isNotBlank()) existing.put("room", ch.room)
                            existing.put("icon", iconKey)
                            existing.put("cancelled", false)
                        } else {
                            arr.put(JSONObject().apply {
                                put("id", "$d-${System.currentTimeMillis()}-${ch.lessonNumber}")
                                put("lessonNumber", ch.lessonNumber.coerceIn(1, 10))
                                put("subject", ch.subject)
                                put("shortName", shortVal)
                                put("room", ch.room)
                                put("icon", iconKey)
                                put("cancelled", false)
                            })
                        }
                    }
                }
            }
        }
        saveJson(context, root)
    }

    fun replaceDayWithLessons(context: Context, dayKey: String, lessons: List<LessonItem>) {
        val arr = JSONArray()
        lessons.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("lessonNumber", item.lessonNumber)
                put("subject", item.subject)
                put("shortName", item.shortName)
                put("room", item.room)
                put("icon", item.icon)
                put("cancelled", item.cancelled)
            })
        }
        val root = loadJson(context)
        root.getJSONObject("schedule").put(dayKey, arr)
        saveJson(context, root)
    }

    fun inferIconKey(name: String): String {
        val s = name.lowercase()
        return when {
            s.contains("физ-ра") || s.contains("физкульт") -> "football"
            s.contains("физ") -> "nuclear"
            s.contains("алг") -> "calculator"
            s.contains("геом") -> "lineika"
            s.contains("вис") || s.contains("вероят") -> "procent"
            s.contains("инф") -> "noutbook"
            s.contains("рус") -> "azbook"
            s.contains("лит") -> "threebook"
            s.contains("анг") -> "tower"
            s.contains("ист") -> "history"
            s.contains("общ") -> "diplomat"
            s.contains("геогр") -> "globus"
            s.contains("био") -> "microscope"
            s.contains("хим") -> "probirka"
            s.contains("обзр") || s.contains("обж") -> "aptechka"
            s.contains("семь") -> "history"
            s.contains("ахт") || s.contains("мхк") || s.contains("изо") -> "perolist"
            else -> "general"
        }
    }

    fun currentNowMin(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun computeTimeline(
        context: Context,
        dayKey: String = todayKey(),
        nowMin: Int = currentNowMin()
    ): TimelineResult {
        val root = loadJson(context)
        val maxCount = getMaxUpcomingCount(root)
        val bells = getBells(root).associateBy { it.number }
        val active = getDayLessons(root, dayKey, false).map { lesson ->
            val bell = bells[lesson.lessonNumber] ?: BellSlot(lesson.lessonNumber, "08:10", "08:50")
            ResolvedLesson(lesson, bell, toMin(bell.start), toMin(bell.end))
        }

        val morningStartMin = 8 * 60 // 08:00 (480 мин)
        val activeIdx = active.indexOfFirst { nowMin in it.startMin until it.endMin }
        val nextIdx = active.indexOfFirst { it.startMin > nowMin }

        return when {
            // До 08:00 утра: чистый статус слева, день недели остаётся в правом верхнем углу
            active.isNotEmpty() && nowMin < morningStartMin -> {
                val firstLesson = active.first()
                TimelineResult(
                    statusKicker = "Утро",
                    hero = firstLesson,
                    countdownLabel = "Старт в ${firstLesson.bell.start}",
                    progressPercent = 0,
                    rightTitle = "Сегодня",
                    rightDayLabel = DAY_SHORT[dayKey] ?: "Пн",
                    upcoming = active.drop(1).take(maxCount)
                )
            }
            // Идёт урок
            activeIdx != -1 -> {
                val hero = active[activeIdx]
                val left = (hero.endMin - nowMin).coerceAtLeast(0)
                val total = (hero.endMin - hero.startMin).coerceAtLeast(1)
                val pct = (((nowMin - hero.startMin).toFloat() / total) * 100).toInt().coerceIn(6, 100)
                TimelineResult(
                    statusKicker = "Урок ${hero.lesson.lessonNumber}",
                    hero = hero,
                    countdownLabel = "До звонка $left мин",
                    progressPercent = pct,
                    rightTitle = "Далее",
                    rightDayLabel = DAY_SHORT[dayKey] ?: "Пн",
                    upcoming = active.drop(activeIdx + 1).take(maxCount)
                )
            }
            // С 08:00 до начала 1-го урока (08:00–08:10) и все перемены между уроками
            nextIdx != -1 -> {
                val hero = active[nextIdx]
                val waitMin = (hero.startMin - nowMin).coerceAtLeast(0)
                TimelineResult(
                    statusKicker = "Перемена",
                    hero = hero,
                    countdownLabel = "Начало через $waitMin мин",
                    progressPercent = 0,
                    rightTitle = "Далее",
                    rightDayLabel = DAY_SHORT[dayKey] ?: "Пн",
                    upcoming = active.drop(nextIdx + 1).take(maxCount)
                )
            }
            // После окончания уроков и до 08:00 следующего дня: день недели остаётся в правом верхнем углу
            else -> {
                val tomorrowKey = nextDayKey(dayKey)
                val tomorrowList = getDayLessons(root, tomorrowKey, false).map { lesson ->
                    val bell = bells[lesson.lessonNumber] ?: BellSlot(lesson.lessonNumber, "08:10", "08:50")
                    ResolvedLesson(lesson, bell, toMin(bell.start), toMin(bell.end))
                }
                val isWeekendToday = (dayKey == "sat" || dayKey == "sun") && active.isEmpty()
                TimelineResult(
                    statusKicker = "Вне уроков",
                    hero = null,
                    countdownLabel = if (isWeekendToday) "Отдых" else "Уроки закончились",
                    progressPercent = 0,
                    rightTitle = "Завтра",
                    rightDayLabel = DAY_SHORT[tomorrowKey] ?: "Пн",
                    upcoming = tomorrowList.take(maxCount),
                    emptyHeroTitle = if (isWeekendToday) "Выходной" else "На сегодня всё"
                )
            }
        }
    }

    fun todayKey(): String {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "mon"
            Calendar.TUESDAY -> "tue"
            Calendar.WEDNESDAY -> "wed"
            Calendar.THURSDAY -> "thu"
            Calendar.FRIDAY -> "fri"
            Calendar.SATURDAY -> "sat"
            Calendar.SUNDAY -> "sun"
            else -> "mon"
        }
    }

    fun nextDayKey(day: String): String {
        val idx = ALL_DAY_KEYS.indexOf(day)
        if (idx == -1) return "mon"
        return ALL_DAY_KEYS[(idx + 1) % ALL_DAY_KEYS.size]
    }

    fun toMin(hhmm: String): Int {
        val parts = hhmm.split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    fun iconResFor(iconKey: String): Int {
        return when (iconKey) {
            "calculator" -> R.drawable.calculator
            "tower" -> R.drawable.tower
            "perolist" -> R.drawable.perolist
            "microscope" -> R.drawable.microscope
            "procent" -> R.drawable.procent
            "globus" -> R.drawable.globus
            "lineika" -> R.drawable.lineika
            "noutbook" -> R.drawable.noutbook
            "threebook" -> R.drawable.threebook
            "aptechka" -> R.drawable.aptechka
            "diplomat" -> R.drawable.diplomat
            "azbook" -> R.drawable.azbook
            "nuclear" -> R.drawable.nuclear
            "football" -> R.drawable.football
            "probirka" -> R.drawable.probirka
            "physics" -> R.drawable.ic_subj_physics
            "algebra", "geometry", "probability" -> R.drawable.ic_subj_math
            "informatics" -> R.drawable.ic_subj_code
            "russian", "literature", "english" -> R.drawable.ic_subj_book
            "chemistry" -> R.drawable.ic_subj_chem
            "biology" -> R.drawable.ic_subj_bio
            "geography" -> R.drawable.ic_subj_globe
            "history", "social", "family" -> R.drawable.ic_subj_history
            "pe" -> R.drawable.ic_subj_sport
            "safety" -> R.drawable.ic_subj_shield
            "art" -> R.drawable.ic_subj_art
            else -> R.drawable.ic_subj_default
        }
    }
}
