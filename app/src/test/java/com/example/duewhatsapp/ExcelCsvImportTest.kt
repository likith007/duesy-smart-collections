package com.example.duewhatsapp

import com.example.duewhatsapp.util.ExcelParser
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class ExcelCsvImportTest {
    private fun tempFile(
        name: String,
        content: String,
    ): File {
        val dir = File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        val f = File.createTempFile("duesy_import_", name, dir)
        f.writeText(content, Charsets.UTF_8)
        f.deleteOnExit()
        return f
    }

    private fun tempXlsx(content: (XSSFWorkbook) -> Unit): File {
        val dir = File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        val f = File.createTempFile("duesy_import_", ".xlsx", dir)
        val wb = XSSFWorkbook()
        content(wb)
        FileOutputStream(f).use { wb.write(it) }
        wb.close()
        f.deleteOnExit()
        return f
    }

    @Test
    fun csvTotalOnlyReportBecomesUnagedNotOverdueOr90Plus() {
        val csv =
            """
            Customer Code,Customer Name,City,ASM Name,Total Outstanding,Virtual Account No,IFSC,Beneficiary Name,Bank Name
            C001,Acme Traders,BLR,Ravi,1000.50,123456,IFSC0001,Acme Traders,HDFC Bank
            C002,"Beta, Stores",Pune,Asha,"2,500",654321,IFSC0002,Beta Stores,ICICI Bank
            """.trimIndent()
        val preview = ExcelParser.parsePreviewFromFile(tempFile(".csv", csv))
        assertEquals(2, preview.rows.size)
        assertFalse(preview.mapping.hasAgingBuckets())
        assertEquals(1, preview.issues.size)
        assertTrue(preview.issues[0].message.contains("unaged", ignoreCase = true))

        val acme = preview.rows.first { it.customerNo == "C001" }
        assertEquals(100_050, acme.dueUnagedPaise)
        assertEquals(100_050, acme.totalOutstandingPaise)
        assertEquals(0, acme.overdue31PlusPaise)
        assertEquals(0, acme.dueAbove90Paise)
        assertFalse(acme.hasOverdue())
        assertFalse(acme.hasAbove90())

        val beta = preview.rows.first { it.customerNo == "C002" }
        assertEquals("Beta, Stores", beta.customerName)
        assertEquals(250_000, beta.dueUnagedPaise)
        assertEquals(0, beta.overdue31PlusPaise)
    }

    @Test
    fun csvWithAgingColumnsMapsBucketsAndKeepsUnagedZero() {
        val csv =
            """
            Customer Code,Customer Name,City,ASM Name,0-15 Days,16-30 Days,31-45 Days,46-60 Days,61-90 Days,Above 90 Days,Total Outstanding
            C001,Acme,BLR,Ravi,100,0,50,0,0,200,350
            """.trimIndent()
        val preview = ExcelParser.parsePreviewFromFile(tempFile(".csv", csv))
        val r = preview.rows.single()
        assertTrue(preview.mapping.hasAgingBuckets())
        assertEquals(10_000, r.due0To15Paise)
        assertEquals(5_000, r.due31To45Paise)
        assertEquals(20_000, r.dueAbove90Paise)
        assertEquals(35_000, r.totalOutstandingPaise)
        assertEquals(0, r.dueUnagedPaise)
        assertEquals(25_000, r.overdue31PlusPaise)
        assertEquals(10_000, r.notDue0To30Paise)
    }

    @Test
    fun semicolonDelimitedCsvIsDetected() {
        val csv = "Customer Code;Customer Name;Total Outstanding\nC1;Acme;123.45\n"
        val preview = ExcelParser.parsePreviewFromFile(tempFile(".csv", csv))
        assertEquals(12_345, preview.rows.single().totalOutstandingPaise)
        assertEquals(12_345, preview.rows.single().dueUnagedPaise)
    }

    @Test
    fun xlsxTotalOnlyReportMapsToUnaged() {
        val file =
            tempXlsx { wb ->
                val sheet = wb.createSheet("Dues")
                val headers = listOf("Customer Code", "Customer Name", "City", "Total Outstanding")
                val header = sheet.createRow(0)
                headers.forEachIndexed { i, h -> header.createCell(i).setCellValue(h) }
                val row = sheet.createRow(1)
                row.createCell(0).setCellValue("C010")
                row.createCell(1).setCellValue("Gamma")
                row.createCell(2).setCellValue("Delhi")
                row.createCell(3).setCellValue(500.25)
            }
        val preview = ExcelParser.parsePreviewFromFile(file)
        val r = preview.rows.single()
        assertEquals(50_025, r.dueUnagedPaise)
        assertEquals(0, r.dueAbove90Paise)
        assertEquals(0, r.overdue31PlusPaise)
        assertEquals(50_025, r.totalOutstandingPaise)
    }

    @Test
    fun xlsxWithTitleRowsAndAgingColumnsParsesRows() {
        val file =
            tempXlsx { wb ->
                val sheet = wb.createSheet("Report")
                sheet.createRow(0).createCell(0).setCellValue("POCO Collections Report")
                val header = sheet.createRow(2)
                listOf(
                    "ASM Name",
                    "Customer Code",
                    "Customer Name",
                    "City",
                    "0-15 Days",
                    "16-30 Days",
                    "31-45 Days",
                    "46-60 Days",
                    "61-90 Days",
                    "Above 90 Days",
                    "Total Outstanding",
                ).forEachIndexed { i, h -> header.createCell(i).setCellValue(h) }
                val row = sheet.createRow(3)
                listOf("Ravi", "C777", "Delta", "Mumbai", "0", "0", "0", "0", "0", "999.99", "999.99")
                    .forEachIndexed { i, v -> row.createCell(i).setCellValue(v) }
            }
        val preview = ExcelParser.parsePreviewFromFile(file)
        val r = preview.rows.single()
        assertEquals("C777", r.customerNo)
        assertEquals("Delta", r.customerName)
        assertEquals(99_999, r.dueAbove90Paise)
        assertEquals(99_999, r.totalOutstandingPaise)
    }

    @Test
    fun csvUnterminatedQuoteIsRejected() {
        val csv = "Customer Code,Customer Name,Total Outstanding\nC1,\"Broken,100\n"
        assertThrows(IllegalArgumentException::class.java) {
            ExcelParser.parsePreviewFromFile(tempFile(".csv", csv))
        }
    }

    @Test
    fun csvBomIsStrippedFromHeaders() {
        val csv = "\uFEFFCustomer Code,Customer Name,Total Outstanding\nC1,Acme,10\n"
        val preview = ExcelParser.parsePreviewFromFile(tempFile(".csv", csv))
        assertNotNull(preview.mapping.customerNo)
        assertEquals("C1", preview.rows.single().customerNo)
        assertEquals(1_000, preview.rows.single().dueUnagedPaise)
    }

    @Test
    fun duplicateCustomerCodesAreMergedAndUnagedSums() {
        val csv =
            """
            Customer Code,Customer Name,City,Total Outstanding
            C1,Acme,BLR,100
            C1,Acme,BLR,50
            """.trimIndent()
        val preview = ExcelParser.parsePreviewFromFile(tempFile(".csv", csv))
        assertEquals(1, preview.rows.size)
        assertEquals(1, preview.duplicateCustomerNos)
        assertEquals(15_000, preview.rows.single().dueUnagedPaise)
        assertEquals(15_000, preview.rows.single().totalOutstandingPaise)
    }
}
