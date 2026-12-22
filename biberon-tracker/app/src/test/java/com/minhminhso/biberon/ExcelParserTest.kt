package com.minhminhso.biberon

import com.minhminhso.biberon.data.CsvHelper
import com.minhminhso.biberon.data.ExcelParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class ExcelParserTest {

    private val zone = ZoneId.of("Europe/Paris")

    @Test
    fun `excel serial 25569 is unix epoch`() {
        assertEquals(0L, ExcelParser.excelSerialToMillis(25569.0))
        assertEquals(43200000L, ExcelParser.excelSerialToMillis(25569.5))
    }

    @Test
    fun `excel serial for 2024-01-01 converts to epoch millis`() {
        assertEquals(1704067200000L, ExcelParser.excelSerialToMillis(45292.0))
    }

    @Test
    fun `serial millis format back to text`() {
        assertEquals(
            "2024-01-01 01:00:00",
            ExcelParser.millisToText(ExcelParser.excelSerialToMillis(45292.0), zone)
        )
    }

    @Test
    fun `rows are converted to csv lines with escaping`() {
        val lines = ExcelParser.rowsToCsvLines(
            listOf(
                listOf("2024-01-15 08:30:00", "120", "Rots; nuit"),
                listOf("15/01/2024 11:45", "150", null)
            )
        )

        assertEquals(
            "2024-01-15 08:30:00;120;\"Rots; nuit\"\n15/01/2024 11:45;150;",
            lines
        )

        val feeds = CsvHelper.parse(lines, zone)
        assertEquals(2, feeds.size)
        assertEquals(120, feeds[0].amountMl)
        assertEquals("Rots; nuit", feeds[0].note)
        assertEquals(150, feeds[1].amountMl)
    }

    @Test
    fun `header rows are skipped by csv parser`() {
        val lines = ExcelParser.rowsToCsvLines(
            listOf(listOf("Date", "Quantité", "Note"), listOf("2024-01-15 08:30:00", "120", null))
        )

        val feeds = CsvHelper.parse(lines, zone)
        assertEquals(1, feeds.size)
        assertEquals(120, feeds[0].amountMl)
    }
}
