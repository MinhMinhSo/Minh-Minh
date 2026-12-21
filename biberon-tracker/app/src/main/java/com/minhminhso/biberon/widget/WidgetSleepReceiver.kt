package com.minhminhso.biberon.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedRepository
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.data.SleepTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WidgetSleepReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE_SLEEP) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(appContext).feedDao()
                val start = SleepTracker.stop(appContext)
                if (start != null) {
                    val minutes =
                        ((System.currentTimeMillis() - start) / 60000L).toInt().coerceAtLeast(1)
                    FeedRepository(dao).add(
                        Feed(timestamp = start, amountMl = minutes, type = FeedType.SLEEP),
                        ""
                    )
                } else {
                    SleepTracker.start(appContext)
                }
                QuickAddWidget.updateAll(appContext, dao.latestMilk())
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_SLEEP = "com.minhminhso.biberon.widget.TOGGLE_SLEEP"
    }
}
