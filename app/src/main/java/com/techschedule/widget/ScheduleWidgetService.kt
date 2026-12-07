package com.techschedule.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class ScheduleWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return ScheduleRemoteViewsFactory(applicationContext)
    }
}

private class ScheduleRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<ResolvedLesson> = emptyList()
    private var showNumbers: Boolean = false
    private var fontScale: Float = 1.0f

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val root = ScheduleRepository.loadJson(context)
        showNumbers = ScheduleRepository.showLessonNumbers(root)
        fontScale = ScheduleRepository.getFontScale(root)
        items = ScheduleRepository.computeTimeline(context).upcoming
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int {
        return if (items.isEmpty()) 0 else items.size + 1
    }

    override fun getViewAt(position: Int): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_row_lesson)
        if (position >= items.size) {
            rv.setViewVisibility(R.id.row_icon_wrap, View.INVISIBLE)
            rv.setViewVisibility(R.id.row_room, View.GONE)
            rv.setViewVisibility(R.id.row_time, View.INVISIBLE)
            rv.setTextViewText(R.id.row_title, " ")
            rv.setTextViewTextSize(R.id.row_title, TypedValue.COMPLEX_UNIT_SP, 11.5f * fontScale)
            return rv
        }

        val item = items[position]
        val baseTitle = item.lesson.shortName.ifBlank { item.lesson.subject }
        val titleStr = if (showNumbers) "${item.lesson.lessonNumber}. $baseTitle" else baseTitle

        rv.setViewVisibility(R.id.row_icon_wrap, View.VISIBLE)
        rv.setImageViewResource(R.id.row_icon, ScheduleRepository.iconResFor(item.lesson.icon))

        rv.setTextViewText(R.id.row_title, titleStr)
        rv.setTextColor(R.id.row_title, Color.parseColor("#FBFAFE"))
        rv.setTextViewTextSize(R.id.row_title, TypedValue.COMPLEX_UNIT_SP, 11.5f * fontScale)

        rv.setViewVisibility(R.id.row_time, View.VISIBLE)
        rv.setTextViewText(R.id.row_time, item.bell.start)
        rv.setTextViewTextSize(R.id.row_time, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)

        if (item.lesson.room.isNotBlank()) {
            rv.setViewVisibility(R.id.row_room, View.VISIBLE)
            rv.setTextViewText(R.id.row_room, item.lesson.room)
            rv.setTextViewTextSize(R.id.row_room, TypedValue.COMPLEX_UNIT_SP, 10f * fontScale)
        } else {
            rv.setViewVisibility(R.id.row_room, View.GONE)
        }

        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
