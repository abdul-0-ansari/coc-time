package com.originos.multitimerwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

/**
 * Full-Board Widget displaying up to 16 timers simultaneously (2 columns x 8 rows)
 * without scrolling — tuned for Vivo X300 (6.31" 2640x1216 OriginOS 7).
 */
class AllTimersWidgetProvider : AppWidgetProvider() {

    companion object {
        private val SLOT_CONTAINER_IDS = intArrayOf(
            R.id.slot_0, R.id.slot_1, R.id.slot_2, R.id.slot_3,
            R.id.slot_4, R.id.slot_5, R.id.slot_6, R.id.slot_7,
            R.id.slot_8, R.id.slot_9, R.id.slot_10, R.id.slot_11,
            R.id.slot_12, R.id.slot_13, R.id.slot_14, R.id.slot_15
        )
        private val SLOT_LABEL_IDS = intArrayOf(
            R.id.slot_label_0, R.id.slot_label_1, R.id.slot_label_2, R.id.slot_label_3,
            R.id.slot_label_4, R.id.slot_label_5, R.id.slot_label_6, R.id.slot_label_7,
            R.id.slot_label_8, R.id.slot_label_9, R.id.slot_label_10, R.id.slot_label_11,
            R.id.slot_label_12, R.id.slot_label_13, R.id.slot_label_14, R.id.slot_label_15
        )
        private val SLOT_TIME_IDS = intArrayOf(
            R.id.slot_time_0, R.id.slot_time_1, R.id.slot_time_2, R.id.slot_time_3,
            R.id.slot_time_4, R.id.slot_time_5, R.id.slot_time_6, R.id.slot_time_7,
            R.id.slot_time_8, R.id.slot_time_9, R.id.slot_time_10, R.id.slot_time_11,
            R.id.slot_time_12, R.id.slot_time_13, R.id.slot_time_14, R.id.slot_time_15
        )
        private val SLOT_DEL_IDS = intArrayOf(
            R.id.slot_del_0, R.id.slot_del_1, R.id.slot_del_2, R.id.slot_del_3,
            R.id.slot_del_4, R.id.slot_del_5, R.id.slot_del_6, R.id.slot_del_7,
            R.id.slot_del_8, R.id.slot_del_9, R.id.slot_del_10, R.id.slot_del_11,
            R.id.slot_del_12, R.id.slot_del_13, R.id.slot_del_14, R.id.slot_del_15
        )
        private val ROW_IDS = intArrayOf(
            R.id.board_row_0, R.id.board_row_1, R.id.board_row_2, R.id.board_row_3,
            R.id.board_row_4, R.id.board_row_5, R.id.board_row_6, R.id.board_row_7
        )

        fun refreshBoardWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, AllTimersWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, AllTimersWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val timers = TimerStorage.getTimers(context)
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_all_timers_board)

            views.setTextViewText(
                R.id.board_title,
                if (timers.isEmpty()) "All Timers (0)" else "All Timers (${timers.size})"
            )

            // "+ Add / CoC" button opens MainActivity
            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPi = PendingIntent.getActivity(
                context,
                10,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_board_add, openAppPi)

            // Refresh button
            val refreshIntent = Intent(context, AllTimersWidgetProvider::class.java).apply {
                action = TimerWidgetProvider.ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                11,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_board_refresh, refreshPi)

            if (timers.isEmpty()) {
                views.setViewVisibility(R.id.board_empty_view, View.VISIBLE)
                for (r in ROW_IDS.indices) {
                    views.setViewVisibility(ROW_IDS[r], View.GONE)
                }
            } else {
                views.setViewVisibility(R.id.board_empty_view, View.GONE)
                val maxSlots = SLOT_CONTAINER_IDS.size
                for (i in 0 until maxSlots) {
                    if (i < timers.size) {
                        val timer = timers[i]
                        views.setViewVisibility(SLOT_CONTAINER_IDS[i], View.VISIBLE)
                        views.setTextViewText(SLOT_LABEL_IDS[i], timer.label)
                        views.setTextViewText(
                            SLOT_TIME_IDS[i],
                            TimerStorage.formatRemaining(timer.endTimeMillis)
                        )

                        val delIntent = Intent(context, AllTimersWidgetProvider::class.java).apply {
                            action = TimerWidgetProvider.ACTION_DELETE_TIMER
                            putExtra(TimerWidgetProvider.EXTRA_TIMER_ID, timer.id)
                        }
                        val delPi = PendingIntent.getBroadcast(
                            context,
                            100 + i,
                            delIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(SLOT_DEL_IDS[i], delPi)
                    } else {
                        views.setViewVisibility(SLOT_CONTAINER_IDS[i], View.INVISIBLE)
                    }
                }

                // Show only rows needed so timers expand cleanly without dead gaps
                for (r in ROW_IDS.indices) {
                    val rowStartIndex = r * 2
                    views.setViewVisibility(
                        ROW_IDS[r],
                        if (rowStartIndex < timers.size) View.VISIBLE else View.GONE
                    )
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            TimerWidgetProvider.ACTION_DELETE_TIMER -> {
                val id = intent.getStringExtra(TimerWidgetProvider.EXTRA_TIMER_ID)
                if (!id.isNullOrEmpty()) {
                    TimerStorage.deleteTimer(context, id)
                    TimerWidgetProvider.refreshAllWidgets(context)
                }
            }
            TimerWidgetProvider.ACTION_REFRESH,
            TimerWidgetProvider.ACTION_TICK,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                TimerStorage.checkExpiredAndSchedule(context)
                TimerWidgetProvider.refreshAllWidgets(context)
            }
        }
    }
}
