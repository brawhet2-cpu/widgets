package com.techschedule.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class ScheduleWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return ScheduleRemoteViewsFactory(applicationContext)
    }
}

class ScheduleRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var items: List<ResolvedLesson> = emptyList()
    private var showNumbers: Boolean = false

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val root = ScheduleRepository.loadJson(context)
        showNumbers = ScheduleRepository.showLessonNumbers(root)
        items = ScheduleRepository.computeTimeline(context).upcoming
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_row_lesson)
        if (position < items.size) {
            val item = items[position]
            views.setImageViewResource(R.id.iv_row_icon, ScheduleRepository.iconResFor(item.lesson.icon))
            val label = if (showNumbers) "${item.lesson.lessonNumber}. ${item.lesson.shortName}" else item.lesson.shortName
            views.setTextViewText(R.id.tv_row_name, label)
            views.setTextViewText(R.id.tv_row_time, item.bell.start)
            views.setOnClickFillInIntent(R.id.row_container, Intent())
        }
        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = false
}
