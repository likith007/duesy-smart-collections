package com.example.duewhatsapp.util

import com.example.duewhatsapp.data.model.CustomerRow

/**
 * Single source of truth for customer list filters (search + city + ASM).
 * "All" (legacy value that used to be written by the clear-filters button) is normalized to
 * the canonical "All Cities" / "All ASMs" sentinels so clearing filters always restores the list.
 */
object CustomerFilters {
    const val ALL_CITIES = "All Cities"
    const val ALL_ASMS = "All ASMs"

    fun normalizeCity(value: String?): String {
        val v = value?.trim().orEmpty()
        return if (v.isEmpty() || v.equals("all", ignoreCase = true) || v == ALL_CITIES) ALL_CITIES else v
    }

    fun normalizeAsm(value: String?): String {
        val v = value?.trim().orEmpty()
        return if (v.isEmpty() || v.equals("all", ignoreCase = true) || v == ALL_ASMS) ALL_ASMS else v
    }

    fun matchesQuery(
        query: String,
        vararg fields: String,
    ): Boolean {
        val tokens =
            query
                .trim()
                .lowercase()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        val haystack = fields.joinToString(" ").lowercase()
        return tokens.all { haystack.contains(it) }
    }

    fun matches(
        row: CustomerRow,
        query: String,
        city: String,
        asm: String,
    ): Boolean {
        val cityFilter = normalizeCity(city)
        val asmFilter = normalizeAsm(asm)
        val queryOk = matchesQuery(query, row.customerName, row.customerNo)
        val cityOk = cityFilter == ALL_CITIES || row.city.trim() == cityFilter
        val asmOk = asmFilter == ALL_ASMS || row.asmName.trim() == asmFilter
        return queryOk && cityOk && asmOk
    }

    fun cityOptions(rows: List<CustomerRow>): List<String> =
        listOf(ALL_CITIES) +
            rows
                .map { it.city.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()

    fun asmOptions(rows: List<CustomerRow>): List<String> =
        listOf(ALL_ASMS) +
            rows
                .map { it.asmName.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
}
