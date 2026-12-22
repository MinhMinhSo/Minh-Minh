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
        "yyyy-MM-dd, HH:mm:ss",
        "yyyy-MM-dd, HH:mm",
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

            val parsedDates = fields.map { parseTimestamp(it, zone) }
            val dateIndex = parsedDates.indexOfFirst { it != null }
            val millis = parsedDates.getOrNull(dateIndex) ?: return@forEach

            if (SKIP_KEYWORDS.any { fields.first().lowercase(Locale.ROOT).contains(it) }) {
                return@forEach
            }

            val contentFields = fields.filterIndexed { i, f -> f.isNotEmpty() && parsedDates[i] == null }
            val typeColumn = contentFields.lastOrNull()?.let { f ->
                FeedType.values().firstOrNull { it.name == f.uppercase(Locale.ROOT) }
            }
            val info = if (typeColumn != null) {
                contentFields.dropLast(1).lastOrNull().orEmpty()
            } else {
                contentFields.lastOrNull().orEmpty()
            }

            val typeFirst = detectType(fields.first())
            val typeLast = detectType(info)
            val type = typeColumn ?: when {
                typeFirst == FeedType.DIAPER || typeFirst == FeedType.SLEEP -> typeFirst
                typeLast != null -> typeLast
                typeFirst != null -> typeFirst
                else -> null
            }

            val quantityMatch = QUANTITY.find(info)
            val hasDecimals = quantityMatch?.value?.contains(',') == true ||
                quantityMatch?.value?.contains('.') == true
            val amount: Int = when {
                quantityMatch == null ->
                    contentFields.firstNotNullOfOrNull {
                        QUANTITY.find(it)?.value?.replace(',', '.')?.toDoubleOrNull()?.toInt()
                    } ?: 0
                type == FeedType.TEMPERATURE && hasDecimals ->
                    quantityMatch.value.replace(',', '.').toDoubleOrNull()?.let { (it * 10).toInt() } ?: 0
                type == FeedType.WEIGHT && hasDecimals ->
                    quantityMatch.value.replace(',', '.').toDoubleOrNull()?.let { (it * 1000).toInt() } ?: 0
                type == FeedType.HEIGHT && hasDecimals ->
                    quantityMatch.value.replace(',', '.').toDoubleOrNull()?.let { (it * 10).toInt() } ?: 0
                else ->
                    quantityMatch.value.split(',')[0].split('.')[0].toIntOrNull() ?: 0
            }

            if (type == null && amount == 0) return@forEach

            val note = info
                .replace(LEADING_QUANTITY, "")
                .replace(TRAILING_QUANTITY, "")
                .trimStart(',', ';', ' ')
                .trim()

            results.add(ParsedFeed(millis, amount, note, type))
        }
        return results
    }

    private val SKIP_KEYWORDS = listOf(
        "vaccin", "vaccine", "bain", "bath", "promenade", "walk", "notes"
    )

    private val QUANTITY = Regex("\\d+([.,]\\d+)?")
    private val LEADING_QUANTITY = Regex("^\\s*\\d+([.,]\\d+)?\\s*(ml|kg|g|cm|mm|min|h|°c)?\\s*", RegexOption.IGNORE_CASE)
    private val TRAILING_QUANTITY = Regex("\\s*\\d+([.,]\\d+)?\\s*(ml|kg|g|cm|mm|min|°c)?\\s*$", RegexOption.IGNORE_CASE)

    private fun detectType(text: String): FeedType? {
        val t = text.lowercase(Locale.ROOT)
        return when {
            containsAny(t, "tirage", "tiré", "tire", "tirer", "pump", "exprim", "les deux", "les 2") ->
                FeedType.PUMPED
            containsAny(t, "couche", "diaper", "pipi", "selles", "caca", "sale", "mouill", "wet", "soiled") ->
                FeedType.DIAPER
            containsAny(t, "sommeil", "sieste", "sleep", "dodo", "endorm") -> FeedType.SLEEP
            containsAny(t, "maternel", "allaitement", "sein", "breast", "tétée", "tetee", "nursing", "mixte", "mixed") ->
                FeedType.BREAST_MILK
            containsAny(t, "artificiel", "formule", "formula", "poudre", "préparation", "preparation", "industriel", "biberon") ->
                FeedType.FORMULA
            containsAny(t, "médicament", "medicament", "medication", "medicine", "vitamine", "vitamin", "inexium") ->
                FeedType.MEDICATION
            containsAny(t, "température", "temperature", "fièvre", "fever") -> FeedType.TEMPERATURE
            containsAny(t, "poids", "weight", "pesée", "balance") -> FeedType.WEIGHT
            containsAny(t, "taille", "height", "longueur", "length") -> FeedType.HEIGHT
            else -> null
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }

    fun toCsv(feeds: List<Feed>, zone: ZoneId = ZoneId.systemDefault()): String {
        val sb = StringBuilder("date;quantite;note;type\n")
        for (feed in feeds) {
            val dateTime = Instant.ofEpochMilli(feed.timestamp)
                .atZone(zone)
                .toLocalDateTime()
                .format(EXPORT_FORMAT)
            sb.append(dateTime).append(';').append(feed.amountMl).append(';')
            if (feed.note.isNotBlank()) {
                sb.append(escape(feed.note)).append(';')
            }
            sb.append(feed.type.name).append('\n')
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
