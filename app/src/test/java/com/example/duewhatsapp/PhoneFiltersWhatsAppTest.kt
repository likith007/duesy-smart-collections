package com.example.duewhatsapp

import com.example.duewhatsapp.data.model.CustomerRow
import com.example.duewhatsapp.util.CustomerFilters
import com.example.duewhatsapp.util.Formatters
import com.example.duewhatsapp.util.WhatsApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PhoneFiltersWhatsAppTest {
    private fun row(
        no: String,
        name: String,
        city: String,
        asm: String,
    ) = CustomerRow(
        asmName = asm,
        customerNo = no,
        customerName = name,
        city = city,
        due0To15Paise = 0,
        due16To30Paise = 0,
        due31To45Paise = 0,
        due46To60Paise = 0,
        due61To90Paise = 0,
        dueAbove90Paise = 0,
        virtualAccountNo = "",
        bankIfsc = "",
        beneficiaryName = "",
        bankName = "",
    )

    @Test
    fun normalizePhoneHandlesIndianFormats() {
        assertEquals("919876543210", Formatters.normalizePhone("9876543210"))
        assertEquals("919876543210", Formatters.normalizePhone("+91 98765 43210"))
        assertEquals("919876543210", Formatters.normalizePhone("09876543210"))
        assertEquals("919876543210", Formatters.normalizePhone("0919876543210"))
        assertEquals("919876543210", Formatters.normalizePhone("0091-98765-43210"))
    }

    @Test
    fun normalizePhoneKeepsValidInternationalNumbers() {
        assertEquals("14155552671", Formatters.normalizePhone("+1 415 555 2671"))
        assertEquals("447911123456", Formatters.normalizePhone("+44 7911 123456"))
    }

    @Test
    fun normalizePhoneRejectsInvalidWithoutTruncatingOverlongNumbers() {
        assertNull(Formatters.normalizePhone(null))
        assertNull(Formatters.normalizePhone(""))
        assertNull(Formatters.normalizePhone("   "))
        assertNull(Formatters.normalizePhone("123"))
        assertNull(Formatters.normalizePhone("+"))
        assertNull(Formatters.normalizePhone("9876543210123456")) // 16 digits: rejected, not truncated
        assertNull(Formatters.normalizePhone("009876543210123456"))
    }

    @Test
    fun isSentTodayUsesLocalCalendarDayNot24HourWindow() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val yesterdayEnd =
            today
                .minusDays(1)
                .atTime(23, 59, 59)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val tomorrowStart =
            today
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

        assertTrue(Formatters.isSentToday(todayStart, todayStart + 60_000))
        assertFalse(Formatters.isSentToday(yesterdayEnd, todayStart + 60_000)) // only 1 min earlier but previous day
        assertFalse(Formatters.isSentToday(null, todayStart))
        assertFalse(Formatters.isSentToday(0L, todayStart))
        assertFalse(Formatters.isSentToday(tomorrowStart, todayStart))
    }

    @Test
    fun startOfDayIsLocalMidnight() {
        val zone = ZoneId.systemDefault()
        val noon =
            LocalDate
                .now(zone)
                .atTime(12, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        assertEquals(
            LocalDate
                .now(zone)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli(),
            Formatters.startOfDay(noon),
        )
    }

    @Test
    fun filterSentinelsAndLegacyAllNormalizeCanonically() {
        assertEquals("All Cities", CustomerFilters.normalizeCity("All"))
        assertEquals("All Cities", CustomerFilters.normalizeCity("all"))
        assertEquals("All Cities", CustomerFilters.normalizeCity(""))
        assertEquals("All Cities", CustomerFilters.normalizeCity("  All Cities "))
        assertEquals("All ASMs", CustomerFilters.normalizeAsm("All"))
        assertEquals("All ASMs", CustomerFilters.normalizeAsm(null))
        assertEquals("Pune", CustomerFilters.normalizeCity(" Pune "))
    }

    @Test
    fun clearFiltersRegressionLegacyAllMatchesEveryRow() {
        val rows =
            listOf(
                row("C1", "Acme Traders", "BLR", "Ravi"),
                row("C2", "Beta Stores", "Pune", "Asha"),
            )
        assertTrue(CustomerFilters.matches(rows[0], "", "All", "All"))
        assertTrue(CustomerFilters.matches(rows[1], "", "All Cities", "All"))
        assertTrue(CustomerFilters.matches(rows[0], "", CustomerFilters.ALL_CITIES, CustomerFilters.ALL_ASMS))
    }

    @Test
    fun cityAsmAndMultiTokenSearchCombineCorrectly() {
        val r = row("C-101", "Acme Traders", "BLR", "Ravi")
        assertTrue(CustomerFilters.matches(r, "acme traders", "BLR", "Ravi"))
        assertTrue(CustomerFilters.matches(r, "c-101 acme", "All Cities", "All ASMs"))
        assertFalse(CustomerFilters.matches(r, "acme", "Pune", "All ASMs"))
        assertFalse(CustomerFilters.matches(r, "acme", "BLR", "Asha"))
        assertFalse(CustomerFilters.matches(r, "missing", "BLR", "Ravi"))
    }

    @Test
    fun filterOptionsIncludeCanonicalSentinelAndAreSorted() {
        val rows =
            listOf(
                row("1", "A", "Pune", "Zed"),
                row("2", "B", "BLR", "Asha"),
                row("3", "C", "Pune", "Asha"),
                row("4", "D", "", ""),
            )
        assertEquals(listOf("All Cities", "BLR", "Pune"), CustomerFilters.cityOptions(rows))
        assertEquals(listOf("All ASMs", "Asha", "Zed"), CustomerFilters.asmOptions(rows))
    }

    @Test
    fun whatsAppUrlUsesDigitsOnlyAndEncodesSpacesAsPercent20() {
        val url = WhatsApp.buildWaMeUrl("+91 98765 43210", "Hello Acme, total ₹1,000 & thanks")
        assertNotNull(url)
        assertTrue(url!!.startsWith("https://wa.me/919876543210?text="))
        assertFalse(url.contains("+"))
        assertFalse(url.substringAfter("text=").contains(" "))
        assertTrue(url.contains("Hello%20Acme"))
        assertTrue(url.contains("%26"))
    }

    @Test
    fun whatsAppUrlRejectsInvalidPhoneNumbers() {
        assertNull(WhatsApp.buildWaMeUrl("123", "hi"))
        assertNull(WhatsApp.buildWaMeUrl("", "hi"))
        assertNull(WhatsApp.buildWaMeUrl("9876543210123456", "hi"))
    }
}
