package com.minhminhso.biberon.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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

    fun parse(context: Context, uri: Uri): List<CsvHelper.ParsedFeed> {
        return if (isLegacyXls(context, uri)) {
            context.contentResolver.openInputStream(uri)?.use { parseXls(it) } ?: emptyList()
        } else {
            val sharedStrings = context.contentResolver.openInputStream(uri)
                ?.use { readSharedStrings(it) } ?: emptyList()
            context.contentResolver.openInputStream(uri)
                ?.use { CsvHelper.parse(rowsToCsvLines(readSheet(it, sharedStrings))) }
                ?: emptyList()
        }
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

    private fun isLegacyXls(context: Context, uri: Uri): Boolean {
        val mime = context.contentResolver.getType(uri)
        if (mime == "application/vnd.ms-excel") return true
        if (mime?.contains("spreadsheetml") == true) return false
        val name = displayName(context, uri)?.lowercase() ?: return false
        return name.endsWith(".xls") && !name.endsWith(".xlsx")
    }

    private fun displayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun parseXls(input: InputStream): List<CsvHelper.ParsedFeed> {
        val workbook = Workbook.getWorkbook(input)
        val feeds = try {
            val sheet = workbook.getSheet(0)
            val lines = mutableListOf<String>()
            if (sheet != null) {
                for (r in 0 until sheet.rows) {
                    val cells = sheet.getRow(r)
                    lines.add(
                        listOf(
                            cellToText(cells.getOrNull(0)),
                            cells.getOrNull(1)?.contents?.trim(),
                            cells.getOrNull(2)?.contents?.trim()
                        ).joinToString(";") { escapeCsv(it) }
                    )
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
