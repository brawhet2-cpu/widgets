package com.techschedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
        scheduleNextMinuteTick(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMinuteTick(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(getTickPendingIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_MINUTE_TICK ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_DATE_CHANGED
        ) {
            refreshAllWidgets(context)
            scheduleNextMinuteTick(context)
        }
    }

    companion object {
        const val ACTION_MINUTE_TICK = "com.techschedule.widget.ACTION_MINUTE_TICK"

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                manager.notifyAppWidgetViewDataChanged(ids, R.id.lv_upcoming)
                for (id in ids) {
                    updateSingleWidget(context, manager, id)
                }
            }
        }

        private fun renderRoundedGlassBitmap(context: Context, alpha255: Int): Bitmap {
            val density = context.resources.displayMetrics.density
            val w = (360 * density).toInt().coerceAtLeast(360)
            val h = (200 * density).toInt().coerceAtLeast(200)
            val radius = 26f * density
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(alpha255.coerceIn(38, 245), 24, 26, 31)
            }
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
            return bmp
        }

        private fun applyTransform(views: RemoteViews, viewId: Int, t: WidgetElementTransform, density: Float) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setFloat(viewId, "setScaleX", t.scale)
                views.setFloat(viewId, "setScaleY", t.scale)
                views.setFloat(viewId, "setTranslationX", t.offsetX * density)
                views.setFloat(viewId, "setTranslationY", t.offsetY * density)
            }
        }

        fun updateSingleWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule_4x2)
            val rootJson = ScheduleRepository.loadJson(context)
            val timeline = ScheduleRepository.computeTimeline(context)
            val density = context.resources.displayMetrics.density
            val fontScale = ScheduleRepository.getFontScale(rootJson)

            // Apply custom glass opacity via pre-rounded bitmap so corners never clip to a square
            val alpha255 = (ScheduleRepository.getGlassOpacity(rootJson) * 255).toInt().coerceIn(38, 245)
            views.setImageViewBitmap(R.id.iv_widget_bg, renderRoundedGlassBitmap(context, alpha255))

            // Apply left card style
            val leftStyle = ScheduleRepository.getLeftCardStyle(rootJson)
            val leftBgRes = when (leftStyle) {
                "weather-blue" -> R.drawable.widget_left_blue_bg
                "black-glass" -> R.drawable.widget_left_black_bg
                else -> 0
            }
            views.setInt(R.id.left_panel, "setBackgroundResource", leftBgRes)

            // Apply font scaling across widget elements
            views.setTextViewTextSize(R.id.tv_status, TypedValue.COMPLEX_UNIT_SP, 11.5f * fontScale)
            views.setTextViewTextSize(R.id.tv_hero_title, TypedValue.COMPLEX_UNIT_SP, 14f * fontScale)
            views.setTextViewTextSize(R.id.tv_hero_room, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)
            views.setTextViewTextSize(R.id.tv_hero_time, TypedValue.COMPLEX_UNIT_SP, 14f * fontScale)
            views.setTextViewTextSize(R.id.tv_countdown, TypedValue.COMPLEX_UNIT_SP, 11f * fontScale)
            views.setTextViewTextSize(R.id.tv_right_title, TypedValue.COMPLEX_UNIT_SP, 12.5f * fontScale)
            views.setTextViewTextSize(R.id.tv_right_day, TypedValue.COMPLEX_UNIT_SP, 12f * fontScale)

            // Apply custom element transforms (scale + X/Y offsets) on Android 12+
            applyTransform(views, R.id.tv_status, ScheduleRepository.getElementTransform(rootJson, "status"), density)
            applyTransform(views, R.id.hero_icon_wrap, ScheduleRepository.getElementTransform(rootJson, "heroIcon"), density)
            applyTransform(views, R.id.hero_title_wrap, ScheduleRepository.getElementTransform(rootJson, "heroTitle"), density)
            applyTransform(views, R.id.tv_hero_time, ScheduleRepository.getElementTransform(rootJson, "heroTime"), density)
            applyTransform(views, R.id.tv_countdown, ScheduleRepository.getElementTransform(rootJson, "countdown"), density)
            applyTransform(views, R.id.pb_lesson, ScheduleRepository.getElementTransform(rootJson, "progress"), density)
            applyTransform(views, R.id.right_header_wrap, ScheduleRepository.getElementTransform(rootJson, "rightHeader"), density)
            applyTransform(views, R.id.lv_upcoming, ScheduleRepository.getElementTransform(rootJson, "rightList"), density)

            val hero = timeline.hero
            if (hero != null) {
                views.setTextViewText(R.id.tv_status, timeline.statusKicker)
                views.setTextViewText(R.id.tv_hero_title, hero.lesson.shortName)
                if (hero.lesson.room.isNotBlank()) {
                    views.setViewVisibility(R.id.tv_hero_room, View.VISIBLE)
                    views.setTextViewText(R.id.tv_hero_room, "каб. ${hero.lesson.room}")
                } else {
                    views.setViewVisibility(R.id.tv_hero_room, View.GONE)
                }
                views.setTextViewText(R.id.tv_hero_time, "${hero.bell.start}–${hero.bell.end}")
                views.setTextViewText(R.id.tv_countdown, timeline.countdownLabel)
                views.setImageViewResource(R.id.iv_hero_icon, ScheduleRepository.iconResFor(hero.lesson.icon))
                views.setViewVisibility(R.id.pb_lesson, View.VISIBLE)
                views.setProgressBar(R.id.pb_lesson, 100, timeline.progressPercent, false)
            } else {
                views.setTextViewText(R.id.tv_status, ScheduleRepository.DAY_FULL[ScheduleRepository.todayKey()] ?: "Сегодня")
                views.setTextViewText(R.id.tv_hero_title, "На сегодня всё")
                views.setViewVisibility(R.id.tv_hero_room, View.VISIBLE)
                views.setTextViewText(R.id.tv_hero_room, "Уроки закончились")
                views.setTextViewText(R.id.tv_hero_time, "— : —")
                views.setTextViewText(R.id.tv_countdown, "Отдых до завтра")
                views.setImageViewResource(R.id.iv_hero_icon, R.drawable.ic_subj_default)
                views.setViewVisibility(R.id.pb_lesson, View.INVISIBLE)
            }

            views.setTextViewText(R.id.tv_right_title, timeline.rightTitle)
            views.setTextViewText(R.id.tv_right_day, timeline.rightDayLabel)

            // Attach scrollable RemoteViewsService for the upcoming list
            val svcIntent = Intent(context, ScheduleWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.lv_upcoming, svcIntent)
            views.setEmptyView(R.id.lv_upcoming, R.id.tv_empty_upcoming)

            // Tap anywhere on widget to open companion app
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingOpen = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingOpen)
            views.setPendingIntentTemplate(R.id.lv_upcoming, pendingOpen)

            manager.updateAppWidget(appWidgetId, views)
        }

        fun scheduleNextMinuteTick(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val now = System.currentTimeMillis()
            val nextMinute = ((now / 60_000L) + 1L) * 60_000L + 250L
            val pi = getTickPendingIntent(context)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, nextMinute, pi)
                } else {
                    alarmManager.setExact(AlarmManager.RTC, nextMinute, pi)
                }
            } catch (_: SecurityException) {
                alarmManager.set(AlarmManager.RTC, nextMinute, pi)
            }
        }

        private fun getTickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                action = ACTION_MINUTE_TICK
            }
            return PendingIntent.getBroadcast(
                context,
                1001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
