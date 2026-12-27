package com.example.duewhatsapp.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedCustomerDao {
    @Query("SELECT * FROM saved_customers ORDER BY customerName COLLATE NOCASE, customerNo")
    fun observeAll(): Flow<List<SavedCustomer>>

    @Query("SELECT * FROM saved_customers")
    suspend fun getAll(): List<SavedCustomer>

    @Query("SELECT * FROM saved_customers WHERE customerNo = :customerNo LIMIT 1")
    suspend fun getById(customerNo: String): SavedCustomer?

    @Upsert
    suspend fun upsert(customer: SavedCustomer)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(customers: List<SavedCustomer>)

    @Query("DELETE FROM saved_customers WHERE customerNo = :customerNo")
    suspend fun deleteById(customerNo: String)

    @Query("UPDATE saved_customers SET lastSentTimestamp = :ts WHERE customerNo = :customerNo")
    suspend fun markSent(
        customerNo: String,
        ts: Long,
    )

    @Query("UPDATE saved_customers SET followUpNote = :note WHERE customerNo = :customerNo")
    suspend fun updateNote(
        customerNo: String,
        note: String?,
    )

    @Query("DELETE FROM saved_customers")
    suspend fun deleteAll()
}

@Dao
interface ReportDao {
    @Insert
    suspend fun insertSnapshot(snapshot: ReportSnapshotEntity): Long

    @Insert
    suspend fun insertRows(rows: List<ReportRowEntity>)

    @Query("SELECT * FROM report_snapshots ORDER BY importedAt DESC")
    fun observeSnapshots(): Flow<List<ReportSnapshotEntity>>

    @Query("SELECT * FROM report_snapshots ORDER BY importedAt DESC")
    suspend fun listSnapshots(): List<ReportSnapshotEntity>

    @Query("SELECT * FROM report_snapshots ORDER BY importedAt DESC LIMIT 1")
    suspend fun latestSnapshot(): ReportSnapshotEntity?

    @Query("SELECT * FROM report_snapshots WHERE id = :id LIMIT 1")
    suspend fun snapshotById(id: Long): ReportSnapshotEntity?

    @Query("SELECT * FROM report_rows WHERE snapshotId = :snapshotId ORDER BY customerName COLLATE NOCASE, customerNo")
    suspend fun rowsForSnapshot(snapshotId: Long): List<ReportRowEntity>

    @Query("SELECT * FROM report_rows WHERE snapshotId = :snapshotId ORDER BY customerName COLLATE NOCASE, customerNo")
    fun observeRowsForSnapshot(snapshotId: Long): Flow<List<ReportRowEntity>>

    @Query(
        "SELECT * FROM report_rows WHERE snapshotId = " +
            "(SELECT id FROM report_snapshots ORDER BY importedAt DESC LIMIT 1) " +
            "ORDER BY customerName COLLATE NOCASE, customerNo",
    )
    fun observeLatestRows(): Flow<List<ReportRowEntity>>

    @Query(
        "SELECT * FROM report_rows WHERE snapshotId = " +
            "(SELECT id FROM report_snapshots ORDER BY importedAt DESC LIMIT 1) " +
            "ORDER BY customerName COLLATE NOCASE, customerNo",
    )
    suspend fun latestRows(): List<ReportRowEntity>

    @Query("SELECT * FROM report_rows WHERE snapshotId = :snapshotId AND customerNo = :customerNo LIMIT 1")
    suspend fun rowForCustomer(
        snapshotId: Long,
        customerNo: String,
    ): ReportRowEntity?

    @Query("DELETE FROM report_rows WHERE snapshotId = :snapshotId")
    suspend fun deleteRowsForSnapshot(snapshotId: Long)

    @Query("DELETE FROM report_snapshots WHERE id = :snapshotId")
    suspend fun deleteSnapshot(snapshotId: Long)

    @Query("DELETE FROM report_rows")
    suspend fun deleteAllRows()

    @Query("DELETE FROM report_snapshots")
    suspend fun deleteAllSnapshots()
}

@Dao
interface PaymentDao {
    @Insert
    suspend fun insert(payment: PaymentEntity): Long

    @Insert
    suspend fun insertAllocation(allocation: PaymentAllocationEntity): Long

    @Query("SELECT * FROM payments ORDER BY paidAt DESC, id DESC")
    fun observeAll(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments ORDER BY paidAt DESC, id DESC")
    suspend fun listAll(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE customerNo = :customerNo ORDER BY paidAt DESC, id DESC")
    fun observeForCustomer(customerNo: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE customerNo = :customerNo ORDER BY paidAt DESC, id DESC")
    suspend fun listForCustomer(customerNo: String): List<PaymentEntity>

    @Query("SELECT * FROM payment_allocations WHERE paymentId = :paymentId ORDER BY id DESC")
    suspend fun allocationsForPayment(paymentId: Long): List<PaymentAllocationEntity>

    @Query("SELECT * FROM payment_allocations WHERE customerNo = :customerNo AND snapshotId = :snapshotId AND reversedAt IS NULL")
    suspend fun allocationsForCustomerSnapshot(
        customerNo: String,
        snapshotId: Long,
    ): List<PaymentAllocationEntity>

    @Query("SELECT * FROM payment_allocations WHERE customerNo = :customerNo AND reversedAt IS NULL")
    suspend fun activeAllocationsForCustomer(customerNo: String): List<PaymentAllocationEntity>

    @Query("SELECT * FROM payment_allocations ORDER BY id DESC")
    suspend fun listAllocations(): List<PaymentAllocationEntity>

    @Query("SELECT * FROM payment_allocations ORDER BY id DESC")
    fun observeAllocations(): Flow<List<PaymentAllocationEntity>>

    @Query("SELECT * FROM payments WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PaymentEntity?

    @Query("UPDATE payments SET reversedAt = :at, reversalReason = :reason WHERE id = :id AND reversedAt IS NULL")
    suspend fun markReversed(
        id: Long,
        at: Long,
        reason: String?,
    )

    @Query("UPDATE payment_allocations SET reversedAt=:at, reversalReason=:reason WHERE paymentId=:paymentId AND reversedAt IS NULL")
    suspend fun markAllocationsReversed(
        paymentId: Long,
        at: Long,
        reason: String?,
    )

    @Query(
        "SELECT COUNT(*) FROM payments WHERE customerNo=:customerNo AND amountPaise=:amountPaise AND paidAt=:paidAt AND reversedAt IS NULL",
    )
    suspend fun countPossibleDuplicate(
        customerNo: String,
        amountPaise: Long,
        paidAt: Long,
    ): Int

    @Query("UPDATE payments SET reversedAt = :at, reversalReason = :reason WHERE id = :id AND reversedAt IS NULL")
    suspend fun markReversedIfActive(
        id: Long,
        at: Long,
        reason: String?,
    ): Int

    @Query(
        "SELECT COALESCE(SUM(allocatedPaise), 0) FROM payment_allocations " +
            "WHERE customerNo = :customerNo AND snapshotId = :snapshotId AND reversedAt IS NULL",
    )
    suspend fun activeAllocatedForSnapshot(
        customerNo: String,
        snapshotId: Long,
    ): Long

    @Query("SELECT * FROM payment_allocations WHERE paymentId = :paymentId AND reversedAt IS NULL LIMIT 1")
    suspend fun activeAllocationForPayment(paymentId: Long): PaymentAllocationEntity?

    @Query(
        "SELECT * FROM payment_allocations WHERE customerNo = :customerNo AND snapshotId = :snapshotId " +
            "AND reversedAt IS NULL ORDER BY id DESC",
    )
    suspend fun activeAllocationsForCustomerSnapshotDesc(
        customerNo: String,
        snapshotId: Long,
    ): List<PaymentAllocationEntity>

    @Query("UPDATE payment_allocations SET allocatedPaise = :allocatedPaise WHERE id = :id")
    suspend fun updateAllocationAmount(
        id: Long,
        allocatedPaise: Long,
    )

    @Query("UPDATE payments SET allocationPaise = :allocatedPaise, unallocatedPaise = :unallocatedPaise WHERE id = :id")
    suspend fun updatePaymentAllocation(
        id: Long,
        allocatedPaise: Long,
        unallocatedPaise: Long,
    )

    @Query(
        """
        SELECT a.customerNo AS customerNo, a.snapshotId AS snapshotId,
               SUM(a.allocatedPaise) AS allocatedTotal,
               COALESCE(r.totalOutstandingPaise, 0) AS billedPaise
        FROM payment_allocations a
        LEFT JOIN report_rows r ON r.snapshotId = a.snapshotId AND r.customerNo = a.customerNo
        WHERE a.reversedAt IS NULL AND a.snapshotId IS NOT NULL
        GROUP BY a.customerNo, a.snapshotId
        HAVING SUM(a.allocatedPaise) > COALESCE(r.totalOutstandingPaise, 0)
        """,
    )
    suspend fun overAllocatedGroups(): List<OverAllocatedGroup>

    @Query("DELETE FROM payment_allocations")
    suspend fun deleteAllAllocations()

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}

data class OverAllocatedGroup(
    val customerNo: String,
    val snapshotId: Long,
    val allocatedTotal: Long,
    val billedPaise: Long,
)

@Dao
interface ReminderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: ReminderEventEntity)

    @Query("SELECT * FROM reminder_events ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ReminderEventEntity>>

    @Query("SELECT * FROM reminder_events ORDER BY createdAt DESC")
    suspend fun listAll(): List<ReminderEventEntity>

    @Query("SELECT * FROM reminder_events WHERE customerNo = :customerNo ORDER BY createdAt DESC")
    fun observeForCustomer(customerNo: String): Flow<List<ReminderEventEntity>>

    @Query("SELECT * FROM reminder_events WHERE status = 'WHATSAPP_LAUNCHED' ORDER BY updatedAt DESC, createdAt DESC LIMIT 1")
    suspend fun latestLaunched(): ReminderEventEntity?

    @Query("SELECT * FROM reminder_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReminderEventEntity?

    @Query("UPDATE reminder_events SET status=:status, updatedAt=:updatedAt, note=:note WHERE id=:id")
    suspend fun updateStatus(
        id: String,
        status: String,
        updatedAt: Long,
        note: String? = null,
    )

    @Query("DELETE FROM reminder_events")
    suspend fun deleteAll()
}

@Dao
interface ImportHistoryDao {
    @Insert
    suspend fun insert(item: ImportHistoryEntity)

    @Query("SELECT * FROM import_history ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<ImportHistoryEntity>>

    @Query("SELECT * FROM import_history ORDER BY importedAt DESC")
    suspend fun listAll(): List<ImportHistoryEntity>

    @Query("DELETE FROM import_history")
    suspend fun deleteAll()
}

@Dao
interface MessageTemplateDao {
    @Query("SELECT * FROM message_templates WHERE key = :key LIMIT 1")
    suspend fun get(key: String): MessageTemplateEntity?

    @Query("SELECT * FROM message_templates")
    suspend fun getAll(): List<MessageTemplateEntity>

    @Upsert
    suspend fun upsert(entity: MessageTemplateEntity)

    @Query("SELECT * FROM message_templates ORDER BY key")
    fun observeAll(): Flow<List<MessageTemplateEntity>>

    @Query("DELETE FROM message_templates")
    suspend fun deleteAll()
}

@Dao
interface PromiseDao {
    @Insert
    suspend fun insert(entity: PromiseEntity): Long

    @Query("SELECT * FROM promises ORDER BY dueDate ASC, createdAt DESC")
    fun observeAll(): Flow<List<PromiseEntity>>

    @Query("SELECT * FROM promises ORDER BY dueDate ASC, createdAt DESC")
    suspend fun listAll(): List<PromiseEntity>

    @Query("SELECT * FROM promises WHERE customerNo = :customerNo ORDER BY dueDate DESC, createdAt DESC")
    fun observeForCustomer(customerNo: String): Flow<List<PromiseEntity>>

    @Query("SELECT * FROM promises WHERE customerNo = :customerNo ORDER BY dueDate DESC, createdAt DESC")
    suspend fun listForCustomer(customerNo: String): List<PromiseEntity>

    @Query("UPDATE promises SET status=:status, updatedAt=:updatedAt, remark=:remark WHERE id=:id")
    suspend fun updateStatus(
        id: Long,
        status: String,
        updatedAt: Long,
        remark: String?,
    )

    @Query("DELETE FROM promises")
    suspend fun deleteAll()
}
