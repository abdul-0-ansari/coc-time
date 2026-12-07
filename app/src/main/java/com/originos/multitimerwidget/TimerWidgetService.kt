package com.originos.multitimerwidget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class TimerWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TimerRemoteViewsFactory(applicationContext)
    }
}

class TimerRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var timers: List<TimerItem> = emptyList()

    override fun onCreate() {
        timers = TimerStorage.getTimers(context)
    }

    override fun onDataSetChanged() {
        timers = TimerStorage.getTimers(context)
    }

    override fun onDestroy() {
        timers = emptyList()
    }

    override fun getCount(): Int = timers.size

    override fun getViewAt(position: Int): RemoteViews {
        val timer = timers[position]
        val rv = RemoteViews(context.packageName, R.layout.widget_timer_item)
        rv.setTextViewText(R.id.item_label, timer.label)
        rv.setTextViewText(R.id.item_remaining, TimerStorage.formatRemaining(timer.endTimeMillis))

        val fillInIntent = Intent().apply {
            putExtra(TimerWidgetProvider.EXTRA_TIMER_ID, timer.id)
        }
        rv.setOnClickFillInIntent(R.id.item_delete, fillInIntent)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = timers[position].id.hashCode().toLong()
    override fun hasStableIds(): Boolean = true
}
