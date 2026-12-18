package com.minhminhso.biberon

import com.minhminhso.biberon.data.CsvHelper
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedType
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

    @Test
    fun `first column gives the entry type`() {
        val csv = "Couche;15/01/2024 08:30;mouillée 2\n" +
            "Sommeil;2024-01-15 20:00;45\n" +
            "Tirage;2024-01-15 14:00;150\n" +
            "Allaitement;15/01/2024 09:10;10 min"
        val feeds = CsvHelper.parse(csv, zone)

        assertEquals(4, feeds.size)
        assertEquals(FeedType.DIAPER, feeds[0].type)
        assertEquals("mouillée", feeds[0].note)
        assertEquals(FeedType.SLEEP, feeds[1].type)
        assertEquals(45, feeds[1].amountMl)
        assertEquals(FeedType.PUMPED, feeds[2].type)
        assertEquals(150, feeds[2].amountMl)
        assertEquals(FeedType.BREAST_MILK, feeds[3].type)
    }

    @Test
    fun `milk type in last column wins over generic first column`() {
        val feeds = CsvHelper.parse("Biberon;2024-01-15 08:30;lait maternel 120", zone)
        val other = CsvHelper.parse("Biberon;2024-01-15 08:30;lait artificiel 90", zone)

        assertEquals(1, feeds.size)
        assertEquals(FeedType.BREAST_MILK, feeds[0].type)
        assertEquals(120, feeds[0].amountMl)
        assertEquals("maternel", feeds[0].note)
        assertEquals(FeedType.FORMULA, other[0].type)
        assertEquals(90, other[0].amountMl)
    }

    @Test
    fun `date in second column with type in first is still parsed`() {
        val feeds = CsvHelper.parse("Biberon;2024-01-15 08:30;120", zone)

        assertEquals(1, feeds.size)
        assertEquals(120, feeds[0].amountMl)
        assertEquals(FeedType.FORMULA, feeds[0].type)
    }
}
