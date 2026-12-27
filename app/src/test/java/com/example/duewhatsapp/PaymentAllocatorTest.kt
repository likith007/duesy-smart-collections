package com.example.duewhatsapp

import com.example.duewhatsapp.data.repo.PaymentAllocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Pure JVM tests for the financial allocation rules (integer paise, no floating point). */
class PaymentAllocatorTest {
    @Test
    fun partialPaymentAllocatesOnlyAmountPaid() {
        val out = PaymentAllocator.allocate(amountPaise = 30_000, billedPaise = 100_000, alreadyAllocatedPaise = 0)
        assertEquals(30_000, out.allocatedPaise)
        assertEquals(0, out.unallocatedPaise)
        assertEquals(70_000, PaymentAllocator.remainingOutstanding(100_000, 30_000))
    }

    @Test
    fun exactPaymentSettlesBalanceWithNoCredit() {
        val out = PaymentAllocator.allocate(amountPaise = 100_000, billedPaise = 100_000, alreadyAllocatedPaise = 0)
        assertEquals(100_000, out.allocatedPaise)
        assertEquals(0, out.unallocatedPaise)
        assertEquals(0, PaymentAllocator.remainingOutstanding(100_000, 100_000))
    }

    @Test
    fun overpaymentPreservesExcessAsUnallocatedCredit() {
        val out = PaymentAllocator.allocate(amountPaise = 125_000, billedPaise = 100_000, alreadyAllocatedPaise = 0)
        assertEquals(100_000, out.allocatedPaise)
        assertEquals(25_000, out.unallocatedPaise)
        assertEquals(0, PaymentAllocator.remainingOutstanding(100_000, 100_000))
    }

    @Test
    fun consecutivePaymentsAllocateAgainstRemainingBalanceOnly() {
        val billed = 100_000L
        val first = PaymentAllocator.allocate(40_000, billed, 0)
        val second = PaymentAllocator.allocate(35_000, billed, first.allocatedPaise)
        val third = PaymentAllocator.allocate(30_000, billed, first.allocatedPaise + second.allocatedPaise)

        assertEquals(40_000, first.allocatedPaise)
        assertEquals(35_000, second.allocatedPaise)
        assertEquals(25_000, third.allocatedPaise)
        assertEquals(5_000, third.unallocatedPaise)
        assertEquals(0, PaymentAllocator.remainingOutstanding(billed, 100_000))
        // Total allocated never exceeds the billed amount.
        assertEquals(billed, first.allocatedPaise + second.allocatedPaise + third.allocatedPaise)
        // Every paise received is accounted for as either allocated or credit.
        assertEquals(
            105_000,
            first.allocatedPaise + first.unallocatedPaise + second.allocatedPaise + second.unallocatedPaise + third.allocatedPaise +
                third.unallocatedPaise,
        )
    }

    @Test
    fun underpaymentLeavesRemainingBalance() {
        val out = PaymentAllocator.allocate(amountPaise = 1, billedPaise = 99_999, alreadyAllocatedPaise = 0)
        assertEquals(1, out.allocatedPaise)
        assertEquals(0, out.unallocatedPaise)
        assertEquals(99_998, PaymentAllocator.remainingOutstanding(99_999, 1))
    }

    @Test
    fun noSnapshotOrZeroBilledRecordsWholePaymentAsCredit() {
        val out = PaymentAllocator.allocate(amountPaise = 50_000, billedPaise = 0, alreadyAllocatedPaise = 0)
        assertEquals(0, out.allocatedPaise)
        assertEquals(50_000, out.unallocatedPaise)
    }

    @Test
    fun alreadySettledBalanceMovesWholePaymentToCredit() {
        val out = PaymentAllocator.allocate(amountPaise = 10_000, billedPaise = 100_000, alreadyAllocatedPaise = 100_000)
        assertEquals(0, out.allocatedPaise)
        assertEquals(10_000, out.unallocatedPaise)
    }

    @Test
    fun overAllocatedBalanceNeverProducesNegativeRemainingOrAllocation() {
        val out = PaymentAllocator.allocate(amountPaise = 10_000, billedPaise = 100_000, alreadyAllocatedPaise = 150_000)
        assertEquals(0, out.allocatedPaise)
        assertEquals(10_000, out.unallocatedPaise)
        assertEquals(0, PaymentAllocator.remainingOutstanding(100_000, 150_000))
    }

    @Test
    fun negativeInputsAreClampedInsteadOfCorruptingMoney() {
        val out = PaymentAllocator.allocate(amountPaise = 5_000, billedPaise = -10_000, alreadyAllocatedPaise = -1)
        assertEquals(0, out.allocatedPaise)
        assertEquals(5_000, out.unallocatedPaise)
        assertEquals(0, PaymentAllocator.remainingOutstanding(-10_000, -5_000))
    }

    @Test
    fun nonPositivePaymentIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            PaymentAllocator.allocate(amountPaise = 0, billedPaise = 100, alreadyAllocatedPaise = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PaymentAllocator.allocate(amountPaise = -1, billedPaise = 100, alreadyAllocatedPaise = 0)
        }
    }

    @Test
    fun largeLongAmountsDoNotOverflow() {
        val billed = Long.MAX_VALUE / 2
        val first = PaymentAllocator.allocate(billed - 1, billed, 0)
        val second = PaymentAllocator.allocate(10, billed, first.allocatedPaise)
        assertEquals(billed - 1, first.allocatedPaise)
        assertEquals(1, second.allocatedPaise)
        assertEquals(9, second.unallocatedPaise)
    }

    @Test
    fun remainingOutstandingMatchesRepeatedAllocations() {
        val billed = 87_650L
        var allocated = 0L
        for (payment in listOf(15_000L, 20_000L, 52_650L, 1_000L)) {
            val out = PaymentAllocator.allocate(payment, billed, allocated)
            allocated += out.allocatedPaise
            assertEquals(PaymentAllocator.remainingOutstanding(billed, allocated), billed - allocated)
            assertEquals(payment, out.allocatedPaise + out.unallocatedPaise)
        }
        assertEquals(billed, allocated)
    }
}
