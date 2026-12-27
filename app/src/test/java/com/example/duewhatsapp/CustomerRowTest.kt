package com.example.duewhatsapp

import com.example.duewhatsapp.data.model.CustomerRow
import com.example.duewhatsapp.util.MessageBuilder
import com.example.duewhatsapp.util.ReminderContext
import com.example.duewhatsapp.util.ReminderTemplateKind
import com.example.duewhatsapp.util.ReminderTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerRowTest {
    private fun row(
        d0: Long = 0,
        d16: Long = 0,
        d31: Long = 0,
        d46: Long = 0,
        d61: Long = 0,
        d90: Long = 0,
        unaged: Long = 0,
    ) = CustomerRow(
        asmName = "ASM",
        customerNo = "C1",
        customerName = "Acme",
        city = "BLR",
        due0To15Paise = d0,
        due16To30Paise = d16,
        due31To45Paise = d31,
        due46To60Paise = d46,
        due61To90Paise = d61,
        dueAbove90Paise = d90,
        virtualAccountNo = "123",
        bankIfsc = "IFSC",
        beneficiaryName = "BEN",
        bankName = "BANK",
        dueUnagedPaise = unaged,
    )

    @Test
    fun unagedBalanceIsOutstandingButNeverOverdueOr90Plus() {
        val r = row(unaged = 500_000)
        assertEquals(500_000, r.totalOutstandingPaise)
        assertTrue(r.hasAnyOutstanding())
        assertTrue(r.hasUnagedBalance)
        assertFalse(r.hasAgedBalance)
        assertFalse(r.hasOverdue())
        assertFalse(r.hasAbove90())
        assertEquals(0, r.overdue31PlusPaise)
        assertEquals(0, r.notDue0To30Paise)
    }

    @Test
    fun withCollectedPaysOldestKnownBucketsThenUnaged() {
        val r = row(d0 = 100, d16 = 200, d31 = 300, d46 = 400, d61 = 500, d90 = 600, unaged = 700)
        assertEquals(2_800, r.totalOutstandingPaise)

        // Pay 1_000 -> clears 600 (90+), 500 (61-90)?? No: 600 + 400 = 1_000 (90+ then 61-90).
        val after1k = r.withCollected(1_000)
        assertEquals(0, after1k.dueAbove90Paise)
        assertEquals(100, after1k.due61To90Paise)
        assertEquals(700, after1k.dueUnagedPaise)
        assertEquals(1_800, after1k.totalOutstandingPaise)

        // Remaining 1_800 fully clears everything including unaged, never negative.
        val settled = r.withCollected(5_000)
        assertEquals(0, settled.totalOutstandingPaise)
        assertEquals(0, settled.dueUnagedPaise)
        assertFalse(settled.hasAnyOutstanding())
    }

    @Test
    fun paymentAllocationOrderIsOldestBucketFirst() {
        val r = row(d0 = 100, d16 = 100, d31 = 100, d46 = 100, d61 = 100, d90 = 100, unaged = 100)
        val p = r.withCollected(250)
        assertEquals(0, p.dueAbove90Paise) // 100 cleared
        assertEquals(0, p.due61To90Paise) // 100 cleared
        assertEquals(50, p.due46To60Paise) // 50 of 100 cleared
        assertEquals(100, p.due31To45Paise)
        assertEquals(100, p.due16To30Paise)
        assertEquals(100, p.due0To15Paise)
        assertEquals(100, p.dueUnagedPaise)
        assertEquals(450, p.totalOutstandingPaise)
    }

    @Test
    fun zeroOrNegativeCollectionLeavesRowUnchanged() {
        val r = row(d31 = 100, unaged = 50)
        assertTrue(r === r.withCollected(0))
        assertTrue(r === r.withCollected(-10))
    }

    @Test
    fun settledUnagedRowDisappearsFromOutstanding() {
        val r = row(unaged = 1_000).withCollected(1_000)
        assertFalse(r.hasAnyOutstanding())
        assertEquals(0, r.dueUnagedPaise)
    }

    @Test
    fun unagedOnlyTemplatesNeverClaimOverdueOr90Plus() {
        val r = row(unaged = 250_000)
        val ctx =
            ReminderContext(
                lastPaymentPaise = 10_000,
                lastPaymentAt = 1_700_000_000_000,
                openPromisePaise = 50_000,
                openPromiseDueAt = 1_700_100_000_000,
            )
        for (kind in ReminderTemplateKind.entries) {
            val msg = ReminderTemplates.build(kind, r, ctx).lowercase()
            assertFalse("$kind falsely claims overdue: $msg", msg.contains("overdue"))
            assertFalse("$kind falsely claims 90+: $msg", msg.contains("90+"))
            assertFalse("$kind falsely claims above 90: $msg", msg.contains("above 90"))
            assertTrue("$kind includes total/unaged truth", msg.contains("2,500"))
        }
    }

    @Test
    fun actualOverdueAnd90PlusAreDescribedAccurately() {
        val r = row(d31 = 50_000, d90 = 100_000, unaged = 20_000)
        val overdue = ReminderTemplates.build(ReminderTemplateKind.OVERDUE, r)
        assertTrue(overdue.contains("overdue outstanding (31+ days) is ₹1,500"))
        assertTrue(overdue.contains("₹1,000 outstanding for more than 90 days"))
        assertTrue(overdue.contains("₹200 is recorded without aging details"))
        assertTrue(overdue.contains("Total outstanding: ₹1,700"))
    }

    @Test
    fun placeholdersIncludeUnagedAndRealValues() {
        val r = row(d31 = 50_000, d90 = 100_000, unaged = 20_000)
        val msg =
            MessageBuilder.build(
                r,
                "Hi {{name}} ({{code}}), total {{total}}, overdue {{overdue}}, above90 {{above90}}, unaged {{unaged}}, keep {{unknown}}",
            )
        assertEquals(
            "Hi Acme (C1), total ₹1,700, overdue ₹1,500, above90 ₹1,000, unaged ₹200, keep {{unknown}}",
            msg,
        )
        val default = MessageBuilder.build(r)
        assertTrue(default.contains("₹1,500"))
        assertTrue(default.contains("₹200 is recorded without aging details"))
    }
}
