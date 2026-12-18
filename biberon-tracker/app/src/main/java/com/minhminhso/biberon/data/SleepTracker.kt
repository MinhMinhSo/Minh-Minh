package com.minhminhso.biberon.data

import android.content.Context

object SleepTracker {
    private const val PREFS = "sleep_prefs"
    private const val KEY_START = "sleep_start"

    fun start(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_START, System.currentTimeMillis()).apply()
    }

    fun stop(context: Context): Long? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val start = prefs.getLong(KEY_START, 0L)
        if (start <= 0L) return null
        prefs.edit().remove(KEY_START).apply()
        return start
    }

    fun runningStart(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_START, 0L)
}
