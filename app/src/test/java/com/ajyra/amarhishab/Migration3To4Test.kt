package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration3To4Test {

    private lateinit var context: Context
    private val createdDbNames = mutableListOf<String>()

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
    }

    @After
    fun tearDown() {
        createdDbNames.forEach { context.deleteDatabase(it) }
    }

    private fun createV3Database(dbName: String, seedData: (SupportSQLiteDatabase) -> Unit) {
        createdDbNames.add(dbName)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `transactions` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `type` TEXT NOT NULL,
                            `amount` REAL NOT NULL,
                            `category` TEXT NOT NULL,
                            `accountCode` TEXT NOT NULL,
                            `toAccountCode` TEXT,
                            `date` TEXT NOT NULL,
                            `description` TEXT,
                            `createdAt` INTEGER NOT NULL,
                            `isSynced` INTEGER NOT NULL,
                            `syncStatus` TEXT NOT NULL,
                            `workspace` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `savings_goals` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `name` TEXT NOT NULL,
                            `targetAmount` REAL NOT NULL,
                            `savedAmount` REAL NOT NULL,
                            `targetDate` TEXT NOT NULL,
                            `description` TEXT,
                            `iconCategory` TEXT,
                            `isActiveOnDashboard` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL,
                            `workspace` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    seedData(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }
    }

    private fun openMigratedDatabase(dbName: String): AmarHishabDatabase {
        return Room.databaseBuilder(context, AmarHishabDatabase::class.java, dbName)
            .addMigrations(
                AmarHishabDatabase.MIGRATION_1_2,
                AmarHishabDatabase.MIGRATION_2_3,
                AmarHishabDatabase.MIGRATION_3_4,
                AmarHishabDatabase.MIGRATION_4_5,
                AmarHishabDatabase.MIGRATION_5_6,
                AmarHishabDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun `migration 3 to 4 validates Room schema and preserves all pre-existing transactions per workspace`() = runBlocking {
        val dbName = "migration_v3_v4_test_${UUID.randomUUID()}.db"

        createV3Database(dbName) { db ->
            db.execSQL(
                """
                INSERT INTO transactions VALUES
                ('tx-p1', 'income', 15000.50, 'salary', 'bank', NULL, '2026-10-05', 'October Salary', 1700000001000, 1, 'SYNCED', 'PERSONAL'),
                ('tx-p2', 'expense', 400.25, 'food', 'cash', NULL, '2026-11-12', 'Groceries', 1700000002000, 0, 'PENDING_CREATE', 'personal'),
                ('tx-p3', 'transfer', 2000.00, 'transfer', 'bank', 'bkash', '2026-11-18', 'Wallet top-up', 1700000003000, 0, 'PENDING_UPDATE', 'PERSONAL'),
                ('tx-b1', 'income', 42000.00, 'client', 'bank', NULL, '2026-09-20', 'Invoice #12', 1700000004000, 1, 'SYNCED', 'BUSINESS'),
                ('tx-del', 'expense', 100.00, 'other', 'cash', NULL, '2026-11-01', 'Deleted row', 1700000005000, 1, 'PENDING_DELETE', 'PERSONAL')
                """.trimIndent()
            )
        }

        val migratedDb = openMigratedDatabase(dbName)
        try {
            val txDao = migratedDb.transactionDao()
            val periodDao = migratedDb.accountingPeriodDao()

            // RoomOpenHelper schema verification runs on first DB access; verify baseline periods
            val personalPeriod = periodDao.getActivePeriod("PERSONAL")
            val businessPeriod = periodDao.getActivePeriod("BUSINESS")

            assertNotNull(personalPeriod)
            assertNotNull(businessPeriod)
            assertNotEquals(personalPeriod!!.id, businessPeriod!!.id)
            assertEquals("2026-10", personalPeriod.periodKey)
            assertEquals("2026-10-01", personalPeriod.startDate)
            assertEquals("2026-09", businessPeriod.periodKey)
            assertEquals("2026-09-01", businessPeriod.startDate)
            assertEquals(AccountingPeriodEntity.STATUS_ACTIVE, personalPeriod.status)
            assertEquals(AccountingPeriodEntity.CF_NONE, personalPeriod.carryForwardStatus)
            assertEquals(1, periodDao.getActiveCountByWorkspace("PERSONAL"))
            assertEquals(1, periodDao.getActiveCountByWorkspace("BUSINESS"))

            // All live pre-existing records preserve IDs, amounts, and receive workspace-specific periodId
            val personalTxs = txDao.getTransactionsByWorkspaceList("PERSONAL")
            assertEquals(3, personalTxs.size) // PENDING_DELETE excluded
            val p1 = personalTxs.first { it.id == "tx-p1" }
            val p2 = personalTxs.first { it.id == "tx-p2" }
            val p3 = personalTxs.first { it.id == "tx-p3" }
            assertEquals(15000.50, p1.amount, 0.0)
            assertEquals(400.25, p2.amount, 0.0)
            assertEquals("PERSONAL", p2.workspace)
            assertEquals(2000.00, p3.amount, 0.0)
            assertEquals(personalPeriod.id, p1.periodId)
            assertEquals(personalPeriod.id, p2.periodId)
            assertEquals(personalPeriod.id, p3.periodId)
            assertFalse(p1.isCarryForward)
            assertNull(p1.sourcePeriodId)

            val businessTxs = txDao.getTransactionsByWorkspaceList("BUSINESS")
            assertEquals(1, businessTxs.size)
            assertEquals("tx-b1", businessTxs[0].id)
            assertEquals(42000.00, businessTxs[0].amount, 0.0)
            assertEquals(businessPeriod.id, businessTxs[0].periodId)

            // Period-scoped DAO queries exclude PENDING_DELETE and match baseline period
            val periodTxs = txDao.getTransactionsByPeriodList(personalPeriod.id)
            assertEquals(3, periodTxs.size)
            assertTrue(periodTxs.none { it.id == "tx-del" })
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun `migration 3 to 4 succeeds on empty v3 database`() = runBlocking {
        val dbName = "migration_empty_v3_${UUID.randomUUID()}.db"
        createV3Database(dbName) { /* empty tables */ }

        val migratedDb = openMigratedDatabase(dbName)
        try {
            val personal = migratedDb.accountingPeriodDao().getActivePeriod("PERSONAL")
            val business = migratedDb.accountingPeriodDao().getActivePeriod("BUSINESS")
            assertNotNull(personal)
            assertNotNull(business)
            assertEquals(0, migratedDb.transactionDao().getCount())
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun `OPENING_BALANCE and LOCAL_ONLY persist accurately and stay excluded from pending sync queue`() = runBlocking {
        val dbName = "v4_inmemory_${UUID.randomUUID()}.db"
        createdDbNames.add(dbName)
        val db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val periodDao = db.accountingPeriodDao()
            val txDao = db.transactionDao()

            val archivedM1 = AccountingPeriodEntity(
                id = "PERSONAL_2026-11",
                workspace = "PERSONAL",
                periodKey = "2026-11",
                startDate = "2026-11-01",
                endDate = "2026-11-30",
                status = AccountingPeriodEntity.STATUS_ARCHIVED,
                lastEvaluatedCalendarMonth = "2026-11",
                archivedIncome = 1000.0,
                archivedBalance = 1000.0
            )
            val activeM2 = AccountingPeriodEntity(
                id = "PERSONAL_2026-12",
                workspace = "PERSONAL",
                periodKey = "2026-12",
                startDate = "2026-12-01",
                status = AccountingPeriodEntity.STATUS_ACTIVE,
                lastEvaluatedCalendarMonth = "2026-12",
                previousPeriodId = archivedM1.id,
                carryForwardStatus = AccountingPeriodEntity.CF_ACCEPTED,
                carryForwardAmount = 1000.0
            )
            periodDao.insertAll(listOf(archivedM1, activeM2))

            val cfEntity = TransactionEntity(
                id = "cf_${activeM2.id}",
                type = TransactionType.OPENING_BALANCE.value,
                amount = 1000.0,
                category = "carry_forward",
                accountCode = "ALL",
                date = "2026-12-01",
                description = "Previous Month Balance Carry Forward",
                isSynced = false,
                syncStatus = SyncStatus.LOCAL_ONLY.name,
                workspace = "PERSONAL",
                periodId = activeM2.id,
                isCarryForward = true,
                sourcePeriodId = archivedM1.id
            )
            val pendingCreate = TransactionEntity(
                id = "tx-create",
                type = TransactionType.INCOME.value,
                amount = 500.0,
                category = "salary",
                accountCode = "cash",
                date = "2026-12-02",
                isSynced = false,
                syncStatus = SyncStatus.PENDING_CREATE.name,
                workspace = "PERSONAL",
                periodId = activeM2.id
            )
            val pendingUpdate = pendingCreate.copy(id = "tx-update", syncStatus = SyncStatus.PENDING_UPDATE.name)
            val failedTx = pendingCreate.copy(id = "tx-failed", syncStatus = SyncStatus.FAILED.name)
            val syncedTx = pendingCreate.copy(id = "tx-synced", isSynced = true, syncStatus = SyncStatus.SYNCED.name)
            val deletedTx = pendingCreate.copy(id = "tx-deleted", isSynced = false, syncStatus = SyncStatus.PENDING_DELETE.name)

            txDao.insertAll(listOf(cfEntity, pendingCreate, pendingUpdate, failedTx, syncedTx, deletedTx))

            // Verify OPENING_BALANCE and LOCAL_ONLY round-trip accurately through Room
            val loadedCf = txDao.getCarryForwardForPeriod(activeM2.id)
            assertNotNull(loadedCf)
            val domainCf = loadedCf!!.toDomain()
            assertEquals(TransactionType.OPENING_BALANCE, domainCf.type)
            assertEquals(SyncStatus.LOCAL_ONLY, domainCf.syncStatus)
            assertTrue(domainCf.isCarryForward)
            assertEquals(archivedM1.id, domainCf.sourcePeriodId)
            assertEquals(activeM2.id, domainCf.periodId)

            // Verify unknown raw type stored in SQLite maps to UNKNOWN (never EXPENSE)
            val unknownEntity = pendingCreate.copy(
                id = "tx-unknown",
                type = "v99_type",
                isSynced = true,
                syncStatus = SyncStatus.SYNCED.name
            )
            txDao.insert(unknownEntity)
            assertEquals(TransactionType.UNKNOWN, txDao.getTransactionById("tx-unknown")!!.toDomain().type)

            // Pending sync queue must ONLY return PENDING_CREATE, PENDING_UPDATE, FAILED
            val pendingSyncIds = txDao.getPendingSyncTransactions().map { it.id }.toSet()
            assertEquals(setOf("tx-create", "tx-update", "tx-failed"), pendingSyncIds)
            assertFalse(pendingSyncIds.contains(cfEntity.id))
            assertFalse(pendingSyncIds.contains("tx-synced"))
            assertFalse(pendingSyncIds.contains("tx-deleted"))

            // Ordinary queries must exclude PENDING_DELETE
            val visibleIds = txDao.getTransactionsByPeriodList(activeM2.id).map { it.id }.toSet()
            assertFalse(visibleIds.contains("tx-deleted"))
            assertTrue(visibleIds.contains(cfEntity.id))

            // Period DAO navigation queries
            assertEquals(activeM2.id, periodDao.getChildPeriod(archivedM1.id)?.id)
            assertEquals(1, periodDao.getArchivedPeriods("PERSONAL").size)
            assertEquals(0, periodDao.getArchivedPeriods("BUSINESS").size)
        } finally {
            db.close()
        }
    }
}
