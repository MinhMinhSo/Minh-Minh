package com.minhminhso.biberon.data

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

object VolumeAggregator {

    data class DailyTotals(
        val dayStart: Long,
        val formula: Int,
        val breastMilk: Int,
        val pumped: Int,
        val diaperCount: Int = 0,
        val sleepMinutes: Int = 0,
        val nursingMinutes: Int = 0,
        val medicationCount: Int = 0
    ) {
        val totalMilk: Int get() = formula + breastMilk + pumped
    }

    fun dailyVolumes(
        feeds: List<Feed>,
        days: Int,
        zone: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zone)
    ): List<DailyTotals> {
        return (days - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val inDay = feeds.filter { it.timestamp in start until end }
            DailyTotals(
                dayStart = start,
                formula = inDay.filter { it.type == FeedType.FORMULA }.sumOf { it.amountMl },
                breastMilk = inDay.filter { it.type == FeedType.BREAST_MILK }.sumOf { it.amountMl },
                pumped = inDay.filter { it.type == FeedType.PUMPED }.sumOf { it.amountMl },
                diaperCount = inDay.count { it.type == FeedType.DIAPER },
                sleepMinutes = inDay.filter { it.type == FeedType.SLEEP }.sumOf { it.amountMl },
                nursingMinutes = inDay.filter { it.type == FeedType.NURSING }.sumOf { it.amountMl },
                medicationCount = inDay.count { it.type == FeedType.MEDICATION }
            )
        }
    }

    data class Stats(val average: Int, val min: Int, val max: Int)

    fun stats(values: List<Int>): Stats =
        if (values.isEmpty()) {
            Stats(0, 0, 0)
        } else {
            Stats(values.average().roundToInt(), values.min(), values.max())
        }
}
