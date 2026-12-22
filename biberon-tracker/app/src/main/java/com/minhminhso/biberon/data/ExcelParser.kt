package com.minhminhso.biberon.data

import android.content.Context
import android.net.Uri
import android.util.Xml
import jxl.DateCell
import jxl.NumberCell
import jxl.Workbook
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

object ExcelParser {

    private val EXPORT_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private const val EXCEL_SERIAL_MIN = 20000.0
    private const val EXCEL_SERIAL_MAX = 80000.0

    private enum class Kind { XLS, XLSX, CSV }

    fun parse(context: Context, uri: Uri): List<CsvHelper.ParsedFeed> =
        when (detectKind(context, uri)) {
            Kind.XLS -> context.contentResolver.openInputStream(uri)
                ?.use { parseXls(it) } ?: emptyList()
            Kind.XLSX -> {
                val sharedStrings = context.contentResolver.openInputStream(uri)
                    ?.use { readSharedStrings(it) } ?: emptyList()
                context.contentResolver.openInputStream(uri)
                    ?.use { CsvHelper.parse(rowsToCsvLines(readSheet(it, sharedStrings))) }
                    ?: emptyList()
            }
            Kind.CSV -> context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                val text = it.readText()
                CsvHelper.parse(text).ifEmpty {
                    htmlTableToCsv(text)?.let { csv -> CsvHelper.parse(csv) } ?: emptyList()
                }
            } ?: emptyList()
        }

    fun excelSerialToMillis(serial: Double): Long =
        ((serial - 25569.0) * 86400000.0).roundToLong()

    fun millisToText(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime().format(EXPORT_FORMAT)

    fun rowsToCsvLines(rows: List<List<String?>>): String =
        rows.joinToString("\n") { row -> row.joinToString(";") { escapeCsv(it) } }

    fun escapeCsv(value: String?): String {
        val text = value.orEmpty()
        return if (text.contains(';') || text.contains('"') || text.contains('\n')) {
            "\"${text.replace("\"", "\"\"")}\""
        } else {
            text
        }
    }

    private fun htmlTableToCsv(text: String): String? {
        val isHtml = text.contains("<table", ignoreCase = true) ||
            text.contains("<tr", ignoreCase = true)
        if (!isHtml) return null
        val rows = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(text)
            .mapNotNull { rowMatch ->
                val cells = Regex(
                    "<t[dh][^>]*>(.*?)</t[dh]>",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                ).findAll(rowMatch.groupValues[1]).map { cellMatch ->
                    cellMatch.groupValues[1]
                        .replace(Regex("<[^>]*>"), "")
                        .replace("&nbsp;", " ")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .trim()
                }.toList()
                if (cells.isEmpty()) null else cells
            }
            .toList()
        if (rows.isEmpty()) return null
        return rowsToCsvLines(rows)
    }

    private fun detectKind(context: Context, uri: Uri): Kind {        val header = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(8)
            var read = 0
            while (read < buffer.size) {
                val r = input.read(buffer, read, buffer.size - read)
                if (r < 0) break
                read += r
            }
            buffer.copyOf(read)
        } ?: ByteArray(0)
        return when {
            header.size >= 4 &&
                header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
                header[2] == 0x11.toByte() && header[3] == 0xE0.toByte() -> Kind.XLS
            header.size >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() -> Kind.XLSX
            else -> Kind.CSV
        }
    }

    private fun parseXls(input: InputStream): List<CsvHelper.ParsedFeed> {
        val workbook = Workbook.getWorkbook(input)
        val feeds = try {
            val sheet = workbook.getSheet(0)
            val lines = mutableListOf<String>()
            if (sheet != null) {
                for (r in 0 until sheet.rows) {
                    val cells = sheet.getRow(r)
                    lines.add(cells.map { cellToText(it) }.joinToString(";") { escapeCsv(it) })
                }
            }
            CsvHelper.parse(lines.joinToString("\n"))
        } finally {
            workbook.close()
        }
        return feeds
    }

    private fun cellToText(cell: jxl.Cell?): String? = when (cell) {
        null -> null
        is DateCell -> SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(cell.date)
        is NumberCell -> numberToText(cell.value)
        else -> cell.contents.trim().ifEmpty { null }
    }

    private fun numberToText(value: Double): String? =
        if (value in EXCEL_SERIAL_MIN..EXCEL_SERIAL_MAX) {
            millisToText(excelSerialToMillis(value))
        } else {
            value.toString()
        }

    private fun readSharedStrings(stream: InputStream): List<String> {
        val parser = newParser(stream)
        val result = mutableListOf<String>()
        var current = StringBuilder()
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> if (parser.name == "si") current = StringBuilder()
                XmlPullParser.TEXT -> current.append(parser.text)
                XmlPullParser.END_TAG -> if (parser.name == "si") {
                    result.add(current.toString())
                    current = StringBuilder()
                }
            }
            parser.next()
        }
        return result
    }

    private fun readSheet(stream: InputStream, sharedStrings: List<String>): List<List<String?>> {
        val parser = newParser(stream)
        val rows = mutableListOf<List<String?>>()
        var row: MutableList<String?>? = null
        var cellType: String? = null
        var cellColumn = -1
        var value = StringBuilder()

        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> row = mutableListOf()
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t")
                        cellColumn = columnIndex(parser.getAttributeValue(null, "r"))
                        value = StringBuilder()
                    }
                    "v", "t" -> if (row != null) value.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "c" -> {
                        if (row != null) {
                            while (row.size < cellColumn) row.add(null)
                            row.add(resolveCell(cellType, value.toString(), sharedStrings))
                        }
                        cellType = null
                    }
                    "row" -> {
                        row?.let { rows.add(it) }
                        row = null
                    }
                }
            }
            parser.next()
        }
        return rows
    }

    private fun resolveCell(cellType: String?, text: String, sharedStrings: List<String>): String? {
        return when (cellType) {
            "s" -> sharedStrings.getOrNull(text.toIntOrNull() ?: -1)
            "str", "inlineStr" -> text
            else -> {
                val number = text.toDoubleOrNull()
                when {
                    number == null -> text.ifEmpty { null }
                    number in EXCEL_SERIAL_MIN..EXCEL_SERIAL_MAX ->
                        millisToText(excelSerialToMillis(number))
                    else -> text
                }
            }
        }
    }

    private fun columnIndex(ref: String?): Int {
        if (ref.isNullOrEmpty()) return -1
        var index = 0
        for (c in ref) {
            if (!c.isLetter()) break
            index = index * 26 + (c.uppercaseChar() - 'A' + 1)
        }
        return index - 1
    }

    private fun newParser(stream: InputStream): XmlPullParser {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, null)
        return parser
    }
}
