package com.example.duewhatsapp.util

import com.example.duewhatsapp.data.model.CustomerRow

object MessageBuilder {
    fun build(row: CustomerRow): String = build(row, null)

    fun build(
        row: CustomerRow,
        template: String?,
    ): String {
        val name = row.customerName.trim().ifBlank { "Customer" }
        val map =
            mapOf(
                "name" to name,
                "customer_name" to name,
                "customer_no" to row.customerNo,
                "code" to row.customerNo,
                "city" to row.city.ifBlank { "-" },
                "asm" to row.asmName.ifBlank { "-" },
                "total" to Formatters.inrPaise(row.totalOutstandingPaise),
                "overdue" to Formatters.inrPaise(row.overdue31PlusPaise),
                "above90" to Formatters.inrPaise(row.dueAbove90Paise),
                "not_due" to Formatters.inrPaise(row.notDue0To30Paise),
                "unaged" to Formatters.inrPaise(row.dueUnagedPaise),
                "account" to row.virtualAccountNo.ifBlank { "-" },
                "ifsc" to row.bankIfsc.ifBlank { "-" },
                "beneficiary" to row.beneficiaryName.ifBlank { "-" },
                "bank" to row.bankName.ifBlank { "-" },
            )
        val base =
            template?.takeIf { it.isNotBlank() }
                ?: ReminderTemplates.build(ReminderTemplateKind.GENERAL, row)
        return base
            .replace(Regex("""\{\{\s*([a-zA-Z0-9_]+)\s*\}\}""")) { m ->
                map[m.groupValues[1].lowercase()] ?: m.value
            }.trim()
    }
}
