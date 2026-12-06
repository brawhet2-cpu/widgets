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
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

class ScheduleWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.techschedule.widget.ACTION_REFRESH"
        const val ACTION_NEXT_DAY = "com.techschedule.widget.ACTION_NEXT_DAY"
        const val ACTION_PREV_DAY = "com.techschedule.widget.ACTION_PREV_DAY"

        private const val PREFS_WIDGET = "tech_schedule_widget_state"
        private const val KEY_DAY_OFFSET = "day_offset"

        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
                mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_lessons_list)
            }
            scheduleNextMinuteTick(context)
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

        fun getSelectedDayKey(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE)
            val offset = prefs.getInt(KEY_DAY_OFFSET, 0)
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            return ScheduleRepository.getTodayDayKey(cal)
        }

        private fun resolveBgDrawable(alphaPercent: Int): Int {
            val step = ((alphaPercent.coerceIn(15, 95) + 2) / 5) * 5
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
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
        scheduleNextMinuteTick(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val prefs = context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE)
        when (intent.action) {
            ACTION_NEXT_DAY -> {
                val cur = prefs.getInt(KEY_DAY_OFFSET, 0)
                prefs.edit().putInt(KEY_DAY_OFFSET, cur + 1).apply()
                updateAllWidgets(context)
            }
            ACTION_PREV_DAY -> {
                val cur = prefs.getInt(KEY_DAY_OFFSET, 0)
                prefs.edit().putInt(KEY_DAY_OFFSET, cur - 1).apply()
                updateAllWidgets(context)
            }
            ACTION_REFRESH -> {
                updateAllWidgets(context)
            }
        }
    }

    private fun updateSingleWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_schedule_4x2)
        val json = ScheduleRepository.loadJson(context)
        val app = ScheduleRepository.getAppearance(json)

        val bgType = app.optString("bgType", "glass")
        val bgAlpha = app.optInt("bgAlpha", 85)
        val bgPath = app.optString("bgImagePath", "")
        val leftStyle = app.optString("leftCardStyle", "blue")
        val showCountdown = app.optBoolean("showCountdown", true)
        val showProgress = app.optBoolean("showProgress", true)
        val fontScale = ScheduleRepository.getFontScale(json)

        if (bgType == "image" && bgPath.isNotBlank()) {
            val bmp = ScheduleRepository.loadCustomBackgroundBitmap(context, bgPath, bgAlpha)
            if (bmp != null) {
                views.setViewVisibility(R.id.widget_bg_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.widget_bg_image, bmp)
                views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_20)
            } else {
                views.setViewVisibility(R.id.widget_bg_image, View.GONE)
                views.setInt(R.id.widget_root, "setBackgroundResource", resolveBgDrawable(bgAlpha))
            }
        } else {
            views.setViewVisibility(R.id.widget_bg_image, View.GONE)
            views.setInt(R.id.widget_root, "setBackgroundResource", resolveBgDrawable(bgAlpha))
        }

        val leftBgRes = when (leftStyle) {
            "transparent" -> R.drawable.widget_left_panel_transparent
            "glass" -> R.drawable.widget_left_panel_bg
            else -> R.drawable.widget_left_panel_blue
        }
        views.setInt(R.id.widget_left_panel, "setBackgroundResource", leftBgRes)

        val primaryColor = try {
            Color.parseColor(app.optString("primaryTextColor", "#FFFFFF"))
        } catch (_: Exception) {
            Color.WHITE
        }
        val secondaryColor = try {
            Color.parseColor(app.optString("secondaryTextColor", "#B8C7E0"))
        } catch (_: Exception) {
            Color.parseColor("#B8C7E0")
        }
        val accentColor = try {
            Color.parseColor(app.optString("accentColor", "#4DA3FF"))
        } catch (_: Exception) {
            Color.parseColor("#4DA3FF")
        }

        val todayKey = ScheduleRepository.getTodayDayKey()
        val selectedDayKey = getSelectedDayKey(context)
        val state = ScheduleRepository.computeActiveState(json, todayKey)
        val weekType = ScheduleRepository.getEffectiveWeekType(json)
        val weekLabel = if (weekType == "numerator") "ЧИСЛ" else "ЗНАМ"
        val dayShort = ScheduleRepository.DAY_SHORT_RU[selectedDayKey] ?: "ПН"

        views.setTextViewText(R.id.widget_status_badge, state.statusLabel)
        views.setTextColor(R.id.widget_status_badge, accentColor)
        views.setTextViewTextSize(R.id.widget_status_badge, TypedValue.COMPLEX_UNIT_SP, 9f * fontScale)

        views.setImageViewResource(R.id.widget_hero_icon, ScheduleRepository.resolveIconRes(state.iconKey))

        views.setTextViewText(R.id.widget_hero_title, state.title)
        views.setTextColor(R.id.widget_hero_title, primaryColor)
        views.setTextViewTextSize(R.id.widget_hero_title, TypedValue.COMPLEX_UNIT_SP, 14f * fontScale)

        views.setTextViewText(R.id.widget_hero_room, state.room)
        views.setTextColor(R.id.widget_hero_room, secondaryColor)
        views.setTextViewTextSize(R.id.widget_hero_room, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)

        views.setTextViewText(R.id.widget_hero_time, state.timeRange)
        views.setTextColor(R.id.widget_hero_time, primaryColor)
        views.setTextViewTextSize(R.id.widget_hero_time, TypedValue.COMPLEX_UNIT_SP, 11f * fontScale)

        views.setViewVisibility(R.id.widget_hero_countdown, if (showCountdown) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.widget_hero_countdown, state.countdown)
        views.setTextColor(R.id.widget_hero_countdown, accentColor)
        views.setTextViewTextSize(R.id.widget_hero_countdown, TypedValue.COMPLEX_UNIT_SP, 10f * fontScale)

        views.setViewVisibility(R.id.widget_hero_progress, if (showProgress) View.VISIBLE else View.GONE)
        views.setProgressBar(R.id.widget_hero_progress, 100, state.progress, false)

        views.setTextViewText(R.id.widget_right_header, "РАСПИСАНИЕ • $weekLabel")
        views.setTextColor(R.id.widget_right_header, secondaryColor)
        views.setTextViewTextSize(R.id.widget_right_header, TypedValue.COMPLEX_UNIT_SP, 9.5f * fontScale)

        views.setTextViewText(R.id.widget_day_label, dayShort)
        views.setTextColor(R.id.widget_day_label, primaryColor)
        views.setTextViewTextSize(R.id.widget_day_label, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)

        applyTransform(context, views, R.id.widget_status_badge, ScheduleRepository.getElementTransform(json, "status"))
        applyTransform(context, views, R.id.hero_icon_wrap, ScheduleRepository.getElementTransform(json, "hero_icon"))
        applyTransform(context, views, R.id.hero_title_wrap, ScheduleRepository.getElementTransform(json, "hero_title"))
        applyTransform(context, views, R.id.widget_hero_time, ScheduleRepository.getElementTransform(json, "hero_time"))
        applyTransform(context, views, R.id.widget_hero_countdown, ScheduleRepository.getElementTransform(json, "hero_time"))
        applyTransform(context, views, R.id.widget_hero_progress, ScheduleRepository.getElementTransform(json, "hero_progress"))
        applyTransform(context, views, R.id.right_header_wrap, ScheduleRepository.getElementTransform(json, "right_header"))
        applyTransform(context, views, R.id.widget_lessons_list, ScheduleRepository.getElementTransform(json, "right_list"))

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openAppPi = PendingIntent.getActivity(
            context,
            2001,
            Intent(context, MainActivity::class.java),
            flags
        )
        views.setOnClickPendingIntent(R.id.widget_left_panel, openAppPi)

        val prevPi = PendingIntent.getBroadcast(
            context,
            2002,
            Intent(context, ScheduleWidgetProvider::class.java).apply { action = ACTION_PREV_DAY },
            flags
        )
        views.setOnClickPendingIntent(R.id.widget_btn_prev_day, prevPi)

        val nextPi = PendingIntent.getBroadcast(
            context,
            2003,
            Intent(context, ScheduleWidgetProvider::class.java).apply { action = ACTION_NEXT_DAY },
            flags
        )
        views.setOnClickPendingIntent(R.id.widget_btn_next_day, nextPi)

        val svcIntent = Intent(context, ScheduleWidgetService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
        }
        views.setRemoteAdapter(R.id.widget_lessons_list, svcIntent)
        views.setEmptyView(R.id.widget_lessons_list, R.id.widget_empty_view)

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}
