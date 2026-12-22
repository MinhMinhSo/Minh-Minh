package com.minhminhso.biberon.data

import java.util.Calendar
import kotlin.math.roundToLong

object ScheduleAnalyzer {

    data class Analysis(
        val nextFeedAt: Long?,
        val feedIntervalMinutes: Int?,
        val wakeAt: Long?,
        val sleepDurationMinutes: Int?,
        val morningWakeMinutesOfDay: Int?,
        val feedTimesMinutesOfDay: List<Int>
    )

    fun analyze(
        now: Long,
        feeds: List<Feed>,
        days: Int = 5,
        sleepingSince: Long = 0L
    ): Analysis {
        val windowStart = now - days * DAY_MS

        val milkFeeds = feeds
            .filter { it.type.isFeed && it.timestamp >= windowStart }
            .sortedBy { it.timestamp }

        val intervals = milkFeeds
            .zipWithNext { a, b -> ((b.timestamp - a.timestamp) / 60_000L).toInt() }
            .filter { it in MIN_INTERVAL..MAX_INTERVAL }
        val feedInterval = median(intervals)
        val nextFeedAt = if (feedInterval != null && milkFeeds.isNotEmpty()) {
            milkFeeds.last().timestamp + (feedInterval * 60_000L).roundToLong()
        } else {
            null
        }

        val sleeps = feeds.filter { it.type == FeedType.SLEEP && it.timestamp >= windowStart }
        val durations = sleeps.map { it.amountMl }.filter { it in MIN_SLEEP..MAX_SLEEP }
        val sleepDuration = median(durations)

        val wakeTimes = sleeps.map { minutesOfDay(it.timestamp + it.amountMl * 60_000L) }
        val morningWake = cluster(wakeTimes, CLUSTER_TOLERANCE_MIN, MIN_CLUSTER_SIZE)
            .filter { it in 4 * 60..12 * 60 }
            .minOrNull()

        val feedTimes = cluster(
            milkFeeds.map { minutesOfDay(it.timestamp) },
            CLUSTER_TOLERANCE_MIN,
            MIN_CLUSTER_SIZE
        )

        val wakeAt = when {
            sleepingSince > 0L && sleepDuration != null ->
                sleepingSince + (sleepDuration * 60_000L).roundToLong()
            morningWake != null -> nextOccurrence(now, morningWake)
            else -> null
        }

        return Analysis(
            nextFeedAt = nextFeedAt,
            feedIntervalMinutes = feedInterval?.toInt(),
            wakeAt = wakeAt,
            sleepDurationMinutes = sleepDuration?.toInt(),
            morningWakeMinutesOfDay = morningWake,
            feedTimesMinutesOfDay = feedTimes
        )
    }

    fun median(values: List<Int>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid].toDouble()
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }

    fun cluster(times: List<Int>, toleranceMin: Int, minSize: Int): List<Int> {
        if (times.isEmpty()) return emptyList()
        val sorted = times.sorted()
        val clusters = mutableListOf<MutableList<Int>>()
        for (t in sorted) {
            val last = clusters.lastOrNull()
            if (last != null && t - last.last() <= toleranceMin) {
                last.add(t)
            } else {
                clusters.add(mutableListOf(t))
            }
        }
        if (clusters.size > 1) {
            val first = clusters.first()
            val lastCluster = clusters.last()
            if (first.first() + (24 * 60 - lastCluster.last()) <= toleranceMin) {
                lastCluster.addAll(first)
                clusters.removeAt(0)
            }
        }
        return clusters
            .filter { it.size >= minSize }
            .map { c -> c.sorted()[c.size / 2] }
            .sorted()
    }

    private fun minutesOfDay(ts: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ts
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun nextOccurrence(now: Long, minutesOfDay: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
        cal.set(Calendar.MINUTE, minutesOfDay % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    private const val DAY_MS = 86_400_000L
    private const val MIN_INTERVAL = 30
    private const val MAX_INTERVAL = 12 * 60
    private const val MIN_SLEEP = 5
    private const val MAX_SLEEP = 14 * 60
    private const val CLUSTER_TOLERANCE_MIN = 45
    private const val MIN_CLUSTER_SIZE = 2
}
