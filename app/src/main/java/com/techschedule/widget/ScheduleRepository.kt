package com.techschedule.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.UUID

data class LessonItem(
    val id: String = UUID.randomUUID().toString(),
    var number: Int = 1,
    var name: String = "",
    var shortName: String = "",
    var room: String = "",
    var teacher: String = "",
    var icon: String = "default",
    var customStartTime: String = "",
    var customEndTime: String = ""
)

data class BellSlot(
    val number: Int,
    var start: String,
    var end: String
)

data class WidgetElementTransform(
    var scale: Float = 1.0f,
    var offsetX: Int = 0,
    var offsetY: Int = 0
)

data class ActiveLessonState(
    val statusLabel: String,
    val title: String,
    val room: String,
    val timeRange: String,
    val countdown: String,
    val progress: Int,
    val iconKey: String,
    val isActive: Boolean
)

object ScheduleRepository {

    private const val PREFS_NAME = "tech_schedule_prefs"
    private const val KEY_JSON = "schedule_json_v1"
    private const val BG_FILENAME = "widget_custom_bg.png"
    private const val EXPORT_PREFIX = "TECHSCHEDULE_V1:"

    val DAYS_ORDER = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday")

    val DAY_NAMES_RU = mapOf(
        "monday" to "Понедельник",
        "tuesday" to "Вторник",
        "wednesday" to "Среда",
        "thursday" to "Четверг",
        "friday" to "Пятница",
        "saturday" to "Суббота",
        "sunday" to "Воскресенье"
    )

    val DAY_SHORT_RU = mapOf(
        "monday" to "ПН",
        "tuesday" to "ВТ",
        "wednesday" to "СР",
        "thursday" to "ЧТ",
        "friday" to "ПТ",
        "saturday" to "СБ",
        "sunday" to "ВС"
    )

    val CUSTOMIZABLE_ELEMENTS = listOf(
        "status" to "Статус («Идёт урок»)",
        "hero_icon" to "Иконка текущего урока",
        "hero_title" to "Название и кабинет",
        "hero_time" to "Время и таймер",
        "hero_progress" to "Полоса прогресса",
        "right_header" to "Заголовок списка и день",
        "right_list" to "Список пар справа"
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
        val defaultText = try {
            context.assets.open("default_schedule.json").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            """{"weekType":"numerator","appearance":{},"bells":{"regular":[],"saturday":[]},"schedule":{"numerator":{},"denominator":{}}}"""
        }
        val obj = JSONObject(defaultText)
        saveJson(context, obj)
        return obj
    }

    fun saveJson(context: Context, json: JSONObject) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, json.toString())
            .apply()
    }

    fun resetToDefault(context: Context): JSONObject {
        val defaultText = try {
            context.assets.open("default_schedule.json").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            """{"weekType":"numerator","appearance":{},"bells":{"regular":[],"saturday":[]},"schedule":{"numerator":{},"denominator":{}}}"""
        }
        val obj = JSONObject(defaultText)
        saveJson(context, obj)
        return obj
    }

    fun exportScheduleCode(context: Context): String {
        val json = loadJson(context)
        val copy = JSONObject(json.toString())
        val app = copy.optJSONObject("appearance")
        if (app != null) {
            app.put("bgImagePath", "")
            app.put("bgType", if (app.optString("bgType") == "image") "glass" else app.optString("bgType", "glass"))
        }
        val bytes = copy.toString().toByteArray(Charsets.UTF_8)
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return EXPORT_PREFIX + b64
    }

    fun importScheduleCode(context: Context, rawCode: String): JSONObject? {
        val cleaned = rawCode.trim()
        val payload = if (cleaned.startsWith(EXPORT_PREFIX)) {
            cleaned.removePrefix(EXPORT_PREFIX).trim()
        } else {
            cleaned
        }
        return try {
            val decoded = String(Base64.decode(payload, Base64.DEFAULT), Charsets.UTF_8)
            val parsed = JSONObject(decoded)
            if (!parsed.has("schedule") && !parsed.has("bells")) return null
            saveJson(context, parsed)
            parsed
        } catch (_: Exception) {
            try {
                val parsed = JSONObject(cleaned)
                if (!parsed.has("schedule") && !parsed.has("bells")) return null
                saveJson(context, parsed)
                parsed
            } catch (_: Exception) {
                null
            }
        }
    }

    fun getAppearance(json: JSONObject): JSONObject {
        if (!json.has("appearance") || json.isNull("appearance")) {
            json.put("appearance", JSONObject())
        }
        return json.getJSONObject("appearance")
    }

    fun getFontScale(json: JSONObject): Float {
        val app = getAppearance(json)
        return app.optDouble("fontScale", 1.0).toFloat().coerceIn(0.75f, 1.45f)
    }

    fun setFontScale(json: JSONObject, scale: Float) {
        val app = getAppearance(json)
        app.put("fontScale", scale.coerceIn(0.75f, 1.45f).toDouble())
    }

    fun getElementTransform(json: JSONObject, elementKey: String): WidgetElementTransform {
        val app = getAppearance(json)
        val transforms = app.optJSONObject("elementTransforms") ?: return WidgetElementTransform()
        val item = transforms.optJSONObject(elementKey) ?: return WidgetElementTransform()
        return WidgetElementTransform(
            scale = item.optDouble("scale", 1.0).toFloat().coerceIn(0.6f, 1.6f),
            offsetX = item.optInt("offsetX", 0).coerceIn(-80, 80),
            offsetY = item.optInt("offsetY", 0).coerceIn(-80, 80)
        )
    }

    fun setElementTransform(json: JSONObject, elementKey: String, transform: WidgetElementTransform) {
        val app = getAppearance(json)
        val transforms = app.optJSONObject("elementTransforms") ?: JSONObject().also {
            app.put("elementTransforms", it)
        }
        val item = JSONObject().apply {
            put("scale", transform.scale.coerceIn(0.6f, 1.6f).toDouble())
            put("offsetX", transform.offsetX.coerceIn(-80, 80))
            put("offsetY", transform.offsetY.coerceIn(-80, 80))
        }
        transforms.put(elementKey, item)
    }

    fun resetElementTransforms(json: JSONObject) {
        val app = getAppearance(json)
        app.put("elementTransforms", JSONObject())
    }

    fun getEffectiveWeekType(json: JSONObject): String {
        val autoWeek = json.optBoolean("autoWeek", false)
        if (!autoWeek) {
            return json.optString("weekType", "numerator")
        }
        val baseWeek = json.optString("autoWeekBaseType", json.optString("weekType", "numerator"))
        val baseWeekOfYear = json.optInt("autoWeekBaseNumber", -1)
        val baseYear = json.optInt("autoWeekBaseYear", -1)
        if (baseWeekOfYear == -1 || baseYear == -1) {
            return json.optString("weekType", "numerator")
        }
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
        }
        val curWeek = cal.get(Calendar.WEEK_OF_YEAR)
        val curYear = cal.get(Calendar.YEAR)
        val diff = (curYear - baseYear) * 52 + (curWeek - baseWeekOfYear)
        return if (Math.abs(diff) % 2 == 0) {
            baseWeek
        } else {
            if (baseWeek == "numerator") "denominator" else "numerator"
        }
    }

    fun setAutoWeekAnchor(json: JSONObject, enabled: Boolean, currentWeekType: String) {
        json.put("autoWeek", enabled)
        json.put("weekType", currentWeekType)
        if (enabled) {
            val cal = Calendar.getInstance().apply {
                firstDayOfWeek = Calendar.MONDAY
                minimalDaysInFirstWeek = 4
            }
            json.put("autoWeekBaseType", currentWeekType)
            json.put("autoWeekBaseNumber", cal.get(Calendar.WEEK_OF_YEAR))
            json.put("autoWeekBaseYear", cal.get(Calendar.YEAR))
        }
    }

    fun saveCustomBackgroundImage(context: Context, uri: Uri): String? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val rawBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (rawBitmap == null) return null

            val maxDim = 1080
            val w = rawBitmap.width
            val h = rawBitmap.height
            val scale = if (w > maxDim || h > maxDim) {
                maxDim.toFloat() / maxOf(w, h).toFloat()
            } else {
                1f
            }
            val scaledBitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    rawBitmap,
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                rawBitmap
            }

            val file = File(context.filesDir, BG_FILENAME)
            FileOutputStream(file).use { out ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun loadCustomBackgroundBitmap(context: Context, path: String?, alphaPercent: Int): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return try {
            val src = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.alpha = ((alphaPercent.coerceIn(10, 100) / 100f) * 255).toInt()
            canvas.drawBitmap(src, 0f, 0f, paint)
            out
        } catch (_: Exception) {
            null
        }
    }

    fun getTodayDayKey(cal: Calendar = Calendar.getInstance()): String {
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "monday"
            Calendar.TUESDAY -> "tuesday"
            Calendar.WEDNESDAY -> "wednesday"
            Calendar.THURSDAY -> "thursday"
            Calendar.FRIDAY -> "friday"
            Calendar.SATURDAY -> "saturday"
            else -> "sunday"
        }
    }

    fun getBells(json: JSONObject, isSaturday: Boolean): MutableList<BellSlot> {
        val bellsObj = json.optJSONObject("bells") ?: JSONObject()
        val key = if (isSaturday) "saturday" else "regular"
        val arr = bellsObj.optJSONArray(key) ?: JSONArray()
        val list = mutableListOf<BellSlot>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            list.add(
                BellSlot(
                    number = item.optInt("number", i + 1),
                    start = item.optString("start", "08:30"),
                    end = item.optString("end", "10:00")
                )
            )
        }
        return list
    }

    fun saveBells(json: JSONObject, isSaturday: Boolean, bells: List<BellSlot>) {
        val bellsObj = json.optJSONObject("bells") ?: JSONObject().also { json.put("bells", it) }
        val key = if (isSaturday) "saturday" else "regular"
        val arr = JSONArray()
        bells.forEachIndexed { idx, slot ->
            val obj = JSONObject()
            obj.put("number", idx + 1)
            obj.put("start", slot.start)
            obj.put("end", slot.end)
            arr.put(obj)
        }
        bellsObj.put(key, arr)
    }

    fun getLessons(json: JSONObject, weekType: String, dayKey: String): MutableList<LessonItem> {
        if (dayKey == "sunday") return mutableListOf()
        val schedObj = json.optJSONObject("schedule") ?: return mutableListOf()
        val weekObj = schedObj.optJSONObject(weekType) ?: return mutableListOf()
        val arr = weekObj.optJSONArray(dayKey) ?: return mutableListOf()
        val list = mutableListOf<LessonItem>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val fullName = item.optString("name", "")
            val rawShort = item.optString("shortName", "")
            val resolvedShort = when {
                rawShort.isBlank() -> fullName.take(26)
                rawShort.length < fullName.length && fullName.startsWith(rawShort) && fullName.length <= 26 -> fullName
                else -> rawShort
            }
            list.add(
                LessonItem(
                    id = item.optString("id", UUID.randomUUID().toString()),
                    number = item.optInt("number", i + 1),
                    name = fullName,
                    shortName = resolvedShort,
                    room = item.optString("room", ""),
                    teacher = item.optString("teacher", ""),
                    icon = item.optString("icon", guessIconKey(fullName)),
                    customStartTime = item.optString("customStartTime", ""),
                    customEndTime = item.optString("customEndTime", "")
                )
            )
        }
        return list
    }

    fun saveLessons(json: JSONObject, weekType: String, dayKey: String, lessons: List<LessonItem>) {
        if (dayKey == "sunday") return
        val schedObj = json.optJSONObject("schedule") ?: JSONObject().also { json.put("schedule", it) }
        val weekObj = schedObj.optJSONObject(weekType) ?: JSONObject().also { schedObj.put(weekType, it) }
        val arr = JSONArray()
        lessons.sortedBy { it.number }.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("number", item.number)
            obj.put("name", item.name)
            obj.put("shortName", item.shortName.ifBlank { item.name.take(26) })
            obj.put("room", item.room)
            obj.put("teacher", item.teacher)
            obj.put("icon", item.icon.ifBlank { guessIconKey(item.name) })
            obj.put("customStartTime", item.customStartTime)
            obj.put("customEndTime", item.customEndTime)
            arr.put(obj)
        }
        weekObj.put(dayKey, arr)
    }

    fun getLessonTimes(lesson: LessonItem, bells: List<BellSlot>): Pair<String, String> {
        if (lesson.customStartTime.matches(Regex("\\d{1,2}:\\d{2}")) &&
            lesson.customEndTime.matches(Regex("\\d{1,2}:\\d{2}"))
        ) {
            return Pair(lesson.customStartTime, lesson.customEndTime)
        }
        val slot = bells.find { it.number == lesson.number }
        return if (slot != null) {
            Pair(slot.start, slot.end)
        } else {
            Pair("08:30", "10:00")
        }
    }

    fun timeToMinutes(hhmm: String): Int {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return 0
        val h = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun computeActiveState(
        json: JSONObject,
        dayKey: String,
        cal: Calendar = Calendar.getInstance()
    ): ActiveLessonState {
        val weekType = getEffectiveWeekType(json)
        val lessons = getLessons(json, weekType, dayKey).sortedBy { it.number }
        val isSat = dayKey == "saturday"
        val bells = getBells(json, isSat)

        if (dayKey == "sunday" || lessons.isEmpty()) {
            return ActiveLessonState(
                statusLabel = "ВЫХОДНОЙ",
                title = "Нет занятий",
                room = "Отдых",
                timeRange = "--:--",
                countdown = "Свободный день",
                progress = 0,
                iconKey = "default",
                isActive = false
            )
        }

        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val nowSec = cal.get(Calendar.SECOND)

        for (i in lessons.indices) {
            val lesson = lessons[i]
            val (startStr, endStr) = getLessonTimes(lesson, bells)
            val startMin = timeToMinutes(startStr)
            val endMin = timeToMinutes(endStr)

            if (nowMin in startMin until endMin) {
                val totalSec = ((endMin - startMin) * 60).coerceAtLeast(1)
                val elapsedSec = ((nowMin - startMin) * 60 + nowSec).coerceIn(0, totalSec)
                val remMin = (endMin - nowMin).coerceAtLeast(1)
                val pct = ((elapsedSec.toFloat() / totalSec.toFloat()) * 100f).toInt().coerceIn(0, 100)
                val displayTitle = lesson.shortName.ifBlank { lesson.name }
                return ActiveLessonState(
                    statusLabel = "ИДЁТ ${lesson.number} ПАРА",
                    title = displayTitle,
                    room = if (lesson.room.isNotBlank()) "Каб. ${lesson.room}" else "Аудитория не указана",
                    timeRange = "$startStr – $endStr",
                    countdown = "Осталось $remMin мин",
                    progress = pct,
                    iconKey = lesson.icon,
                    isActive = true
                )
            }

            if (nowMin < startMin) {
                val diffMin = startMin - nowMin
                val displayTitle = lesson.shortName.ifBlank { lesson.name }
                val label = if (i == 0) "СКОРО 1 ПАРА" else "ПЕРЕМЕНА • ДАЛЕЕ ${lesson.number} ПАРА"
                val waitText = if (diffMin >= 60) {
                    val h = diffMin / 60
                    val m = diffMin % 60
                    "Через ${h}ч ${m}м"
                } else {
                    "Через $diffMin мин"
                }
                return ActiveLessonState(
                    statusLabel = label,
                    title = displayTitle,
                    room = if (lesson.room.isNotBlank()) "Каб. ${lesson.room}" else "Аудитория не указана",
                    timeRange = "$startStr – $endStr",
                    countdown = waitText,
                    progress = 0,
                    iconKey = lesson.icon,
                    isActive = false
                )
            }
        }

        return ActiveLessonState(
            statusLabel = "ПАРЫ ЗАВЕРШЕНЫ",
            title = "Занятия окончены",
            room = "Можно отдыхать",
            timeRange = "До завтра",
            countdown = "Все пары прошли",
            progress = 100,
            iconKey = "default",
            isActive = false
        )
    }

    fun resolveIconRes(iconKey: String): Int {
        return when (iconKey.lowercase()) {
            "code", "info", "informatics", "it", "prog" -> R.drawable.ic_subj_code
            "math", "algebra", "geom" -> R.drawable.ic_subj_math
            "physics", "phys" -> R.drawable.ic_subj_physics
            "chem", "chemistry" -> R.drawable.ic_subj_chem
            "bio", "biology" -> R.drawable.ic_subj_bio
            "history", "hist", "soc" -> R.drawable.ic_subj_history
            "globe", "geo", "eng", "lang" -> R.drawable.ic_subj_globe
            "book", "lit", "rus", "russian" -> R.drawable.ic_subj_book
            "art", "draw", "design" -> R.drawable.ic_subj_art
            "sport", "pe", "fizra" -> R.drawable.ic_subj_sport
            "shield", "obzh", "bzhd" -> R.drawable.ic_subj_shield
            else -> R.drawable.ic_subj_default
        }
    }

    fun guessIconKey(subjectName: String): String {
        val s = subjectName.lowercase()
        return when {
            s.contains("информ") || s.contains("програм") || s.contains("алгоритм") ||
                s.contains("баз") || s.contains("сет") || s.contains("веб") ||
                s.contains("web") || s.contains("код") || s.contains("оаип") ||
                s.contains("мдк") || s.contains("ис") || s.contains("по") -> "code"
            s.contains("матем") || s.contains("алгебр") || s.contains("геометр") ||
                s.contains("дискрет") || s.contains("статист") || s.contains("высш") -> "math"
            s.contains("физик") || s.contains("электро") || s.contains("механ") -> "physics"
            s.contains("хим") -> "chem"
            s.contains("биолог") || s.contains("эколог") -> "bio"
            s.contains("истор") || s.contains("обществ") || s.contains("прав") || s.contains("философ") -> "history"
            s.contains("англ") || s.contains("иностр") || s.contains("немец") || s.contains("географ") -> "globe"
            s.contains("русск") || s.contains("литер") || s.contains("язык") || s.contains("культур") -> "book"
            s.contains("рисун") || s.contains("дизайн") || s.contains("график") || s.contains("черч") -> "art"
            s.contains("физ") || s.contains("спорт") -> "sport"
            s.contains("обж") || s.contains("бжд") || s.contains("безопас") -> "shield"
            else -> "default"
        }
    }
}
