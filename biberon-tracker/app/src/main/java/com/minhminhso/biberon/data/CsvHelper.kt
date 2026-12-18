package com.minhminhso.biberon.data

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object CsvHelper {

    data class ParsedFeed(
        val timestamp: Long,
        val amountMl: Int,
        val note: String,
        val type: FeedType? = null
    )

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
            val fields = splitCsv(line, delimiter).map { it.trim() }
            if (fields.isEmpty()) return@forEach

            var timestamp: Long? = null
            var dateIndex = -1
            for ((index, field) in fields.withIndex()) {
                val parsed = parseTimestamp(field, zone)
                if (parsed != null) {
                    timestamp = parsed
                    dateIndex = index
                    break
                }
            }
            val millis = timestamp ?: return@forEach

            val last = fields.last()
            val typeFirst = detectType(fields.first())
            val typeLast = detectType(last)
            val type = when {
                typeFirst == FeedType.DIAPER || typeFirst == FeedType.SLEEP -> typeFirst
                typeLast != null -> typeLast
                typeFirst != null -> typeFirst
                else -> null
            }

            val amount = QUANTITY.find(last)?.value?.toIntOrNull()
                ?: fields.filterIndexed { i, _ -> i != dateIndex }
                    .firstNotNullOfOrNull { QUANTITY.find(it)?.value?.toIntOrNull() }
                ?: 0
            val note = last.replace(LEADING_QUANTITY, "").replace(TRAILING_QUANTITY, "").trim()

            results.add(ParsedFeed(millis, amount, note, type))
        }
        return results
    }

    private val QUANTITY = Regex("\\d+")
    private val LEADING_QUANTITY = Regex("^\\s*\\d+\\s*(ml|min|h)?\\s*", RegexOption.IGNORE_CASE)
    private val TRAILING_QUANTITY = Regex("\\s*\\d+\\s*(ml|min)?\\s*$", RegexOption.IGNORE_CASE)

    private fun detectType(text: String): FeedType? {
        val t = text.lowercase(Locale.ROOT)
        return when {
            containsAny(t, "tirage", "tiré", "tire", "tirer", "pump", "exprim") -> FeedType.PUMPED
            containsAny(t, "couche", "diaper", "pipi", "selles", "caca") -> FeedType.DIAPER
            containsAny(t, "sommeil", "sieste", "sleep", "dodo", "endorm") -> FeedType.SLEEP
            containsAny(t, "maternel", "allaitement", "sein", "breast", "tétée", "tetee", "nursing") ->
                FeedType.BREAST_MILK
            containsAny(t, "artificiel", "poudre", "formula", "préparation", "preparation", "industriel", "biberon") ->
                FeedType.FORMULA
            else -> null
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }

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
