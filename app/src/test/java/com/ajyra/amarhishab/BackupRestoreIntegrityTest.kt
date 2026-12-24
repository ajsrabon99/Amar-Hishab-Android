package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.service.DataBackupService
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRestoreIntegrityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun buildZipFromEntries(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun periodJson(
        id: String,
        workspace: String = "PERSONAL",
        periodKey: String = "2026-11",
        startDate: String = "$periodKey-01",
        endDate: String? = null,
        status: String = AccountingPeriodEntity.STATUS_ACTIVE,
        lastEval: String = periodKey,
        continuedMonths: Int = 0,
        previousPeriodId: String? = null,
        cfStatus: String = AccountingPeriodEntity.CF_NONE,
        cfAmount: Double = 0.0,
        cfVariance: Double = 0.0,
        archOpening: Double = 0.0,
        archIncome: Double = 0.0,
        archExpense: Double = 0.0,
        archBalance: Double = 0.0,
        walletSnapshotJson: String? = null,
        createdAt: Long = 1700000000000L,
        closedAt: Long? = null
    ): JSONObject = JSONObject().apply {
        put("id", id)
        put("workspace", workspace)
        put("periodKey", periodKey)
        put("startDate", startDate)
        put("endDate", endDate ?: JSONObject.NULL)
        put("status", status)
        put("lastEvaluatedCalendarMonth", lastEval)
        put("continuedMonthsCount", continuedMonths)
        put("previousPeriodId", previousPeriodId ?: JSONObject.NULL)
        put("carryForwardStatus", cfStatus)
        put("carryForwardAmount", cfAmount)
        put("carryForwardVariance", cfVariance)
        put("archivedOpeningBalance", archOpening)
        put("archivedIncome", archIncome)
        put("archivedExpense", archExpense)
        put("archivedBalance", archBalance)
        put("archivedWalletSnapshotJson", walletSnapshotJson ?: JSONObject.NULL)
        put("createdAt", createdAt)
        put("closedAt", closedAt ?: JSONObject.NULL)
    }

    private fun txJson(
        id: String,
        type: String = "expense",
        amount: Double = 100.0,
        category: String = "Food",
        accountCode: String = "cash",
        date: String = "2026-11-10",
        description: String? = "Sample",
        workspace: String = "PERSONAL",
        periodId: String,
        isCarryForward: Boolean = false,
        sourcePeriodId: String? = null,
        syncStatus: String = SyncStatus.SYNCED.name,
        createdAt: Long = 1700000001000L
    ): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type)
        put("amount", amount)
        put("category", category)
        put("accountCode", accountCode)
        put("toAccountCode", "")
        put("date", date)
        put("description", description ?: "")
        put("createdAt", createdAt)
        put("workspace", workspace)
        put("periodId", periodId)
        put("isCarryForward", isCarryForward)
        put("sourcePeriodId", sourcePeriodId ?: JSONObject.NULL)
        put("syncStatus", syncStatus)
        put("isSynced", syncStatus == SyncStatus.SYNCED.name)
    }

    @Test
    fun `v14 round trip preserves accounting periods all columns carryForwardVariance and wallet snapshot`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()
        val goalDao = db.savingsGoalDao()

        val walletSnap = """{"cash":1500.25,"bkash":2500.75,"nagad":0.00,"bank":5000.00,"total":9001.00}"""
        val m1 = AccountingPeriodEntity(
            id = "p_nov_2026",
            workspace = Workspace.PERSONAL.id,
            periodKey = "2026-11",
            startDate = "2026-11-01",
            endDate = "2026-11-30",
            status = AccountingPeriodEntity.STATUS_ARCHIVED,
            lastEvaluatedCalendarMonth = "2026-11",
            continuedMonthsCount = 1,
            previousPeriodId = null,
            carryForwardStatus = AccountingPeriodEntity.CF_NONE,
            carryForwardAmount = 0.0,
            carryForwardVariance = 0.0,
            archivedOpeningBalance = 0.0,
            archivedIncome = 10000.50,
            archivedExpense = 4000.25,
            archivedBalance = 6000.25,
            archivedWalletSnapshotJson = walletSnap,
            createdAt = 1700000000100L,
            closedAt = 1700000900000L
        )
        val m2 = AccountingPeriodEntity(
            id = "p_dec_2026",
            workspace = Workspace.PERSONAL.id,
            periodKey = "2026-12",
            startDate = "2026-12-01",
            endDate = null,
            status = AccountingPeriodEntity.STATUS_ACTIVE,
            lastEvaluatedCalendarMonth = "2026-12",
            continuedMonthsCount = 0,
            previousPeriodId = m1.id,
            carryForwardStatus = AccountingPeriodEntity.CF_ACCEPTED,
            carryForwardAmount = 6000.25,
            carryForwardVariance = -250.50,
            archivedOpeningBalance = 0.0,
            archivedIncome = 0.0,
            archivedExpense = 0.0,
            archivedBalance = 0.0,
            archivedWalletSnapshotJson = null,
            createdAt = 1700001000000L,
            closedAt = null
        )
        periodDao.insertAll(listOf(m1, m2))

        val cfTx = TransactionEntity(
            id = AccountingPeriodRepository.carryForwardTransactionId(m2.id),
            type = TransactionType.OPENING_BALANCE.value,
            amount = 6000.25,
            category = AccountingPeriodRepository.CARRY_FORWARD_CATEGORY,
            accountCode = AccountingPeriodRepository.CARRY_FORWARD_ACCOUNT,
            toAccountCode = null,
            date = "2026-12-01",
            description = AccountingPeriodRepository.CARRY_FORWARD_DESCRIPTION,
            createdAt = 1700001000500L,
            isSynced = false,
            syncStatus = SyncStatus.LOCAL_ONLY.name,
            workspace = Workspace.PERSONAL.id,
            periodId = m2.id,
            isCarryForward = true,
            sourcePeriodId = m1.id
        )
        val regularTx = TransactionEntity(
            id = "tx_sal_nov",
            type = TransactionType.INCOME.value,
            amount = 10000.50,
            category = "Salary",
            accountCode = "bank",
            date = "2026-11-05",
            description = "Nov Salary",
            createdAt = 1700000002000L,
            isSynced = true,
            syncStatus = SyncStatus.SYNCED.name,
            workspace = Workspace.PERSONAL.id,
            periodId = m1.id,
            isCarryForward = false,
            sourcePeriodId = null
        )
        txDao.insertAll(listOf(regularTx, cfTx))

        val zipFile = File(tempFolder.root, "v14_backup.zip")
        DataBackupService.createBackup(context, txDao, goalDao, customOutputFile = zipFile, periodDao = periodDao)

        // Verify ZIP entries and format version
        ZipFile(zipFile).use { zf ->
            assertNotNull(zf.getEntry("accounting_periods.json"))
            val meta = JSONObject(zf.getInputStream(zf.getEntry("backup_metadata.json")).bufferedReader().readText())
            assertEquals("1.5", meta.getString("backupFormatVersion"))
            assertEquals(2, meta.getInt("periodCount"))
        }

        val analysis = FileInputStream(zipFile).use { DataBackupService.analyzeBackupStream(it) }
        assertTrue(analysis.isValid)
        assertEquals("1.5", analysis.backupFormatVersion)
        assertEquals(2, analysis.periodCount)
        assertEquals(2, analysis.transactionCount)

        // Restore into a fresh DB
        val targetDb = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val result = FileInputStream(zipFile).use { stream ->
                DataBackupService.restoreBackupStream(
                    context = context,
                    inputStream = stream,
                    dao = targetDb.transactionDao(),
                    goalDao = targetDb.savingsGoalDao(),
                    database = targetDb,
                    periodDao = targetDb.accountingPeriodDao()
                )
            }
            assertTrue(result.errorMessage ?: "", result.success)
            assertEquals(2, result.periodsRestored)
            assertEquals(2, result.transactionsRestored)

            val restoredM1 = targetDb.accountingPeriodDao().getPeriodById("p_nov_2026")!!
            assertEquals(AccountingPeriodEntity.STATUS_ARCHIVED, restoredM1.status)
            assertEquals(1, restoredM1.continuedMonthsCount)
            assertEquals(10000.50, restoredM1.archivedIncome, 0.001)
            assertEquals(4000.25, restoredM1.archivedExpense, 0.001)
            assertEquals(6000.25, restoredM1.archivedBalance, 0.001)
            assertEquals(walletSnap, restoredM1.archivedWalletSnapshotJson)

            val restoredM2 = targetDb.accountingPeriodDao().getPeriodById("p_dec_2026")!!
            assertEquals(AccountingPeriodEntity.STATUS_ACTIVE, restoredM2.status)
            assertEquals("p_nov_2026", restoredM2.previousPeriodId)
            assertEquals(AccountingPeriodEntity.CF_ACCEPTED, restoredM2.carryForwardStatus)
            assertEquals(6000.25, restoredM2.carryForwardAmount, 0.001)
            assertEquals(-250.50, restoredM2.carryForwardVariance, 0.001)

            val restoredCf = targetDb.transactionDao().getTransactionById("cf_p_dec_2026")!!
            assertTrue(restoredCf.isCarryForward)
            assertEquals(TransactionType.OPENING_BALANCE.value, restoredCf.type)
            assertEquals("p_nov_2026", restoredCf.sourcePeriodId)
            assertEquals(SyncStatus.LOCAL_ONLY.name, restoredCf.syncStatus)
            assertFalse(restoredCf.isSynced)
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `v13 legacy restore creates archived historical periods and isolated current active periods`() = runBlocking {
        val meta = JSONObject().apply {
            put("backupFormatVersion", "1.3")
            put("transactionCount", 2)
        }.toString()
        val txArray = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "leg_p1")
                put("type", "income")
                put("amount", 5000.0)
                put("category", "Salary")
                put("accountCode", "cash")
                put("date", "2026-09-10")
                put("workspace", "PERSONAL")
            })
            put(JSONObject().apply {
                put("id", "leg_b1")
                put("type", "expense")
                put("amount", 1200.0)
                put("category", "Supplies")
                put("accountCode", "bank")
                put("date", "2026-10-03")
                put("workspace", "BUSINESS")
            })
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to meta,
                "transactions.json" to txArray
            )
        )

        val result = DataBackupService.restoreBackupStream(
            context = context,
            inputStream = ByteArrayInputStream(zipBytes),
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            database = db,
            periodDao = db.accountingPeriodDao(),
            currentCalendarMonth = "2026-12"
        )

        assertTrue(result.errorMessage ?: "", result.success)
        assertEquals(2, result.transactionsRestored)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("BUSINESS"))

        val pActive = db.accountingPeriodDao().getActivePeriod("PERSONAL")!!
        val bActive = db.accountingPeriodDao().getActivePeriod("BUSINESS")!!
        assertEquals("2026-12", pActive.periodKey)
        assertEquals("2026-12", bActive.periodKey)

        val pArchived = db.accountingPeriodDao().getArchivedPeriods("PERSONAL").single()
        val bArchived = db.accountingPeriodDao().getArchivedPeriods("BUSINESS").single()
        assertEquals("2026-09", pArchived.periodKey)
        assertEquals(5000.0, pArchived.archivedIncome, 0.001)
        assertEquals("2026-10", bArchived.periodKey)
        assertEquals(1200.0, bArchived.archivedExpense, 0.001)

        val pTx = db.transactionDao().getTransactionById("leg_p1")!!
        val bTx = db.transactionDao().getTransactionById("leg_b1")!!
        assertEquals(pArchived.id, pTx.periodId)
        assertEquals(bArchived.id, bTx.periodId)
        assertFalse(pTx.isCarryForward)
    }

    @Test
    fun `empty baseline placeholders are cleanly replaced by same month backup without stray active periods`() = runBlocking {
        val repo = AccountingPeriodRepository(db, clockYearMonth = { "2026-11" })
        val pPlaceholder = repo.ensureActivePeriod("PERSONAL")
        val bPlaceholder = repo.ensureActivePeriod("BUSINESS")
        assertNotNull(pPlaceholder)
        assertNotNull(bPlaceholder)

        // Incoming backup has Oct archived + Nov active for PERSONAL (same month as placeholder)
        val periods = JSONArray().apply {
            put(periodJson("bak_p1", "PERSONAL", "2026-10", status = AccountingPeriodEntity.STATUS_ARCHIVED, endDate = "2026-10-31", archBalance = 300.0))
            put(periodJson("bak_p2", "PERSONAL", "2026-11", status = AccountingPeriodEntity.STATUS_ACTIVE, previousPeriodId = "bak_p1", cfStatus = AccountingPeriodEntity.CF_ACCEPTED, cfAmount = 300.0))
        }.toString()
        val txs = JSONArray().apply {
            put(txJson("tx1", type = "income", amount = 300.0, date = "2026-10-10", periodId = "bak_p1"))
            put(txJson("cf_bak_p2", type = "opening_balance", amount = 300.0, date = "2026-11-01", periodId = "bak_p2", isCarryForward = true, sourcePeriodId = "bak_p1", syncStatus = "LOCAL_ONLY"))
        }.toString()
        val meta = JSONObject().apply { put("backupFormatVersion", "1.4") }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to meta,
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )

        val result = DataBackupService.restoreBackupStream(
            context,
            ByteArrayInputStream(zipBytes),
            db.transactionDao(),
            db.savingsGoalDao(),
            db,
            db.accountingPeriodDao(),
            currentCalendarMonth = "2026-11"
        )
        assertTrue(result.errorMessage ?: "", result.success)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("BUSINESS"))
        assertNull(db.accountingPeriodDao().getPeriodById(pPlaceholder.id))
        assertEquals("bak_p2", db.accountingPeriodDao().getActivePeriod("PERSONAL")?.id)
    }

    @Test
    fun `same month active merge prevents duplicate active rows and duplicate carry forward`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()

        val localPrev = AccountingPeriodEntity(
            id = "local_prev",
            workspace = "PERSONAL",
            periodKey = "2026-11",
            startDate = "2026-11-01",
            endDate = "2026-11-30",
            status = AccountingPeriodEntity.STATUS_ARCHIVED,
            lastEvaluatedCalendarMonth = "2026-11",
            archivedBalance = 1000.0
        )
        val localActive = AccountingPeriodEntity(
            id = "local_dec",
            workspace = "PERSONAL",
            periodKey = "2026-12",
            startDate = "2026-12-01",
            status = AccountingPeriodEntity.STATUS_ACTIVE,
            lastEvaluatedCalendarMonth = "2026-12",
            previousPeriodId = "local_prev",
            carryForwardStatus = AccountingPeriodEntity.CF_ACCEPTED,
            carryForwardAmount = 1000.0
        )
        periodDao.insertAll(listOf(localPrev, localActive))
        txDao.insert(
            TransactionEntity(
                id = "cf_local_dec",
                type = TransactionType.OPENING_BALANCE.value,
                amount = 1000.0,
                category = "carry_forward",
                accountCode = "ALL",
                date = "2026-12-01",
                isSynced = false,
                syncStatus = SyncStatus.LOCAL_ONLY.name,
                workspace = "PERSONAL",
                periodId = "local_dec",
                isCarryForward = true,
                sourcePeriodId = "local_prev"
            )
        )

        val periods = JSONArray().apply {
            put(periodJson("remote_nov", "PERSONAL", "2026-11", status = AccountingPeriodEntity.STATUS_ARCHIVED, endDate = "2026-11-30", archBalance = 1500.0))
            put(periodJson("remote_dec", "PERSONAL", "2026-12", status = AccountingPeriodEntity.STATUS_ACTIVE, previousPeriodId = "remote_nov", cfStatus = AccountingPeriodEntity.CF_ACCEPTED, cfAmount = 1500.0))
        }.toString()
        val txs = JSONArray().apply {
            put(txJson("cf_remote_dec", type = "opening_balance", amount = 1500.0, date = "2026-12-01", periodId = "remote_dec", isCarryForward = true, sourcePeriodId = "remote_nov"))
            put(txJson("remote_exp", type = "expense", amount = 220.0, date = "2026-12-05", periodId = "remote_dec"))
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), txDao, db.savingsGoalDao(), db, periodDao
        )
        assertTrue(res.errorMessage ?: "", res.success)
        assertEquals(1, periodDao.getActiveCountByWorkspace("PERSONAL"))
        assertEquals("local_dec", periodDao.getActivePeriod("PERSONAL")?.id)

        // Merged expense mapped onto local_dec, and NO duplicate opening_balance row inserted
        val decTxs = txDao.getTransactionsByPeriodList("local_dec")
        val cfRows = decTxs.filter { it.isCarryForward || it.type == TransactionType.OPENING_BALANCE.value }
        assertEquals(1, cfRows.size)
        assertTrue(decTxs.any { it.id == "remote_exp" && it.periodId == "local_dec" })
    }

    @Test
    fun `older backup active period is auto archived while newer local active remains active`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()

        periodDao.insert(
            AccountingPeriodEntity(
                id = "local_dec_active",
                workspace = "PERSONAL",
                periodKey = "2026-12",
                startDate = "2026-12-01",
                status = AccountingPeriodEntity.STATUS_ACTIVE,
                lastEvaluatedCalendarMonth = "2026-12"
            )
        )
        txDao.insert(
            TransactionEntity(
                id = "tx_dec_local",
                type = "expense",
                amount = 100.0,
                category = "Food",
                accountCode = "cash",
                date = "2026-12-02",
                workspace = "PERSONAL",
                periodId = "local_dec_active"
            )
        )

        val periods = JSONArray().apply {
            put(periodJson("bak_nov_active", "PERSONAL", "2026-11", status = AccountingPeriodEntity.STATUS_ACTIVE))
        }.toString()
        val txs = JSONArray().apply {
            put(txJson("bak_inc", type = "income", amount = 5000.0, date = "2026-11-05", periodId = "bak_nov_active"))
            put(txJson("bak_exp", type = "expense", amount = 1200.0, date = "2026-11-12", periodId = "bak_nov_active"))
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), txDao, db.savingsGoalDao(), db, periodDao
        )
        assertTrue(res.errorMessage ?: "", res.success)
        assertEquals(1, periodDao.getActiveCountByWorkspace("PERSONAL"))
        assertEquals("local_dec_active", periodDao.getActivePeriod("PERSONAL")?.id)

        val autoArchived = periodDao.getPeriodById("bak_nov_active")!!
        assertEquals(AccountingPeriodEntity.STATUS_ARCHIVED, autoArchived.status)
        assertEquals("2026-11-30", autoArchived.endDate)
        assertEquals(5000.0, autoArchived.archivedIncome, 0.001)
        assertEquals(1200.0, autoArchived.archivedExpense, 0.001)
        assertEquals(3800.0, autoArchived.archivedBalance, 0.001)
    }

    @Test
    fun `newer backup active period archives local active and takes over as sole active`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()

        periodDao.insert(
            AccountingPeriodEntity(
                id = "local_oct_active",
                workspace = "PERSONAL",
                periodKey = "2026-10",
                startDate = "2026-10-01",
                status = AccountingPeriodEntity.STATUS_ACTIVE,
                lastEvaluatedCalendarMonth = "2026-10"
            )
        )
        txDao.insert(
            TransactionEntity(
                id = "tx_oct_local",
                type = "income",
                amount = 2000.0,
                category = "Bonus",
                accountCode = "cash",
                date = "2026-10-04",
                workspace = "PERSONAL",
                periodId = "local_oct_active"
            )
        )

        val periods = JSONArray().apply {
            put(periodJson("bak_dec_active", "PERSONAL", "2026-12", status = AccountingPeriodEntity.STATUS_ACTIVE))
        }.toString()
        val txs = JSONArray().apply {
            put(txJson("bak_dec_tx", type = "expense", amount = 300.0, date = "2026-12-01", periodId = "bak_dec_active"))
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), txDao, db.savingsGoalDao(), db, periodDao
        )
        assertTrue(res.errorMessage ?: "", res.success)
        assertEquals(1, periodDao.getActiveCountByWorkspace("PERSONAL"))
        assertEquals("bak_dec_active", periodDao.getActivePeriod("PERSONAL")?.id)

        val archivedLocal = periodDao.getPeriodById("local_oct_active")!!
        assertEquals(AccountingPeriodEntity.STATUS_ARCHIVED, archivedLocal.status)
        assertEquals("2026-10-31", archivedLocal.endDate)
        assertEquals(2000.0, archivedLocal.archivedIncome, 0.001)
        assertEquals(2000.0, archivedLocal.archivedBalance, 0.001)
    }

    @Test
    fun `colliding period IDs remap deterministically across parent child and carry forward references`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()

        // Existing local period occupies ID "PERSONAL_2026-10" for 2026-09 data (different periodKey/createdAt)
        periodDao.insert(
            AccountingPeriodEntity(
                id = "PERSONAL_2026-10",
                workspace = "PERSONAL",
                periodKey = "2026-09",
                startDate = "2026-09-01",
                endDate = "2026-09-30",
                status = AccountingPeriodEntity.STATUS_ARCHIVED,
                lastEvaluatedCalendarMonth = "2026-09",
                createdAt = 1690000000000L
            )
        )
        periodDao.insert(
            AccountingPeriodEntity(
                id = "local_dec",
                workspace = "PERSONAL",
                periodKey = "2026-12",
                startDate = "2026-12-01",
                status = AccountingPeriodEntity.STATUS_ACTIVE,
                lastEvaluatedCalendarMonth = "2026-12",
                previousPeriodId = "PERSONAL_2026-10"
            )
        )

        // Incoming backup uses colliding ID "PERSONAL_2026-10" and child "PERSONAL_2026-11" with CF
        val periods = JSONArray().apply {
            put(
                periodJson(
                    id = "PERSONAL_2026-10",
                    workspace = "PERSONAL",
                    periodKey = "2026-10",
                    status = AccountingPeriodEntity.STATUS_ARCHIVED,
                    endDate = "2026-10-31",
                    archBalance = 750.0,
                    createdAt = 1700000000000L
                )
            )
            put(
                periodJson(
                    id = "PERSONAL_2026-11",
                    workspace = "PERSONAL",
                    periodKey = "2026-11",
                    status = AccountingPeriodEntity.STATUS_ARCHIVED,
                    endDate = "2026-11-30",
                    previousPeriodId = "PERSONAL_2026-10",
                    cfStatus = AccountingPeriodEntity.CF_ACCEPTED,
                    cfAmount = 750.0,
                    createdAt = 1700005000000L
                )
            )
        }.toString()

        // Collide PERSONAL_2026-11 ID too so we verify CF ID rewrite on remapped child period!
        periodDao.insert(
            AccountingPeriodEntity(
                id = "PERSONAL_2026-11",
                workspace = "PERSONAL",
                periodKey = "2026-08",
                startDate = "2026-08-01",
                endDate = "2026-08-31",
                status = AccountingPeriodEntity.STATUS_ARCHIVED,
                lastEvaluatedCalendarMonth = "2026-08",
                createdAt = 1680000000000L
            )
        )

        val txs = JSONArray().apply {
            put(txJson("tx_bak_oct", type = "income", amount = 750.0, date = "2026-10-15", periodId = "PERSONAL_2026-10"))
            put(
                txJson(
                    id = "cf_PERSONAL_2026-11",
                    type = "opening_balance",
                    amount = 750.0,
                    date = "2026-11-01",
                    periodId = "PERSONAL_2026-11",
                    isCarryForward = true,
                    sourcePeriodId = "PERSONAL_2026-10",
                    syncStatus = "SYNCED" // Ensure restore forces LOCAL_ONLY
                )
            )
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to periods,
                "transactions.json" to txs
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), txDao, db.savingsGoalDao(), db, periodDao
        )
        assertTrue(res.errorMessage ?: "", res.success)

        // Original local periods untouched
        assertEquals("2026-09", periodDao.getPeriodById("PERSONAL_2026-10")?.periodKey)
        assertEquals("2026-08", periodDao.getPeriodById("PERSONAL_2026-11")?.periodKey)

        // Remapped parent & child preserve parent link and rewritten cf_ ID
        val remappedOct = periodDao.getPeriodsByWorkspace("PERSONAL").first { it.periodKey == "2026-10" }
        val remappedNov = periodDao.getPeriodsByWorkspace("PERSONAL").first { it.periodKey == "2026-11" }
        assertNotEquals("PERSONAL_2026-10", remappedOct.id)
        assertNotEquals("PERSONAL_2026-11", remappedNov.id)
        assertEquals(remappedOct.id, remappedNov.previousPeriodId)

        val octTx = txDao.getTransactionById("tx_bak_oct")!!
        assertEquals(remappedOct.id, octTx.periodId)

        val cfTx = txDao.getTransactionById("cf_${remappedNov.id}")
        assertNotNull("CF tx ID must be rewritten to cf_<mappedTargetPeriodId>", cfTx)
        assertEquals(remappedNov.id, cfTx!!.periodId)
        assertEquals(remappedOct.id, cfTx.sourcePeriodId)
        assertEquals(SyncStatus.LOCAL_ONLY.name, cfTx.syncStatus)
        assertFalse(cfTx.isSynced)
    }

    @Test
    fun `cycle in accounting periods rejects backup before any database mutation`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()
        periodDao.insert(AccountingPeriodEntity(id = "safe_existing", workspace = "PERSONAL", periodKey = "2026-12", startDate = "2026-12-01", lastEvaluatedCalendarMonth = "2026-12"))

        val cyclicPeriods = JSONArray().apply {
            put(periodJson("cyc_1", "PERSONAL", "2026-10", status = AccountingPeriodEntity.STATUS_ARCHIVED, endDate = "2026-10-31", previousPeriodId = "cyc_2"))
            put(periodJson("cyc_2", "PERSONAL", "2026-11", status = AccountingPeriodEntity.STATUS_ACTIVE, previousPeriodId = "cyc_1"))
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to cyclicPeriods,
                "transactions.json" to "[]"
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), txDao, db.savingsGoalDao(), db, periodDao
        )
        assertFalse(res.success)
        assertTrue(res.errorMessage?.contains("Cycle", ignoreCase = true) == true)
        assertEquals(1, periodDao.getAllPeriodsList().size)
        assertNotNull(periodDao.getPeriodById("safe_existing"))
    }

    @Test
    fun `dangling periodId and dangling previousPeriodId reject backup atomically`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()

        val danglingPeriods = JSONArray().apply {
            put(periodJson("p1", "PERSONAL", "2026-11", status = AccountingPeriodEntity.STATUS_ACTIVE))
        }.toString()
        val danglingTxs = JSONArray().apply {
            put(txJson("tx_bad", type = "expense", amount = 50.0, date = "2026-11-05", periodId = "missing_period"))
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to danglingPeriods,
                "transactions.json" to danglingTxs
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), txDao, db.savingsGoalDao(), db, periodDao
        )
        assertFalse(res.success)
        assertTrue(periodDao.getAllPeriodsList().isEmpty())
        assertTrue(txDao.getAllTransactionsList().isEmpty())
    }

    @Test
    fun `corrupted transaction mid restore rolls back all periods transactions goals and settings`() = runBlocking {
        val periodDao = db.accountingPeriodDao()
        val txDao = db.transactionDao()
        val goalDao = db.savingsGoalDao()
        val session = EncryptedSessionManager.getInstance(context)
        session.setLanguage("bn")

        val validPeriods = JSONArray().apply {
            put(periodJson("p_ok", "PERSONAL", "2026-12", status = AccountingPeriodEntity.STATUS_ACTIVE))
        }.toString()
        val corruptTxs = JSONArray().apply {
            put(txJson("tx_valid_1", type = "income", amount = 1000.0, date = "2026-12-01", periodId = "p_ok"))
            // Corrupt second transaction: negative amount
            put(txJson("tx_corrupt_2", type = "expense", amount = -500.0, date = "2026-12-02", periodId = "p_ok"))
        }.toString()
        val goals = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "g1")
                put("name", "Emergency")
                put("targetAmount", 10000.0)
                put("savedAmount", 500.0)
                put("targetDate", "2027-01-01")
                put("workspace", "PERSONAL")
            })
        }.toString()
        val settings = JSONObject().apply { put("language", "en") }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to validPeriods,
                "transactions.json" to corruptTxs,
                "goals.json" to goals,
                "settings.json" to settings
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), txDao, goalDao, db, periodDao
        )
        assertFalse(res.success)
        assertTrue("Zero partial periods allowed on rollback", periodDao.getAllPeriodsList().isEmpty())
        assertTrue("Zero partial transactions allowed on rollback", txDao.getAllTransactionsList().isEmpty())
        assertTrue("Zero partial goals allowed on rollback", goalDao.getAllGoalsList().isEmpty())
        assertEquals("Settings must not mutate when restore fails", "bn", session.getSavedLanguage())
    }

    @Test
    fun `multiple active periods per workspace in backup is rejected`() = runBlocking {
        val twoActive = JSONArray().apply {
            put(periodJson("p_a", "PERSONAL", "2026-11", status = AccountingPeriodEntity.STATUS_ACTIVE))
            put(periodJson("p_b", "PERSONAL", "2026-12", status = AccountingPeriodEntity.STATUS_ACTIVE))
        }.toString()

        val zipBytes = buildZipFromEntries(
            mapOf(
                "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                "accounting_periods.json" to twoActive,
                "transactions.json" to "[]"
            )
        )

        val res = DataBackupService.restoreBackupStream(
            context, ByteArrayInputStream(zipBytes), db.transactionDao(), db.savingsGoalDao(), db, db.accountingPeriodDao()
        )
        assertFalse(res.success)
        assertTrue(db.accountingPeriodDao().getAllPeriodsList().isEmpty())
    }

    @Test
    fun `duplicate restore of identical v14 backup is completely idempotent`() = runBlocking {
        val periods = JSONArray().apply {
            put(periodJson("p1", "PERSONAL", "2026-11", status = AccountingPeriodEntity.STATUS_ARCHIVED, endDate = "2026-11-30", archBalance = 400.0))
            put(periodJson("p2", "PERSONAL", "2026-12", status = AccountingPeriodEntity.STATUS_ACTIVE, previousPeriodId = "p1", cfStatus = AccountingPeriodEntity.CF_ACCEPTED, cfAmount = 400.0))
        }.toString()
        val txs = JSONArray().apply {
            put(txJson("tx1", type = "income", amount = 400.0, date = "2026-11-10", periodId = "p1"))
            put(txJson("cf_p2", type = "opening_balance", amount = 400.0, date = "2026-12-01", periodId = "p2", isCarryForward = true, sourcePeriodId = "p1", syncStatus = "LOCAL_ONLY"))
            put(txJson("tx2", type = "expense", amount = 50.0, date = "2026-12-03", periodId = "p2"))
        }.toString()

        val zipFile = File(tempFolder.root, "idempotent.zip")
        FileOutputStream(zipFile).use { fos ->
            fos.write(
                buildZipFromEntries(
                    mapOf(
                        "backup_metadata.json" to JSONObject().apply { put("backupFormatVersion", "1.4") }.toString(),
                        "accounting_periods.json" to periods,
                        "transactions.json" to txs
                    )
                )
            )
        }

        val first = FileInputStream(zipFile).use {
            DataBackupService.restoreBackupStream(
                context, it, db.transactionDao(), db.savingsGoalDao(), db, db.accountingPeriodDao()
            )
        }
        assertTrue(first.errorMessage ?: "", first.success)
        assertEquals(2, first.periodsRestored)
        assertEquals(3, first.transactionsRestored)

        val second = FileInputStream(zipFile).use {
            DataBackupService.restoreBackupStream(
                context, it, db.transactionDao(), db.savingsGoalDao(), db, db.accountingPeriodDao()
            )
        }
        assertTrue(second.errorMessage ?: "", second.success)
        assertEquals(0, second.periodsRestored)
        assertEquals(0, second.transactionsRestored)
        assertEquals(2, db.accountingPeriodDao().getAllPeriodsList().size)
        assertEquals(3, db.transactionDao().getAllTransactionsList().size)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))
    }
}
