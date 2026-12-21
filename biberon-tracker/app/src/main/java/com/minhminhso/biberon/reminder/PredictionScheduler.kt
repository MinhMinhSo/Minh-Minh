package com.minhminhso.biberon.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.minhminhso.biberon.data.ScheduleAnalyzer

object PredictionScheduler {

    private const val PREFS = "biberon_prefs"
    private const val KEY_FEED_AT = "pred_feed_at"
    private const val KEY_WAKE_AT = "pred_wake_at"
    private const val REQUEST_FEED = 2101
    private const val REQUEST_WAKE = 2102
    private const val MIN_LEAD_MS = 5 * 60_000L
    private const val MAX_HORIZON_MS = 24 * 60 * 60_000L

    fun nextFeedAt(context: Context): Long =
        prefs(context).getLong(KEY_FEED_AT, 0L)

    fun nextWakeAt(context: Context): Long =
        prefs(context).getLong(KEY_WAKE_AT, 0L)

    fun reschedule(context: Context, analysis: ScheduleAnalyzer.Analysis) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(feedPendingIntent(context))
        am.cancel(wakePendingIntent(context))
        val now = System.currentTimeMillis()
        val feedAt = analysis.nextFeedAt?.takeIf { it in now + MIN_LEAD_MS until now + MAX_HORIZON_MS }
        val wakeAt = analysis.wakeAt?.takeIf { it in now + MIN_LEAD_MS until now + MAX_HORIZON_MS }
        feedAt?.let {
            am.setInexactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it, feedPendingIntent(context))
        }
        wakeAt?.let {
            am.setInexactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it, wakePendingIntent(context))
        }
        prefs(context).edit()
            .putLong(KEY_FEED_AT, feedAt ?: 0L)
            .putLong(KEY_WAKE_AT, wakeAt ?: 0L)
            .apply()
    }

    private fun feedPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_FEED,
            Intent(context, PredictionReceiver::class.java)
                .putExtra(PredictionReceiver.EXTRA_KIND, PredictionReceiver.KIND_FEED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun wakePendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_WAKE,
            Intent(context, PredictionReceiver::class.java)
                .putExtra(PredictionReceiver.EXTRA_KIND, PredictionReceiver.KIND_WAKE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
