package com.techschedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
        scheduleNextTick(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH ||
            intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED
        ) {
            refreshAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.techschedule.widget.ACTION_REFRESH"

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
            scheduleNextTick(context)
        }

        private fun scheduleNextTick(context: Context) {
            try {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    1001,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val nextMinute = Calendar.getInstance().apply {
                    set(Calendar.SECOND, 1)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.MINUTE, 1)
                }.timeInMillis
                alarmManager.set(AlarmManager.RTC, nextMinute, pi)
            } catch (_: Exception) {
                // Ignore alarm restrictions on battery-saver devices
            }
        }

        private fun bgResForOpacity(opacity: Double): Int {
            val pct = (opacity * 100).toInt().coerceIn(15, 95)
            val step = ((pct + 2) / 5 * 5).coerceIn(15, 95)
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

        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule_4x2)

            val launchIntent = Intent(context, MainActivity::class.java)
            val clickPi = PendingIntent.getActivity(
                context, 0, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.left_panel, clickPi)
            views.setOnClickPendingIntent(R.id.tv_right_header, clickPi)
            views.setPendingIntentTemplate(R.id.lv_upcoming, clickPi)

            val serviceIntent = Intent(context, ScheduleWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.lv_upcoming, serviceIntent)
            views.setEmptyView(R.id.lv_upcoming, R.id.tv_empty_right)

            try {
                val root = ScheduleRepository.loadJson(context)
                val bgRes = bgResForOpacity(ScheduleRepository.getGlassOpacity(root))
                views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

                val leftBg = when (ScheduleRepository.getLeftCardStyle(root)) {
                    "weather-blue" -> R.drawable.widget_left_panel_blue
                    "black-glass" -> R.drawable.widget_left_panel_bg
                    else -> R.drawable.widget_left_panel_transparent
                }
                views.setInt(R.id.left_panel, "setBackgroundResource", leftBg)

                val timeline = ScheduleRepository.computeTimeline(context)
                views.setTextViewText(R.id.tv_status_kicker, timeline.statusKicker)
                views.setTextViewText(R.id.tv_right_header, timeline.rightTitle)
                views.setTextViewText(R.id.tv_right_day, timeline.rightDayLabel)

                val hero = timeline.hero
                if (hero != null) {
                    views.setTextViewText(R.id.tv_hero_subject, hero.lesson.shortName)
                    views.setTextViewText(R.id.tv_hero_time, "${hero.bell.start}–${hero.bell.end}")
                    views.setTextViewText(R.id.tv_hero_countdown, timeline.countdownLabel)
                    views.setImageViewResource(R.id.iv_hero_icon, ScheduleRepository.iconResFor(hero.lesson.icon))
                    views.setProgressBar(R.id.pb_lesson_progress, 100, timeline.progressPercent, false)
                    views.setViewVisibility(R.id.pb_lesson_progress, View.VISIBLE)
                    if (hero.lesson.room.isNotBlank()) {
                        views.setTextViewText(R.id.tv_hero_room, "каб. ${hero.lesson.room}")
                        views.setViewVisibility(R.id.tv_hero_room, View.VISIBLE)
                    } else {
                        views.setViewVisibility(R.id.tv_hero_room, View.GONE)
                    }
                } else {
                    val cal = Calendar.getInstance()
                    views.setTextViewText(R.id.tv_hero_subject, timeline.emptyHeroTitle)
                    views.setTextViewText(
                        R.id.tv_hero_time,
                        String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                    )
                    views.setTextViewText(R.id.tv_hero_countdown, timeline.countdownLabel)
                    views.setImageViewResource(R.id.iv_hero_icon, R.drawable.ic_subj_default)
                    views.setViewVisibility(R.id.tv_hero_room, View.GONE)
                    views.setViewVisibility(R.id.pb_lesson_progress, View.INVISIBLE)
                }
            } catch (_: Exception) {
                // Keep default layout intact if anything fails
            }

            manager.updateAppWidget(appWidgetId, views)
            manager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.lv_upcoming)
        }
    }
}
