package com.example.duewhatsapp.data.repo

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.duewhatsapp.data.db.AppDatabase
import com.example.duewhatsapp.data.db.ImportHistoryEntity
import com.example.duewhatsapp.data.db.MessageTemplateEntity
import com.example.duewhatsapp.data.db.PaymentAllocationEntity
import com.example.duewhatsapp.data.db.PaymentEntity
import com.example.duewhatsapp.data.db.PromiseEntity
import com.example.duewhatsapp.data.db.ReminderEventEntity
import com.example.duewhatsapp.data.db.ReportRowEntity
import com.example.duewhatsapp.data.db.ReportSnapshotEntity
import com.example.duewhatsapp.data.db.SavedCustomer
import com.example.duewhatsapp.data.model.CustomerRow
import com.example.duewhatsapp.util.ExcelColumnMapping
import com.example.duewhatsapp.util.ExcelImportPreview
import com.example.duewhatsapp.util.ExcelParser
import com.example.duewhatsapp.util.ExcelWorkbookInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class CustomerRepository(
    context: Context,
    private val db: AppDatabase = AppDatabase.get(context),
) {
    private val dao = db.savedCustomerDao()
    private val reportDao = db.reportDao()
    private val paymentDao = db.paymentDao()
    private val reminderDao = db.reminderDao()
    private val importHistoryDao = db.importHistoryDao()
    private val templateDao = db.messageTemplateDao()
    private val promiseDao = db.promiseDao()
    private val backupManager = BackupManager(context)
    private val reportCache = ReportCache(context)
    private val appContext = context.applicationContext

    fun observeSaved(): Flow<List<SavedCustomer>> = dao.observeAll()

    fun observeLatestReportRows(): Flow<List<ReportRowEntity>> = reportDao.observeLatestRows()

    fun observeSnapshots(): Flow<List<ReportSnapshotEntity>> = reportDao.observeSnapshots()

    fun observePayments(): Flow<List<PaymentEntity>> = paymentDao.observeAll()

    fun observeAllocations(): Flow<List<PaymentAllocationEntity>> = paymentDao.observeAllocations()

    fun observeReminderEvents(): Flow<List<ReminderEventEntity>> = reminderDao.observeAll()

    fun observeImportHistory(): Flow<List<ImportHistoryEntity>> = importHistoryDao.observeAll()

    fun observeTemplates(): Flow<List<MessageTemplateEntity>> = templateDao.observeAll()

    fun observePromises(): Flow<List<PromiseEntity>> = promiseDao.observeAll()

    suspend fun getSaved(): List<SavedCustomer> = dao.getAll()

    suspend fun upsertSaved(customer: SavedCustomer) = dao.upsert(customer)

    suspend fun deleteSaved(customerNo: String) = dao.deleteById(customerNo)

    suspend fun markSent(
        customerNo: String,
        timestamp: Long,
    ) = dao.markSent(customerNo, timestamp)

    suspend fun inspectExcel(
        uri: Uri,
        fallbackName: String?,
    ): ExcelWorkbookInfo =
        withContext(Dispatchers.IO) {
            ExcelParser.inspectFromUri(appContext, uri, fallbackName)
        }

    suspend fun parseExcelPreview(uri: Uri): ExcelImportPreview =
        withContext(Dispatchers.IO) {
            ExcelParser.parsePreviewFromUri(appContext, uri)
        }

    suspend fun parseExcelPreview(
        uri: Uri,
        sheetIndex: Int,
        mapping: ExcelColumnMapping?,
        headerRowIndex: Int,
        fallbackName: String?,
        workbookInfo: ExcelWorkbookInfo?,
    ): ExcelImportPreview =
        withContext(Dispatchers.IO) {
            ExcelParser.parsePreviewFromUri(
                context = appContext,
                uri = uri,
                sheetIndex = sheetIndex,
                mapping = mapping,
                headerRowIndex = headerRowIndex,
                fallbackName = fallbackName,
                workbookInfo = workbookInfo,
            )
        }

    suspend fun commitImportedReport(preview: ExcelImportPreview): Pair<Long, Long> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val totalOutstanding = preview.rows.sumOf { it.totalOutstandingPaise }
            val totalOverdue = preview.rows.sumOf { it.overdue31PlusPaise }
            val snapshot =
                ReportSnapshotEntity(
                    fileName = preview.fileName,
                    importedAt = now,
                    rowCount = preview.rows.size,
                    totalOutstandingPaise = totalOutstanding,
                    totalOverduePaise = totalOverdue,
                )
            val snapshotId =
                db.withTransaction {
                    val id = reportDao.insertSnapshot(snapshot)
                    reportDao.insertRows(preview.rows.map { it.toEntity(id) })
                    importHistoryDao.insert(
                        ImportHistoryEntity(
                            fileName = preview.fileName,
                            importedAt = now,
                            sheetName = preview.sheetName,
                            rowCount = preview.totalRowsRead,
                            importedCount = preview.rows.size,
                            duplicateCount = preview.duplicateCustomerNos,
                            invalidCount =
                                preview.issues.count {
                                    it.message.startsWith("Invalid amount") ||
                                        it.message.startsWith("Missing customer number")
                                },
                            warningCount = preview.issues.size,
                            totalOutstandingPaise = totalOutstanding,
                            summary =
                                buildString {
                                    append("Imported ${preview.rows.size} customers")
                                    if (preview.duplicateCustomerNos >
                                        0
                                    ) {
                                        append(", merged ${preview.duplicateCustomerNos} duplicate code(s)")
                                    }
                                    val invalid =
                                        preview.issues.count {
                                            it.message.startsWith("Invalid amount") ||
                                                it.message.startsWith("Missing customer number")
                                        }
                                    if (invalid > 0) append(", skipped $invalid invalid row(s)")
                                },
                        ),
                    )
                    id
                }
            reportCache.save(preview.fileName, preview.rows, snapshotId)
            snapshotId to now
        }

    suspend fun loadLastReport(): CachedReport? = withContext(Dispatchers.IO) { reportCache.load() }

    suspend fun clearLastReport() = withContext(Dispatchers.IO) { reportCache.clear() }

    suspend fun latestRows(): List<CustomerRow> = withContext(Dispatchers.IO) { reportDao.latestRows().map { it.toModel() } }

    suspend fun rowsForSnapshot(snapshotId: Long): List<CustomerRow> =
        withContext(Dispatchers.IO) {
            reportDao.rowsForSnapshot(snapshotId).map { it.toModel() }
        }

    suspend fun snapshotById(id: Long): ReportSnapshotEntity? = withContext(Dispatchers.IO) { reportDao.snapshotById(id) }

    suspend fun latestSnapshot(): ReportSnapshotEntity? = withContext(Dispatchers.IO) { reportDao.latestSnapshot() }

    suspend fun listSnapshots(): List<ReportSnapshotEntity> = withContext(Dispatchers.IO) { reportDao.listSnapshots() }

    /**
     * Records a payment and allocates it against the REMAINING balance of the latest report.
     * Allocation = min(amount, max(billed - alreadyActiveAllocations, 0)). Excess is preserved
     * as unallocated (advance/credit) and never discarded. Atomic Room transaction.
     */
    suspend fun recordPayment(payment: PaymentEntity): PaymentOutcome =
        withContext(Dispatchers.IO) {
            require(payment.customerNo.isNotBlank()) { "Customer number is required." }
            require(payment.amountPaise > 0L) { "Payment amount must be greater than zero." }
            db.withTransaction {
                val dup = paymentDao.countPossibleDuplicate(payment.customerNo, payment.amountPaise, payment.paidAt)
                require(dup == 0) { "Possible duplicate payment detected for same customer/amount/time." }
                val latest = reportDao.latestSnapshot()
                val billed = latest?.let { reportDao.rowForCustomer(it.id, payment.customerNo)?.totalOutstandingPaise } ?: 0L
                val alreadyAllocated =
                    if (latest != null) {
                        paymentDao.activeAllocatedForSnapshot(payment.customerNo, latest.id)
                    } else {
                        0L
                    }
                val outcome = PaymentAllocator.allocate(payment.amountPaise, billed, alreadyAllocated)
                val paymentId =
                    paymentDao.insert(
                        payment.copy(
                            snapshotId = latest?.id,
                            allocationPaise = outcome.allocatedPaise,
                            unallocatedPaise = outcome.unallocatedPaise,
                        ),
                    )
                if (outcome.allocatedPaise > 0L) {
                    paymentDao.insertAllocation(
                        PaymentAllocationEntity(
                            paymentId = paymentId,
                            customerNo = payment.customerNo,
                            snapshotId = latest?.id,
                            allocatedPaise = outcome.allocatedPaise,
                        ),
                    )
                }
                PaymentOutcome(
                    paymentId = paymentId,
                    allocatedPaise = outcome.allocatedPaise,
                    unallocatedPaise = outcome.unallocatedPaise,
                    remainingOutstandingPaise = PaymentAllocator.remainingOutstanding(billed, alreadyAllocated + outcome.allocatedPaise),
                )
            }
        }

    /** Reverses a payment (idempotent). Payment row is preserved for audit; allocation excluded. */
    suspend fun reversePayment(
        id: Long,
        reason: String?,
    ): Boolean =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val payment = paymentDao.getById(id) ?: error("Payment not found.")
                if (payment.reversedAt != null) return@withTransaction false
                val at = System.currentTimeMillis()
                val cleanReason = reason?.trim()?.takeIf { it.isNotBlank() }
                val updated = paymentDao.markReversedIfActive(id, at, cleanReason)
                paymentDao.markAllocationsReversed(id, at, cleanReason)
                updated > 0
            }
        }

    /**
     * Repairs legacy over-allocation (e.g. v2.7 consecutive payments bug): if active allocations
     * for a customer/snapshot exceed the billed amount, the excess is trimmed from the newest
     * allocations (LIFO) and moved to unallocated on the corresponding payment. Totals paid stay
     * intact; no money is discarded. Returns number of allocation rows adjusted.
     */
    suspend fun repairOverAllocations(): Int =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                var repaired = 0
                for (group in paymentDao.overAllocatedGroups()) {
                    var excess = group.allocatedTotal - group.billedPaise
                    if (excess <= 0L) continue
                    val allocations = paymentDao.activeAllocationsForCustomerSnapshotDesc(group.customerNo, group.snapshotId)
                    for (allocation in allocations) {
                        if (excess <= 0L) break
                        val cut = minOf(allocation.allocatedPaise, excess)
                        if (cut <= 0L) continue
                        paymentDao.updateAllocationAmount(allocation.id, allocation.allocatedPaise - cut)
                        val payment = paymentDao.getById(allocation.paymentId)
                        if (payment != null) {
                            val newAllocated = (payment.allocationPaise - cut).coerceAtLeast(0L)
                            val newUnallocated = (payment.amountPaise - newAllocated).coerceAtLeast(0L)
                            paymentDao.updatePaymentAllocation(payment.id, newAllocated, newUnallocated)
                        }
                        excess -= cut
                        repaired++
                    }
                }
                repaired
            }
        }

    suspend fun paymentsForCustomer(customerNo: String): List<PaymentEntity> =
        withContext(Dispatchers.IO) {
            paymentDao.listForCustomer(customerNo)
        }

    /**
     * Allocation-aware reconciliation for one customer against the latest report.
     * Balance = latest billed - payments allocated to that snapshot (not reversed), never negative.
     */
    suspend fun customerLedger(customerNo: String): CustomerLedger =
        withContext(Dispatchers.IO) {
            val latest = reportDao.latestSnapshot()
            val billed = latest?.let { reportDao.rowForCustomer(it.id, customerNo)?.totalOutstandingPaise } ?: 0L
            val collectedLatest =
                if (latest != null) {
                    paymentDao.activeAllocatedForSnapshot(customerNo, latest.id)
                } else {
                    0L
                }
            val activeAllocations = paymentDao.activeAllocationsForCustomer(customerNo)
            val totalCollected = activeAllocations.sumOf { it.allocatedPaise }
            val payments = paymentDao.listForCustomer(customerNo)
            val activePayments = payments.filter { it.reversedAt == null }
            CustomerLedger(
                customerNo = customerNo,
                billedPaise = billed,
                collectedAgainstLatestPaise = collectedLatest,
                totalCollectedPaise = totalCollected,
                balancePaise = PaymentAllocator.remainingOutstanding(billed, collectedLatest),
                payments = payments,
                promises = promiseDao.listForCustomer(customerNo),
                totalReceivedPaise = activePayments.sumOf { it.amountPaise },
                unallocatedCreditPaise = activePayments.sumOf { (it.amountPaise - it.allocationPaise).coerceAtLeast(0L) },
            )
        }

    suspend fun saveReminderEvent(event: ReminderEventEntity) = withContext(Dispatchers.IO) { reminderDao.upsert(event) }

    suspend fun updateReminderStatus(
        id: String,
        status: String,
        note: String? = null,
    ) = withContext(Dispatchers.IO) {
        reminderDao.updateStatus(id, status, System.currentTimeMillis(), note)
    }

    /** Atomically confirms a WhatsApp reminder as sent by the user and stamps the customer. */
    suspend fun confirmReminderSent(id: String): Boolean =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val event = reminderDao.getById(id) ?: return@withTransaction false
                if (event.status == "USER_CONFIRMED_SENT") return@withTransaction true
                val now = System.currentTimeMillis()
                reminderDao.updateStatus(id, "USER_CONFIRMED_SENT", now, event.note)
                dao.markSent(event.customerNo, now)
                true
            }
        }

    suspend fun latestLaunchedReminder(): ReminderEventEntity? = withContext(Dispatchers.IO) { reminderDao.latestLaunched() }

    suspend fun getReminderById(id: String): ReminderEventEntity? = withContext(Dispatchers.IO) { reminderDao.getById(id) }

    suspend fun getTemplate(key: String): MessageTemplateEntity? = withContext(Dispatchers.IO) { templateDao.get(key) }

    suspend fun upsertTemplate(entity: MessageTemplateEntity) = withContext(Dispatchers.IO) { templateDao.upsert(entity) }

    suspend fun addPromise(entity: PromiseEntity): Long = withContext(Dispatchers.IO) { promiseDao.insert(entity) }

    suspend fun updatePromiseStatus(
        id: Long,
        status: String,
        remark: String?,
    ) = withContext(Dispatchers.IO) {
        promiseDao.updateStatus(id, status, System.currentTimeMillis(), remark)
    }

    suspend fun exportBackup(uri: Uri): Int =
        withContext(Dispatchers.IO) {
            val all = dao.getAll()
            backupManager.exportToUri(uri, all)
            all.size
        }

    suspend fun exportFullBackupJson(): String =
        withContext(Dispatchers.IO) {
            val snaps = reportDao.listSnapshots().map { s -> ReportSnapshotWithRows(s, reportDao.rowsForSnapshot(s.id)) }
            backupManager.exportFullJson(
                FullBackup(
                    version = BackupManager.CURRENT_BACKUP_VERSION,
                    exportedAt = System.currentTimeMillis(),
                    savedCustomers = dao.getAll(),
                    snapshots = snaps,
                    payments = paymentDao.listAll(),
                    allocations = paymentDao.listAllocations(),
                    reminders = reminderDao.listAll(),
                    templates = templateDao.getAll(),
                    promises = promiseDao.listAll(),
                    importHistory = importHistoryDao.listAll(),
                ),
            )
        }

    /** Reads and validates a backup file (size-limited) and returns its text. */
    suspend fun readBackupText(uri: Uri): String = withContext(Dispatchers.IO) { backupManager.readBackupText(uri) }

    fun isFullBackupText(text: String): Boolean = backupManager.isFullBackup(text)

    /** Size-limited, validated backup inspection used to confirm a restore before mutating data. */
    suspend fun inspectBackup(uri: Uri): BackupInspectionData =
        withContext(Dispatchers.IO) {
            val text = backupManager.readBackupText(uri)
            val isFull = backupManager.isFullBackup(text)
            val parsed = backupManager.parseBackup(text)
            BackupInspectionData(isFullBackup = isFull, parsed = parsed)
        }

    suspend fun restoreFullBackup(uri: Uri): RestoreResult =
        withContext(Dispatchers.IO) {
            restoreFullBackupFromText(backupManager.readBackupText(uri))
        }

    suspend fun exportOverdueCsv(): String =
        withContext(Dispatchers.IO) {
            val latest = reportDao.latestSnapshot()
            val collectedByCustomer =
                if (latest != null) {
                    paymentDao
                        .listAllocations()
                        .filter { it.reversedAt == null && it.snapshotId == latest.id }
                        .groupBy { it.customerNo }
                        .mapValues { (_, rows) -> rows.sumOf { it.allocatedPaise } }
                } else {
                    emptyMap()
                }
            val rows =
                latestRows()
                    .map { it.withCollected(collectedByCustomer[it.customerNo] ?: 0L) }
                    .filter { it.totalOutstandingPaise > 0L }
            val sb = StringBuilder()
            sb.appendLine(
                "customer_no,customer_name,city,asm,not_due_0_30_paise,overdue_31_plus_paise," +
                    "above_90_paise,total_outstanding_paise,not_due_0_30_inr,overdue_31_plus_inr," +
                    "above_90_inr,total_outstanding_inr,unaged_paise",
            )
            rows.forEach { r ->
                fun esc(v: String?): String = "\"" + (v ?: "").replace("\"", "\"\"") + "\""

                fun inr(p: Long) =
                    com.example.duewhatsapp.data.money.MoneyFormat
                        .inr(p)
                sb.appendLine(
                    listOf(
                        esc(r.customerNo),
                        esc(r.customerName),
                        esc(r.city),
                        esc(r.asmName),
                        r.notDue0To30Paise.toString(),
                        r.overdue31PlusPaise.toString(),
                        r.dueAbove90Paise.toString(),
                        r.totalOutstandingPaise.toString(),
                        esc(inr(r.notDue0To30Paise)),
                        esc(inr(r.overdue31PlusPaise)),
                        esc(inr(r.dueAbove90Paise)),
                        esc(inr(r.totalOutstandingPaise)),
                        r.dueUnagedPaise.toString(),
                    ).joinToString(","),
                )
            }
            sb.toString()
        }

    suspend fun exportPaymentsCsv(): String =
        withContext(Dispatchers.IO) {
            val payments = paymentDao.listAll()
            val sb = StringBuilder()
            sb.appendLine(
                "customer_no,customer_name,amount_paise,amount_inr,method,reference,note,paid_at," +
                    "reversed_at,reverse_reason,allocated_paise,unallocated_paise",
            )
            payments.forEach { p ->
                fun esc(v: String?): String = "\"" + (v ?: "").replace("\"", "\"\"") + "\""
                val inr =
                    com.example.duewhatsapp.data.money.MoneyFormat
                        .inr(p.amountPaise)
                sb.appendLine(
                    listOf(
                        esc(p.customerNo),
                        esc(p.customerName),
                        p.amountPaise.toString(),
                        esc(inr),
                        esc(p.method),
                        esc(p.reference),
                        esc(p.note),
                        p.paidAt.toString(),
                        (p.reversedAt ?: "").toString(),
                        esc(p.reversalReason),
                        p.allocationPaise.toString(),
                        p.unallocatedPaise.toString(),
                    ).joinToString(","),
                )
            }
            sb.toString()
        }

    /**
     * Restores a full backup atomically. Parsing/validation happens before the transaction and
     * the transaction uses DML deletes (not clearAllTables), so any failure rolls back and the
     * existing database is preserved.
     */
    suspend fun restoreFullBackupFromText(text: String): RestoreResult =
        withContext(Dispatchers.IO) {
            val parsed = backupManager.parseBackup(text)
            db.withTransaction {
                paymentDao.deleteAllAllocations()
                paymentDao.deleteAll()
                reportDao.deleteAllRows()
                reportDao.deleteAllSnapshots()
                reminderDao.deleteAll()
                importHistoryDao.deleteAll()
                templateDao.deleteAll()
                promiseDao.deleteAll()
                dao.deleteAll()

                if (parsed.savedCustomers.isNotEmpty()) dao.insertAll(parsed.savedCustomers)
                val snapshotIdMap = mutableMapOf<Long, Long>()
                parsed.snapshots.sortedBy { it.importedAt }.forEach { snap ->
                    val oldId = snap.id
                    val newId = reportDao.insertSnapshot(snap.copy(id = 0))
                    snapshotIdMap[oldId] = newId
                    val rows = parsed.snapshotRows.filter { it.snapshotId == oldId }.map { it.copy(id = 0, snapshotId = newId) }
                    if (rows.isNotEmpty()) reportDao.insertRows(rows)
                }
                val paymentIdMap = mutableMapOf<Long, Long>()
                parsed.payments.sortedBy { it.createdAt }.forEach { p ->
                    val old = p.id
                    val newId = paymentDao.insert(p.copy(id = 0, snapshotId = p.snapshotId?.let { snapshotIdMap[it] }))
                    paymentIdMap[old] = newId
                }
                // Allocation rows are unique per payment (enforced by DB index).
                parsed.allocations.distinctBy { it.paymentId }.forEach { a ->
                    val pid = paymentIdMap[a.paymentId] ?: return@forEach
                    paymentDao.insertAllocation(a.copy(id = 0, paymentId = pid, snapshotId = a.snapshotId?.let { snapshotIdMap[it] }))
                }
                parsed.reminders.forEach { reminderDao.upsert(it) }
                parsed.templates.forEach { templateDao.upsert(it) }
                parsed.importHistory.forEach { importHistoryDao.insert(it.copy(id = 0)) }
                parsed.promises.forEach { promiseDao.insert(it.copy(id = 0)) }
            }
            RestoreResult(
                customers = parsed.savedCustomers.size,
                snapshots = parsed.snapshots.size,
                payments = parsed.payments.size,
                reminders = parsed.reminders.size,
                promises = parsed.promises.size,
            )
        }

    suspend fun importCustomersFromBackupText(text: String): Int =
        withContext(Dispatchers.IO) {
            val parsed = backupManager.parseBackup(text)
            val imported = parsed.savedCustomers
            if (imported.isNotEmpty()) {
                db.withTransaction {
                    val existing = dao.getAll().associateBy { it.customerNo }
                    val merged =
                        imported.map { inc ->
                            val ex = existing[inc.customerNo]
                            if (ex !=
                                null
                            ) {
                                inc.copy(
                                    lastSentTimestamp = inc.lastSentTimestamp ?: ex.lastSentTimestamp,
                                    followUpNote =
                                        inc.followUpNote ?: ex.followUpNote,
                                )
                            } else {
                                inc
                            }
                        }
                    dao.insertAll(merged)
                }
            }
            imported.size
        }

    suspend fun compareSnapshots(
        olderId: Long,
        newerId: Long,
    ): SnapshotComparison? =
        withContext(Dispatchers.IO) {
            val older = reportDao.snapshotById(olderId) ?: return@withContext null
            val newer = reportDao.snapshotById(newerId) ?: return@withContext null
            val oldRows = reportDao.rowsForSnapshot(olderId).associateBy { it.customerNo }
            val newRows = reportDao.rowsForSnapshot(newerId).associateBy { it.customerNo }
            val keys = (oldRows.keys + newRows.keys)
            var increased = 0
            var decreased = 0
            var newCount = 0
            var removed = 0
            val changes = mutableListOf<CustomerBalanceChange>()
            for (k in keys) {
                val o = oldRows[k]
                val n = newRows[k]
                val prev = o?.totalOutstandingPaise ?: 0L
                val cur = n?.totalOutstandingPaise ?: 0L
                val delta = cur - prev
                if (o == null) newCount++
                if (n == null) removed++
                if (delta > 0) increased++
                if (delta < 0) decreased++
                if (delta != 0L || o == null || n == null) {
                    changes += CustomerBalanceChange(k, n?.customerName ?: o?.customerName ?: k, prev, cur, delta)
                }
            }
            SnapshotComparison(
                older = older,
                newer = newer,
                previousOutstandingPaise = older.totalOutstandingPaise,
                currentOutstandingPaise = newer.totalOutstandingPaise,
                deltaPaise = newer.totalOutstandingPaise - older.totalOutstandingPaise,
                newCustomers = newCount,
                removedCustomers = removed,
                increased = increased,
                decreased = decreased,
                changes = changes.sortedByDescending { kotlin.math.abs(it.deltaPaise) }.take(50),
            )
        }

    suspend fun validateBackup(text: String): Int = withContext(Dispatchers.IO) { backupManager.validateBackupText(text) }
}

data class PaymentOutcome(
    val paymentId: Long,
    val allocatedPaise: Long,
    val unallocatedPaise: Long,
    val remainingOutstandingPaise: Long,
)

data class RestoreResult(
    val customers: Int,
    val snapshots: Int,
    val payments: Int,
    val reminders: Int,
    val promises: Int,
)

data class CustomerLedger(
    val customerNo: String,
    val billedPaise: Long,
    val collectedAgainstLatestPaise: Long,
    val totalCollectedPaise: Long,
    val balancePaise: Long,
    val payments: List<PaymentEntity> = emptyList(),
    val promises: List<PromiseEntity> = emptyList(),
    val totalReceivedPaise: Long = totalCollectedPaise,
    val unallocatedCreditPaise: Long = 0L,
)

data class SnapshotComparison(
    val older: ReportSnapshotEntity,
    val newer: ReportSnapshotEntity,
    val previousOutstandingPaise: Long,
    val currentOutstandingPaise: Long,
    val deltaPaise: Long,
    val newCustomers: Int,
    val removedCustomers: Int,
    val increased: Int,
    val decreased: Int,
    val changes: List<CustomerBalanceChange> = emptyList(),
)

data class CustomerBalanceChange(
    val customerNo: String,
    val customerName: String,
    val previousPaise: Long,
    val currentPaise: Long,
    val deltaPaise: Long,
)

fun CustomerRow.toEntity(snapshotId: Long) =
    ReportRowEntity(
        snapshotId = snapshotId,
        asmName = asmName,
        customerNo = customerNo,
        customerName = customerName,
        city = city,
        due0To15Paise = due0To15Paise,
        due16To30Paise = due16To30Paise,
        due31To45Paise = due31To45Paise,
        due46To60Paise = due46To60Paise,
        due61To90Paise = due61To90Paise,
        dueAbove90Paise = dueAbove90Paise,
        totalOutstandingPaise = totalOutstandingPaise,
        virtualAccountNo = virtualAccountNo,
        bankIfsc = bankIfsc,
        beneficiaryName = beneficiaryName,
        bankName = bankName,
        dueUnagedPaise = dueUnagedPaise,
    )

fun ReportRowEntity.toModel() =
    CustomerRow(
        asmName = asmName,
        customerNo = customerNo,
        customerName = customerName,
        city = city,
        due0To15Paise = due0To15Paise,
        due16To30Paise = due16To30Paise,
        due31To45Paise = due31To45Paise,
        due46To60Paise = due46To60Paise,
        due61To90Paise = due61To90Paise,
        dueAbove90Paise = dueAbove90Paise,
        virtualAccountNo = virtualAccountNo,
        bankIfsc = bankIfsc,
        beneficiaryName = beneficiaryName,
        bankName = bankName,
        dueUnagedPaise = dueUnagedPaise,
    )

data class ReportSnapshotWithRows(
    val snapshot: ReportSnapshotEntity,
    val rows: List<ReportRowEntity>,
)

data class FullBackup(
    val version: Int,
    val exportedAt: Long,
    val savedCustomers: List<SavedCustomer>,
    val snapshots: List<ReportSnapshotWithRows> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val allocations: List<PaymentAllocationEntity> = emptyList(),
    val reminders: List<ReminderEventEntity> = emptyList(),
    val templates: List<MessageTemplateEntity> = emptyList(),
    val promises: List<PromiseEntity> = emptyList(),
    val importHistory: List<ImportHistoryEntity> = emptyList(),
    val checksum: String? = null,
)

data class BackupInspectionData(
    val isFullBackup: Boolean,
    val parsed: ParsedBackup,
)
