package com.techschedule.widget

import android.content.Context
import android.content.Intent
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

    override fun onCreate() {
        loadData()
    }

    override fun onDataSetChanged() {
        loadData()
    }

    private fun loadData() {
        val root = ScheduleRepository.loadJson(context)
        showNumbers = ScheduleRepository.showLessonNumbers(root)
        fontScale = ScheduleRepository.getFontScale(root)
        items = ScheduleRepository.computeTimeline(context).upcoming
    }

    override fun onDestroy() {
        items = emptyList()
    }

    // Если список не пустой, добавляем 1 пустую строку-буфер в самый низ, чтобы последний урок не обрезался краем виджета
    override fun getCount(): Int = if (items.isEmpty()) 0 else items.size + 1

    override fun getViewAt(position: Int): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_row_lesson)
        if (position >= items.size) {
            rv.setViewVisibility(R.id.row_icon, View.INVISIBLE)
            rv.setTextViewText(R.id.row_title, "")
            rv.setTextViewText(R.id.row_time, "")
            rv.setTextViewText(R.id.row_room, "")
            rv.setViewVisibility(R.id.row_room, View.GONE)
            return rv
        }

        val item = items[position]
        val baseTitle = item.lesson.shortName.ifBlank { item.lesson.subject }
        val title = if (showNumbers) "${item.lesson.lessonNumber}. $baseTitle" else baseTitle

        rv.setViewVisibility(R.id.row_icon, View.VISIBLE)
        rv.setImageViewResource(R.id.row_icon, ScheduleRepository.iconResFor(item.lesson.icon))

        rv.setTextViewText(R.id.row_title, title)
        rv.setTextViewTextSize(R.id.row_title, TypedValue.COMPLEX_UNIT_SP, 11.5f * fontScale)

        rv.setTextViewText(R.id.row_time, item.bell.start)
        rv.setTextViewTextSize(R.id.row_time, TypedValue.COMPLEX_UNIT_SP, 10.5f * fontScale)

        if (item.lesson.room.isNotBlank()) {
            rv.setTextViewText(R.id.row_room, item.lesson.room)
            rv.setTextViewTextSize(R.id.row_room, TypedValue.COMPLEX_UNIT_SP, 10f * fontScale)
            rv.setViewVisibility(R.id.row_room, View.VISIBLE)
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
