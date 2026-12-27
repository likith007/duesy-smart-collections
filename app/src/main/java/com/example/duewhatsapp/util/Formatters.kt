package com.example.duewhatsapp.util

import com.example.duewhatsapp.data.money.MoneyFormat
import com.example.duewhatsapp.data.money.Paise
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object Formatters {
    private val inLocale = Locale("en", "IN")
    private val inrFormat: NumberFormat =
        NumberFormat.getInstance(inLocale).apply {
            maximumFractionDigits = 0
            minimumFractionDigits = 0
        }

    /** Legacy display for double rupees (kept for compatibility). */
    fun inr(amount: Double): String {
        if (amount == 0.0) return "₹0"
        return "₹${inrFormat.format(amount.roundToLong())}"
    }

    fun inrPaise(paise: Long): String = MoneyFormat.inr(paise)

    fun inrPaise(paise: Paise): String = MoneyFormat.inr(paise.value)

    fun normalizeCustomerNo(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val t = raw.trim()
        return if (t.matches(Regex("""\d+\.0+"""))) {
            t.substringBefore('.')
        } else if (t.matches(Regex("""\d+(\.\d+)?E\+?\d+""", RegexOption.IGNORE_CASE))) {
            try {
                java.math
                    .BigDecimal(t)
                    .toPlainString()
                    .substringBefore('.')
            } catch (_: Exception) {
                t
            }
        } else {
            t
        }
    }

    /**
     * Normalizes a phone number to international digits (no leading "+"), suitable for wa.me.
     * Indian 10-digit numbers become 91XXXXXXXXXX. Numbers already carrying a country code are
     * kept intact; over-long numbers are rejected instead of being silently truncated.
     * Returns null when the input is not a plausible phone number.
     */
    fun normalizePhone(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val hadPlus = trimmed.startsWith("+")
        var digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
            if (digits.isEmpty()) return null
        }
        val normalized =
            when {
                digits.length == 10 -> "91$digits"
                digits.length == 11 && digits.startsWith("0") -> "91" + digits.drop(1)
                digits.length == 13 && digits.startsWith("091") -> digits.drop(1)
                digits.length == 12 && digits.startsWith("91") -> digits
                hadPlus && digits.length in 8..15 -> digits
                digits.length in 11..15 -> digits
                else -> return null
            }
        return normalized.takeIf { it.length in 10..15 }
    }

    fun displayPhone(phone91: String): String {
        val d = phone91.filter { it.isDigit() }
        return if (d.length == 12 && d.startsWith("91")) "+91 ${d.substring(2, 7)} ${d.substring(7)}" else "+$d"
    }

    fun cooldownLabel(
        lastSentTimestamp: Long?,
        now: Long = System.currentTimeMillis(),
    ): String? {
        if (lastSentTimestamp == null) return null
        val diff = now - lastSentTimestamp
        val minutes = diff / 60_000
        val hours = diff / 3_600_000
        val days = diff / 86_400_000
        return when {
            diff < 0 || minutes < 1 -> "Sent just now"
            minutes < 60 -> "Sent ${minutes}m ago"
            hours < 24 -> "Sent ${hours}h ago"
            days == 1L -> "Sent 1d ago"
            else -> "Sent ${days}d ago"
        }
    }

    fun isSentWithin24Hours(
        lastSentTimestamp: Long?,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (lastSentTimestamp == null) return false
        val diff = now - lastSentTimestamp
        return diff in 0..86_400_000L
    }

    /** True only when the timestamp falls on the same local calendar day as [now]. */
    fun isSentToday(
        lastSentTimestamp: Long?,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (lastSentTimestamp == null || lastSentTimestamp <= 0L) return false
        return sameCalendarDay(lastSentTimestamp, now)
    }

    fun sameCalendarDay(
        a: Long,
        b: Long,
    ): Boolean {
        val zone = java.time.ZoneId.systemDefault()
        val dayA =
            java.time.Instant
                .ofEpochMilli(a)
                .atZone(zone)
                .toLocalDate()
        val dayB =
            java.time.Instant
                .ofEpochMilli(b)
                .atZone(zone)
                .toLocalDate()
        return dayA == dayB
    }

    /** Local start-of-day epoch millis for [now]. */
    fun startOfDay(now: Long = System.currentTimeMillis()): Long =
        java.time.Instant
            .ofEpochMilli(now)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    fun reportUploadedLabel(
        savedAt: Long?,
        now: Long = System.currentTimeMillis(),
    ): String {
        if (savedAt == null) return "No file uploaded"
        val calNow =
            java.util.Calendar
                .getInstance(inLocale)
                .apply { timeInMillis = now }
        val calThen =
            java.util.Calendar
                .getInstance(inLocale)
                .apply { timeInMillis = savedAt }
        val sameYear = calNow.get(java.util.Calendar.YEAR) == calThen.get(java.util.Calendar.YEAR)
        val dayDiff = calNow.get(java.util.Calendar.DAY_OF_YEAR) - calThen.get(java.util.Calendar.DAY_OF_YEAR)
        return when {
            now - savedAt in 0..10 * 60_000L -> "Now"
            sameYear && dayDiff == 0 -> "Today"
            sameYear && dayDiff == 1 -> "Yesterday"
            else -> SimpleDateFormat("dd MMM yyyy", inLocale).format(Date(savedAt))
        }
    }

    fun timeAgo(
        ts: Long,
        now: Long = System.currentTimeMillis(),
    ): String {
        val diff = (now - ts).coerceAtLeast(0L)
        val mins = diff / 60000L
        val hrs = mins / 60L
        val days = hrs / 24L
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "${mins}m ago"
            hrs < 24 -> "${hrs}h ago"
            days == 1L -> "1 day ago"
            else -> "$days days ago"
        }
    }

    fun dateTime(ts: Long): String = SimpleDateFormat("dd MMM yyyy, hh:mm a", inLocale).format(Date(ts))

    fun dateOnly(ts: Long): String = SimpleDateFormat("dd MMM yyyy", inLocale).format(Date(ts))
}
