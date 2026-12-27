package com.example.duewhatsapp.util

import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File

/**
 * Lightweight RFC-4180-style CSV reader used to import ledger files. Rows are converted into a
 * workbook shape so the same header detection, column mapping and validation pipeline applies.
 */
object CsvSupport {
    fun isCsvFile(file: File): Boolean {
        val buf = ByteArray(4)
        val read =
            file.inputStream().use { input ->
                var total = 0
                while (total < 4) {
                    val n = input.read(buf, total, 4 - total)
                    if (n < 0) break
                    total += n
                }
                total
            }
        if (read >= 2 && buf[0] == 0x50.toByte() && buf[1] == 0x4B.toByte()) return false // zip/xlsx
        if (read >= 4 &&
            buf[0] == 0xD0.toByte() &&
            buf[1] == 0xCF.toByte() &&
            buf[2] == 0x11.toByte() &&
            buf[3] == 0xE0.toByte()
        ) {
            return false // xls
        }
        return true
    }

    fun toWorkbook(file: File): Workbook {
        val text = file.readText(Charsets.UTF_8).removePrefix("\uFEFF")
        val records = parse(text)
        val workbook = XSSFWorkbook()
        val sheet = workbook.createSheet("CSV")
        records.forEachIndexed { r, cells ->
            val row = sheet.createRow(r)
            cells.forEachIndexed { c, value ->
                if (value.isNotEmpty()) row.createCell(c).setCellValue(value)
            }
        }
        return workbook
    }

    fun detectDelimiter(text: String): Char {
        val sample = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ','
        val counts = listOf(',', ';', '\t').associateWith { d -> sample.count { it == d } }
        val best = counts.maxByOrNull { it.value }
        return if (best != null && best.value > 0) best.key else ','
    }

    fun parse(
        text: String,
        delimiter: Char = detectDelimiter(text),
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        fun endField() {
            row.add(field.toString())
            field.clear()
        }

        fun endRow() {
            endField()
            rows.add(row)
            row = mutableListOf()
        }
        while (i < n) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append('"')
                    delimiter -> endField()
                    '\r' -> {
                        if (i + 1 < n && text[i + 1] == '\n') i++
                        endRow()
                    }
                    '\n' -> endRow()
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (inQuotes) throw IllegalArgumentException("CSV file has an unterminated quoted field.")
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
