package com.example.duewhatsapp.data.repo

import android.content.Context
import android.net.Uri
import com.example.duewhatsapp.data.db.ImportHistoryEntity
import com.example.duewhatsapp.data.db.MessageTemplateEntity
import com.example.duewhatsapp.data.db.PaymentAllocationEntity
import com.example.duewhatsapp.data.db.PaymentEntity
import com.example.duewhatsapp.data.db.PromiseEntity
import com.example.duewhatsapp.data.db.ReminderEventEntity
import com.example.duewhatsapp.data.db.ReportRowEntity
import com.example.duewhatsapp.data.db.ReportSnapshotEntity
import com.example.duewhatsapp.data.db.SavedCustomer
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStreamWriter
import java.security.MessageDigest

class BackupManager(
    private val context: Context,
) {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun exportToUri(
        uri: Uri,
        customers: List<SavedCustomer>,
    ) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            OutputStreamWriter(out, Charsets.UTF_8).use { writer -> gson.toJson(customers, writer) }
        } ?: error("Unable to open destination for backup.")
    }

    fun exportFullBackupToUri(
        uri: Uri,
        json: String,
    ) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            OutputStreamWriter(out, Charsets.UTF_8).use { it.write(json) }
        } ?: error("Unable to open destination for backup.")
    }

    fun importFromUri(uri: Uri): List<SavedCustomer> = parseSavedCustomers(readBackupText(uri))

    fun readBackup(uri: Uri): ParsedBackup = parseBackup(readBackupText(uri))

    /** Reads a backup from a content URI with a hard size limit to avoid OOM on hostile files. */
    fun readBackupText(uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri) ?: error("Unable to open selected backup file.")
        val bytes = input.use { readLimited(it, MAX_BACKUP_BYTES.toLong()) }
        return String(bytes, Charsets.UTF_8)
    }

    private fun readLimited(
        input: InputStream,
        maxBytes: Long,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) error("Backup file is too large (limit ${maxBytes / (1024 * 1024)} MB).")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun parseSavedCustomers(text: String): List<SavedCustomer> = parseBackup(text).savedCustomers

    fun parseBackup(text: String): ParsedBackup {
        require(text.length <= MAX_BACKUP_CHARS) { "Backup file is too large." }
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "Backup file is empty." }
        val parsed =
            try {
                parseBackupInternal(trimmed)
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (e: Exception) {
                throw IllegalArgumentException("Backup file is not valid JSON or has an unsupported structure.")
            }
        validate(parsed)
        return parsed
    }

    private fun parseBackupInternal(trimmed: String): ParsedBackup {
        if (trimmed.startsWith("[")) {
            return ParsedBackup(savedCustomers = parseCustomerArray(trimmed))
        }
        val root = JsonParser.parseString(trimmed).asJsonObject
        val rawChecksum = root.get("checksum")?.takeIf { it.isJsonPrimitive }?.asString
        var checksumVerified = false
        if (!rawChecksum.isNullOrBlank()) {
            val copy = root.deepCopy()
            copy.remove("checksum")
            val computed = sha256Hex(gson.toJson(copy))
            require(computed.equals(rawChecksum, ignoreCase = true)) {
                "Backup integrity check failed (checksum mismatch). The file may be corrupted."
            }
            checksumVerified = true
        }
        val version = root.get("version")?.takeIf { it.isJsonPrimitive }?.asInt ?: 1
        require(version in 1..CURRENT_BACKUP_VERSION) {
            "Backup version $version is not supported by this app version (max $CURRENT_BACKUP_VERSION)."
        }
        val customers =
            when {
                root.has("savedCustomers") -> parseCustomerArray(root.get("savedCustomers").toString())
                root.has("customers") -> parseCustomerArray(root.get("customers").toString())
                else -> emptyList()
            }
        val (snapshots, snapshotRows) = parseSnapshots(root)
        return ParsedBackup(
            version = version,
            savedCustomers = customers,
            snapshots = snapshots,
            snapshotRows = snapshotRows,
            payments = parseList(root, "payments"),
            allocations = parseList(root, "allocations"),
            reminders = parseList(root, "reminders"),
            templates = parseList(root, "templates"),
            promises = parseList(root, "promises"),
            importHistory = parseList(root, "importHistory"),
            checksumVerified = checksumVerified,
        )
    }

    private fun parseSnapshots(root: JsonObject): Pair<List<ReportSnapshotEntity>, List<ReportRowEntity>> {
        if (!root.has("snapshots") || !root.get("snapshots").isJsonArray) return emptyList<ReportSnapshotEntity>() to emptyList()
        val arr = root.getAsJsonArray("snapshots")
        val snaps = mutableListOf<ReportSnapshotEntity>()
        val rows = mutableListOf<ReportRowEntity>()
        arr.forEach { el ->
            require(el.isJsonObject) { "Backup snapshot entry is invalid." }
            val obj = el.asJsonObject
            // v2/v3/v4 format: { snapshot: {...}, rows: [...] }
            if (obj.has("snapshot") && obj.get("snapshot").isJsonObject) {
                val snap =
                    gson.fromJson(obj.getAsJsonObject("snapshot"), ReportSnapshotEntity::class.java)
                        ?: error("Backup contains an unreadable snapshot.")
                snaps += snap
                if (obj.has("rows") && obj.get("rows").isJsonArray) {
                    val r: List<ReportRowEntity> =
                        gson.fromJson(
                            obj.getAsJsonArray("rows"),
                            object : TypeToken<List<ReportRowEntity>>() {}.type,
                        ) ?: emptyList()
                    rows += r
                }
            } else if (obj.has("id") && obj.has("importedAt")) {
                // legacy/plain snapshot entity
                val snap =
                    gson.fromJson(obj, ReportSnapshotEntity::class.java)
                        ?: error("Backup contains an unreadable snapshot.")
                snaps += snap
            } else {
                error("Backup contains an unrecognised snapshot entry.")
            }
        }
        if (rows.isEmpty() && root.has("reportRows")) {
            rows += parseList<ReportRowEntity>(root, "reportRows")
        }
        return snaps to rows
    }

    private fun parseCustomerArray(arrJson: String): List<SavedCustomer> {
        val type = object : TypeToken<List<SavedCustomer>>() {}.type
        val list: List<SavedCustomer>? = gson.fromJson(arrJson, type)
        require(list != null) { "Backup contains an unreadable customer list." }
        return list
            .filter { it.customerNo.isNotBlank() && it.customerName.isNotBlank() }
            .map {
                it.copy(
                    customerNo = it.customerNo.trim(),
                    customerName = it.customerName.trim(),
                    city = it.city.trim(),
                    asmName = it.asmName.trim(),
                    // Keep only digits. Legacy data stored 91XXXXXXXXXX; never silently truncate.
                    phoneNumber = it.phoneNumber.filter { c -> c.isDigit() },
                )
            }.distinctBy { it.customerNo }
    }

    private inline fun <reified T> parseList(
        root: JsonObject,
        name: String,
    ): List<T> {
        if (!root.has(name) || root.get(name).isJsonNull) return emptyList()
        val el = root.get(name)
        require(el.isJsonArray) { "Backup section '$name' must be a list." }
        val list: List<T>? = gson.fromJson(el, object : TypeToken<List<T>>() {}.type)
        require(list != null) { "Backup section '$name' is unreadable." }
        return list
    }

    private fun validate(parsed: ParsedBackup) {
        val hasAnything =
            parsed.savedCustomers.isNotEmpty() ||
                parsed.snapshots.isNotEmpty() ||
                parsed.payments.isNotEmpty() ||
                parsed.reminders.isNotEmpty() ||
                parsed.promises.isNotEmpty()
        require(hasAnything) { "Backup contains no restorable data." }

        parsed.savedCustomers.forEach { c ->
            require(c.customerNo.isNotBlank() && c.customerName.isNotBlank()) { "Backup contains a customer without a code or name." }
            require(c.phoneNumber.length <= 15) { "Backup contains an invalid phone number for ${c.customerNo}." }
        }
        parsed.snapshots.forEach { s ->
            require(s.id >= 0L && s.importedAt >= 0L) { "Backup contains an invalid report snapshot." }
            require(s.rowCount >= 0 && s.totalOutstandingPaise >= 0L && s.totalOverduePaise >= 0L) {
                "Backup contains an invalid snapshot total."
            }
        }
        parsed.snapshotRows.forEach { r ->
            require(r.snapshotId > 0L && r.customerNo.isNotBlank()) { "Backup contains an invalid report row." }
            require(
                r.due0To15Paise >= 0L &&
                    r.due16To30Paise >= 0L &&
                    r.due31To45Paise >= 0L &&
                    r.due46To60Paise >= 0L &&
                    r.due61To90Paise >= 0L &&
                    r.dueAbove90Paise >= 0L &&
                    r.dueUnagedPaise >= 0L &&
                    r.totalOutstandingPaise >= 0L,
            ) { "Backup contains a negative balance or invalid amount." }
            val bucketSum =
                r.due0To15Paise + r.due16To30Paise + r.due31To45Paise + r.due46To60Paise +
                    r.due61To90Paise + r.dueAbove90Paise + r.dueUnagedPaise
            require(bucketSum == r.totalOutstandingPaise) {
                "Backup report row for ${r.customerNo} has inconsistent totals."
            }
            require(
                r.dueUnagedPaise == 0L ||
                    r.due0To15Paise + r.due16To30Paise + r.due31To45Paise + r.due46To60Paise + r.due61To90Paise + r.dueAbove90Paise == 0L,
            ) {
                "Backup report row for ${r.customerNo} mixes unaged and aged balances."
            }
        }
        parsed.payments.forEach { p ->
            require(p.id >= 0L && p.customerNo.isNotBlank()) { "Backup contains an invalid payment." }
            require(p.amountPaise > 0L) { "Backup contains a payment with a non-positive amount." }
            require(p.allocationPaise >= 0L && p.unallocatedPaise >= 0L) { "Backup contains a payment with invalid allocation fields." }
            require(p.allocationPaise + p.unallocatedPaise <= p.amountPaise) {
                "Backup payment ${p.id} allocates more than its amount."
            }
        }
        parsed.allocations.forEach { a ->
            require(a.paymentId >= 0L && a.customerNo.isNotBlank() && a.allocatedPaise >= 0L) {
                "Backup contains an invalid payment allocation."
            }
        }
        parsed.payments.groupBy { it.id }.values.forEach { dup ->
            require(dup.size == 1) { "Backup contains duplicate payment ids." }
        }
        parsed.reminders.forEach { r ->
            require(r.id.isNotBlank() && r.customerNo.isNotBlank() && r.amountPaise >= 0L) { "Backup contains an invalid reminder event." }
        }
        parsed.promises.forEach { p ->
            require(p.customerNo.isNotBlank() && p.promisedAmountPaise > 0L) { "Backup contains an invalid promise." }
            require(p.status in PROMISE_STATUSES) { "Backup contains an unknown promise status '${p.status}'." }
        }
        parsed.templates.forEach { t -> require(t.key.isNotBlank()) { "Backup contains a template without a key." } }
        parsed.importHistory.forEach { h ->
            require(h.rowCount >= 0 && h.importedCount >= 0) { "Backup contains an invalid import history entry." }
        }
    }

    /** Returns true when the JSON looks like a full backup object rather than a legacy numbers-only array. */
    fun isFullBackup(text: String): Boolean {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{")) return false
        val root = runCatching { JsonParser.parseString(trimmed).asJsonObject }.getOrNull() ?: return false
        return root.has("version") ||
            root.has("snapshots") ||
            root.has("payments") ||
            root.has("allocations") ||
            root.has("reminders") ||
            root.has("promises") ||
            root.has("templates") ||
            root.has("importHistory") ||
            root.has("savedCustomers") ||
            root.has("customers")
    }

    fun exportFullJson(backup: FullBackup): String {
        val payload = backup.copy(checksum = null)
        val checksum = sha256Hex(gson.toJson(payload))
        return gson.toJson(payload.copy(checksum = checksum))
    }

    fun validateBackupText(text: String): Int = parseBackup(text).savedCustomers.size

    companion object {
        const val CURRENT_BACKUP_VERSION = 4
        const val MAX_BACKUP_BYTES = 64 * 1024 * 1024
        const val MAX_BACKUP_CHARS = MAX_BACKUP_BYTES
        val PROMISE_STATUSES = setOf("OPEN", "KEPT", "BROKEN", "CANCELLED")
        val REMINDER_STATUSES =
            setOf(
                "PREPARED",
                "PENDING",
                "WHATSAPP_LAUNCHED",
                "USER_CONFIRMED_SENT",
                "NOT_SENT",
                "FAILED_TO_LAUNCH",
            )

        fun sha256Hex(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

data class ParsedBackup(
    val version: Int = 1,
    val savedCustomers: List<SavedCustomer> = emptyList(),
    val snapshots: List<ReportSnapshotEntity> = emptyList(),
    val snapshotRows: List<ReportRowEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val allocations: List<PaymentAllocationEntity> = emptyList(),
    val reminders: List<ReminderEventEntity> = emptyList(),
    val templates: List<MessageTemplateEntity> = emptyList(),
    val promises: List<PromiseEntity> = emptyList(),
    val importHistory: List<ImportHistoryEntity> = emptyList(),
    val checksumVerified: Boolean = false,
)
