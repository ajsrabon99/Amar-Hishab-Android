package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration6To7Test {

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

    private fun createV6Database(dbName: String, seedData: (SupportSQLiteDatabase) -> Unit) {
        createdDbNames.add(dbName)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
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

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `financial_accounts` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `workspace` TEXT NOT NULL,
                            `name` TEXT NOT NULL,
                            `categoryType` TEXT NOT NULL,
                            `providerName` TEXT NOT NULL,
                            `nickname` TEXT,
                            `lastDigits` TEXT,
                            `openingBalance` REAL NOT NULL DEFAULT 0.0,
                            `openingBalanceDate` TEXT,
                            `isArchived` INTEGER NOT NULL DEFAULT 0,
                            `isLegacyDefault` INTEGER NOT NULL DEFAULT 0,
                            `legacyCode` TEXT,
                            `colorHex` INTEGER,
                            `createdAt` INTEGER NOT NULL,
                            `updatedAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_accounts_workspace_isArchived` ON `financial_accounts` (`workspace`, `isArchived`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_accounts_workspace_legacyCode` ON `financial_accounts` (`workspace`, `legacyCode`)")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `debt_records` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `workspace` TEXT NOT NULL,
                            `direction` TEXT NOT NULL,
                            `personName` TEXT NOT NULL,
                            `personPhone` TEXT,
                            `originalAmount` REAL NOT NULL,
                            `accountId` TEXT NOT NULL,
                            `date` TEXT NOT NULL,
                            `dueDate` TEXT,
                            `note` TEXT,
                            `isArchived` INTEGER NOT NULL DEFAULT 0,
                            `createdAt` INTEGER NOT NULL,
                            `updatedAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_records_workspace_isArchived` ON `debt_records` (`workspace`, `isArchived`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_records_workspace_direction` ON `debt_records` (`workspace`, `direction`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_records_accountId` ON `debt_records` (`accountId`)")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `debt_repayments` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `debtId` TEXT NOT NULL,
                            `workspace` TEXT NOT NULL,
                            `amount` REAL NOT NULL,
                            `accountId` TEXT NOT NULL,
                            `date` TEXT NOT NULL,
                            `note` TEXT,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_repayments_debtId` ON `debt_repayments` (`debtId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_repayments_workspace` ON `debt_repayments` (`workspace`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_repayments_accountId` ON `debt_repayments` (`accountId`)")

                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `nfc_local_scan_history` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `scannedAt` INTEGER NOT NULL,
                            `cardType` TEXT NOT NULL,
                            `cardLabelEn` TEXT NOT NULL,
                            `cardLabelBn` TEXT NOT NULL,
                            `maskedIdentifier` TEXT NOT NULL,
                            `balanceBdt` REAL,
                            `latestTransactionBdt` REAL,
                            `statusSummaryEn` TEXT NOT NULL,
                            `statusSummaryBn` TEXT NOT NULL,
                            `rawDetailsJson` TEXT
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_nfc_local_scan_history_scannedAt` ON `nfc_local_scan_history` (`scannedAt`)")

                    seedData(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }
    }

    @Test
    fun `migration 6 to 7 drops nfc table cleanly while preserving all financial records`() = runBlocking {
        val dbName = "migration_v6_v7_test_${UUID.randomUUID()}.db"

        createV6Database(dbName) { db ->
            db.execSQL(
                """
                INSERT INTO accounting_periods VALUES
                ('PERSONAL_2026-12', 'PERSONAL', '2026-12', '2026-12-01', NULL, 'ACTIVE', '2026-12', 0, NULL, 'NONE', 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, NULL, 1700000000000, NULL)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO transactions VALUES
                ('tx-v6-1', 'income', 48500.75, 'Salary', 'bank', NULL, '2026-12-01', 'Payroll', 1700000001000, 1, 'SYNCED', 'PERSONAL', 'PERSONAL_2026-12', 0, NULL)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO financial_accounts VALUES
                ('personal_bank', 'PERSONAL', 'Main Bank', 'BANK', 'City Bank', NULL, '1234', 0.0, NULL, 0, 1, 'bank', NULL, 1700000000000, 1700000000000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO debt_records VALUES
                ('debt-v6-1', 'PERSONAL', 'LENT', 'Nadia', NULL, 2500.0, 'personal_bank', '2026-12-02', '2026-12-10', NULL, 0, 1700000002000, 1700000002000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO nfc_local_scan_history VALUES
                ('nfc-1', 1700000500000, 'MRT_PASS', 'Dhaka Metro MRT Pass', 'ঢাকা মেট্রো', '****98AB', 420.0, 60.0, 'Balance 420', 'ব্যালেন্স ৪২০', NULL)
                """.trimIndent()
            )
        }

        val migratedDb = Room.databaseBuilder(context, AmarHishabDatabase::class.java, dbName)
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

        try {
            val txs = migratedDb.transactionDao().getAllTransactionsList()
            assertEquals(1, txs.size)
            assertEquals(48500.75, txs.first().amount, 0.001)
            assertEquals(1, migratedDb.accountingPeriodDao().getAllPeriodsList().size)
            assertEquals(1, migratedDb.financialAccountDao().getAllAccountsList().size)
            assertEquals(1, migratedDb.debtDao().getAllDebtsList().size)

            migratedDb.openHelper.writableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='nfc_local_scan_history'"
            ).use { cursor ->
                assertFalse("nfc_local_scan_history table must be dropped in v7", cursor.moveToFirst())
            }
        } finally {
            migratedDb.close()
        }
    }
}
