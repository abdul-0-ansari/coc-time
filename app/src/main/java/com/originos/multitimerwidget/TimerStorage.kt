package com.originos.multitimerwidget

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class TimerItem(
    val id: String,
    val label: String,
    val endTimeMillis: Long,
    val notified: Boolean = false,
    val source: String = "manual"
)

object TimerStorage {
    private const val PREFS_NAME = "originos_multi_timer_prefs"
    private const val KEY_TIMERS = "timers_json"
    private const val CHANNEL_ID = "originos_timer_done_channel"

    fun getTimers(context: Context): List<TimerItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TIMERS, "[]") ?: "[]"
        val array = JSONArray(raw)
        val list = mutableListOf<TimerItem>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                TimerItem(
                    id = obj.getString("id"),
                    label = obj.getString("label"),
                    endTimeMillis = obj.getLong("endTimeMillis"),
                    notified = obj.optBoolean("notified", false),
                    source = obj.optString("source", "manual")
                )
            )
        }
        return list.sortedBy { it.endTimeMillis }
    }

    private fun saveTimers(context: Context, timers: List<TimerItem>) {
        val array = JSONArray()
        for (t in timers) {
            val obj = JSONObject().apply {
                put("id", t.id)
                put("label", t.label)
                put("endTimeMillis", t.endTimeMillis)
                put("notified", t.notified)
                put("source", t.source)
            }
            array.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TIMERS, array.toString())
            .apply()
    }

    fun addTimer(context: Context, label: String, days: Int, hours: Int, minutes: Int) {
        val durationMillis = TimeUnit.DAYS.toMillis(days.toLong()) +
                TimeUnit.HOURS.toMillis(hours.toLong()) +
                TimeUnit.MINUTES.toMillis(minutes.toLong())
        if (durationMillis <= 0L) return

        val current = getTimers(context).toMutableList()
        current.add(
            TimerItem(
                id = UUID.randomUUID().toString(),
                label = label.ifBlank { "Timer ${current.size + 1}" },
                endTimeMillis = System.currentTimeMillis() + durationMillis,
                notified = false,
                source = "manual"
            )
        )
        saveTimers(context, current)
        scheduleNextTick(context)
    }

    fun importCoCTimers(context: Context, imported: List<TimerItem>, replaceExistingCoC: Boolean) {
        val base = if (replaceExistingCoC) {
            getTimers(context).filterNot { it.source == "coc" }.toMutableList()
        } else {
            getTimers(context).toMutableList()
        }
        base.addAll(imported)
        saveTimers(context, base)
        scheduleNextTick(context)
    }

    fun deleteTimer(context: Context, id: String) {
        val updated = getTimers(context).filterNot { it.id == id }
        saveTimers(context, updated)
        scheduleNextTick(context)
    }

    fun clearAllTimers(context: Context) {
        saveTimers(context, emptyList())
        scheduleNextTick(context)
    }

    fun formatRemaining(endTimeMillis: Long): String {
        val diff = endTimeMillis - System.currentTimeMillis()
        if (diff <= 0L) return "0d 0h 0m · Done"

        val totalMinutes = (diff + 59_999L) / 60_000L
        val days = totalMinutes / (24 * 60)
        val remAfterDays = totalMinutes % (24 * 60)
        val hours = remAfterDays / 60
        val minutes = remAfterDays % 60
        return "${days}d ${hours}h ${minutes}m"
    }

    fun checkExpiredAndSchedule(context: Context) {
        val now = System.currentTimeMillis()
        var changed = false
        val updated = getTimers(context).map { timer ->
            if (!timer.notified && timer.endTimeMillis <= now) {
                sendCompletionNotification(context, timer)
                changed = true
                timer.copy(notified = true)
            } else {
                timer
            }
        }
        if (changed) saveTimers(context, updated)
        scheduleNextTick(context)
    }

    fun scheduleNextTick(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AllTimersWidgetProvider::class.java).apply {
            action = TimerWidgetProvider.ACTION_TICK
        }
        val pi = PendingIntent.getBroadcast(
            context,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val activeTimers = getTimers(context).filter { it.endTimeMillis > System.currentTimeMillis() }
        if (activeTimers.isEmpty()) {
            alarmManager.cancel(pi)
            return
        }

        val now = System.currentTimeMillis()
        val nextMinute = ((now / 60_000L) + 1L) * 60_000L
        val earliestEnd = activeTimers.minOf { it.endTimeMillis }
        val triggerAt = minOf(nextMinute, earliestEnd)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun sendCompletionNotification(context: Context, timer: TimerItem) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Completed Timers",
            NotificationManager.IMPORTANCE_HIGH
        )
        nm.createNotificationChannel(channel)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Upgrade / Timer Finished")
            .setContentText("${timer.label} is complete!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(timer.id.hashCode(), notification)
    }
}
