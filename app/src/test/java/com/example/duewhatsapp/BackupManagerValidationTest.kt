package com.example.duewhatsapp

import com.example.duewhatsapp.data.db.PaymentAllocationEntity
import com.example.duewhatsapp.data.db.PaymentEntity
import com.example.duewhatsapp.data.db.PromiseEntity
import com.example.duewhatsapp.data.db.ReportRowEntity
import com.example.duewhatsapp.data.db.ReportSnapshotEntity
import com.example.duewhatsapp.data.db.SavedCustomer
import com.example.duewhatsapp.data.repo.BackupManager
import com.example.duewhatsapp.data.repo.FullBackup
import com.example.duewhatsapp.data.repo.ReportSnapshotWithRows
import com.google.gson.GsonBuilder
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerValidationTest {
    private val manager = BackupManager(mockk(relaxed = true))

    private fun customer(
        no: String = "C1",
        phone: String = "919876543210",
    ) = SavedCustomer(
        customerNo = no,
        customerName = "Acme",
        city = "BLR",
        asmName = "Ravi",
        phoneNumber = phone,
        lastSentTimestamp = null,
        followUpNote = null,
    )

    private fun row(
        no: String = "C1",
        aged: Long = 10_000,
        unaged: Long = 0,
    ) = ReportRowEntity(
        snapshotId = 1,
        asmName = "Ravi",
        customerNo = no,
        customerName = "Acme",
        city = "BLR",
        due0To15Paise = aged,
        due16To30Paise = 0,
        due31To45Paise = 0,
        due46To60Paise = 0,
        due61To90Paise = 0,
        dueAbove90Paise = 0,
        totalOutstandingPaise = aged + unaged,
        virtualAccountNo = "",
        bankIfsc = "",
        beneficiaryName = "",
        bankName = "",
        dueUnagedPaise = unaged,
    )

    private fun payment(
        id: Long = 5,
        amount: Long = 5_000,
        allocated: Long = 5_000,
    ) = PaymentEntity(
        id = id,
        customerNo = "C1",
        customerName = "Acme",
        amountPaise = amount,
        paidAt = 200,
        method = "Cash",
        snapshotId = 1,
        allocationPaise = allocated,
        unallocatedPaise = amount - allocated,
        createdAt = 200,
    )

    private fun fullBackup(
        customers: List<SavedCustomer> = listOf(customer()),
        rows: List<ReportRowEntity> = listOf(row()),
        payments: List<PaymentEntity> = listOf(payment()),
        allocations: List<PaymentAllocationEntity> =
            listOf(
                PaymentAllocationEntity(id = 1, paymentId = 5, customerNo = "C1", snapshotId = 1, allocatedPaise = 5_000, createdAt = 200),
            ),
        promises: List<PromiseEntity> =
            listOf(
                PromiseEntity(
                    id = 1,
                    customerNo = "C1",
                    customerName = "Acme",
                    promisedAmountPaise = 5_000,
                    dueDate = 300,
                    status = "OPEN",
                ),
            ),
    ) = FullBackup(
        version = 4,
        exportedAt = 1_000,
        savedCustomers = customers,
        snapshots =
            listOf(
                ReportSnapshotWithRows(
                    snapshot =
                        ReportSnapshotEntity(
                            id = 1,
                            fileName = "r.xlsx",
                            importedAt = 100,
                            rowCount = rows.size,
                            totalOutstandingPaise = rows.sumOf { it.totalOutstandingPaise },
                            totalOverduePaise = 0,
                        ),
                    rows = rows,
                ),
            ),
        payments = payments,
        allocations = allocations,
        promises = promises,
    )

    @Test
    fun exportFullJsonRoundTripsWithVerifiedChecksum() {
        val json = manager.exportFullJson(fullBackup())
        val parsed = manager.parseBackup(json)
        assertTrue(parsed.checksumVerified)
        assertEquals(4, parsed.version)
        assertEquals(1, parsed.savedCustomers.size)
        assertEquals(1, parsed.snapshots.size)
        assertEquals(1, parsed.snapshotRows.size)
        assertEquals(1, parsed.payments.size)
        assertEquals(1, parsed.allocations.size)
        assertEquals(1, parsed.promises.size)
        assertEquals(10_000, parsed.snapshotRows.single().totalOutstandingPaise)
        assertTrue(manager.isFullBackup(json))
    }

    @Test
    fun tamperedChecksumIsRejected() {
        val backup = fullBackup(customers = listOf(customer(phone = "919876543210")))
        val json = manager.exportFullJson(backup)
        val tampered = json.replace("919876543210", "919999999999")
        assertTrue(tampered != json)
        val ex = assertThrows(IllegalArgumentException::class.java) { manager.parseBackup(tampered) }
        assertTrue(ex.message!!.contains("checksum", ignoreCase = true))
    }

    @Test
    fun editedJsonWithoutChecksumStillParsesButIsNotVerified() {
        val json = manager.exportFullJson(fullBackup())
        val root =
            com.google.gson.JsonParser
                .parseString(json)
                .asJsonObject
        root.remove("checksum")
        val parsed = manager.parseBackup(root.toString())
        assertFalse(parsed.checksumVerified)
    }

    @Test
    fun invalidChecksumFormatMismatchIsRejected() {
        val json = manager.exportFullJson(fullBackup())
        val root =
            com.google.gson.JsonParser
                .parseString(json)
                .asJsonObject
        root.addProperty("checksum", "deadbeef")
        assertThrows(IllegalArgumentException::class.java) { manager.parseBackup(root.toString()) }
    }

    @Test
    fun unsupportedFutureVersionIsRejected() {
        val root =
            com.google.gson.JsonParser
                .parseString(manager.exportFullJson(fullBackup()))
                .asJsonObject
        root.addProperty("version", 99)
        root.remove("checksum")
        val ex = assertThrows(IllegalArgumentException::class.java) { manager.parseBackup(root.toString()) }
        assertTrue(ex.message!!.contains("version", ignoreCase = true))
    }

    @Test
    fun inconsistentSnapshotTotalIsRejected() {
        val badRow = row().copy(totalOutstandingPaise = 99_999)
        val ex =
            assertThrows(IllegalArgumentException::class.java) {
                manager.parseBackup(manager.exportFullJson(fullBackup(rows = listOf(badRow))))
            }
        assertTrue(ex.message!!.contains("inconsistent", ignoreCase = true))
    }

    @Test
    fun mixingAgedAndUnagedInOneRowIsRejected() {
        val mixed = row(aged = 10_000, unaged = 5_000)
        val ex =
            assertThrows(IllegalArgumentException::class.java) {
                manager.parseBackup(manager.exportFullJson(fullBackup(rows = listOf(mixed))))
            }
        assertTrue(ex.message!!.contains("mixes unaged", ignoreCase = true))
    }

    @Test
    fun negativeBalancesAndPaymentWithInvalidAllocationAreRejected() {
        val negative = row().copy(due0To15Paise = -1)
        assertThrows(IllegalArgumentException::class.java) {
            manager.parseBackup(manager.exportFullJson(fullBackup(rows = listOf(negative))))
        }
        val badPayment = payment(amount = 5_000, allocated = 6_000)
        assertThrows(IllegalArgumentException::class.java) {
            manager.parseBackup(manager.exportFullJson(fullBackup(payments = listOf(badPayment))))
        }
        val zeroPayment = payment(amount = 0, allocated = 0)
        assertThrows(IllegalArgumentException::class.java) {
            manager.parseBackup(manager.exportFullJson(fullBackup(payments = listOf(zeroPayment))))
        }
    }

    @Test
    fun duplicatePaymentIdsAreRejected() {
        val dup = listOf(payment(id = 5), payment(id = 6).copy(id = 5, createdAt = 300, paidAt = 300))
        val ex =
            assertThrows(IllegalArgumentException::class.java) {
                manager.parseBackup(manager.exportFullJson(fullBackup(payments = dup)))
            }
        assertTrue(ex.message!!.contains("duplicate payment ids", ignoreCase = true))
    }

    @Test
    fun unknownPromiseStatusIsRejected() {
        val bad =
            PromiseEntity(id = 1, customerNo = "C1", customerName = "Acme", promisedAmountPaise = 5_000, dueDate = 300, status = "MAYBE")
        val ex =
            assertThrows(IllegalArgumentException::class.java) {
                manager.parseBackup(manager.exportFullJson(fullBackup(promises = listOf(bad))))
            }
        assertTrue(ex.message!!.contains("promise status", ignoreCase = true))
    }

    @Test
    fun legacyCustomerArrayStillParsesAndSanitizesPhone() {
        val text =
            """
            [{"customerNo":"C1","customerName":"Acme","city":"BLR","asmName":"Ravi",
              "phoneNumber":"+91 98765 43210","lastSentTimestamp":null,"followUpNote":null}]
            """.trimIndent()
        val parsed = manager.parseBackup(text)
        assertEquals(1, parsed.savedCustomers.size)
        assertEquals("919876543210", parsed.savedCustomers.single().phoneNumber)
        assertFalse(manager.isFullBackup(text))
        assertFalse(parsed.checksumVerified)
    }

    @Test
    fun overlongPhoneAndEmptyBackupAndMalformedJsonAreRejected() {
        val badPhone = """[{"customerNo":"C1","customerName":"Acme","city":"BLR","asmName":"Ravi","phoneNumber":"1234567890123456"}]"""
        assertThrows(IllegalArgumentException::class.java) { manager.parseBackup(badPhone) }
        assertThrows(IllegalArgumentException::class.java) { manager.parseBackup("") }
        assertThrows(IllegalArgumentException::class.java) { manager.parseBackup("not json") }
        assertThrows(IllegalArgumentException::class.java) { manager.parseBackup("{}") }
        assertThrows(IllegalArgumentException::class.java) { manager.parseBackup("[]") }
    }

    @Test
    fun fullBackupDetectionDistinguishesObjectFromArray() {
        assertTrue(manager.isFullBackup("""{"version":4,"savedCustomers":[]}"""))
        assertTrue(manager.isFullBackup("""{"snapshots":[]}"""))
        assertFalse(manager.isFullBackup("""[{"customerNo":"C1"}]"""))
        assertFalse(manager.isFullBackup("not json"))
    }

    @Test
    fun exportedJsonIsDeterministicAndChecksumCoversAllPayload() {
        val backup = fullBackup()
        val first = manager.exportFullJson(backup)
        val second = manager.exportFullJson(backup)
        assertEquals(first, second)
        val root =
            com.google.gson.JsonParser
                .parseString(first)
                .asJsonObject
        assertEquals("4", root.get("version").asJsonPrimitive.asString)
        val checksum = root.get("checksum").asString
        assertEquals(64, checksum.length)
        assertTrue(checksum.matches(Regex("[0-9a-f]{64}")))
        val payload = root.deepCopy().also { it.remove("checksum") }
        assertEquals(checksum, BackupManager.sha256Hex(GsonBuilder().setPrettyPrinting().create().toJson(payload)))
    }
}
