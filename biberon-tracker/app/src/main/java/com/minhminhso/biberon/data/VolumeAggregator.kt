package com.minhminhso.biberon.data

import java.time.LocalDate
import java.time.ZoneId

object VolumeAggregator {

    data class DailyTotals(
        val dayStart: Long,
        val formula: Int,
        val breastMilk: Int,
        val pumped: Int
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
                pumped = inDay.filter { it.type == FeedType.PUMPED }.sumOf { it.amountMl }
            )
        }
    }
}
