package com.example.duewhatsapp.util

import com.example.duewhatsapp.data.model.CustomerRow

/** Optional real data used by payment/promise acknowledgement templates. */
data class ReminderContext(
    val lastPaymentPaise: Long? = null,
    val lastPaymentAt: Long? = null,
    val openPromisePaise: Long? = null,
    val openPromiseDueAt: Long? = null,
)

enum class ReminderTemplateKind(
    val label: String,
) {
    GENERAL("General outstanding"),
    CURRENT("Current outstanding"),
    OVERDUE("Overdue"),
    FOLLOW_UP("Payment follow-up"),
    PARTIAL_ACK("Part payment received"),
    PAYMENT_ACK("Payment received"),
    PROMISE_FOLLOW_UP("Promise follow-up"),
}

/**
 * Reminder message templates built strictly from real customer/financial data.
 * Unaged balances are never described as overdue or 90+.
 */
object ReminderTemplates {
    fun build(
        kind: ReminderTemplateKind,
        row: CustomerRow,
        ctx: ReminderContext = ReminderContext(),
    ): String {
        val body =
            when (kind) {
                ReminderTemplateKind.GENERAL -> general(row)
                ReminderTemplateKind.CURRENT -> current(row)
                ReminderTemplateKind.OVERDUE -> overdue(row)
                ReminderTemplateKind.FOLLOW_UP -> followUp(row)
                ReminderTemplateKind.PARTIAL_ACK -> partialAck(row, ctx)
                ReminderTemplateKind.PAYMENT_ACK -> paymentAck(row, ctx)
                ReminderTemplateKind.PROMISE_FOLLOW_UP -> promiseFollowUp(row, ctx)
            }
        return body.trim() + paymentDetails(row)
    }

    private fun header(row: CustomerRow): String = "Dear ${row.customerName.trim().ifBlank { "Customer" }},"

    private fun inr(paise: Long): String = Formatters.inrPaise(paise)

    private fun general(row: CustomerRow): String =
        buildString {
            appendLine(header(row))
            appendLine()
            appendLine("Payment Reminder")
            appendLine()
            if (row.totalOutstandingPaise <= 0L) {
                appendLine(
                    "Our records show no outstanding balance on your account. If you have made a payment " +
                        "recently, kindly share the details.",
                )
                return@buildString
            }
            appendLine("Your total outstanding balance is ${inr(row.totalOutstandingPaise)}.")
            if (row.hasOverdue()) {
                appendLine("Out of this, ${inr(row.overdue31PlusPaise)} is overdue (31+ days).")
            }
            if (row.dueAbove90Paise > 0L) {
                appendLine("This includes ${inr(row.dueAbove90Paise)} outstanding for more than 90 days.")
            }
            if (row.notDue0To30Paise > 0L) {
                appendLine("${inr(row.notDue0To30Paise)} is within the 0-30 day payment period.")
            }
            if (row.dueUnagedPaise > 0L) {
                appendLine("${inr(row.dueUnagedPaise)} is recorded without aging details in the latest report.")
            }
            appendLine()
            appendLine("Kindly arrange the payment at the earliest. If you have already paid, please share the payment details.")
        }

    private fun current(row: CustomerRow): String =
        buildString {
            appendLine(header(row))
            appendLine()
            if (row.notDue0To30Paise > 0L) {
                appendLine("Payment Reminder")
                appendLine()
                appendLine("Your current outstanding (within the 0-30 day payment period) is ${inr(row.notDue0To30Paise)}.")
                if (row.hasOverdue()) appendLine("In addition, ${inr(row.overdue31PlusPaise)} is overdue (31+ days).")
                if (row.dueUnagedPaise > 0L) appendLine("${inr(row.dueUnagedPaise)} is recorded without aging details.")
                appendLine("Total outstanding: ${inr(row.totalOutstandingPaise)}.")
                appendLine()
                appendLine("Kindly ensure timely payment. If you have already paid, please ignore this message.")
            } else {
                append(general(row))
            }
        }

    private fun overdue(row: CustomerRow): String =
        buildString {
            appendLine(header(row))
            appendLine()
            if (row.hasOverdue()) {
                appendLine("Payment Reminder - Overdue")
                appendLine()
                appendLine("Your overdue outstanding (31+ days) is ${inr(row.overdue31PlusPaise)}.")
                if (row.dueAbove90Paise > 0L) appendLine("This includes ${inr(row.dueAbove90Paise)} outstanding for more than 90 days.")
                if (row.notDue0To30Paise > 0L) appendLine("In addition, ${inr(row.notDue0To30Paise)} is within the 0-30 day period.")
                if (row.dueUnagedPaise > 0L) appendLine("${inr(row.dueUnagedPaise)} is recorded without aging details.")
                appendLine("Total outstanding: ${inr(row.totalOutstandingPaise)}.")
                appendLine()
                appendLine("Kindly arrange the payment immediately. If already paid, please share the payment details.")
            } else {
                append(general(row))
            }
        }

    private fun followUp(row: CustomerRow): String =
        buildString {
            appendLine(header(row))
            appendLine()
            appendLine("Payment Follow-up")
            appendLine()
            if (row.totalOutstandingPaise > 0L) {
                appendLine("We would like to follow up on your outstanding balance of ${inr(row.totalOutstandingPaise)}.")
                if (row.hasOverdue()) appendLine("Of this, ${inr(row.overdue31PlusPaise)} is overdue (31+ days).")
                if (row.dueUnagedPaise > 0L) appendLine("${inr(row.dueUnagedPaise)} is recorded without aging details.")
            } else {
                appendLine("Our records show no outstanding balance on your account.")
            }
            appendLine()
            appendLine("Kindly share your expected payment date or payment plan at the earliest.")
        }

    private fun partialAck(
        row: CustomerRow,
        ctx: ReminderContext,
    ): String {
        val paid = ctx.lastPaymentPaise?.takeIf { it > 0L } ?: return general(row)
        return buildString {
            appendLine(header(row))
            appendLine()
            appendLine("Payment Acknowledgement")
            appendLine()
            val whenText = ctx.lastPaymentAt?.let { " received on ${Formatters.dateOnly(it)}" } ?: " received"
            appendLine("Thank you for your part payment of ${inr(paid)}$whenText.")
            if (row.totalOutstandingPaise > 0L) {
                appendLine("After this payment, your remaining outstanding balance is ${inr(row.totalOutstandingPaise)}.")
                if (row.hasOverdue()) appendLine("Of this, ${inr(row.overdue31PlusPaise)} is overdue (31+ days).")
                appendLine("Kindly arrange the balance at the earliest.")
            } else {
                appendLine("Your account has no remaining outstanding balance as per our records.")
            }
        }
    }

    private fun paymentAck(
        row: CustomerRow,
        ctx: ReminderContext,
    ): String {
        val paid = ctx.lastPaymentPaise?.takeIf { it > 0L } ?: return general(row)
        return buildString {
            appendLine(header(row))
            appendLine()
            appendLine("Payment Received")
            appendLine()
            val whenText = ctx.lastPaymentAt?.let { " on ${Formatters.dateOnly(it)}" } ?: ""
            appendLine("Thank you for your payment of ${inr(paid)}$whenText.")
            if (row.totalOutstandingPaise > 0L) {
                appendLine("Your outstanding balance is now ${inr(row.totalOutstandingPaise)}.")
                if (row.hasOverdue()) appendLine("Of this, ${inr(row.overdue31PlusPaise)} is overdue (31+ days).")
            } else {
                appendLine("Your account is fully settled as per our records. No balance is pending.")
            }
        }
    }

    private fun promiseFollowUp(
        row: CustomerRow,
        ctx: ReminderContext,
    ): String {
        val promised = ctx.openPromisePaise?.takeIf { it > 0L } ?: return followUp(row)
        return buildString {
            appendLine(header(row))
            appendLine()
            appendLine("Promise to Pay Follow-up")
            appendLine()
            val dateText = ctx.openPromiseDueAt?.let { " by ${Formatters.dateOnly(it)}" } ?: ""
            appendLine("As per your promise to pay ${inr(promised)}$dateText, kindly confirm the payment status.")
            if (row.totalOutstandingPaise > 0L) {
                appendLine("Your current outstanding balance is ${inr(row.totalOutstandingPaise)}.")
            } else {
                appendLine("Our records show no outstanding balance. Thank you.")
            }
        }
    }

    private fun paymentDetails(row: CustomerRow): String {
        val lines =
            buildList {
                if (row.virtualAccountNo.isNotBlank()) add("A/C: ${row.virtualAccountNo}")
                if (row.bankIfsc.isNotBlank()) add("IFSC: ${row.bankIfsc}")
                if (row.beneficiaryName.isNotBlank()) add("Beneficiary: ${row.beneficiaryName}")
                if (row.bankName.isNotBlank()) add("Bank: ${row.bankName}")
            }
        if (lines.isEmpty()) return ""
        return "\n\nPayment Details:\n" + lines.joinToString("\n") + "\n\nThank you."
    }
}
