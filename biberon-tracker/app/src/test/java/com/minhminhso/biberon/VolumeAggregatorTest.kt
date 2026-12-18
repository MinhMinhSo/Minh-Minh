package com.minhminhso.biberon

import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.data.VolumeAggregator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class VolumeAggregatorTest {

    private val zone = ZoneId.of("Europe/Paris")

    @Test
    fun `aggregates daily volumes by type`() {
        val today = LocalDate.of(2024, 1, 15)
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val prevDayStart = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val feeds = listOf(
            Feed(timestamp = dayStart + 3600_000, amountMl = 120, type = FeedType.FORMULA),
            Feed(timestamp = dayStart + 7200_000, amountMl = 80, type = FeedType.BREAST_MILK),
            Feed(timestamp = dayStart + 8000_000, amountMl = 50, type = FeedType.PUMPED),
            Feed(timestamp = dayStart + 9000_000, amountMl = 2, type = FeedType.DIAPER),
            Feed(timestamp = prevDayStart + 3600_000, amountMl = 100, type = FeedType.FORMULA)
        )

        val result = VolumeAggregator.dailyVolumes(feeds, 2, zone, today)

        assertEquals(2, result.size)
        assertEquals(100, result[0].formula)
        assertEquals(0, result[0].breastMilk)
        assertEquals(0, result[0].pumped)
        assertEquals(120, result[1].formula)
        assertEquals(80, result[1].breastMilk)
        assertEquals(50, result[1].pumped)
        assertEquals(2, result[1].diaperCount)
        assertEquals(250, result[1].totalMilk)
    }

    @Test
    fun `pads missing days with zeros and excludes diapers`() {
        val today = LocalDate.of(2024, 1, 15)
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()

        val result = VolumeAggregator.dailyVolumes(
            listOf(Feed(timestamp = dayStart + 1000, amountMl = 3, type = FeedType.DIAPER)),
            7,
            zone,
            today
        )

        assertEquals(7, result.size)
        assertEquals(0, result.sumOf { it.totalMilk })
        assertEquals(3, result.last().diaperCount)
        assertEquals(today, LocalDate.ofInstant(java.time.Instant.ofEpochMilli(result.last().dayStart), zone))
    }

    @Test
    fun `stats compute average min and max`() {
        val stats = VolumeAggregator.stats(listOf(100, 200, 300, 250))

        assertEquals(213, stats.average)
        assertEquals(100, stats.min)
        assertEquals(300, stats.max)
        assertEquals(VolumeAggregator.Stats(0, 0, 0), VolumeAggregator.stats(emptyList()))
    }
}
