package com.techschedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class ScheduleWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.techschedule.widget.ACTION_REFRESH"
        const val ACTION_ANIMATE_HERO = "com.techschedule.widget.ACTION_ANIMATE_HERO"

        private val mainHandler = Handler(Looper.getMainLooper())
        private var activeAnimRunnable: Runnable? = null
        private var currentAnimDisplayText: String? = null

        fun refreshAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateSingleWidget(context, mgr, id)
                }
                mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_lessons_list)
            }
            scheduleNextMinuteTick(context)
        }

        fun updateAllWidgets(context: Context) {
            refreshAllWidgets(context)
        }

        fun scheduleNextMinuteTick(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pi = PendingIntent.getBroadcast(context, 1001, intent, flags)
            val cal = Calendar.getInstance().apply {
                add(Calendar.MINUTE, 1)
                set(Calendar.SECOND, 1)
                set(Calendar.MILLISECOND, 0)
            }
            try {
                alarmManager.setExact(AlarmManager.RTC, cal.timeInMillis, pi)
            } catch (_: SecurityException) {
                alarmManager.set(AlarmManager.RTC, cal.timeInMillis, pi)
            }
        }

        private fun startBounceMarquee(context: Context, fullTitle: String) {
            activeAnimRunnable?.let { mainHandler.removeCallbacks(it) }
            val appCtx = context.applicationContext
            val windowLen = 14
            if (fullTitle.length <= windowLen) {
                currentAnimDisplayText = null
                refreshAllWidgets(appCtx)
                return
            }

            val maxOffset = fullTitle.length - windowLen
            val sequence = mutableListOf<Int>()
            // Пауза в начале -> плавный сдвиг до конца -> пауза в конце -> возврат обратно в начало
            repeat(3) { sequence.add(0) }
            for (pos in 1..maxOffset) sequence.add(pos)
            repeat(4) { sequence.add(maxOffset) }
            for (pos in (maxOffset - 1) downTo 0) sequence.add(pos)

            var stepIdx = 0
            val runnable = object : Runnable {
                override fun run() {
                    if (stepIdx >= sequence.size) {
                        currentAnimDisplayText = null
                        activeAnimRunnable = null
                        pushHeroTextOnly(appCtx, fullTitle)
                        return
                    }
                    val offset = sequence[stepIdx]
                    val slice = if (offset == 0) {
                        fullTitle
                    } else {
                        fullTitle.substring(offset)
                    }
                    currentAnimDisplayText = slice
                    pushHeroTextOnly(appCtx, slice)
                    stepIdx++
                    mainHandler.postDelayed(this, 190L)
                }
            }
            activeAnimRunnable = runnable
            mainHandler.post(runnable)
        }

        private fun pushHeroTextOnly(context: Context, textToShow: String) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                val partial = RemoteViews(context.packageName, R.layout.widget_schedule_4x2)
                partial.setTextViewText(R.id.widget_hero_title, textToShow)
                mgr.partiallyUpdateAppWidget(id, partial)
            }
        }

        private fun resolveBgDrawable(opacity: Double): Int {
            val pct = (opacity * 100.0).roundToInt().coerceIn(15, 95)
            val step = ((pct + 2) / 5) * 5
            return when (step) {
                15 -> R.drawable.widget_bg_15
                20 -> R.drawable.widget_bg_20
                25 -> R.drawable.widget_bg_25
                30 -> R.drawable.widget_bg_30
                35 -> R.drawable.widget_bg_35
                40 -> R.drawable.widget_bg_40
                45 -> R.drawable.widget_bg_45
                50 -> R.drawable.widget_bg_50
                55 -> R.drawable.widget_bg_55
                60 -> R.drawable.widget_bg_60
                65 -> R.drawable.widget_bg_65
                70 -> R.drawable.widget_bg_70
                75 -> R.drawable.widget_bg_75
                80 -> R.drawable.widget_bg_80
                85 -> R.drawable.widget_bg_85
                90 -> R.drawable.widget_bg_90
                else -> R.drawable.widget_bg_95
            }
        }

        private fun applyTransform(
            context: Context,
            views: RemoteViews,
            viewId: Int,
            t: WidgetElementTransform
        ) {
            val density = context.resources.displayMetrics.density
            views.setFloat(viewId, "setScaleX", t.scale)
            views.setFloat(viewId, "setScaleY", t.scale)
            views.setFloat(viewId, "setTranslationX", t.offsetX * density)
            views.setFloat(viewId, "setTranslationY", t.offsetY * density)
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule_4x2)
            val root = ScheduleRepository.loadJson(context)
            val opacity = ScheduleRepository.getGlassOpacity(root)
            val leftStyle = ScheduleRepository.getLeftCardStyle(root)
            val showNum = ScheduleRepository.showLessonNumbers(root)
            val fontScale = ScheduleRepository.getFontScale(root)
            val primaryTextColor = Color.parseColor("#FBFAFE")

            views.setViewVisibility(R.id.widget_bg_image, View.GONE)
            views.setInt(R.id.widget_root, "setBackgroundResource", resolveBgDrawable(opacity))

            val leftBgRes = when (leftStyle) {
                "transparent" -> R.drawable.widget_left_panel_transparent
                "blue" -> R.drawable.widget_left_panel_blue
                else -> R.drawable.widget_left_panel_bg
            }
            views.setInt(R.id.widget_left_panel, "setBackgroundResource", leftBgRes)

            val timeline = ScheduleRepository.computeTimeline(context)
            val hero = timeline.hero

            views.setTextViewText(R.id.widget_status_badge, timeline.statusKicker)
            views.setTextViewTextSize(R.id.widget_status_badge, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)

            val fullHeroTitle: String
            if (hero != null) {
                val baseTitle = hero.lesson.shortName.ifBlank { hero.lesson.subject }
                fullHeroTitle = if (showNum) "${hero.lesson.lessonNumber}. $baseTitle" else baseTitle
                val roomStr = if (hero.lesson.room.isNotBlank()) "Каб. ${hero.lesson.room}" else ""
                views.setImageViewResource(R.id.widget_hero_icon, ScheduleRepository.iconResFor(hero.lesson.icon))
                views.setTextViewText(R.id.widget_hero_title, currentAnimDisplayText ?: fullHeroTitle)
                views.setTextViewText(R.id.widget_hero_room, roomStr)
                views.setViewVisibility(R.id.widget_hero_room, if (roomStr.isNotEmpty()) View.VISIBLE else View.GONE)
                views.setTextViewText(R.id.widget_hero_time, "${hero.bell.start} – ${hero.bell.end}")
                views.setTextViewText(R.id.widget_hero_countdown, timeline.countdownLabel)
            } else {
                fullHeroTitle = timeline.emptyHeroTitle
                val nowTimeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                views.setImageViewResource(R.id.widget_hero_icon, R.drawable.ic_subj_default)
                views.setTextViewText(R.id.widget_hero_title, currentAnimDisplayText ?: fullHeroTitle)
                views.setTextViewText(R.id.widget_hero_room, timeline.countdownLabel)
                views.setViewVisibility(R.id.widget_hero_room, View.VISIBLE)
                views.setTextViewText(R.id.widget_hero_time, nowTimeStr)
                views.setTextViewText(R.id.widget_hero_countdown, "Отдых до завтра")
            }

            views.setTextColor(R.id.widget_hero_title, primaryTextColor)
            views.setTextColor(R.id.widget_hero_time, primaryTextColor)
            views.setTextColor(R.id.widget_right_header, primaryTextColor)

            views.setTextViewTextSize(R.id.widget_hero_title, TypedValue.COMPLEX_UNIT_SP, 14.5f * fontScale)
            views.setTextViewTextSize(R.id.widget_hero_room, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)
            views.setTextViewTextSize(R.id.widget_hero_time, TypedValue.COMPLEX_UNIT_SP, 13f * fontScale)
            views.setTextViewTextSize(R.id.widget_hero_countdown, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)
            views.setViewVisibility(R.id.widget_hero_countdown, View.VISIBLE)

            views.setProgressBar(R.id.widget_hero_progress, 100, timeline.progressPercent, false)
            views.setViewVisibility(
                R.id.widget_hero_progress,
                if (timeline.progressPercent > 0) View.VISIBLE else View.GONE
            )

            views.setTextViewText(R.id.widget_right_header, timeline.rightTitle)
            views.setTextViewTextSize(R.id.widget_right_header, TypedValue.COMPLEX_UNIT_SP, 11f * fontScale)

            views.setTextViewText(R.id.widget_day_label, timeline.rightDayLabel)
            views.setTextViewTextSize(R.id.widget_day_label, TypedValue.COMPLEX_UNIT_SP, 11f * fontScale)

            applyTransform(context, views, R.id.widget_status_badge, ScheduleRepository.getElementTransform(root, "status"))
            applyTransform(context, views, R.id.hero_icon_wrap, ScheduleRepository.getElementTransform(root, "hero_icon"))
            applyTransform(context, views, R.id.hero_title_wrap, ScheduleRepository.getElementTransform(root, "hero_title"))
            applyTransform(context, views, R.id.widget_hero_time, ScheduleRepository.getElementTransform(root, "hero_time"))
            applyTransform(context, views, R.id.widget_hero_countdown, ScheduleRepository.getElementTransform(root, "hero_time"))
            applyTransform(context, views, R.id.widget_hero_progress, ScheduleRepository.getElementTransform(root, "hero_progress"))
            applyTransform(context, views, R.id.right_header_wrap, ScheduleRepository.getElementTransform(root, "right_header"))
            applyTransform(context, views, R.id.widget_lessons_list, ScheduleRepository.getElementTransform(root, "right_list"))

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            // Клик по названию урока слева запускает прокрутку до конца и плавный возврат обратно
            val animateIntent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                action = ACTION_ANIMATE_HERO
            }
            val animatePi = PendingIntent.getBroadcast(context, 2002, animateIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_hero_title, animatePi)

            // Клик по остальной левой карточке открывает приложение
            val openAppPi = PendingIntent.getActivity(
                context,
                2001,
                Intent(context, MainActivity::class.java),
                flags
            )
            views.setOnClickPendingIntent(R.id.widget_left_panel, openAppPi)

            val svcIntent = Intent(context, ScheduleWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_lessons_list, svcIntent)
            views.setEmptyView(R.id.widget_lessons_list, R.id.widget_empty_view)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
        scheduleNextMinuteTick(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH -> refreshAllWidgets(context)
            ACTION_ANIMATE_HERO -> {
                val root = ScheduleRepository.loadJson(context)
                val showNum = ScheduleRepository.showLessonNumbers(root)
                val timeline = ScheduleRepository.computeTimeline(context)
                val hero = timeline.hero
                val fullTitle = if (hero != null) {
                    val base = hero.lesson.shortName.ifBlank { hero.lesson.subject }
                    if (showNum) "${hero.lesson.lessonNumber}. $base" else base
                } else {
                    timeline.emptyHeroTitle
                }
                startBounceMarquee(context, fullTitle)
            }
        }
    }
}
