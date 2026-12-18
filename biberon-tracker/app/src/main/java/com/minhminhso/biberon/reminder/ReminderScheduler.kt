package com.minhminhso.biberon.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object ReminderScheduler {

    private const val PREFS = "biberon_prefs"
    private const val KEY_INTERVAL_MINUTES = "interval_minutes"
    private const val KEY_NEXT_ALARM = "next_alarm_at"
    private const val REQUEST_CODE = 1001

    fun intervalMinutes(context: Context): Int =
        prefs(context).getInt(KEY_INTERVAL_MINUTES, 0)

    fun setIntervalMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_INTERVAL_MINUTES, minutes.coerceAtLeast(0)).apply()
    }

    fun nextAlarmAt(context: Context): Long =
        prefs(context).getLong(KEY_NEXT_ALARM, 0L)

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun scheduleFrom(context: Context, lastFeedAt: Long) {
        val interval = intervalMinutes(context)
        if (interval <= 0) {
            cancel(context)
            return
        }
        var triggerAt = lastFeedAt + interval * 60_000L
        val now = System.currentTimeMillis()
        if (triggerAt <= now) triggerAt = now + 30_000L
        scheduleAt(context, triggerAt)
    }

    fun repeatFromNow(context: Context) {
        val interval = intervalMinutes(context)
        if (interval <= 0) return
        scheduleAt(context, System.currentTimeMillis() + interval * 60_000L)
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context))
        prefs(context).edit().putLong(KEY_NEXT_ALARM, 0L).apply()
    }

    private fun scheduleAt(context: Context, triggerAt: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
        prefs(context).edit().putLong(KEY_NEXT_ALARM, triggerAt).apply()
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
