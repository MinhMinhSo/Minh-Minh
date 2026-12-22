package com.minhminhso.biberon.data

import android.content.Context

object SleepTracker {
    private const val PREFS = "sleep_prefs"
    private const val KEY_START = "sleep_start"
    private const val KEY_NURSING_START = "nursing_start"
    private const val KEY_NURSING_SIDE = "nursing_side"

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

    fun startNursing(context: Context, side: String) {
        val now = System.currentTimeMillis()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_NURSING_START, now)
            .putString(KEY_NURSING_SIDE, side)
            .apply()
    }

    fun stopNursing(context: Context): Pair<Long, String>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val start = prefs.getLong(KEY_NURSING_START, 0L)
        if (start <= 0L) return null
        val side = prefs.getString(KEY_NURSING_SIDE, "").orEmpty()
        prefs.edit().remove(KEY_NURSING_START).remove(KEY_NURSING_SIDE).apply()
        return start to side
    }

    fun runningNursing(context: Context): Pair<Long, String>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val start = prefs.getLong(KEY_NURSING_START, 0L)
        if (start <= 0L) return null
        return start to prefs.getString(KEY_NURSING_SIDE, "").orEmpty()
    }
}
