package com.techschedule.widget

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class ScheduleWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return ScheduleRemoteViewsFactory(this.applicationContext)
    }
}

class ScheduleRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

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
        val timeline = ScheduleRepository.computeTimeline(context)
        items = timeline.upcoming
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_row_lesson)
        if (position < 0 || position >= items.size) return views

        val resolved = items[position]
        val lesson = resolved.lesson

        views.setImageViewResource(R.id.row_icon, ScheduleRepository.iconResFor(lesson.icon))

        val baseTitle = lesson.shortName.ifBlank { lesson.subject }
        val titleStr = if (showNumbers) "${lesson.lessonNumber}. $baseTitle" else baseTitle
        views.setTextViewText(R.id.row_title, titleStr)
        views.setTextViewTextSize(R.id.row_title, TypedValue.COMPLEX_UNIT_SP, 11.5f * fontScale)

        views.setTextViewText(R.id.row_time, resolved.bell.start)
        views.setTextViewTextSize(R.id.row_time, TypedValue.COMPLEX_UNIT_SP, 10f * fontScale)

        if (lesson.room.isNotBlank()) {
            views.setViewVisibility(R.id.row_room, View.VISIBLE)
            views.setTextViewText(R.id.row_room, lesson.room)
            views.setTextViewTextSize(R.id.row_room, TypedValue.COMPLEX_UNIT_SP, 9.5f * fontScale)
        } else {
            views.setViewVisibility(R.id.row_room, View.GONE)
        }

        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
