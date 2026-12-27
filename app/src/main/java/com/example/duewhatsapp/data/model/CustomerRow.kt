package com.example.duewhatsapp.data.model

import com.example.duewhatsapp.data.money.Paise

/**
 * A row parsed from an Excel/CSV report (Sheet). customerNo is the business key.
 * Monetary values are integer paise for financial accuracy.
 *
 * [dueUnagedPaise] holds an outstanding amount whose aging is unknown (reports that only
 * expose a total outstanding column). It is deliberately kept out of the overdue buckets
 * so the app never fabricates overdue/90+ information.
 */
data class CustomerRow(
    val asmName: String,
    val customerNo: String,
    val customerName: String,
    val city: String,
    val due0To15Paise: Long,
    val due16To30Paise: Long,
    val due31To45Paise: Long,
    val due46To60Paise: Long,
    val due61To90Paise: Long,
    val dueAbove90Paise: Long,
    val virtualAccountNo: String,
    val bankIfsc: String,
    val beneficiaryName: String,
    val bankName: String,
    val dueUnagedPaise: Long = 0L,
) {
    val notDue0To30Paise: Long get() = Paise(due0To15Paise).plus(Paise(due16To30Paise)).value
    val overdue31PlusPaise: Long
        get() =
            Paise(due31To45Paise)
                .plus(Paise(due46To60Paise))
                .plus(Paise(due61To90Paise))
                .plus(Paise(dueAbove90Paise))
                .value

    /** Gross billed outstanding from the report (all buckets including unaged). */
    val totalOutstandingPaise: Long
        get() = Paise(notDue0To30Paise).plus(Paise(overdue31PlusPaise)).plus(Paise(dueUnagedPaise)).value

    /** True when at least one actual aging bucket has a balance. */
    val hasAgedBalance: Boolean
        get() =
            due0To15Paise > 0L ||
                due16To30Paise > 0L ||
                due31To45Paise > 0L ||
                due46To60Paise > 0L ||
                due61To90Paise > 0L ||
                dueAbove90Paise > 0L

    val hasUnagedBalance: Boolean get() = dueUnagedPaise > 0L

    fun hasOverdue(): Boolean = overdue31PlusPaise > 0L

    fun hasAbove90(): Boolean = dueAbove90Paise > 0L

    fun hasAnyOutstanding(): Boolean = totalOutstandingPaise > 0L

    /**
     * Applies collected money to this row, oldest known bucket first
     * (90+ -> 61-90 -> 46-60 -> 31-45 -> 16-30 -> 0-15), then any unaged balance.
     * The result is a net row: all derived totals and aging values reflect the payment.
     * Collections beyond the billed amount are ignored here (they stay unallocated at repo level).
     */
    fun withCollected(collectedPaise: Long): CustomerRow {
        var credit = collectedPaise.coerceAtLeast(0L)

        fun apply(bucket: Long): Long {
            if (bucket <= 0L || credit <= 0L) return bucket
            val take = minOf(bucket, credit)
            credit -= take
            return bucket - take
        }
        val above90 = apply(dueAbove90Paise)
        val d61 = apply(due61To90Paise)
        val d46 = apply(due46To60Paise)
        val d31 = apply(due31To45Paise)
        val d16 = apply(due16To30Paise)
        val d0 = apply(due0To15Paise)
        val unaged = apply(dueUnagedPaise)
        if (above90 == dueAbove90Paise &&
            d61 == due61To90Paise &&
            d46 == due46To60Paise &&
            d31 == due31To45Paise &&
            d16 == due16To30Paise &&
            d0 == due0To15Paise &&
            unaged == dueUnagedPaise
        ) {
            return this
        }
        return copy(
            due0To15Paise = d0,
            due16To30Paise = d16,
            due31To45Paise = d31,
            due46To60Paise = d46,
            due61To90Paise = d61,
            dueAbove90Paise = above90,
            dueUnagedPaise = unaged,
        )
    }
}
