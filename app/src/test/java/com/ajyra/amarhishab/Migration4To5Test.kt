package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.DebtRecordEntity
import com.ajyra.amarhishab.data.local.DebtRepaymentEntity
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Migration4To5Test {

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

    private fun createV4Database(dbName: String, seedData: (SupportSQLiteDatabase) -> Unit) {
        createdDbNames.add(dbName)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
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
                            `workspace` TEXT NOT NULL,
                            `periodId` TEXT NOT NULL DEFAULT '',
                            `isCarryForward` INTEGER NOT NULL DEFAULT 0,
                            `sourcePeriodId` TEXT DEFAULT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_workspace_periodId` ON `transactions` (`workspace`, `periodId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_isCarryForward` ON `transactions` (`isCarryForward`)")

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

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `accounting_periods` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `workspace` TEXT NOT NULL,
                            `periodKey` TEXT NOT NULL,
                            `startDate` TEXT NOT NULL,
                            `endDate` TEXT,
                            `status` TEXT NOT NULL,
                            `lastEvaluatedCalendarMonth` TEXT NOT NULL,
                            `continuedMonthsCount` INTEGER NOT NULL DEFAULT 0,
                            `previousPeriodId` TEXT,
                            `carryForwardStatus` TEXT NOT NULL DEFAULT 'NONE',
                            `carryForwardAmount` REAL NOT NULL DEFAULT 0.0,
                            `carryForwardVariance` REAL NOT NULL DEFAULT 0.0,
                            `archivedOpeningBalance` REAL NOT NULL DEFAULT 0.0,
                            `archivedIncome` REAL NOT NULL DEFAULT 0.0,
                            `archivedExpense` REAL NOT NULL DEFAULT 0.0,
                            `archivedBalance` REAL NOT NULL DEFAULT 0.0,
                            `archivedWalletSnapshotJson` TEXT,
                            `createdAt` INTEGER NOT NULL,
                            `closedAt` INTEGER
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounting_periods_workspace_status` ON `accounting_periods` (`workspace`, `status`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounting_periods_workspace_periodKey` ON `accounting_periods` (`workspace`, `periodKey`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounting_periods_previousPeriodId` ON `accounting_periods` (`previousPeriodId`)")

                    seedData(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }
    }

    private fun openMigratedV5Database(dbName: String): AmarHishabDatabase {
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
    fun `migration 4 to 5 preserves v4 periods and transactions and seeds default workspace accounts`() = runBlocking {
        val dbName = "migration_v4_v5_test_${UUID.randomUUID()}.db"

        createV4Database(dbName) { db ->
            db.execSQL(
                """
                INSERT INTO accounting_periods (
                    id, workspace, periodKey, startDate, endDate, status, lastEvaluatedCalendarMonth,
                    continuedMonthsCount, previousPeriodId, carryForwardStatus, carryForwardAmount,
                    carryForwardVariance, archivedOpeningBalance, archivedIncome, archivedExpense,
                    archivedBalance, archivedWalletSnapshotJson, createdAt, closedAt
                ) VALUES
                ('PERSONAL_2026-11', 'PERSONAL', '2026-11', '2026-11-01', NULL, 'ACTIVE', '2026-12', 1, NULL, 'NONE', 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, NULL, 1700000000000, NULL),
                ('BUSINESS_2026-12', 'BUSINESS', '2026-12', '2026-12-01', NULL, 'ACTIVE', '2026-12', 0, NULL, 'NONE', 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, NULL, 1700000000000, NULL)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO transactions VALUES
                ('tx-p1', 'income', 18000.00, 'Salary', 'bank', NULL, '2026-11-05', 'Monthly Pay', 1700000001000, 1, 'SYNCED', 'PERSONAL', 'PERSONAL_2026-11', 0, NULL),
                ('tx-p2', 'transfer', 3000.00, 'Transfer', 'bank', 'bkash', '2026-11-10', 'Top up bKash', 1700000002000, 1, 'SYNCED', 'PERSONAL', 'PERSONAL_2026-11', 0, NULL),
                ('tx-p3', 'expense', 750.50, 'Food', 'bkash', NULL, '2026-12-01', 'Lunch', 1700000003000, 0, 'LOCAL_ONLY', 'PERSONAL', 'PERSONAL_2026-11', 0, NULL),
                ('tx-b1', 'income', 45000.00, 'Sales', 'cash', NULL, '2026-12-03', 'Shop Sales', 1700000004000, 1, 'SYNCED', 'BUSINESS', 'BUSINESS_2026-12', 0, NULL)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO savings_goals VALUES
                ('goal-1', 'Emergency Fund', 50000.0, 12000.0, '2027-06-01', NULL, 'Savings', 1, 1700000005000, 'PERSONAL')
                """.trimIndent()
            )
        }

        val migratedDb = openMigratedV5Database(dbName)
        try {
            // 1. Existing v4 rows are untouched
            val txs = migratedDb.transactionDao().getAllTransactionsList()
            assertEquals(4, txs.size)
            assertEquals(45000.00, txs.first { it.id == "tx-b1" }.amount, 0.001)
            assertEquals("PERSONAL_2026-11", txs.first { it.id == "tx-p1" }.periodId)

            val periods = migratedDb.accountingPeriodDao().getAllPeriodsList()
            assertEquals(2, periods.size)

            val goals = migratedDb.savingsGoalDao().getAllGoalsList()
            assertEquals(1, goals.size)
            assertEquals("Emergency Fund", goals.first().name)

            // 2. All 8 default legacy accounts seeded cleanly across PERSONAL & BUSINESS
            val accounts = migratedDb.financialAccountDao().getAllAccountsList()
            assertEquals(8, accounts.size)
            val personalAccounts = accounts.filter { it.workspace == "PERSONAL" }
            val businessAccounts = accounts.filter { it.workspace == "BUSINESS" }
            assertEquals(4, personalAccounts.size)
            assertEquals(4, businessAccounts.size)
            assertEquals(setOf("cash", "bkash", "nagad", "bank"), personalAccounts.map { it.legacyCode }.toSet())
            assertEquals(setOf("cash", "bkash", "nagad", "bank"), businessAccounts.map { it.legacyCode }.toSet())
            assertTrue(accounts.all { it.isLegacyDefault && !it.isArchived })

            // 3. Account balances resolve legacy "bank"/"bkash"/"cash" codes seamlessly
            val accountRepo = FinancialAccountRepository(migratedDb)
            val balances = accountRepo.observeAccountsWithBalances("PERSONAL").first()
            val bankBal = balances.first { it.account.legacyCode == "bank" }
            val bkashBal = balances.first { it.account.legacyCode == "bkash" }
            assertEquals(1500000L, bankBal.balancePoisha) // 18000 - 3000 = 15000 BDT
            assertEquals(224950L, bkashBal.balancePoisha) // 3000 - 750.50 = 2249.50 BDT

            // 4. Debt tables are operational post-migration
            val customBank = migratedDb.financialAccountDao().getAccountById("personal_bank")!!
            assertEquals(AccountCategoryType.BANK.code, customBank.categoryType)

            migratedDb.debtDao().insertDebt(
                DebtRecordEntity(
                    id = "debt_mig_1",
                    workspace = "PERSONAL",
                    direction = DebtDirection.LENT.code,
                    personName = "Karim",
                    originalAmount = 1000.0,
                    accountId = "cash",
                    date = "2026-12-05"
                )
            )
            migratedDb.debtDao().insertRepayment(
                DebtRepaymentEntity(
                    id = "rep_mig_1",
                    debtId = "debt_mig_1",
                    workspace = "PERSONAL",
                    amount = 400.0,
                    accountId = "cash",
                    date = "2026-12-06"
                )
            )
            val storedDebt = migratedDb.debtDao().getDebtById("debt_mig_1")
            assertNotNull(storedDebt)
            assertEquals(100000L, MoneyMath.toPoisha(storedDebt!!.originalAmount))
            assertEquals(1, migratedDb.debtDao().getRepaymentsForDebtList("debt_mig_1").size)
        } finally {
            migratedDb.close()
        }
    }
}
