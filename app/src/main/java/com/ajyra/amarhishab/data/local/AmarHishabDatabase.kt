package com.ajyra.amarhishab.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TransactionEntity::class,
        SavingsGoalEntity::class,
        AccountingPeriodEntity::class,
        FinancialAccountEntity::class,
        DebtRecordEntity::class,
        DebtRepaymentEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AmarHishabDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun accountingPeriodDao(): AccountingPeriodDao
    abstract fun financialAccountDao(): FinancialAccountDao
    abstract fun debtDao(): DebtDao

    companion object {
        @Volatile
        private var INSTANCE: AmarHishabDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                        `isActiveOnDashboard` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `workspace` TEXT NOT NULL DEFAULT 'PERSONAL'")
                db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `workspace` TEXT NOT NULL DEFAULT 'PERSONAL'")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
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

                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `periodId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `isCarryForward` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `sourcePeriodId` TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_workspace_periodId` ON `transactions` (`workspace`, `periodId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_isCarryForward` ON `transactions` (`isCarryForward`)")

                val currentCal = java.util.Calendar.getInstance()
                val currentMonth = String.format(
                    java.util.Locale.US,
                    "%04d-%02d",
                    currentCal.get(java.util.Calendar.YEAR),
                    currentCal.get(java.util.Calendar.MONTH) + 1
                )
                val nowMillis = System.currentTimeMillis()
                val dateRegex = Regex("^\\d{4}-\\d{2}.*")
                val workspaces = listOf("PERSONAL", "BUSINESS")

                for (ws in workspaces) {
                    var minDate: String? = null
                    db.query(
                        "SELECT MIN(`date`) FROM `transactions` WHERE UPPER(TRIM(`workspace`)) = ? AND `syncStatus` != 'PENDING_DELETE' AND `date` != ''",
                        arrayOf(ws)
                    ).use { cursor ->
                        if (cursor.moveToFirst() && !cursor.isNull(0)) {
                            minDate = cursor.getString(0)
                        }
                    }

                    val anchorMonth = minDate?.trim()
                        ?.takeIf { it.length >= 7 && dateRegex.matches(it) }
                        ?.substring(0, 7)
                        ?: currentMonth
                    val startDate = "$anchorMonth-01"
                    val periodId = "${ws}_baseline_$anchorMonth"

                    val cv = android.content.ContentValues().apply {
                        put("id", periodId)
                        put("workspace", ws)
                        put("periodKey", anchorMonth)
                        put("startDate", startDate)
                        putNull("endDate")
                        put("status", AccountingPeriodEntity.STATUS_ACTIVE)
                        put("lastEvaluatedCalendarMonth", currentMonth)
                        put("continuedMonthsCount", 0)
                        putNull("previousPeriodId")
                        put("carryForwardStatus", AccountingPeriodEntity.CF_NONE)
                        put("carryForwardAmount", 0.0)
                        put("carryForwardVariance", 0.0)
                        put("archivedOpeningBalance", 0.0)
                        put("archivedIncome", 0.0)
                        put("archivedExpense", 0.0)
                        put("archivedBalance", 0.0)
                        putNull("archivedWalletSnapshotJson")
                        put("createdAt", nowMillis)
                        putNull("closedAt")
                    }
                    db.insert("accounting_periods", android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE, cv)

                    db.execSQL(
                        "UPDATE `transactions` SET `workspace` = ?, `periodId` = ? WHERE UPPER(TRIM(`workspace`)) = ? AND `periodId` = ''",
                        arrayOf(ws, periodId, ws)
                    )
                }

                // Backfill any orphaned/unrecognized workspace transactions into PERSONAL baseline
                var personalPeriodId: String? = null
                db.query(
                    "SELECT `id` FROM `accounting_periods` WHERE `workspace` = 'PERSONAL' AND `status` = 'ACTIVE' LIMIT 1"
                ).use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) {
                        personalPeriodId = cursor.getString(0)
                    }
                }
                if (personalPeriodId != null) {
                    db.execSQL(
                        "UPDATE `transactions` SET `workspace` = 'PERSONAL', `periodId` = ? WHERE `periodId` = ''",
                        arrayOf(personalPeriodId)
                    )
                }
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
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

                val nowMillis = System.currentTimeMillis()
                for (seed in FinancialAccountEntity.defaultSeedEntities(nowMillis)) {
                    val cv = android.content.ContentValues().apply {
                        put("id", seed.id)
                        put("workspace", seed.workspace)
                        put("name", seed.name)
                        put("categoryType", seed.categoryType)
                        put("providerName", seed.providerName)
                        putNull("nickname")
                        putNull("lastDigits")
                        put("openingBalance", seed.openingBalance)
                        putNull("openingBalanceDate")
                        put("isArchived", 0)
                        put("isLegacyDefault", 1)
                        put("legacyCode", seed.legacyCode)
                        if (seed.colorHex != null) put("colorHex", seed.colorHex) else putNull("colorHex")
                        put("createdAt", seed.createdAt)
                        put("updatedAt", seed.updatedAt)
                    }
                    db.insert("financial_accounts", android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE, cv)
                }
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_nfc_local_scan_history_scannedAt` ON `nfc_local_scan_history` (`scannedAt`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_nfc_local_scan_history_scannedAt`")
                db.execSQL("DROP TABLE IF EXISTS `nfc_local_scan_history`")
            }
        }

        fun getInstance(context: Context): AmarHishabDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AmarHishabDatabase::class.java,
                    "amar_hishab_db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

