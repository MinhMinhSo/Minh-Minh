package com.minhminhso.biberon.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.minhminhso.biberon.MainActivity
import com.minhminhso.biberon.R

class PredictionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getStringExtra(EXTRA_KIND)) {
            KIND_FEED -> show(context, KIND_FEED, R.string.notif_pred_feed_title, R.string.notif_pred_feed_text)
            KIND_WAKE -> show(context, KIND_WAKE, R.string.notif_pred_wake_title, R.string.notif_pred_wake_text)
        }
    }

    private fun show(context: Context, kind: String, titleRes: Int, textRes: Int) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.channel_predictions),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(textRes))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        try {
            manager.notify(if (kind == KIND_FEED) ID_FEED else ID_WAKE, notification)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val CHANNEL_ID = "biberon_predictions"
        const val EXTRA_KIND = "extra_kind"
        const val KIND_FEED = "feed"
        const val KIND_WAKE = "wake"
        private const val ID_FEED = 2002
        private const val ID_WAKE = 2003
    }
}
