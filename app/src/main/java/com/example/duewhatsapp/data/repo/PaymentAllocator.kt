package com.example.duewhatsapp.data.repo

/** Result of allocating one payment against an outstanding balance (exact integer paise). */
data class AllocationOutcome(
    val allocatedPaise: Long,
    val unallocatedPaise: Long,
) {
    init {
        require(allocatedPaise >= 0L) { "Allocated amount cannot be negative." }
        require(unallocatedPaise >= 0L) { "Unallocated amount cannot be negative." }
    }
}

/**
 * Pure payment allocation rules.
 *
 * A payment is allocated against the *remaining* balance of the latest report snapshot:
 * remaining = max(billed - alreadyAllocatedActive, 0). Anything above the remaining balance is
 * preserved as an unallocated (advance/credit) amount and is never silently discarded.
 */
object PaymentAllocator {
    fun allocate(
        amountPaise: Long,
        billedPaise: Long,
        alreadyAllocatedPaise: Long,
    ): AllocationOutcome {
        require(amountPaise > 0L) { "Payment amount must be greater than zero." }
        val billed = billedPaise.coerceAtLeast(0L)
        val already = alreadyAllocatedPaise.coerceAtLeast(0L)
        val remaining = (billed - already).coerceAtLeast(0L)
        val allocated = minOf(amountPaise, remaining)
        return AllocationOutcome(allocatedPaise = allocated, unallocatedPaise = amountPaise - allocated)
    }

    /** Remaining outstanding for a billed balance after active allocations (never negative). */
    fun remainingOutstanding(
        billedPaise: Long,
        activeAllocatedPaise: Long,
    ): Long = (billedPaise.coerceAtLeast(0L) - activeAllocatedPaise.coerceAtLeast(0L)).coerceAtLeast(0L)
}
