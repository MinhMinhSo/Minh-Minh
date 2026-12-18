package com.minhminhso.biberon

import com.minhminhso.biberon.data.CsvHelper
import com.minhminhso.biberon.data.Feed
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class CsvHelperTest {

    private val zone = ZoneId.of("Europe/Paris")

    @Test
    fun `parses iso datetimes with amounts and notes`() {
        val csv = "2024-01-15 08:30,120\n2024-01-15T11:45:00,150,Rots"
        val feeds = CsvHelper.parse(csv, zone)

        assertEquals(2, feeds.size)
        assertEquals(120, feeds[0].amountMl)
        assertEquals(150, feeds[1].amountMl)
        assertEquals("", feeds[0].note)
        assertEquals("Rots", feeds[1].note)
        assertEquals((3 * 60 + 15) * 60 * 1000L, feeds[1].timestamp - feeds[0].timestamp)
    }

    @Test
    fun `skips header and handles semicolon delimiter`() {
        val csv = "date;quantité (ml);note\n15/01/2024 08:30;120;\n15/01/2024 11:45;150;Rots"
        val feeds = CsvHelper.parse(csv, zone)

        assertEquals(2, feeds.size)
        assertEquals(120, feeds[0].amountMl)
        assertEquals(150, feeds[1].amountMl)
        assertEquals("", feeds[0].note)
        assertEquals("Rots", feeds[1].note)
    }

    @Test
    fun `parses epoch seconds`() {
        val feeds = CsvHelper.parse("1705306200,90", zone)

        assertEquals(1, feeds.size)
        assertEquals(1705306200000L, feeds[0].timestamp)
        assertEquals(90, feeds[0].amountMl)
    }

    @Test
    fun `amount with unit is cleaned`() {
        val feeds = CsvHelper.parse("2024-01-15 08:30;\"120 ml\";bon appétit", zone)

        assertEquals(1, feeds.size)
        assertEquals(120, feeds[0].amountMl)
        assertEquals("bon appétit", feeds[0].note)
    }

    @Test
    fun `lines without a valid date are ignored`() {
        val feeds = CsvHelper.parse("hello,world\n\n2024-01-15 08:30,120", zone)

        assertEquals(1, feeds.size)
        assertEquals(120, feeds[0].amountMl)
    }

    @Test
    fun `toCsv round trip keeps amounts and notes`() {
        val feed = Feed(timestamp = 1705306200000L, amountMl = 130, note = "ok")
        val text = CsvHelper.toCsv(listOf(feed), zone)
        val parsed = CsvHelper.parse(text, zone)

        assertEquals(2, text.lineSequence().count())
        assertEquals(1, parsed.size)
        assertEquals(1705306200000L, parsed[0].timestamp)
        assertEquals(130, parsed[0].amountMl)
        assertEquals("ok", parsed[0].note)
    }
}
