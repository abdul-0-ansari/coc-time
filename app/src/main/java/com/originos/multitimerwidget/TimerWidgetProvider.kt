package com.originos.multitimerwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews

class TimerWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.originos.multitimerwidget.ACTION_REFRESH"
        const val ACTION_DELETE_TIMER = "com.originos.multitimerwidget.ACTION_DELETE_TIMER"
        const val ACTION_TICK = "com.originos.multitimerwidget.ACTION_TICK"
        const val EXTRA_TIMER_ID = "extra_timer_id"

        fun refreshAllWidgets(context: Context) {
            // Refresh scrollable list widgets
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TimerWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
                val updateIntent = Intent(context, TimerWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(updateIntent)
            }
            // Refresh All-Timers-Visible board widgets
            AllTimersWidgetProvider.refreshBoardWidgets(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_timers)

            val serviceIntent = Intent(context, TimerWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_list_view, serviceIntent)
            views.setEmptyView(R.id.widget_list_view, R.id.widget_empty_view)

            val addIntent = Intent(context, MainActivity::class.java)
            val addPi = PendingIntent.getActivity(
                context,
                0,
                addIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_add, addPi)

            val refreshIntent = Intent(context, TimerWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_refresh, refreshPi)

            val deleteTemplate = Intent(context, TimerWidgetProvider::class.java).apply {
                action = ACTION_DELETE_TIMER
            }
            val deletePi = PendingIntent.getBroadcast(
                context,
                2,
                deleteTemplate,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_list_view, deletePi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_DELETE_TIMER -> {
                val id = intent.getStringExtra(EXTRA_TIMER_ID)
                if (!id.isNullOrEmpty()) {
                    TimerStorage.deleteTimer(context, id)
                    refreshAllWidgets(context)
                }
            }
            ACTION_REFRESH, ACTION_TICK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                TimerStorage.checkExpiredAndSchedule(context)
                refreshAllWidgets(context)
            }
        }
    }
}
