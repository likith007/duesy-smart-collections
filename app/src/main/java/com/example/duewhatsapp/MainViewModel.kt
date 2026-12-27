package com.example.duewhatsapp

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.duewhatsapp.data.db.ImportHistoryEntity
import com.example.duewhatsapp.data.db.PaymentAllocationEntity
import com.example.duewhatsapp.data.db.PaymentEntity
import com.example.duewhatsapp.data.db.PromiseEntity
import com.example.duewhatsapp.data.db.ReminderEventEntity
import com.example.duewhatsapp.data.db.ReportSnapshotEntity
import com.example.duewhatsapp.data.db.SavedCustomer
import com.example.duewhatsapp.data.model.CustomerRow
import com.example.duewhatsapp.data.money.MoneyFormat
import com.example.duewhatsapp.data.repo.CustomerLedger
import com.example.duewhatsapp.data.repo.CustomerRepository
import com.example.duewhatsapp.data.repo.PaymentOutcome
import com.example.duewhatsapp.util.CustomerFilters
import com.example.duewhatsapp.util.ExcelColumnMapping
import com.example.duewhatsapp.util.ExcelImportPreview
import com.example.duewhatsapp.util.ExcelWorkbookInfo
import com.example.duewhatsapp.util.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class DueCustomer(
    val row: CustomerRow,
    val saved: SavedCustomer?,
) {
    val customerNo: String get() = row.customerNo
    val isSaved: Boolean get() = saved != null
    val phoneNumber: String? get() = saved?.phoneNumber
}

data class UiState(
    val reportRows: List<CustomerRow> = emptyList(),
    val savedCustomers: List<SavedCustomer> = emptyList(),
    val snapshots: List<ReportSnapshotEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val allocations: List<PaymentAllocationEntity> = emptyList(),
    val reminderEvents: List<ReminderEventEntity> = emptyList(),
    val importHistory: List<ImportHistoryEntity> = emptyList(),
    val promises: List<PromiseEntity> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val lastReportName: String? = null,
    val lastReportSavedAt: Long? = null,
    val searchQuery: String = "",
    val cityFilter: String = CustomerFilters.ALL_CITIES,
    val asmFilter: String = CustomerFilters.ALL_ASMS,
    val selectedTab: Int = 0,
    val pendingContact: PendingContactLink? = null,
    val manualPhoneTarget: CustomerRow? = null,
    val importPreview: ExcelImportPreview? = null,
    /** Active allocations grouped by customer for the latest snapshot (already applied to reportRows). */
    val latestCollectedByCustomer: Map<String, Long> = emptyMap(),
)

data class PendingContactLink(
    val customerNo: String,
    val customerName: String,
    val city: String,
    val asmName: String,
    val pickedPhone: String,
)

/** In-progress Excel import: lets the user pick a sheet and adjust column mapping. */
data class ImportSession(
    val uri: Uri,
    val fileName: String,
    val workbook: ExcelWorkbookInfo,
    val sheetIndex: Int,
    val headerRowIndex: Int,
    val mapping: ExcelColumnMapping,
)

/** Summary shown before a backup restore so the user can confirm what will happen. */
data class BackupInspection(
    val isFullBackup: Boolean = false,
    val customers: Int = 0,
    val snapshots: Int = 0,
    val payments: Int = 0,
    val promises: Int = 0,
    val checksumVerified: Boolean = false,
    val version: Int = 1,
    val error: String? = null,
)

class MainViewModel(
    app: Application,
) : AndroidViewModel(app) {
    private val repo = CustomerRepository(app)
    private val prefs = app.getSharedPreferences("due_whatsapp_prefs", Application.MODE_PRIVATE)
    private val reminderMutex = Mutex()

    private val reportRows = MutableStateFlow<List<CustomerRow>>(emptyList())
    private val loading = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val message = MutableStateFlow<String?>(null)
    private val lastReportName = MutableStateFlow<String?>(null)
    private val lastReportSavedAt = MutableStateFlow<Long?>(null)
    private val searchQuery = MutableStateFlow("")
    private val cityFilter =
        MutableStateFlow(
            CustomerFilters.normalizeCity(prefs.getString("city_filter", CustomerFilters.ALL_CITIES)),
        )
    private val asmFilter =
        MutableStateFlow(
            CustomerFilters.normalizeAsm(prefs.getString("asm_filter", CustomerFilters.ALL_ASMS)),
        )
    private val selectedTab = MutableStateFlow(0)
    private val pendingContact = MutableStateFlow<PendingContactLink?>(null)
    private val manualPhoneTarget = MutableStateFlow<CustomerRow?>(null)
    private val importPreview = MutableStateFlow<ExcelImportPreview?>(null)
    private val importSessionState = MutableStateFlow<ImportSession?>(null)
    val importSession: StateFlow<ImportSession?> = importSessionState
    private val customerLedgerState = MutableStateFlow<CustomerLedger?>(null)
    val customerLedger: StateFlow<CustomerLedger?> = customerLedgerState

    private data class Core(
        val rows: List<CustomerRow>,
        val saved: List<SavedCustomer>,
        val snapshots: List<ReportSnapshotEntity>,
        val payments: List<PaymentEntity>,
        val allocations: List<PaymentAllocationEntity>,
        val reminders: List<ReminderEventEntity>,
        val imports: List<ImportHistoryEntity>,
        val promises: List<PromiseEntity>,
        val isLoading: Boolean,
        val error: String?,
        val message: String?,
        val lastReportName: String?,
        val lastReportSavedAt: Long?,
    )

    private data class Filters(
        val searchQuery: String,
        val cityFilter: String,
        val asmFilter: String,
        val selectedTab: Int,
        val pendingContact: PendingContactLink?,
        val manualPhoneTarget: CustomerRow?,
        val importPreview: ExcelImportPreview?,
    )

    private val coreA =
        combine(
            reportRows,
            repo.observeSaved(),
            repo.observeSnapshots(),
            repo.observePayments(),
            repo.observeAllocations(),
            repo.observeReminderEvents(),
            repo.observeImportHistory(),
            repo.observePromises(),
        ) { vals ->
            @Suppress("UNCHECKED_CAST")
            arrayOf<Any?>(vals[0], vals[1], vals[2], vals[3], vals[4], vals[5], vals[6], vals[7])
        }
    private val coreB =
        combine(loading, error, message, lastReportName, lastReportSavedAt) { l, e, m, n, t -> arrayOf<Any?>(l, e, m, n, t) }
    private val coreFlow =
        combine(coreA, coreB) { a, b ->
            @Suppress("UNCHECKED_CAST")
            Core(
                rows = a[0] as List<CustomerRow>,
                saved = a[1] as List<SavedCustomer>,
                snapshots = a[2] as List<ReportSnapshotEntity>,
                payments = a[3] as List<PaymentEntity>,
                allocations = a[4] as List<PaymentAllocationEntity>,
                reminders = a[5] as List<ReminderEventEntity>,
                imports = a[6] as List<ImportHistoryEntity>,
                promises = a[7] as List<PromiseEntity>,
                isLoading = b[0] as Boolean,
                error = b[1] as String?,
                message = b[2] as String?,
                lastReportName = b[3] as String?,
                lastReportSavedAt = b[4] as Long?,
            )
        }
    private val filtersFlow =
        combine(searchQuery, cityFilter, asmFilter, selectedTab, pendingContact, manualPhoneTarget, importPreview) { values ->
            @Suppress("UNCHECKED_CAST")
            Filters(
                values[0] as String,
                values[1] as String,
                values[2] as String,
                values[3] as Int,
                values[4] as PendingContactLink?,
                values[5] as CustomerRow?,
                values[6] as ExcelImportPreview?,
            )
        }

    val uiState: StateFlow<UiState> =
        combine(coreFlow, filtersFlow) { c, f ->
            val latestSnapshotId = c.snapshots.firstOrNull()?.id
            val collectedByCustomer: Map<String, Long> =
                if (latestSnapshotId == null) {
                    emptyMap()
                } else {
                    c.allocations
                        .asSequence()
                        .filter { it.reversedAt == null && it.snapshotId == latestSnapshotId }
                        .groupBy { it.customerNo }
                        .mapValues { (_, rows) -> rows.sumOf { it.allocatedPaise } }
                }
            // Report rows exposed to the UI are net of active payment allocations for the latest snapshot.
            val netRows = c.rows.map { row -> row.withCollected(collectedByCustomer[row.customerNo] ?: 0L) }
            UiState(
                reportRows = netRows,
                savedCustomers = c.saved,
                snapshots = c.snapshots,
                payments = c.payments,
                allocations = c.allocations,
                reminderEvents = c.reminders,
                importHistory = c.imports,
                promises = c.promises,
                isLoading = c.isLoading,
                error = c.error,
                message = c.message,
                lastReportName = c.lastReportName,
                lastReportSavedAt = c.lastReportSavedAt,
                searchQuery = f.searchQuery,
                cityFilter = f.cityFilter,
                asmFilter = f.asmFilter,
                selectedTab = f.selectedTab,
                pendingContact = f.pendingContact,
                manualPhoneTarget = f.manualPhoneTarget,
                importPreview = f.importPreview,
                latestCollectedByCustomer = collectedByCustomer,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        viewModelScope.launch {
            // Repair any legacy over-allocation (e.g. created by v2.7 consecutive-payment bug) once.
            runCatching { repo.repairOverAllocations() }
            restoreLastReport()
        }
    }

    private suspend fun restoreLastReport() {
        runCatching { repo.latestRows() }.getOrNull()?.let { rows ->
            if (rows.isNotEmpty()) {
                reportRows.value = rows
                val snap = runCatching { repo.latestSnapshot() }.getOrNull()
                lastReportName.value = snap?.fileName ?: "Last report"
                lastReportSavedAt.value = snap?.importedAt
                return
            }
        }
        val cached = runCatching { repo.loadLastReport() }.getOrNull() ?: return
        if (cached.rows.isNotEmpty()) {
            reportRows.value = cached.rows
            lastReportName.value = cached.fileName ?: "Last report"
            lastReportSavedAt.value = cached.savedAt
            message.value = "Loaded last report (${cached.rows.size} customers)."
        }
    }

    fun onSearchQueryChange(v: String) {
        searchQuery.value = v
    }

    fun onCityFilterChange(v: String) {
        val normalized = CustomerFilters.normalizeCity(v)
        cityFilter.value = normalized
        prefs.edit().putString("city_filter", normalized).apply()
    }

    fun onAsmFilterChange(v: String) {
        val normalized = CustomerFilters.normalizeAsm(v)
        asmFilter.value = normalized
        prefs.edit().putString("asm_filter", normalized).apply()
    }

    fun onTabChange(v: Int) {
        selectedTab.value = v
    }

    fun clearError() {
        error.value = null
    }

    fun clearMessage() {
        message.value = null
    }

    fun reportMessage(text: String) {
        message.value = text
    }

    fun importExcel(
        uri: Uri,
        displayName: String?,
    ) {
        if (loading.value) return
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val info = repo.inspectExcel(uri, displayName)
                require(info.sheets.isNotEmpty()) { "No sheets found in the workbook." }
                val name = displayName ?: info.fileName ?: "Report.xlsx"
                val first = info.sheets.first()
                val session = ImportSession(uri, name, info, first.index, first.headerRowIndex, first.detectedMapping)
                importSessionState.value = session
                parseSession(session)
            } catch (e: Exception) {
                error.value = "Could not read file: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    private suspend fun parseSession(session: ImportSession) {
        val preview =
            repo
                .parseExcelPreview(
                    uri = session.uri,
                    sheetIndex = session.sheetIndex,
                    mapping = session.mapping,
                    headerRowIndex = session.headerRowIndex,
                    fallbackName = session.fileName,
                    workbookInfo = session.workbook,
                ).copy(fileName = session.fileName)
        importPreview.value = preview
        if (preview.rows.isEmpty()) {
            error.value = "No valid customer rows found. Pick another sheet or adjust column mapping."
        }
    }

    fun selectImportSheet(index: Int) {
        val session = importSessionState.value ?: return
        val sheet = session.workbook.sheets.getOrNull(index) ?: return
        val updated =
            session.copy(
                sheetIndex = index,
                headerRowIndex = sheet.headerRowIndex,
                mapping = sheet.detectedMapping,
            )
        importSessionState.value = updated
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                parseSession(updated)
            } catch (
                e: Exception,
            ) {
                error.value = "Could not read sheet: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    fun applyImportMapping(mapping: ExcelColumnMapping) {
        val session = importSessionState.value ?: return
        val updated = session.copy(mapping = mapping)
        importSessionState.value = updated
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                parseSession(updated)
            } catch (
                e: Exception,
            ) {
                error.value = "Could not apply mapping: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    fun redetectImportColumns() {
        val session = importSessionState.value ?: return
        val sheet = session.workbook.sheets.getOrNull(session.sheetIndex) ?: return
        applyImportMapping(sheet.detectedMapping)
    }

    fun confirmImportPreview() {
        val preview = importPreview.value ?: return
        if (loading.value) return
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val (id, savedAt) = repo.commitImportedReport(preview)
                reportRows.value = preview.rows
                lastReportName.value = preview.fileName
                lastReportSavedAt.value = savedAt
                importPreview.value = null
                importSessionState.value = null
                message.value = "Imported ${preview.rows.size} customers. Snapshot #$id saved."
            } catch (e: Exception) {
                error.value = "Import failed: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    fun dismissImportPreview() {
        importPreview.value = null
        importSessionState.value = null
    }

    fun beginContactLink(
        row: CustomerRow,
        pickedPhoneRaw: String,
    ) {
        val normalized =
            Formatters.normalizePhone(pickedPhoneRaw) ?: run {
                error.value = "Could not read a valid phone number from contact."
                return
            }
        pendingContact.value = PendingContactLink(row.customerNo, row.customerName, row.city, row.asmName, normalized)
    }

    fun cancelContactLink() {
        pendingContact.value = null
    }

    fun confirmContactLink(onSaved: (() -> Unit)? = null) {
        val p = pendingContact.value ?: return
        viewModelScope.launch {
            val existing = uiState.value.savedCustomers.find { it.customerNo == p.customerNo }
            val alreadyUsed = uiState.value.savedCustomers.any { it.customerNo != p.customerNo && it.phoneNumber == p.pickedPhone }
            repo.upsertSaved(
                SavedCustomer(
                    p.customerNo,
                    p.customerName,
                    p.city,
                    p.asmName,
                    p.pickedPhone,
                    existing?.lastSentTimestamp,
                    existing?.followUpNote,
                ),
            )
            pendingContact.value = null
            message.value =
                if (alreadyUsed) {
                    "Number saved for ${p.customerName}. Note: this number is also used by another customer."
                } else {
                    "Number saved for ${p.customerName}."
                }
            onSaved?.invoke()
        }
    }

    fun openManualPhone(row: CustomerRow) {
        manualPhoneTarget.value = row
    }

    fun closeManualPhone() {
        manualPhoneTarget.value = null
    }

    fun saveManualPhone(
        row: CustomerRow,
        phoneRaw: String,
        note: String? = null,
        onSaved: (() -> Unit)? = null,
    ) {
        val normalized =
            Formatters.normalizePhone(phoneRaw)
                ?: run {
                    error.value = "Enter a valid phone number (10 digits for India, or with country code)."
                    return
                }
        viewModelScope.launch {
            val existing = uiState.value.savedCustomers.find { it.customerNo == row.customerNo }
            val cleanNote = note?.trim()?.takeIf { it.isNotBlank() } ?: existing?.followUpNote
            repo.upsertSaved(
                SavedCustomer(row.customerNo, row.customerName, row.city, row.asmName, normalized, existing?.lastSentTimestamp, cleanNote),
            )
            manualPhoneTarget.value = null
            message.value = "Number saved for ${row.customerName}."
            onSaved?.invoke()
        }
    }

    fun removeDedicated(customerNo: String) {
        viewModelScope.launch {
            repo.deleteSaved(customerNo)
            message.value =
                "Customer removed from My List."
        }
    }

    // ---- Reminder event sequencing (serialized through a Mutex) ----

    /** Creates a prepared reminder attempt (status PREPARED) and returns its unique id. */
    fun createReminderEvent(
        row: CustomerRow,
        phone: String,
        messageText: String,
    ): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val bucket =
            when {
                row.hasAbove90() -> "ABOVE_90"
                row.hasOverdue() -> "OVERDUE_31_PLUS"
                row.notDue0To30Paise > 0L -> "NOT_DUE_0_30"
                row.dueUnagedPaise > 0L -> "UNAGED"
                else -> "TOTAL"
            }
        prepareReminder(
            ReminderEventEntity(
                id = id,
                customerNo = row.customerNo,
                customerName = row.customerName,
                phoneNumber = phone,
                amountPaise = row.totalOutstandingPaise,
                bucket = bucket,
                status = STATUS_PREPARED,
                message = messageText,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    fun markReminderLaunched(id: String) {
        viewModelScope.launch {
            reminderMutex.withLock { runCatching { repo.updateReminderStatus(id, STATUS_LAUNCHED) } }
        }
    }

    fun prepareReminder(event: ReminderEventEntity) {
        viewModelScope.launch {
            reminderMutex.withLock {
                val now = System.currentTimeMillis()
                runCatching { repo.saveReminderEvent(event.copy(status = STATUS_PREPARED, createdAt = now, updatedAt = now)) }
            }
        }
    }

    fun cancelPreparedReminder(id: String) {
        viewModelScope.launch {
            reminderMutex.withLock {
                runCatching { repo.updateReminderStatus(id, STATUS_NOT_SENT, "Cancelled before opening WhatsApp") }
            }
        }
    }

    /**
     * Saves the prepared attempt, opens WhatsApp (must run on Main), then records whether an
     * activity actually launched. Never marks a message as sent at this stage.
     */
    fun launchReminder(
        event: ReminderEventEntity,
        open: () -> Boolean,
        onFinished: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            reminderMutex.withLock {
                val now = System.currentTimeMillis()
                var opened = false
                try {
                    repo.saveReminderEvent(event.copy(status = STATUS_PREPARED, createdAt = event.createdAt, updatedAt = now))
                    opened = runCatching { open() }.getOrDefault(false)
                } catch (e: Exception) {
                    error.value = "Could not open WhatsApp: ${e.message ?: "unknown error"}"
                }
                val status = if (opened) STATUS_LAUNCHED else STATUS_FAILED
                runCatching {
                    repo.updateReminderStatus(event.id, status, if (opened) null else "Could not open WhatsApp")
                }.onFailure { error.value = it.message ?: "Could not save reminder status." }
                onFinished(opened)
            }
        }
    }

    fun markReminderConfirmed(id: String) {
        viewModelScope.launch {
            reminderMutex.withLock {
                runCatching { repo.confirmReminderSent(id) }
                    .onSuccess { if (it) message.value = "Marked as sent." }
                    .onFailure { error.value = it.message ?: "Could not update reminder." }
            }
        }
    }

    fun markReminderNotSent(id: String) {
        viewModelScope.launch {
            reminderMutex.withLock { runCatching { repo.updateReminderStatus(id, STATUS_NOT_SENT) } }
        }
    }

    fun markReminderFailed(
        id: String,
        reason: String?,
    ) {
        viewModelScope.launch {
            reminderMutex.withLock { runCatching { repo.updateReminderStatus(id, STATUS_FAILED, reason) } }
        }
    }

    fun markSent(customerNo: String) {
        viewModelScope.launch { repo.markSent(customerNo, System.currentTimeMillis()) }
    }

    fun addPayment(
        customerNo: String,
        customerName: String,
        amountPaise: Long,
        method: String,
        reference: String?,
        note: String?,
        paidAt: Long,
        onDone: (() -> Unit)? = null,
    ) {
        viewModelScope.launch {
            try {
                require(amountPaise > 0) { "Amount must be greater than zero." }
                val outcome =
                    repo.recordPayment(
                        PaymentEntity(
                            customerNo = customerNo,
                            customerName = customerName,
                            amountPaise = amountPaise,
                            paidAt = paidAt,
                            method = method.ifBlank { "Cash" },
                            reference = reference?.trim()?.takeIf { it.isNotBlank() },
                            note = note?.trim()?.takeIf { it.isNotBlank() },
                        ),
                    )
                message.value = describePaymentOutcome(customerName, outcome)
                onDone?.invoke()
            } catch (e: Exception) {
                error.value = e.message ?: "Could not save payment."
            }
        }
    }

    private fun describePaymentOutcome(
        customerName: String,
        outcome: PaymentOutcome,
    ): String =
        buildString {
            append("Payment saved for $customerName: ${MoneyFormat.inrExact(outcome.allocatedPaise)} allocated")
            if (outcome.unallocatedPaise > 0L) {
                append(", ${MoneyFormat.inrExact(outcome.unallocatedPaise)} unallocated (recorded as credit)")
            }
            append(". Remaining outstanding: ${MoneyFormat.inrExact(outcome.remainingOutstandingPaise)}.")
        }

    fun addPromise(
        customerNo: String,
        customerName: String,
        amountPaise: Long,
        dueDate: Long,
        remark: String?,
    ) {
        viewModelScope.launch {
            try {
                require(amountPaise > 0) { "Promise amount must be greater than zero." }
                repo
                    .addPromise(
                        PromiseEntity(
                            customerNo = customerNo,
                            customerName = customerName,
                            promisedAmountPaise = amountPaise,
                            dueDate = dueDate,
                            remark =
                                remark
                                    ?.trim()
                                    ?.takeIf {
                                        it.isNotBlank()
                                    },
                        ),
                    )
                message.value = "Promise saved for $customerName."
            } catch (e: Exception) {
                error.value = e.message ?: "Could not save promise."
            }
        }
    }

    fun updatePromiseStatus(
        id: Long,
        status: String,
        remark: String? = null,
    ) {
        viewModelScope.launch {
            runCatching { repo.updatePromiseStatus(id, status, remark) }.onFailure {
                error.value =
                    it.message ?: "Could not update promise."
            }
        }
    }

    fun loadLedger(customerNo: String) {
        viewModelScope.launch {
            runCatching { repo.customerLedger(customerNo) }.onSuccess { customerLedgerState.value = it }
        }
    }

    fun clearLedger() {
        customerLedgerState.value = null
    }

    fun reversePayment(
        id: Long,
        reason: String?,
    ) {
        viewModelScope.launch {
            runCatching { repo.reversePayment(id, reason) }
                .onSuccess { reversed ->
                    message.value = if (reversed) "Payment reversed. Outstanding balance restored." else "Payment was already reversed."
                }.onFailure { error.value = it.message ?: "Could not reverse payment." }
        }
    }

    fun exportBackup(
        uri: Uri,
        onDone: ((Int) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val count = repo.exportBackup(uri)
                message.value = "Backup saved ($count customers)."
                onDone?.invoke(count)
            } catch (
                e: Exception,
            ) {
                error.value = "Backup export failed: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    fun exportOverdueCsv(
        uri: Uri,
        onDone: (() -> Unit)? = null,
    ) {
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val csv = repo.exportOverdueCsv()
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination for export.")
                message.value = "Overdue report CSV exported."
                onDone?.invoke()
            } catch (e: Exception) {
                error.value = "Export failed: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    fun exportPaymentsCsv(
        uri: Uri,
        onDone: (() -> Unit)? = null,
    ) {
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val csv = repo.exportPaymentsCsv()
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination for export.")
                message.value = "Payments CSV exported."
                onDone?.invoke()
            } catch (e: Exception) {
                error.value = "Export failed: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    fun exportFullBackup(
        uri: Uri,
        onDone: (() -> Unit)? = null,
    ) {
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val json = repo.exportFullBackupJson()
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination for backup.")
                message.value = "Full backup exported (integrity checksum included)."
                onDone?.invoke()
            } catch (
                e: Exception,
            ) {
                error.value = "Full backup export failed: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    /** Reads and validates a backup file off the main thread, returning a summary for confirmation. */
    fun inspectBackup(
        uri: Uri,
        onResult: (BackupInspection) -> Unit,
    ) {
        viewModelScope.launch {
            val inspection =
                try {
                    val data = repo.inspectBackup(uri)
                    val parsed = data.parsed
                    BackupInspection(
                        isFullBackup = data.isFullBackup,
                        customers = parsed.savedCustomers.size,
                        snapshots = parsed.snapshots.size,
                        payments = parsed.payments.size,
                        promises = parsed.promises.size,
                        checksumVerified = parsed.checksumVerified,
                        version = parsed.version,
                    )
                } catch (e: Exception) {
                    BackupInspection(error = e.message ?: "Could not read backup file.")
                }
            if (inspection.error != null) error.value = "Backup import failed: ${inspection.error}"
            onResult(inspection)
        }
    }

    fun importBackup(
        uri: Uri,
        onDone: ((BackupInspection) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            loading.value = true
            error.value = null
            try {
                val text = repo.readBackupText(uri)
                if (repo.isFullBackupText(text)) {
                    val result = repo.restoreFullBackupFromText(text)
                    reportRows.value = runCatching { repo.latestRows() }.getOrDefault(emptyList())
                    val snap = runCatching { repo.latestSnapshot() }.getOrNull()
                    lastReportName.value = snap?.fileName
                    lastReportSavedAt.value = snap?.importedAt
                    message.value =
                        "Full backup restored (${result.customers} customers, " +
                        "${result.snapshots} snapshots, ${result.payments} payments, " +
                        "${result.promises} promises)."
                    onDone?.invoke(
                        BackupInspection(
                            isFullBackup = true,
                            customers = result.customers,
                            snapshots = result.snapshots,
                            payments = result.payments,
                        ),
                    )
                } else {
                    val count = repo.importCustomersFromBackupText(text)
                    message.value = "Numbers backup restored ($count customers)."
                    onDone?.invoke(BackupInspection(isFullBackup = false, customers = count))
                }
            } catch (e: Exception) {
                error.value = "Backup import failed: ${e.message ?: "unknown error"}"
            } finally {
                loading.value = false
            }
        }
    }

    fun clearLoadedReport() {
        viewModelScope.launch {
            runCatching { repo.clearLastReport() }
            reportRows.value = emptyList()
            lastReportName.value = null
            lastReportSavedAt.value = null
            message.value = "Loaded report cleared. Saved numbers/history are kept."
        }
    }

    companion object {
        const val STATUS_PREPARED = "PREPARED"
        const val STATUS_LAUNCHED = "WHATSAPP_LAUNCHED"
        const val STATUS_CONFIRMED = "USER_CONFIRMED_SENT"
        const val STATUS_NOT_SENT = "NOT_SENT"
        const val STATUS_FAILED = "FAILED_TO_LAUNCH"
    }
}
