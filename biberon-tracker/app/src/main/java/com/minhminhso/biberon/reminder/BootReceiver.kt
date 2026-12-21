package com.minhminhso.biberon.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.minhminhso.biberon.data.AppDatabase
import com.minhminhso.biberon.data.ScheduleAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val last = AppDatabase.get(context).feedDao().latestMilk()
                if (last != null) {
                    ReminderScheduler.scheduleFrom(context, last.timestamp)
                }
                val feeds = AppDatabase.get(context).feedDao().all()
                PredictionScheduler.reschedule(
                    context,
                    ScheduleAnalyzer.analyze(System.currentTimeMillis(), feeds)
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
