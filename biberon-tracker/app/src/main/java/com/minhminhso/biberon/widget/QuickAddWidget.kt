package com.minhminhso.biberon.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.minhminhso.biberon.MainActivity
import com.minhminhso.biberon.R
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.data.Formats
import com.minhminhso.biberon.data.SleepTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuickAddWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val last = AppDatabase.get(context).feedDao().latestMilk()
                appWidgetIds.forEach { id ->
                    appWidgetManager.updateAppWidget(id, buildRemoteViews(context, last))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_FEED_TYPE = "extra_feed_type"
        const val EXTRA_TOGGLE_SLEEP = "extra_toggle_sleep"

        fun updateAll(context: Context, last: Feed?) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, QuickAddWidget::class.java)
            )
            ids.forEach { id ->
                manager.updateAppWidget(id, buildRemoteViews(context, last))
            }
        }

        private fun buildRemoteViews(context: Context, last: Feed?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_add)
            views.setTextViewText(R.id.widget_last_feed, lastFeedText(context, last))
            views.setTextViewText(R.id.widget_elapsed, elapsedText(context, last))
            views.setOnClickPendingIntent(
                R.id.widget_btn_formula,
                clickIntent(context, FeedType.FORMULA, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_breast,
                clickIntent(context, FeedType.BREAST_MILK, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_pumped,
                clickIntent(context, FeedType.PUMPED, 103)
            )
            val sleepStart = SleepTracker.runningStart(context)
            if (sleepStart > 0L) {
                views.setViewVisibility(R.id.widget_chrono_sleep, View.VISIBLE)
                val elapsed = System.currentTimeMillis() - sleepStart
                views.setChronometer(
                    R.id.widget_chrono_sleep,
                    SystemClock.elapsedRealtime() - elapsed,
                    "😴 %s",
                    true
                )
            } else {
                views.setViewVisibility(R.id.widget_chrono_sleep, View.GONE)
            }
            views.setTextViewText(
                R.id.widget_btn_sleep,
                if (sleepStart > 0L) context.getString(R.string.widget_sleep_stop)
                else context.getString(R.string.widget_sleep_start)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_sleep,
                toggleSleepIntent(context)
            )
            return views
        }

        private fun toggleSleepIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                104,
                Intent(context, WidgetSleepReceiver::class.java)
                    .setAction(WidgetSleepReceiver.ACTION_TOGGLE_SLEEP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun clickIntent(context: Context, type: FeedType, requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java).putExtra(EXTRA_FEED_TYPE, type.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun lastFeedText(context: Context, last: Feed?): String {
            if (last == null) return context.getString(R.string.widget_last_feed_none)
            val amount = when (last.type) {
                FeedType.DIAPER -> last.amountMl.toString()
                FeedType.SLEEP, FeedType.NURSING -> Formats.duration(last.amountMl)
                FeedType.TEMPERATURE -> Formats.temperature(last.amountMl)
                FeedType.WEIGHT -> Formats.weight(last.amountMl)
                FeedType.HEIGHT -> Formats.height(last.amountMl)
                else -> "${last.amountMl} ml"
            }
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(last.timestamp))
            return context.getString(
                R.string.widget_last_feed,
                amount,
                context.getString(last.type.labelRes()),
                time
            )
        }

        private fun elapsedText(context: Context, last: Feed?): String {
            if (last == null) return ""
            val minutes = ((System.currentTimeMillis() - last.timestamp) / 60000L).toInt().coerceAtLeast(1)
            return context.getString(R.string.widget_elapsed, Formats.duration(minutes))
        }
    }
}
