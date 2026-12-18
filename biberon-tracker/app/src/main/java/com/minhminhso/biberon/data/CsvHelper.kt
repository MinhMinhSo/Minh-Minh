package com.minhminhso.biberon.data

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object CsvHelper {

    data class ParsedFeed(val timestamp: Long, val amountMl: Int, val note: String)

    private val DATE_FORMATS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd HH:mm",
        "dd/MM/yyyy HH:mm:ss",
        "dd/MM/yyyy HH:mm",
        "dd/MM/yy HH:mm",
        "d/M/yyyy HH:mm",
        "d/M/yy HH:mm"
    ).map { DateTimeFormatter.ofPattern(it) }

    private val EXPORT_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun parse(text: String, zone: ZoneId = ZoneId.systemDefault()): List<ParsedFeed> {
        val results = mutableListOf<ParsedFeed>()
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            val delimiter = if (line.contains(';')) ';' else ','
            val fields = splitCsv(line, delimiter)
            val timestamp = parseTimestamp(fields.firstOrNull()?.trim().orEmpty(), zone)
            if (timestamp == null) {
                return@forEach
            }
            val amount = fields.getOrNull(1)
                ?.filter { it.isDigit() }
                ?.takeIf { it.isNotEmpty() }
                ?.toIntOrNull() ?: 0
            val note = fields.getOrNull(2)?.trim().orEmpty()
            results.add(ParsedFeed(timestamp, amount, note))
        }
        return results
    }

    fun toCsv(feeds: List<Feed>, zone: ZoneId = ZoneId.systemDefault()): String {
        val sb = StringBuilder("date;quantite_ml;note\n")
        for (feed in feeds) {
            val dateTime = Instant.ofEpochMilli(feed.timestamp)
                .atZone(zone)
                .toLocalDateTime()
                .format(EXPORT_FORMAT)
            sb.append(dateTime).append(';').append(feed.amountMl)
            if (feed.note.isNotBlank()) {
                sb.append(';').append(escape(feed.note))
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun escape(value: String): String =
        if (value.contains(';') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun parseTimestamp(value: String, zone: ZoneId): Long? {
        if (value.isEmpty()) return null
        if (value.all { it.isDigit() }) {
            return when (value.length) {
                in 13..15 -> value.toLongOrNull()
                in 10..12 -> value.toLongOrNull()?.times(1000)
                else -> null
            }
        }
        for (format in DATE_FORMATS) {
            try {
                return LocalDateTime.parse(value, format).atZone(zone).toInstant().toEpochMilli()
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun splitCsv(line: String, delimiter: Char): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (c in line) {
            when {
                c == '"' -> inQuotes = !inQuotes
                c == delimiter && !inQuotes -> {
                    fields.add(current.toString())
                    current.clear()
                }
                else -> current.append(c)
            }
        }
        fields.add(current.toString())
        return fields
    }
}
