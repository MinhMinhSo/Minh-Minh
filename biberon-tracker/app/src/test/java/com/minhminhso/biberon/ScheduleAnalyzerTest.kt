package com.minhminhso.biberon

import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedType
import com.minhminhso.biberon.data.ScheduleAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleAnalyzerTest {

    private val now = 1_766_300_000_000L
    private val hour = 3_600_000L

    private fun feed(timestamp: Long, amountMl: Int, type: FeedType) =
        Feed(timestamp = timestamp, amountMl = amountMl, type = type)

    @Test
    fun `median ignores even count average and empty list`() {
        assertEquals(3.0, ScheduleAnalyzer.median(listOf(3)))
        assertEquals(2.5, ScheduleAnalyzer.median(listOf(2, 3)))
        assertNull(ScheduleAnalyzer.median(emptyList()))
    }

    @Test
    fun `outlier intervals do not shift the median`() {
        val feeds = mutableListOf<Feed>()
        var t = now - 5 * 24 * hour
        for (i in 0 until 20) {
            feeds.add(feed(t, 120, FeedType.FORMULA))
            t += 3 * hour
        }
        feeds.add(feed(feeds.last().timestamp + 20 * hour, 120, FeedType.FORMULA))

        val analysis = ScheduleAnalyzer.analyze(now, feeds)

        assertEquals(180, analysis.feedIntervalMinutes)
        assertEquals(feeds.last().timestamp + 180 * 60_000L, analysis.nextFeedAt)
    }

    @Test
    fun `missed feeds are tolerated by the median`() {
        val feeds = mutableListOf<Feed>()
        var t = now - 5 * 24 * hour
        for (day in 0 until 5) {
            for (i in 0 until 4) {
                feeds.add(feed(t, 120, FeedType.FORMULA))
                t += if (day == 2 && i == 1) 6 * hour else 3 * hour
            }
        }

        val analysis = ScheduleAnalyzer.analyze(now, feeds)

        assertEquals(180, analysis.feedIntervalMinutes)
    }

    @Test
    fun `diapers and sleeps do not count as milk feeds`() {
        val feeds = listOf(
            feed(now - 2 * hour, 120, FeedType.FORMULA),
            feed(now - hour, 10, FeedType.DIAPER),
            feed(now - 30 * 60_000L, 45, FeedType.SLEEP)
        )

        val analysis = ScheduleAnalyzer.analyze(now, feeds)

        assertNull(analysis.nextFeedAt)
        assertNull(analysis.wakeAt)
    }

    @Test
    fun `wake prediction while sleeping uses median sleep duration`() {
        val feeds = mutableListOf<Feed>()
        var t = now - 5 * 24 * hour
        for (i in 0 until 10) {
            feeds.add(feed(t, 90, FeedType.SLEEP))
            t += 6 * hour
        }
        feeds.add(feed(t, 1, FeedType.FORMULA))

        val sleepingSince = now - 30 * 60_000L
        val analysis = ScheduleAnalyzer.analyze(now, feeds, sleepingSince = sleepingSince)

        assertEquals(90, analysis.sleepDurationMinutes)
        assertEquals(sleepingSince + 90 * 60_000L, analysis.wakeAt)
    }

    @Test
    fun `habitual feed times cluster around repeated clock times`() {
        val feeds = mutableListOf<Feed>()
        for (day in 5 downTo 1) {
            val dayStart = now - day * 24 * hour
            feeds.add(feed(dayStart + 8 * hour + 20 * 60_000L, 120, FeedType.FORMULA))
            feeds.add(feed(dayStart + 8 * hour + 40 * 60_000L, 120, FeedType.FORMULA))
            feeds.add(feed(dayStart + 12 * hour, 120, FeedType.FORMULA))
        }

        val analysis = ScheduleAnalyzer.analyze(now, feeds)

        assertTrue(analysis.feedTimesMinutesOfDay.contains(8 * 60 + 40))
        assertTrue(analysis.feedTimesMinutesOfDay.contains(12 * 60))
    }

    @Test
    fun `absurd sleep durations are filtered`() {
        val feeds = listOf(
            feed(now - 10 * hour, 3, FeedType.SLEEP),
            feed(now - 8 * hour, 20 * 60, FeedType.SLEEP),
            feed(now - 5 * hour, 60, FeedType.SLEEP),
            feed(now - 2 * hour, 120, FeedType.SLEEP)
        )

        val analysis = ScheduleAnalyzer.analyze(now, feeds)

        assertEquals(90, analysis.sleepDurationMinutes)
    }
}
