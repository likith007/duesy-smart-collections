package com.example.duewhatsapp

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.duewhatsapp.data.db.AppDatabase
import com.example.duewhatsapp.data.db.MessageTemplateEntity
import com.example.duewhatsapp.data.db.PaymentAllocationEntity
import com.example.duewhatsapp.data.db.PaymentEntity
import com.example.duewhatsapp.data.db.PromiseEntity
import com.example.duewhatsapp.data.db.ReminderEventEntity
import com.example.duewhatsapp.data.db.SavedCustomer
import com.example.duewhatsapp.data.model.CustomerRow
import com.example.duewhatsapp.data.repo.BackupManager
import com.example.duewhatsapp.data.repo.CustomerRepository
import com.example.duewhatsapp.data.repo.FullBackup
import com.example.duewhatsapp.util.ExcelColumnMapping
import com.example.duewhatsapp.util.ExcelImportPreview
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@ConscryptMode(ConscryptMode.Mode.OFF)
class CustomerRepositoryDbTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: CustomerRepository

    @Before
    fun setUp() {
        // Robolectric's native SQLite runtime ships Linux glibc binaries and cannot load on
        // Termux/Android bionic. These DB tests execute in CI (Ubuntu x86_64); local Termux
        // runs skip them while pure-JVM allocation/domain tests still cover the rules.
        assumeFalse(
            "Robolectric native SQLite is not supported on Termux/Android hosts",
            isAndroidHost(),
        )
        context = ApplicationProvider.getApplicationContext()
        db =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        repo = CustomerRepository(context, db)
    }

    private fun isAndroidHost(): Boolean = File("/system/build.prop").exists() || System.getenv("TERMUX_VERSION") != null

    @After
    fun tearDown() {
        if (::db.isInitialized) db.close()
    }

    private fun row(
        no: String,
        name: String = "Customer $no",
        d0: Long = 0,
        d16: Long = 0,
        d31: Long = 0,
        d46: Long = 0,
        d61: Long = 0,
        d90: Long = 0,
        unaged: Long = 0,
    ) = CustomerRow(
        asmName = "Ravi",
        customerNo = no,
        customerName = name,
        city = "BLR",
        due0To15Paise = d0,
        due16To30Paise = d16,
        due31To45Paise = d31,
        due46To60Paise = d46,
        due61To90Paise = d61,
        dueAbove90Paise = d90,
        virtualAccountNo = "VA$no",
        bankIfsc = "IFSC0001",
        beneficiaryName = name,
        bankName = "Bank",
        dueUnagedPaise = unaged,
    )

    private fun preview(rows: List<CustomerRow>) =
        ExcelImportPreview(
            fileName = "report.xlsx",
            sheetName = "Sheet1",
            mapping = ExcelColumnMapping(customerNo = 0, customerName = 1),
            rows = rows,
            issues = emptyList(),
            totalRowsRead = rows.size,
            duplicateCustomerNos = 0,
        )

    private suspend fun commitReport(
        rows: List<CustomerRow>,
        fileName: String = "report.xlsx",
    ) {
        repo.commitImportedReport(preview(rows).copy(fileName = fileName))
    }

    private fun payment(
        no: String,
        amount: Long,
        paidAt: Long,
        method: String = "Cash",
    ) = PaymentEntity(
        customerNo = no,
        customerName = "Customer $no",
        amountPaise = amount,
        paidAt = paidAt,
        method = method,
        reference = null,
        note = null,
    )

    @Test
    fun consecutivePaymentsAllocateAgainstRemainingBalanceNotRawBilled() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 100_000)))

            val p1 = repo.recordPayment(payment("C1", 30_000, 1_000))
            assertEquals(30_000, p1.allocatedPaise)
            assertEquals(0, p1.unallocatedPaise)
            assertEquals(70_000, p1.remainingOutstandingPaise)

            val p2 = repo.recordPayment(payment("C1", 50_000, 2_000))
            assertEquals(50_000, p2.allocatedPaise)
            assertEquals(0, p2.unallocatedPaise)
            assertEquals(20_000, p2.remainingOutstandingPaise)

            val p3 = repo.recordPayment(payment("C1", 40_000, 3_000))
            assertEquals(20_000, p3.allocatedPaise)
            assertEquals(20_000, p3.unallocatedPaise)
            assertEquals(0, p3.remainingOutstandingPaise)

            val ledger = repo.customerLedger("C1")
            assertEquals(100_000, ledger.billedPaise)
            assertEquals(100_000, ledger.collectedAgainstLatestPaise)
            assertEquals(0, ledger.balancePaise)
            assertEquals(120_000, ledger.totalReceivedPaise)
            assertEquals(20_000, ledger.unallocatedCreditPaise)
            assertEquals(3, ledger.payments.size)

            val activeAllocations = db.paymentDao().listAllocations().filter { it.reversedAt == null }
            assertEquals(3, activeAllocations.size)
            assertEquals(100_000, activeAllocations.sumOf { it.allocatedPaise })
            val stored = db.paymentDao().listAll().associateBy { it.id }
            assertEquals(20_000, stored.getValue(p3.paymentId).allocationPaise)
            assertEquals(20_000, stored.getValue(p3.paymentId).unallocatedPaise)
        }

    @Test
    fun overpaymentIsPreservedAsCreditAndBalanceNeverGoesNegative() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d31 = 50_000)))
            val first = repo.recordPayment(payment("C1", 80_000, 1_000))
            assertEquals(50_000, first.allocatedPaise)
            assertEquals(30_000, first.unallocatedPaise)
            assertEquals(0, first.remainingOutstandingPaise)

            val second = repo.recordPayment(payment("C1", 10_000, 2_000))
            assertEquals(0, second.allocatedPaise)
            assertEquals(10_000, second.unallocatedPaise)

            val ledger = repo.customerLedger("C1")
            assertEquals(50_000, ledger.billedPaise)
            assertEquals(50_000, ledger.collectedAgainstLatestPaise)
            assertEquals(0, ledger.balancePaise)
            assertEquals(90_000, ledger.totalReceivedPaise)
            assertEquals(40_000, ledger.unallocatedCreditPaise)
            // Only the first payment produced an active allocation row.
            assertEquals(1, db.paymentDao().listAllocations().count { it.reversedAt == null })
            // The full ledger can never go below zero.
            assertTrue(ledger.balancePaise >= 0L)
        }

    @Test
    fun paymentWithoutAnyImportedReportIsRecordedAsFullCredit() =
        runBlocking {
            val out = repo.recordPayment(payment("C9", 25_000, 1_000))
            assertEquals(0, out.allocatedPaise)
            assertEquals(25_000, out.unallocatedPaise)
            assertEquals(0, out.remainingOutstandingPaise)
            val ledger = repo.customerLedger("C9")
            assertEquals(0, ledger.billedPaise)
            assertEquals(0, ledger.balancePaise)
            assertEquals(25_000, ledger.totalReceivedPaise)
            assertEquals(25_000, ledger.unallocatedCreditPaise)
        }

    @Test
    fun duplicatePaymentWithinSameTimestampIsRejectedAtomically() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 50_000)))
            repo.recordPayment(payment("C1", 10_000, 555_000))
            val ex =
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { repo.recordPayment(payment("C1", 10_000, 555_000)) }
                }
            assertTrue(ex.message!!.contains("duplicate", ignoreCase = true))
            assertEquals(1, db.paymentDao().listAll().size)
            assertEquals(1, db.paymentDao().listAllocations().size)
            assertEquals(10_000, repo.customerLedger("C1").collectedAgainstLatestPaise)
        }

    @Test
    fun reversalIsIdempotentAndRestoresOutstandingBalance() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 90_000)))
            val paid = repo.recordPayment(payment("C1", 40_000, 1_000))
            assertEquals(40_000, paid.allocatedPaise)
            assertEquals(50_000, repo.customerLedger("C1").balancePaise)

            assertTrue(repo.reversePayment(paid.paymentId, "entered by mistake"))
            val afterReverse = db.paymentDao().getById(paid.paymentId)!!
            val reversedAt = afterReverse.reversedAt
            assertNotNull(reversedAt)
            assertEquals("entered by mistake", afterReverse.reversalReason)
            assertTrue(db.paymentDao().allocationsForPayment(paid.paymentId).all { it.reversedAt != null })

            // Reversal keeps the row for audit but excludes it from balances and totals.
            assertTrue(db.paymentDao().listAll().any { it.id == paid.paymentId })
            var ledger = repo.customerLedger("C1")
            assertEquals(90_000, ledger.balancePaise)
            assertEquals(0, ledger.collectedAgainstLatestPaise)
            assertEquals(0, ledger.totalReceivedPaise)

            // Reversing the same payment again is a no-op (idempotent).
            assertFalse(repo.reversePayment(paid.paymentId, "second attempt"))
            assertEquals(reversedAt, db.paymentDao().getById(paid.paymentId)!!.reversedAt)

            // A fresh payment allocates against the restored balance.
            val replacement = repo.recordPayment(payment("C1", 40_000, 2_000))
            assertEquals(40_000, replacement.allocatedPaise)
            ledger = repo.customerLedger("C1")
            assertEquals(50_000, ledger.balancePaise)
            assertEquals(40_000, ledger.totalReceivedPaise)
        }

    @Test
    fun repairOverAllocationsTrimsNewestFirstAndPreservesReceivedMoney() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 60_000)))
            val latest = db.reportDao().latestSnapshot()!!
            // Simulate legacy v2.7 bug: both payments were allocated against the raw billed amount.
            val p1 =
                db.paymentDao().insert(
                    payment(
                        "C1",
                        50_000,
                        1_000,
                    ).copy(snapshotId = latest.id, allocationPaise = 50_000, unallocatedPaise = 0, createdAt = 1_000),
                )
            val p2 =
                db.paymentDao().insert(
                    payment(
                        "C1",
                        40_000,
                        2_000,
                    ).copy(snapshotId = latest.id, allocationPaise = 40_000, unallocatedPaise = 0, createdAt = 2_000),
                )
            db.paymentDao().insertAllocation(
                PaymentAllocationEntity(
                    paymentId = p1,
                    customerNo = "C1",
                    snapshotId = latest.id,
                    allocatedPaise = 50_000,
                    createdAt = 1_000,
                ),
            )
            db.paymentDao().insertAllocation(
                PaymentAllocationEntity(
                    paymentId = p2,
                    customerNo = "C1",
                    snapshotId = latest.id,
                    allocatedPaise = 40_000,
                    createdAt = 2_000,
                ),
            )
            assertEquals(90_000, db.paymentDao().activeAllocatedForSnapshot("C1", latest.id))

            val repaired = repo.repairOverAllocations()
            assertEquals(1, repaired)
            assertEquals(0, repo.repairOverAllocations()) // idempotent

            // Newest allocation trimmed by the 30_000 excess; excess moved to unallocated credit.
            assertEquals(50_000, db.paymentDao().getById(p1)!!.allocationPaise)
            assertEquals(0, db.paymentDao().getById(p1)!!.unallocatedPaise)
            assertEquals(10_000, db.paymentDao().getById(p2)!!.allocationPaise)
            assertEquals(30_000, db.paymentDao().getById(p2)!!.unallocatedPaise)
            assertEquals(60_000, db.paymentDao().activeAllocatedForSnapshot("C1", latest.id))

            val ledger = repo.customerLedger("C1")
            assertEquals(0, ledger.balancePaise)
            assertEquals(60_000, ledger.collectedAgainstLatestPaise)
            assertEquals(90_000, ledger.totalReceivedPaise)
            assertEquals(30_000, ledger.unallocatedCreditPaise)
        }

    @Test
    fun reminderConfirmationIsAtomicAndStampsCustomerLastSent() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 10_000)))
            val saved = SavedCustomer("C1", "Acme", "BLR", "Ravi", "919876543210")
            repo.upsertSaved(saved)
            val now = System.currentTimeMillis()
            repo.saveReminderEvent(
                ReminderEventEntity(
                    id = "attempt-1",
                    customerNo = "C1",
                    customerName = "Acme",
                    phoneNumber = "919876543210",
                    amountPaise = 10_000,
                    bucket = "NOT_DUE_0_30",
                    status = "PREPARED",
                    message = "hello",
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            assertEquals("PREPARED", repo.getReminderById("attempt-1")!!.status)
            assertNull(repo.latestLaunchedReminder())

            repo.updateReminderStatus("attempt-1", "WHATSAPP_LAUNCHED")
            assertEquals("attempt-1", repo.latestLaunchedReminder()!!.id)
            // Launching WhatsApp alone must not stamp the customer as sent.
            assertNull(repo.getSaved().single().lastSentTimestamp)

            assertTrue(repo.confirmReminderSent("attempt-1"))
            val confirmed = repo.getReminderById("attempt-1")!!
            assertEquals("USER_CONFIRMED_SENT", confirmed.status)
            val stamp = repo.getSaved().single().lastSentTimestamp
            assertNotNull(stamp)
            assertTrue(stamp!! > 0L)
            assertNull(repo.latestLaunchedReminder())

            // Idempotent: confirming again neither fails nor changes status/timestamp.
            assertTrue(repo.confirmReminderSent("attempt-1"))
            assertEquals(stamp, repo.getSaved().single().lastSentTimestamp)
            assertEquals("USER_CONFIRMED_SENT", repo.getReminderById("attempt-1")!!.status)

            // Unknown attempts are reported as not confirmed.
            assertFalse(repo.confirmReminderSent("missing"))
        }

    @Test
    fun csvExportsUseNetBalancesAfterAllocationsAndExposeUnagedColumn() =
        runBlocking {
            commitReport(
                listOf(
                    row("C1", "Aged Co", d0 = 10_000, d31 = 20_000),
                    row("C2", "Unaged Co", unaged = 15_000),
                ),
            )
            repo.recordPayment(payment("C1", 25_000, 1_000))
            repo.recordPayment(payment("C2", 5_000, 2_000))

            val overdueCsv = repo.exportOverdueCsv()
            val lines = overdueCsv.trim().lines()
            assertTrue(lines.first().contains("unaged_paise"))
            assertEquals(3, lines.size)
            val c1 = lines.first { it.startsWith("\"C1\"") }
            assertTrue(c1.contains("5000,\"₹50\"") || c1.contains(",5000,"))
            assertTrue(c1.endsWith(",0")) // no unaged amount for aged customer
            val c2 = lines.first { it.startsWith("\"C2\"") }
            assertTrue(c2.contains("10000"))
            assertTrue(c2.endsWith(",10000")) // unaged_paise reflects net unaged balance

            val paymentsCsv = repo.exportPaymentsCsv()
            val payLines = paymentsCsv.trim().lines()
            assertTrue(payLines.first().contains("allocated_paise,unallocated_paise"))
            assertTrue(payLines.any { it.contains("\"C1\"") && it.contains(",25000,0") })
            assertTrue(payLines.any { it.contains("\"C2\"") && it.contains(",5000,0") })
        }

    @Test
    fun unagedOnlyBalanceAllocatesPaymentsWithoutBecomingOverdue() =
        runBlocking {
            commitReport(listOf(row("C2", "Unaged Co", unaged = 20_000)))
            val raw = repo.latestRows().single()
            assertFalse(raw.hasOverdue())
            assertFalse(raw.hasAbove90())
            assertEquals(0, raw.overdue31PlusPaise)
            assertEquals(20_000, raw.totalOutstandingPaise)

            val first = repo.recordPayment(payment("C2", 12_000, 1_000))
            assertEquals(12_000, first.allocatedPaise)
            assertEquals(8_000, first.remainingOutstandingPaise)
            val net = raw.withCollected(first.allocatedPaise)
            assertEquals(8_000, net.dueUnagedPaise)
            assertEquals(0, net.overdue31PlusPaise)
            assertFalse(net.hasOverdue())

            val second = repo.recordPayment(payment("C2", 10_000, 2_000))
            assertEquals(8_000, second.allocatedPaise)
            assertEquals(2_000, second.unallocatedPaise)
            assertEquals(0, second.remainingOutstandingPaise)
            val ledger = repo.customerLedger("C2")
            assertEquals(0, ledger.balancePaise)
            assertEquals(2_000, ledger.unallocatedCreditPaise)
        }

    @Test
    fun newReportSnapshotStartsFreshCollectionWhilePreservingPaymentHistory() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 50_000)), fileName = "old.xlsx")
            val oldPayment = repo.recordPayment(payment("C1", 20_000, 1_000))
            assertEquals(20_000, oldPayment.allocatedPaise)
            Thread.sleep(5)
            commitReport(listOf(row("C1", "Acme", d0 = 60_000)), fileName = "new.xlsx")

            val ledger = repo.customerLedger("C1")
            assertEquals(60_000, ledger.billedPaise)
            assertEquals(0, ledger.collectedAgainstLatestPaise)
            assertEquals(60_000, ledger.balancePaise)
            assertEquals(20_000, ledger.totalCollectedPaise)
            assertEquals(20_000, ledger.totalReceivedPaise)

            val newPayment = repo.recordPayment(payment("C1", 25_000, 2_000))
            assertEquals(25_000, newPayment.allocatedPaise) // not reduced by old snapshot's allocation
            assertEquals(35_000, newPayment.remainingOutstandingPaise)
        }

    @Test
    fun fullBackupRoundTripRestoresAllDataAndIsAtomicOnFailure() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 30_000), row("C2", "Unaged Co", unaged = 20_000)))
            repo.upsertSaved(SavedCustomer("C1", "Acme", "BLR", "Ravi", "919876543210", lastSentTimestamp = 1234L, followUpNote = "call"))
            val paid = repo.recordPayment(payment("C1", 10_000, 1_000))
            repo.addPromise(
                PromiseEntity(
                    customerNo = "C2",
                    customerName = "Unaged Co",
                    promisedAmountPaise = 20_000,
                    dueDate = 99_000,
                    status = "OPEN",
                    remark = "friday",
                ),
            )
            db.messageTemplateDao().upsert(
                MessageTemplateEntity(key = "general", title = "General", body = "Hello {{name}}", updatedAt = 1),
            )
            val reminder =
                ReminderEventEntity(
                    id = "r1",
                    customerNo = "C1",
                    customerName = "Acme",
                    phoneNumber = "919876543210",
                    amountPaise = 30_000,
                    bucket = "NOT_DUE_0_30",
                    status = "USER_CONFIRMED_SENT",
                    message = "hi",
                    createdAt = 100,
                    updatedAt = 200,
                )
            repo.saveReminderEvent(reminder)

            val backupJson = repo.exportFullBackupJson()
            val parsed = BackupManager(context).parseBackup(backupJson)
            assertTrue(parsed.checksumVerified)
            assertEquals(BackupManager.CURRENT_BACKUP_VERSION, parsed.version)

            // Mutate current data after backup.
            repo.recordPayment(payment("C2", 5_000, 2_000))
            repo.deleteSaved("C1")
            commitReport(listOf(row("C3", "Later Co", d0 = 99_000)), fileName = "later.xlsx")
            Thread.sleep(5)

            val result = repo.restoreFullBackupFromText(backupJson)
            assertEquals(1, result.customers)
            assertEquals(1, result.snapshots)
            assertEquals(1, result.payments)
            assertEquals(1, result.reminders)
            assertEquals(1, result.promises)

            assertEquals(listOf("C1"), repo.getSaved().map { it.customerNo })
            assertEquals("919876543210", repo.getSaved().single().phoneNumber)
            assertEquals(1, repo.listSnapshots().size)
            assertEquals(2, repo.latestRows().size)
            assertEquals(listOf("C1", "C2"), repo.latestRows().map { it.customerNo }.sorted())
            assertEquals(1, db.paymentDao().listAll().size)
            assertEquals(1, db.paymentDao().listAllocations().size)
            assertEquals("general", db.messageTemplateDao().get("general")!!.key)
            val restoredLedger = repo.customerLedger("C1")
            assertEquals(10_000, restoredLedger.collectedAgainstLatestPaise)
            assertEquals(20_000, restoredLedger.balancePaise)
            assertEquals(
                "friday",
                repo
                    .customerLedger("C2")
                    .promises
                    .single()
                    .remark,
            )
            assertEquals("USER_CONFIRMED_SENT", repo.getReminderById("r1")!!.status)

            // A corrupt backup must not mutate existing data.
            val before = repo.latestRows().map { it.customerNo to it.totalOutstandingPaise }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repo.restoreFullBackupFromText(backupJson.replace("\"Acme\"", "\"Evil\"")) }
            }
            assertEquals(before, repo.latestRows().map { it.customerNo to it.totalOutstandingPaise })
            assertEquals(1, repo.getSaved().size)
            assertEquals(1, db.paymentDao().listAll().size)
        }

    @Test
    fun fullBackupWithOnlySavedCustomersCanBeRestored() =
        runBlocking {
            commitReport(listOf(row("C1", "Acme", d0 = 5_000)))
            val backup =
                BackupManager(context).exportFullJson(
                    FullBackup(
                        version = 4,
                        exportedAt = 1_000,
                        savedCustomers = listOf(SavedCustomer("C9", "Only Saved", "Pune", "Asha", "919800000009")),
                    ),
                )
            val result = repo.restoreFullBackupFromText(backup)
            assertEquals(1, result.customers)
            assertEquals(0, result.snapshots)
            assertEquals(listOf("C9"), repo.getSaved().map { it.customerNo })
            assertTrue(repo.latestRows().isEmpty())
        }

    @Test
    fun numbersImportMergesWithoutClobberingExistingSentTimestamps() =
        runBlocking {
            repo.upsertSaved(SavedCustomer("C1", "Acme", "BLR", "Ravi", "919800000001", lastSentTimestamp = 777L, followUpNote = "keep"))
            val text =
                """
                [{"customerNo":"C1","customerName":"Acme","city":"BLR","asmName":"Ravi",
                  "phoneNumber":"+91 98000 00002","lastSentTimestamp":null,"followUpNote":null},
                 {"customerNo":"C2","customerName":"Beta","city":"Pune","asmName":"Asha",
                  "phoneNumber":"919800000003","lastSentTimestamp":50}]
                """.trimIndent()
            val count = repo.importCustomersFromBackupText(text)
            assertEquals(2, count)
            val saved = repo.getSaved().associateBy { it.customerNo }
            assertEquals(2, saved.size)
            assertEquals("919800000002", saved.getValue("C1").phoneNumber)
            assertEquals(777L, saved.getValue("C1").lastSentTimestamp)
            assertEquals("keep", saved.getValue("C1").followUpNote)
            assertEquals(50L, saved.getValue("C2").lastSentTimestamp)
        }

    @Test
    fun migration3To4AddsUnagedColumnCollapsesDuplicateAllocationsAndEnforcesUniqueness() {
        val name = "duesy_migration_test_${System.nanoTime()}.db"
        context.deleteDatabase(name)
        val helper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(context)
                    .name(name)
                    .callback(
                        object : SupportSQLiteOpenHelper.Callback(3) {
                            override fun onCreate(db: SupportSQLiteDatabase) {
                                db.execSQL(
                                    """
                                    CREATE TABLE report_rows (
                                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                        snapshotId INTEGER NOT NULL,
                                        asmName TEXT NOT NULL,
                                        customerNo TEXT NOT NULL,
                                        customerName TEXT NOT NULL,
                                        city TEXT NOT NULL,
                                        due0To15Paise INTEGER NOT NULL,
                                        due16To30Paise INTEGER NOT NULL,
                                        due31To45Paise INTEGER NOT NULL,
                                        due46To60Paise INTEGER NOT NULL,
                                        due61To90Paise INTEGER NOT NULL,
                                        dueAbove90Paise INTEGER NOT NULL,
                                        totalOutstandingPaise INTEGER NOT NULL,
                                        virtualAccountNo TEXT NOT NULL,
                                        bankIfsc TEXT NOT NULL,
                                        beneficiaryName TEXT NOT NULL,
                                        bankName TEXT NOT NULL
                                    )
                                    """.trimIndent(),
                                )
                                db.execSQL(
                                    """
                                    CREATE TABLE payment_allocations (
                                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                        paymentId INTEGER NOT NULL,
                                        customerNo TEXT NOT NULL,
                                        snapshotId INTEGER,
                                        allocatedPaise INTEGER NOT NULL,
                                        createdAt INTEGER NOT NULL,
                                        reversedAt INTEGER,
                                        reversalReason TEXT
                                    )
                                    """.trimIndent(),
                                )
                                db.execSQL("CREATE INDEX index_payment_allocations_paymentId ON payment_allocations (paymentId)")
                                db.execSQL(
                                    "INSERT INTO report_rows(snapshotId,asmName,customerNo,customerName,city," +
                                        "due0To15Paise,due16To30Paise,due31To45Paise,due46To60Paise,due61To90Paise," +
                                        "dueAbove90Paise,totalOutstandingPaise,virtualAccountNo,bankIfsc," +
                                        "beneficiaryName,bankName) " +
                                        "VALUES (1,'Ravi','C1','Acme','BLR',1000,0,0,0,0,0,1000,'','','','')",
                                )
                                db.execSQL(
                                    "INSERT INTO payment_allocations(paymentId,customerNo,snapshotId," +
                                        "allocatedPaise,createdAt) VALUES (5,'C1',1,500,10)",
                                )
                                db.execSQL(
                                    "INSERT INTO payment_allocations(paymentId,customerNo,snapshotId," +
                                        "allocatedPaise,createdAt) VALUES (5,'C1',1,500,11)",
                                )
                                db.execSQL(
                                    "INSERT INTO payment_allocations(paymentId,customerNo,snapshotId," +
                                        "allocatedPaise,createdAt) VALUES (6,'C1',1,400,12)",
                                )
                            }

                            override fun onUpgrade(
                                db: SupportSQLiteDatabase,
                                oldVersion: Int,
                                newVersion: Int,
                            ) = Unit
                        },
                    ).build(),
            )
        try {
            val db = helper.writableDatabase
            AppDatabase.MIGRATION_3_4.migrate(db)

            db.query("SELECT dueUnagedPaise, totalOutstandingPaise FROM report_rows WHERE customerNo='C1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0L, c.getLong(0)) // existing rows default to no unaged amount
                assertEquals(1000L, c.getLong(1))
            }
            db.query("SELECT paymentId, allocatedPaise, id FROM payment_allocations ORDER BY paymentId").use { c ->
                assertEquals(2, c.count)
                assertTrue(c.moveToFirst())
                assertEquals(5L, c.getLong(0))
                assertEquals(500L, c.getLong(1))
                val keptId = c.getLong(2)
                assertTrue(c.moveToNext())
                assertEquals(6L, c.getLong(0))
                assertEquals(400L, c.getLong(1))
                // Duplicate row for payment 5 was collapsed by keeping the earliest id.
                assertEquals(1L, keptId)
            }

            // Unique index now rejects duplicate payment allocations.
            var failed = false
            try {
                db.execSQL(
                    "INSERT INTO payment_allocations(paymentId,customerNo,snapshotId," +
                        "allocatedPaise,createdAt) VALUES (5,'C1',1,1,99)",
                )
            } catch (e: android.database.sqlite.SQLiteConstraintException) {
                failed = true
            }
            assertTrue("duplicate paymentId must be rejected by unique index", failed)
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }
}
