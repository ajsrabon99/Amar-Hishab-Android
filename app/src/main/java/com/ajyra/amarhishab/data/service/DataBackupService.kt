package com.ajyra.amarhishab.data.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.ajyra.amarhishab.BuildConfig
import com.ajyra.amarhishab.data.local.AccountingPeriodDao
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.CategoryManager
import com.ajyra.amarhishab.data.local.DebtDao
import com.ajyra.amarhishab.data.local.DebtRecordEntity
import com.ajyra.amarhishab.data.local.DebtRepaymentEntity
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.FinancialAccountDao
import com.ajyra.amarhishab.data.local.FinancialAccountEntity
import com.ajyra.amarhishab.data.local.SavingsGoalDao
import com.ajyra.amarhishab.data.local.SavingsGoalEntity
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.local.TransactionDao
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.CategoryItem
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupAnalysis(
    val isValid: Boolean,
    val transactionCount: Int = 0,
    val personalTransactionCount: Int = 0,
    val businessTransactionCount: Int = 0,
    val categoryCount: Int = 0,
    val goalCount: Int = 0,
    val hasProfileData: Boolean = false,
    val hasProfilePhoto: Boolean = false,
    val hasSettings: Boolean = false,
    val hasSmartSpending: Boolean = false,
    val profileName: String = "",
    val backupDate: String = "",
    val appVersion: String = "",
    val errorReason: String? = null,
    val periodCount: Int = 0,
    val backupFormatVersion: String = "1.3",
    val accountCount: Int = 0,
    val debtCount: Int = 0,
    val repaymentCount: Int = 0
)

data class RestoreResult(
    val success: Boolean,
    val transactionsRestored: Int = 0,
    val personalTransactionsRestored: Int = 0,
    val businessTransactionsRestored: Int = 0,
    val categoriesRestored: Int = 0,
    val goalsRestored: Int = 0,
    val profileRestored: Boolean = false,
    val settingsRestored: Boolean = false,
    val smartSpendingRestored: Boolean = false,
    val budgetsRestored: Int = 0,
    val recurringRestored: Int = 0,
    val remindersRestored: Int = 0,
    val errorMessage: String? = null,
    val periodsRestored: Int = 0,
    val accountsRestored: Int = 0,
    val debtsRestored: Int = 0,
    val repaymentsRestored: Int = 0
)

private data class ParsedBackupPeriod(
    val id: String,
    val workspace: String,
    val periodKey: String,
    val startDate: String,
    val endDate: String?,
    val status: String,
    val lastEvaluatedCalendarMonth: String,
    val continuedMonthsCount: Int,
    val previousPeriodId: String?,
    val carryForwardStatus: String,
    val carryForwardAmount: Double,
    val carryForwardVariance: Double,
    val archivedOpeningBalance: Double,
    val archivedIncome: Double,
    val archivedExpense: Double,
    val archivedBalance: Double,
    val archivedWalletSnapshotJson: String?,
    val createdAt: Long,
    val closedAt: Long?
)

private data class ParsedBackupTransaction(
    val id: String,
    val type: String,
    val typeEnum: TransactionType,
    val amount: Double,
    val category: String,
    val accountCode: String,
    val toAccountCode: String?,
    val date: String,
    val description: String?,
    val createdAt: Long,
    val isSynced: Boolean,
    val syncStatus: String,
    val workspace: String,
    val periodId: String,
    val isCarryForward: Boolean,
    val sourcePeriodId: String?
)

private enum class ActivePeriodMergeMode {
    INSERT_AS_ACTIVE,
    REUSE_SAME_MONTH,
    AUTO_ARCHIVE_INCOMING,
    TAKEOVER_ARCHIVE_LOCAL
}

object DataBackupService {

    private const val TAG = "DataBackupService"
    private const val PREFS_BACKUP = "amar_hishab_backup_prefs"
    private const val KEY_LAST_BACKUP = "key_last_backup_timestamp"
    private const val KEY_LAST_VERIFIED_BACKUP = "key_last_verified_backup_timestamp"
    private const val KEY_AUTO_BACKUP = "key_auto_backup_enabled"
    const val BACKUP_FORMAT_V14 = "1.4"
    const val BACKUP_FORMAT_V15 = "1.5"

    private val validPeriodStatuses = setOf(
        AccountingPeriodEntity.STATUS_ACTIVE,
        AccountingPeriodEntity.STATUS_ARCHIVED
    )
    private val validCarryForwardStatuses = setOf(
        AccountingPeriodEntity.CF_NONE,
        AccountingPeriodEntity.CF_PENDING,
        AccountingPeriodEntity.CF_ACCEPTED,
        AccountingPeriodEntity.CF_DECLINED,
        AccountingPeriodEntity.CF_NOT_APPLICABLE
    )

    fun getLastBackupTime(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_LAST_BACKUP, 0L)
    }

    fun getVerifiedLastBackupTime(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_LAST_VERIFIED_BACKUP, 0L)
    }

    fun isAutoBackupEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_AUTO_BACKUP, false)
    }

    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_AUTO_BACKUP, enabled).apply()
    }

    private fun setLastBackupTime(context: Context, timestamp: Long) {
        val prefs = context.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_LAST_BACKUP, timestamp)
            .putLong(KEY_LAST_VERIFIED_BACKUP, timestamp)
            .apply()
        runCatching {
            com.ajyra.amarhishab.notifications.NotificationPreferenceRepository
                .getInstance(context.applicationContext)
                .clearBackupSnooze()
        }
    }

    suspend fun createBackup(
        context: Context,
        dao: TransactionDao,
        goalDao: SavingsGoalDao,
        customOutputFile: File? = null,
        periodDao: AccountingPeriodDao? = null,
        accountDao: FinancialAccountDao? = null,
        debtDao: DebtDao? = null
    ): File = withContext(Dispatchers.IO) {
        val dateStamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        val fileName = "Amar-Hishab-Backup-$dateStamp.zip"
        val zipFile = customOutputFile ?: File(context.cacheDir, fileName)

        val db by lazy { AmarHishabDatabase.getInstance(context) }
        val effectivePeriodDao = periodDao ?: db.accountingPeriodDao()
        val effectiveAccountDao = accountDao ?: db.financialAccountDao()
        val effectiveDebtDao = debtDao ?: db.debtDao()

        // 1. Accounting Periods JSON (v1.4 - all 19 columns)
        val periods = effectivePeriodDao.getAllPeriodsList()
        val periodArray = JSONArray()
        for (p in periods) {
            val ws = Workspace.fromId(p.workspace).id
            val obj = JSONObject().apply {
                put("id", p.id)
                put("workspace", ws)
                put("periodKey", p.periodKey)
                put("startDate", p.startDate)
                put("endDate", p.endDate ?: JSONObject.NULL)
                put("status", p.status)
                put("lastEvaluatedCalendarMonth", p.lastEvaluatedCalendarMonth)
                put("continuedMonthsCount", p.continuedMonthsCount)
                put("previousPeriodId", p.previousPeriodId ?: JSONObject.NULL)
                put("carryForwardStatus", p.carryForwardStatus)
                put("carryForwardAmount", MoneyMath.normalizeBdt(p.carryForwardAmount))
                put("carryForwardVariance", MoneyMath.normalizeBdt(p.carryForwardVariance))
                put("archivedOpeningBalance", MoneyMath.normalizeBdt(p.archivedOpeningBalance))
                put("archivedIncome", MoneyMath.normalizeBdt(p.archivedIncome))
                put("archivedExpense", MoneyMath.normalizeBdt(p.archivedExpense))
                put("archivedBalance", MoneyMath.normalizeBdt(p.archivedBalance))
                put("archivedWalletSnapshotJson", p.archivedWalletSnapshotJson ?: JSONObject.NULL)
                put("createdAt", p.createdAt)
                put("closedAt", p.closedAt ?: JSONObject.NULL)
            }
            periodArray.put(obj)
        }

        // 2. Transactions JSON (Personal, Business, Incomes, Expenses, Transfers, Carry-Forward)
        val transactions = dao.getAllTransactionsList()
        val txArray = JSONArray()
        var personalCount = 0
        var businessCount = 0

        for (tx in transactions) {
            val ws = if (tx.workspace.equals("BUSINESS", ignoreCase = true)) "BUSINESS" else "PERSONAL"
            if (ws == "BUSINESS") businessCount++ else personalCount++

            val obj = JSONObject().apply {
                put("id", tx.id)
                put("type", tx.type)
                put("amount", MoneyMath.normalizeBdt(tx.amount))
                put("category", tx.category)
                put("accountCode", tx.accountCode)
                put("toAccountCode", tx.toAccountCode ?: "")
                put("date", tx.date)
                put("description", tx.description ?: "")
                put("createdAt", tx.createdAt)
                put("workspace", ws)
                put("periodId", tx.periodId)
                put("isCarryForward", tx.isCarryForward)
                put("sourcePeriodId", tx.sourcePeriodId ?: JSONObject.NULL)
                put("syncStatus", tx.syncStatus)
                put("isSynced", tx.isSynced)
            }
            txArray.put(obj)
        }

        // 3. Custom Categories JSON
        val categoryManager = CategoryManager.getInstance(context)
        val categories: List<CategoryItem> = categoryManager.customCategories.value
        val catArray = JSONArray()
        for (cat in categories) {
            val obj = JSONObject().apply {
                put("id", cat.id)
                put("nameEn", cat.nameEn)
                put("nameBn", cat.nameBn)
                put("type", cat.type.value)
                put("iconName", cat.iconName)
                put("colorHex", cat.colorHex)
                put("workspace", cat.workspace)
            }
            catArray.put(obj)
        }

        // 4. Savings Goals JSON
        val goals = goalDao.getAllGoalsList()
        val goalArray = JSONArray()
        for (g in goals) {
            val obj = JSONObject().apply {
                put("id", g.id)
                put("name", g.name)
                put("targetAmount", g.targetAmount)
                put("savedAmount", g.savedAmount)
                put("targetDate", g.targetDate)
                put("description", g.description ?: "")
                put("iconCategory", g.iconCategory ?: "")
                put("isActiveOnDashboard", g.isActiveOnDashboard)
                put("createdAt", g.createdAt)
                put("workspace", g.workspace)
            }
            goalArray.put(obj)
        }

        // 5. Smart Spending Settings JSON
        val plannerManager = SpendingPlannerManager.getInstance(context)
        val smartSpendingObj = JSONObject().apply {
            put("personalMonthlyLimit", plannerManager.getMonthlyLimit(Workspace.PERSONAL))
            put("businessMonthlyLimit", plannerManager.getMonthlyLimit(Workspace.BUSINESS))
            put("personalRecurringLimit", plannerManager.isRecurringLimitEnabled(Workspace.PERSONAL))
            put("businessRecurringLimit", plannerManager.isRecurringLimitEnabled(Workspace.BUSINESS))
        }

        // 6. User Profile JSON and actual profile photo extraction
        val session = EncryptedSessionManager.getInstance(context)
        val user = session.getSavedUser()
        var profilePhotoBytes: ByteArray? = null
        if (!user.avatarUri.isNullOrBlank()) {
            try {
                val avatarFile = File(user.avatarUri)
                if (avatarFile.exists() && avatarFile.canRead()) {
                    profilePhotoBytes = avatarFile.readBytes()
                } else {
                    val uri = Uri.parse(user.avatarUri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        profilePhotoBytes = stream.readBytes()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Profile photo read note: ${e.message}")
            }
        }

        val profileObj = JSONObject().apply {
            put("name", user.displayName)
            put("email", user.email)
            put("phone", user.phone)
            put("hasPhoto", profilePhotoBytes != null)
            put("photoEntryName", if (profilePhotoBytes != null) "profile_photo.jpg" else "")
        }

        // 7. User Preferences & Settings JSON (strictly non-sensitive, no tokens or passwords)
        val settingsObj = JSONObject().apply {
            put("language", session.getSavedLanguage())
            put("themeMode", session.getSavedTheme())
            put("activeWorkspace", session.getSavedWorkspace().id)
            put("isBalanceHidden", session.isBalanceHidden())
            put("appLockEnabled", session.isAppLockEnabled())
            put("notificationsEnabled", session.areNotificationsEnabled())
            put("expenseRemindersEnabled", session.areExpenseRemindersEnabled())
            put("monthlySummaryEnabled", session.isMonthlySummaryEnabled())
        }

        // 7b. Financial Accounts JSON (v1.5 - strictly non-sensitive: never full bank numbers or PINs)
        val accountsList = effectiveAccountDao.getAllAccountsList()
        val accountsArray = JSONArray()
        for (acc in accountsList) {
            val sanitizedLastDigits = acc.lastDigits
                ?.filter { it.isDigit() }
                ?.takeLast(4)
                ?.takeIf { it.isNotBlank() }
            accountsArray.put(JSONObject().apply {
                put("id", acc.id)
                put("workspace", Workspace.fromId(acc.workspace).id)
                put("name", acc.name)
                put("categoryType", acc.categoryType)
                put("providerName", acc.providerName)
                put("nickname", acc.nickname ?: JSONObject.NULL)
                put("lastDigits", sanitizedLastDigits ?: JSONObject.NULL)
                put("openingBalance", MoneyMath.normalizeBdt(acc.openingBalance))
                put("openingBalanceDate", acc.openingBalanceDate ?: JSONObject.NULL)
                put("isArchived", acc.isArchived)
                put("isLegacyDefault", acc.isLegacyDefault)
                put("legacyCode", acc.legacyCode ?: JSONObject.NULL)
                put("colorHex", acc.colorHex ?: JSONObject.NULL)
                put("createdAt", acc.createdAt)
                put("updatedAt", acc.updatedAt)
            })
        }

        // 7c. Debt Records & Repayments JSON (v1.5)
        val debtRecordsList = effectiveDebtDao.getAllDebtsList()
        val debtsArray = JSONArray()
        for (d in debtRecordsList) {
            debtsArray.put(JSONObject().apply {
                put("id", d.id)
                put("workspace", Workspace.fromId(d.workspace).id)
                put("direction", d.direction)
                put("personName", d.personName)
                put("personPhone", d.personPhone ?: JSONObject.NULL)
                put("originalAmount", MoneyMath.normalizeBdt(d.originalAmount))
                put("accountId", d.accountId)
                put("date", d.date)
                put("dueDate", d.dueDate ?: JSONObject.NULL)
                put("note", d.note ?: JSONObject.NULL)
                put("isArchived", d.isArchived)
                put("createdAt", d.createdAt)
                put("updatedAt", d.updatedAt)
            })
        }

        val debtRepaymentsList = effectiveDebtDao.getAllRepaymentsList()
        val repaymentsArray = JSONArray()
        for (r in debtRepaymentsList) {
            repaymentsArray.put(JSONObject().apply {
                put("id", r.id)
                put("debtId", r.debtId)
                put("workspace", Workspace.fromId(r.workspace).id)
                put("amount", MoneyMath.normalizeBdt(r.amount))
                put("accountId", r.accountId)
                put("date", r.date)
                put("note", r.note ?: JSONObject.NULL)
                put("createdAt", r.createdAt)
            })
        }

        // 8. Metadata JSON (v1.5)
        val metaObj = JSONObject().apply {
            put("appName", "Amar Hishab")
            put("appVersion", BuildConfig.VERSION_NAME)
            put("versionCode", BuildConfig.VERSION_CODE)
            put("backupFormatVersion", BACKUP_FORMAT_V15)
            put("backupTimestamp", System.currentTimeMillis())
            put("backupDateFormatted", SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.US).format(Date()))
            put("periodCount", periods.size)
            put("transactionCount", transactions.size)
            put("personalTransactionCount", personalCount)
            put("businessTransactionCount", businessCount)
            put("categoryCount", categories.size)
            put("goalCount", goals.size)
            put("accountCount", accountsList.size)
            put("debtCount", debtRecordsList.size)
            put("repaymentCount", debtRepaymentsList.size)
            put("hasProfile", true)
            put("hasProfilePhoto", profilePhotoBytes != null)
            put("profileName", user.displayName)
            put("hasSettings", true)
            put("hasSmartSpending", true)
        }

        // 9. Universal compatibility entry (BackupManager format)
        val legacyObj = JSONObject().apply {
            put("version", 2)
            put("timestamp", System.currentTimeMillis())
            put("transactions", txArray)
            val accArr = JSONArray()
            val accounts = listOf("cash", "bkash", "nagad", "bank")
            accounts.forEach { acc ->
                accArr.put(JSONObject().apply {
                    put("id", acc)
                    put("name", acc)
                })
            }
            put("accounts", accArr)
        }

        // Write Zip File
        zipFile.parentFile?.mkdirs()
        FileOutputStream(zipFile).use { fos ->
            ZipOutputStream(fos).use { zos ->
                fun writeZipEntry(name: String, content: String) {
                    val entry = ZipEntry(name)
                    zos.putNextEntry(entry)
                    zos.write(content.toByteArray(StandardCharsets.UTF_8))
                    zos.closeEntry()
                }

                writeZipEntry("backup_metadata.json", metaObj.toString(2))
                writeZipEntry("accounting_periods.json", periodArray.toString(2))
                writeZipEntry("transactions.json", txArray.toString(2))
                writeZipEntry("accounts.json", accountsArray.toString(2))
                writeZipEntry("debt_records.json", debtsArray.toString(2))
                writeZipEntry("debt_repayments.json", repaymentsArray.toString(2))
                writeZipEntry("categories.json", catArray.toString(2))
                writeZipEntry("goals.json", goalArray.toString(2))
                writeZipEntry("smart_spending.json", smartSpendingObj.toString(2))
                writeZipEntry("profile.json", profileObj.toString(2))
                writeZipEntry("settings.json", settingsObj.toString(2))
                writeZipEntry("amar_hishab_backup.json", legacyObj.toString(2))

                // Embed actual profile photo binary if present
                val photoBytesToWrite = profilePhotoBytes
                if (photoBytesToWrite != null && photoBytesToWrite.isNotEmpty()) {
                    val photoEntry = ZipEntry("profile_photo.jpg")
                    zos.putNextEntry(photoEntry)
                    zos.write(photoBytesToWrite)
                    zos.closeEntry()
                }
            }
        }

        setLastBackupTime(context, System.currentTimeMillis())
        zipFile
    }

    fun shareBackupFile(context: Context, file: File, isBengali: Boolean) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, if (isBengali) "আমার হিসাব সম্পূর্ণ ব্যাকআপ" else "Amar Hishab Complete Backup")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = if (isBengali) "ব্যাকআপ ফাইল সংরক্ষণ বা শেয়ার করুন" else "Save or Share Amar Hishab Backup"
        context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
    }

    suspend fun analyzeBackup(context: Context, uri: Uri): BackupAnalysis = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext BackupAnalysis(false, errorReason = "Unable to open backup file")
            analyzeBackupStream(stream)
        } catch (e: Exception) {
            BackupAnalysis(isValid = false, errorReason = "Failed to parse backup ZIP: ${e.message}")
        }
    }

    fun analyzeBackupStream(inputStream: InputStream): BackupAnalysis {
        return try {
            val textFilesMap = mutableMapOf<String, String>()
            var hasPhotoBinary = false

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (isUnsafeZipPath(entry.name)) {
                        return BackupAnalysis(isValid = false, errorReason = "Unsafe archive entry path detected")
                    }
                    if (!entry.isDirectory) {
                        val name = entry.name.lowercase(Locale.US).substringAfterLast('/')
                        val baos = ByteArrayOutputStream()
                        zis.copyTo(baos)
                        if (name == "profile_photo.jpg" || name.endsWith(".jpg") || name.endsWith(".png") || name.endsWith(".jpeg")) {
                            hasPhotoBinary = true
                        } else {
                            textFilesMap[name] = String(baos.toByteArray(), StandardCharsets.UTF_8)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val metaJson = textFilesMap["backup_metadata.json"]
            val hasTx = textFilesMap.containsKey("transactions.json") || textFilesMap.containsKey("amar_hishab_backup.json")
            if (metaJson == null && !hasTx) {
                return BackupAnalysis(
                    isValid = false,
                    errorReason = "Not a valid Amar Hishab backup file (missing backup_metadata.json or transactions.json)"
                )
            }

            var txCount = 0
            var personalTx = 0
            var businessTx = 0
            var catCount = 0
            var goalCount = 0
            var periodCount = 0
            var accountCount = 0
            var debtCount = 0
            var repaymentCount = 0
            var hasProfile = textFilesMap.containsKey("profile.json")
            var hasSettings = textFilesMap.containsKey("settings.json")
            var hasSmartSpending = textFilesMap.containsKey("smart_spending.json")
            var profileName = ""
            var dateStr = "Unknown"
            var verStr = "1.3.0"
            val hasV15Entries = textFilesMap.containsKey("accounts.json") ||
                textFilesMap.containsKey("debt_records.json") ||
                textFilesMap.containsKey("debt_repayments.json")
            var formatVersion = when {
                hasV15Entries -> BACKUP_FORMAT_V15
                textFilesMap.containsKey("accounting_periods.json") -> BACKUP_FORMAT_V14
                else -> "1.3"
            }

            if (metaJson != null) {
                val meta = JSONObject(metaJson)
                txCount = meta.optInt("transactionCount", 0)
                personalTx = meta.optInt("personalTransactionCount", 0)
                businessTx = meta.optInt("businessTransactionCount", 0)
                catCount = meta.optInt("categoryCount", 0)
                goalCount = meta.optInt("goalCount", 0)
                periodCount = meta.optInt("periodCount", 0)
                accountCount = meta.optInt("accountCount", 0)
                debtCount = meta.optInt("debtCount", 0)
                repaymentCount = meta.optInt("repaymentCount", 0)
                hasProfile = meta.optBoolean("hasProfile", hasProfile)
                hasPhotoBinary = meta.optBoolean("hasProfilePhoto", hasPhotoBinary)
                profileName = meta.optString("profileName", "")
                hasSettings = meta.optBoolean("hasSettings", hasSettings)
                hasSmartSpending = meta.optBoolean("hasSmartSpending", hasSmartSpending)
                dateStr = meta.optString("backupDateFormatted", "Unknown")
                verStr = meta.optString("appVersion", "1.3.0")
                formatVersion = meta.optNullableString("backupFormatVersion") ?: formatVersion
            }

            textFilesMap["accounting_periods.json"]?.let {
                try {
                    periodCount = JSONArray(it).length()
                    if (formatVersion != BACKUP_FORMAT_V15) {
                        formatVersion = BACKUP_FORMAT_V14
                    }
                } catch (_: Exception) {}
            }
            textFilesMap["accounts.json"]?.let {
                try {
                    accountCount = JSONArray(it).length()
                    formatVersion = BACKUP_FORMAT_V15
                } catch (_: Exception) {}
            }
            textFilesMap["debt_records.json"]?.let {
                try {
                    debtCount = JSONArray(it).length()
                    formatVersion = BACKUP_FORMAT_V15
                } catch (_: Exception) {}
            }
            textFilesMap["debt_repayments.json"]?.let {
                try {
                    repaymentCount = JSONArray(it).length()
                    formatVersion = BACKUP_FORMAT_V15
                } catch (_: Exception) {}
            }
            textFilesMap["transactions.json"]?.let {
                try {
                    val arr = JSONArray(it)
                    txCount = arr.length()
                    var p = 0
                    var b = 0
                    for (i in 0 until arr.length()) {
                        val ws = arr.getJSONObject(i).optString("workspace", "PERSONAL")
                        if (ws.equals("BUSINESS", ignoreCase = true)) b++ else p++
                    }
                    personalTx = p
                    businessTx = b
                } catch (_: Exception) {}
            }
            textFilesMap["categories.json"]?.let {
                try {
                    catCount = JSONArray(it).length()
                } catch (_: Exception) {}
            }
            textFilesMap["goals.json"]?.let {
                try {
                    goalCount = JSONArray(it).length()
                } catch (_: Exception) {}
            }
            textFilesMap["profile.json"]?.let {
                try {
                    val obj = JSONObject(it)
                    profileName = obj.optString("name", profileName)
                    hasProfile = true
                    if (obj.optBoolean("hasPhoto", false)) {
                        hasPhotoBinary = true
                    }
                } catch (_: Exception) {}
            }

            BackupAnalysis(
                isValid = true,
                transactionCount = txCount,
                personalTransactionCount = personalTx,
                businessTransactionCount = businessTx,
                categoryCount = catCount,
                goalCount = goalCount,
                hasProfileData = hasProfile,
                hasProfilePhoto = hasPhotoBinary,
                hasSettings = hasSettings,
                hasSmartSpending = hasSmartSpending,
                profileName = profileName,
                backupDate = dateStr,
                appVersion = verStr,
                periodCount = periodCount,
                backupFormatVersion = formatVersion,
                accountCount = accountCount,
                debtCount = debtCount,
                repaymentCount = repaymentCount
            )
        } catch (e: Exception) {
            BackupAnalysis(isValid = false, errorReason = "Failed to parse backup ZIP: ${e.message}")
        }
    }

    suspend fun restoreBackup(
        context: Context,
        uri: Uri,
        dao: TransactionDao,
        goalDao: SavingsGoalDao,
        database: AmarHishabDatabase,
        periodDao: AccountingPeriodDao = database.accountingPeriodDao(),
        accountDao: FinancialAccountDao = database.financialAccountDao(),
        debtDao: DebtDao = database.debtDao()
    ): RestoreResult = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext RestoreResult(false, errorMessage = "Cannot open selected backup file")
            restoreBackupStream(context, stream, dao, goalDao, database, periodDao, accountDao, debtDao)
        } catch (e: Exception) {
            RestoreResult(success = false, errorMessage = e.message ?: "Failed to restore backup")
        }
    }

    suspend fun restoreBackupStream(
        context: Context,
        inputStream: InputStream,
        dao: TransactionDao,
        goalDao: SavingsGoalDao,
        database: AmarHishabDatabase,
        periodDao: AccountingPeriodDao = database.accountingPeriodDao(),
        accountDao: FinancialAccountDao = database.financialAccountDao(),
        debtDao: DebtDao = database.debtDao(),
        currentCalendarMonth: String = AccountingPeriodRepository.currentCalendarMonthString()
    ): RestoreResult = withContext(Dispatchers.IO) {
        try {
            val textFilesMap = mutableMapOf<String, String>()
            val binaryFilesMap = mutableMapOf<String, ByteArray>()

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (isUnsafeZipPath(entry.name)) {
                        return@withContext RestoreResult(
                            success = false,
                            errorMessage = "Unsafe archive entry path detected: ${entry.name}"
                        )
                    }
                    if (!entry.isDirectory) {
                        val name = entry.name.lowercase(Locale.US).substringAfterLast('/')
                        val baos = ByteArrayOutputStream()
                        zis.copyTo(baos)
                        val bytes = baos.toByteArray()
                        if (name == "profile_photo.jpg" || name.endsWith(".jpg") || name.endsWith(".png") || name.endsWith(".jpeg")) {
                            binaryFilesMap[name] = bytes
                        } else {
                            textFilesMap[name] = String(bytes, StandardCharsets.UTF_8)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val hasTx = textFilesMap.containsKey("transactions.json") || textFilesMap.containsKey("amar_hishab_backup.json")
            val hasPeriods = textFilesMap.containsKey("accounting_periods.json")
            if (!hasTx && !hasPeriods && !textFilesMap.containsKey("backup_metadata.json")) {
                return@withContext RestoreResult(
                    success = false,
                    errorMessage = "The selected file is not a valid Amar Hishab backup archive."
                )
            }

            val metaObj = textFilesMap["backup_metadata.json"]?.let { JSONObject(it) }
            val declaredFormatVersion = metaObj?.optNullableString("backupFormatVersion")
            val isV14 = hasPeriods || declaredFormatVersion == BACKUP_FORMAT_V14 || declaredFormatVersion == BACKUP_FORMAT_V15
            if ((declaredFormatVersion == BACKUP_FORMAT_V14 || declaredFormatVersion == BACKUP_FORMAT_V15) && !hasPeriods) {
                throw IllegalArgumentException("Malformed v$declaredFormatVersion backup: missing accounting_periods.json")
            }

            // ------------------------------------------------------------------
            // STAGE 1: Parse & validate ENTIRE backup strictly before any writes
            // ------------------------------------------------------------------
            val parsedPeriods = if (hasPeriods) {
                parseAndValidatePeriods(textFilesMap.getValue("accounting_periods.json"))
            } else {
                emptyList()
            }
            val parsedPeriodsById = parsedPeriods.associateBy { it.id }

            // Topological sort validates DAG (no cycles) & orders parent before child
            val sortedPeriods = if (parsedPeriods.isNotEmpty()) {
                topologicalSortPeriods(parsedPeriods)
            } else {
                emptyList()
            }

            val txJsonStr = textFilesMap["transactions.json"]
                ?: textFilesMap["amar_hishab_backup.json"]?.let { legacy ->
                    JSONObject(legacy).optJSONArray("transactions")?.toString()
                }
            val parsedTransactions = if (txJsonStr != null) {
                parseAndValidateTransactions(
                    txJsonStr = txJsonStr,
                    isV14 = isV14,
                    periodsById = parsedPeriodsById
                )
            } else {
                emptyList()
            }

            val parsedAccounts = textFilesMap["accounts.json"]?.let { parseAndValidateAccounts(it) } ?: emptyList()
            val parsedDebts = textFilesMap["debt_records.json"]?.let { parseAndValidateDebts(it) } ?: emptyList()
            val parsedRepayments = textFilesMap["debt_repayments.json"]?.let { parseAndValidateRepayments(it, parsedDebts) } ?: emptyList()

            val parsedGoals = textFilesMap["goals.json"]?.let { parseGoals(it) } ?: emptyList()

            // Pre-validate optional metadata JSON blocks so corrupt files fail cleanly before any mutation
            val parsedProfileObj = textFilesMap["profile.json"]?.let { JSONObject(it) }
            val parsedSettingsObj = textFilesMap["settings.json"]?.let { JSONObject(it) }
            val parsedSmartObj = textFilesMap["smart_spending.json"]?.let { JSONObject(it) }
            val parsedCategoriesArray = textFilesMap["categories.json"]?.let { JSONArray(it) }

            // ------------------------------------------------------------------
            // STAGE 2: Atomic database restore with referential integrity
            // ------------------------------------------------------------------
            var restoredPeriods = 0
            var restoredTx = 0
            var restoredPersonalTx = 0
            var restoredBusinessTx = 0
            var restoredGoals = 0
            var restoredAccounts = 0
            var restoredDebts = 0
            var restoredRepayments = 0

            val now = System.currentTimeMillis()
            val currentMonth = AccountingPeriodRepository.normalizeYearMonth(currentCalendarMonth)
                ?: AccountingPeriodRepository.currentCalendarMonthString()

            database.withTransaction {
                val periodIdMap = mutableMapOf<String, String>()
                val autoArchivedIncomingPeriodIds = mutableSetOf<String>()
                val touchedWorkspaces = mutableSetOf<String>()
                val preservedEmptyPlaceholderIds = mutableMapOf<String, String>()

                if (isV14) {
                    val allDbPeriods = periodDao.getAllPeriodsList()
                    val allUsedPeriodIds = allDbPeriods.map { it.id }.toMutableSet()
                    val periodsByWs = sortedPeriods.groupBy { it.workspace }

                    for ((ws, incPeriodsWs) in periodsByWs) {
                        touchedWorkspaces.add(ws)
                        val localPeriods = periodDao.getPeriodsByWorkspace(ws)
                        val localTxs = dao.getTransactionsByWorkspaceList(ws)

                        val incActive = incPeriodsWs.firstOrNull { it.status == AccountingPeriodEntity.STATUS_ACTIVE }

                        // Empty baseline placeholder can ONLY be replaced by an incoming active period from
                        // the same or newer month (or an earlier period explicitly continued into that month).
                        // Never overwrite a current-month placeholder (e.g. 2026-12) with an older month (e.g. 2026-11).
                        val emptyPlaceholder = if (localPeriods.size == 1) {
                            val candidate = localPeriods[0]
                            val hasAttachedTx = localTxs.any { it.periodId == candidate.id }
                            if (candidate.status == AccountingPeriodEntity.STATUS_ACTIVE &&
                                candidate.previousPeriodId == null &&
                                candidate.carryForwardStatus == AccountingPeriodEntity.CF_NONE &&
                                candidate.continuedMonthsCount == 0 &&
                                !hasAttachedTx
                            ) {
                                candidate
                            } else {
                                null
                            }
                        } else {
                            null
                        }

                        val incActiveLastEval = incActive?.let {
                            AccountingPeriodRepository.normalizeYearMonth(it.lastEvaluatedCalendarMonth) ?: it.periodKey
                        }
                        val incActiveIsContinuedIntoCurrent = incActive != null &&
                            incActive.continuedMonthsCount > 0 &&
                            (incActiveLastEval ?: incActive.periodKey) >= currentMonth
                        val incActiveIsPastUncontinued = incActive != null &&
                            incActive.periodKey < currentMonth &&
                            !incActiveIsContinuedIntoCurrent

                        val canReplaceEmptyPlaceholder = emptyPlaceholder != null && incActive != null && (
                            incActive.periodKey >= emptyPlaceholder.periodKey ||
                                (incActive.continuedMonthsCount > 0 &&
                                    (incActiveLastEval ?: incActive.periodKey) >= emptyPlaceholder.periodKey)
                            )

                        if (canReplaceEmptyPlaceholder && emptyPlaceholder != null) {
                            val placeholderId = emptyPlaceholder.id
                            periodDao.deleteById(placeholderId)
                            allUsedPeriodIds.remove(placeholderId)
                        } else if (emptyPlaceholder != null) {
                            preservedEmptyPlaceholderIds[ws] = emptyPlaceholder.id
                        }

                        val localActive = periodDao.getActivePeriod(ws)
                        val activeMergeMode = when {
                            incActive == null -> ActivePeriodMergeMode.INSERT_AS_ACTIVE
                            localActive == null -> if (incActiveIsPastUncontinued) {
                                ActivePeriodMergeMode.AUTO_ARCHIVE_INCOMING
                            } else {
                                ActivePeriodMergeMode.INSERT_AS_ACTIVE
                            }
                            incActive.periodKey == localActive.periodKey -> ActivePeriodMergeMode.REUSE_SAME_MONTH
                            incActive.periodKey < localActive.periodKey -> ActivePeriodMergeMode.AUTO_ARCHIVE_INCOMING
                            else -> ActivePeriodMergeMode.TAKEOVER_ARCHIVE_LOCAL
                        }

                        // Newer backup takes over ACTIVE: archive existing local active period first
                        if (activeMergeMode == ActivePeriodMergeMode.TAKEOVER_ARCHIVE_LOCAL && localActive != null) {
                            val localActiveTxs = dao.getTransactionsByPeriodList(localActive.id).map { it.toDomain() }
                            val localMetrics = AccountingPeriodRepository.computePeriodMetrics(localActiveTxs)
                            val walletSnapshot = serializeWalletSnapshot(
                                AccountingPeriodRepository.computeWalletPoishaTotals(localTxs.map { it.toDomain() })
                            )
                            val endMonth = if (localActive.continuedMonthsCount > 0) {
                                localActive.lastEvaluatedCalendarMonth
                            } else {
                                localActive.periodKey
                            }
                            val archivedLocal = localActive.copy(
                                status = AccountingPeriodEntity.STATUS_ARCHIVED,
                                endDate = localActive.endDate
                                    ?: AccountingPeriodRepository.lastDayOfMonth(endMonth),
                                archivedOpeningBalance = MoneyMath.toBdt(localMetrics.openingPoisha),
                                archivedIncome = MoneyMath.toBdt(localMetrics.earnedIncomePoisha),
                                archivedExpense = MoneyMath.toBdt(localMetrics.expensePoisha),
                                archivedBalance = MoneyMath.toBdt(localMetrics.availableBalancePoisha),
                                archivedWalletSnapshotJson = walletSnapshot,
                                closedAt = localActive.closedAt ?: now
                            )
                            periodDao.update(archivedLocal)
                        }

                        // Restore incoming periods in topological order (parent before child)
                        for (p in incPeriodsWs) {
                            val mappedPrevId = p.previousPeriodId?.let { origPrev ->
                                periodIdMap[origPrev] ?: origPrev
                            }

                            val isIncomingActive = (incActive != null && p.id == incActive.id)
                            if (isIncomingActive && activeMergeMode == ActivePeriodMergeMode.REUSE_SAME_MONTH && localActive != null) {
                                periodIdMap[p.id] = localActive.id
                                val canAdoptCf = localActive.carryForwardStatus in setOf(
                                    AccountingPeriodEntity.CF_NONE,
                                    AccountingPeriodEntity.CF_PENDING,
                                    AccountingPeriodEntity.CF_NOT_APPLICABLE
                                ) && p.carryForwardStatus in setOf(
                                    AccountingPeriodEntity.CF_ACCEPTED,
                                    AccountingPeriodEntity.CF_DECLINED
                                )
                                val mergedLocal = localActive.copy(
                                    continuedMonthsCount = maxOf(localActive.continuedMonthsCount, p.continuedMonthsCount),
                                    lastEvaluatedCalendarMonth = maxOf(
                                        localActive.lastEvaluatedCalendarMonth,
                                        p.lastEvaluatedCalendarMonth
                                    ),
                                    previousPeriodId = if (canAdoptCf) (mappedPrevId ?: localActive.previousPeriodId) else localActive.previousPeriodId,
                                    carryForwardStatus = if (canAdoptCf) p.carryForwardStatus else localActive.carryForwardStatus,
                                    carryForwardAmount = if (canAdoptCf) p.carryForwardAmount else localActive.carryForwardAmount,
                                    carryForwardVariance = if (canAdoptCf) p.carryForwardVariance else localActive.carryForwardVariance
                                )
                                periodDao.update(mergedLocal)
                                continue
                            }

                            val shouldAutoArchiveIncoming = isIncomingActive &&
                                (activeMergeMode == ActivePeriodMergeMode.AUTO_ARCHIVE_INCOMING || incActiveIsPastUncontinued)
                            val targetStatus = if (shouldAutoArchiveIncoming) {
                                AccountingPeriodEntity.STATUS_ARCHIVED
                            } else {
                                p.status
                            }

                            val targetEndDate = if (targetStatus == AccountingPeriodEntity.STATUS_ARCHIVED) {
                                val endMonth = if (p.continuedMonthsCount > 0) {
                                    p.lastEvaluatedCalendarMonth
                                } else {
                                    p.periodKey
                                }
                                p.endDate ?: AccountingPeriodRepository.lastDayOfMonth(endMonth)
                            } else {
                                null
                            }

                            val existingById = periodDao.getPeriodById(p.id)
                            val isExactSamePeriod = existingById != null &&
                                existingById.workspace == ws &&
                                existingById.periodKey == p.periodKey &&
                                existingById.startDate == p.startDate &&
                                existingById.createdAt == p.createdAt &&
                                existingById.status == targetStatus

                            if (isExactSamePeriod) {
                                periodIdMap[p.id] = p.id
                                continue
                            }

                            val candidateRemapId = deterministicRemappedPeriodId(p, ws, emptySet())
                            val existingRemapped = periodDao.getPeriodById(candidateRemapId)
                            val isExactSameRemapped = existingRemapped != null &&
                                existingRemapped.workspace == ws &&
                                existingRemapped.periodKey == p.periodKey &&
                                existingRemapped.startDate == p.startDate &&
                                existingRemapped.createdAt == p.createdAt &&
                                existingRemapped.status == targetStatus

                            if (isExactSameRemapped) {
                                periodIdMap[p.id] = existingRemapped!!.id
                                continue
                            }

                            val finalId = if (existingById != null || allUsedPeriodIds.contains(p.id)) {
                                deterministicRemappedPeriodId(p, ws, allUsedPeriodIds)
                            } else {
                                p.id
                            }

                            allUsedPeriodIds.add(finalId)
                            periodIdMap[p.id] = finalId

                            val entity = AccountingPeriodEntity(
                                id = finalId,
                                workspace = ws,
                                periodKey = p.periodKey,
                                startDate = p.startDate,
                                endDate = targetEndDate,
                                status = targetStatus,
                                lastEvaluatedCalendarMonth = p.lastEvaluatedCalendarMonth,
                                continuedMonthsCount = p.continuedMonthsCount,
                                previousPeriodId = mappedPrevId,
                                carryForwardStatus = p.carryForwardStatus,
                                carryForwardAmount = p.carryForwardAmount,
                                carryForwardVariance = p.carryForwardVariance,
                                archivedOpeningBalance = p.archivedOpeningBalance,
                                archivedIncome = p.archivedIncome,
                                archivedExpense = p.archivedExpense,
                                archivedBalance = p.archivedBalance,
                                archivedWalletSnapshotJson = p.archivedWalletSnapshotJson,
                                createdAt = p.createdAt,
                                closedAt = if (targetStatus == AccountingPeriodEntity.STATUS_ARCHIVED) {
                                    p.closedAt ?: now
                                } else {
                                    null
                                }
                            )
                            periodDao.insert(entity)
                            restoredPeriods++

                            if (targetStatus == AccountingPeriodEntity.STATUS_ARCHIVED &&
                                p.status == AccountingPeriodEntity.STATUS_ACTIVE
                            ) {
                                autoArchivedIncomingPeriodIds.add(finalId)
                            }
                        }
                    }
                } else {
                    // v1.3 legacy backup: isolate transactions by calendar month.
                    // Any historical month (< currentMonth) goes into an ARCHIVED period so historical
                    // data never pollutes the current month's Dashboard totals.
                    val txByWs = parsedTransactions.groupBy { it.workspace }
                    val usedPeriodIds = periodDao.getAllPeriodsList().map { it.id }.toMutableSet()

                    for ((ws, wsTxs) in txByWs) {
                        touchedWorkspaces.add(ws)
                        val localPeriods = periodDao.getPeriodsByWorkspace(ws)
                        val localTxs = dao.getTransactionsByWorkspaceList(ws)
                        val localActive = periodDao.getActivePeriod(ws)

                        if (localPeriods.size == 1 && localActive != null &&
                            localActive.previousPeriodId == null &&
                            localActive.carryForwardStatus == AccountingPeriodEntity.CF_NONE &&
                            localActive.continuedMonthsCount == 0 &&
                            localTxs.none { it.periodId == localActive.id }
                        ) {
                            preservedEmptyPlaceholderIds[ws] = localActive.id
                        }

                        val txMonths = wsTxs
                            .map { AccountingPeriodRepository.normalizeYearMonth(it.date) ?: currentMonth }
                            .distinct()
                            .sorted()

                        var lastArchivedId: String? = periodDao.getArchivedPeriods(ws)
                            .maxByOrNull { it.periodKey }?.id

                        for (ym in txMonths) {
                            val legacyKey = "LEGACY_${ws}_$ym"
                            if (ym < currentMonth) {
                                val existingArchived = localPeriods.firstOrNull {
                                    it.periodKey == ym && it.status == AccountingPeriodEntity.STATUS_ARCHIVED
                                }
                                if (existingArchived != null) {
                                    periodIdMap[legacyKey] = existingArchived.id
                                    autoArchivedIncomingPeriodIds.add(existingArchived.id)
                                    lastArchivedId = existingArchived.id
                                    continue
                                }

                                val currentActive = periodDao.getActivePeriod(ws)
                                if (currentActive != null && currentActive.periodKey == ym) {
                                    val activeLastEval = AccountingPeriodRepository.normalizeYearMonth(
                                        currentActive.lastEvaluatedCalendarMonth
                                    ) ?: currentActive.periodKey
                                    if (currentActive.continuedMonthsCount > 0 && activeLastEval >= currentMonth) {
                                        periodIdMap[legacyKey] = currentActive.id
                                        continue
                                    } else {
                                        val archivedOld = currentActive.copy(
                                            status = AccountingPeriodEntity.STATUS_ARCHIVED,
                                            endDate = currentActive.endDate ?: AccountingPeriodRepository.lastDayOfMonth(ym),
                                            closedAt = currentActive.closedAt ?: now
                                        )
                                        periodDao.update(archivedOld)
                                        periodIdMap[legacyKey] = archivedOld.id
                                        autoArchivedIncomingPeriodIds.add(archivedOld.id)
                                        lastArchivedId = archivedOld.id
                                        continue
                                    }
                                }

                                val newArchId = generateUniqueBaselineIdFromSet(ws, ym, usedPeriodIds)
                                usedPeriodIds.add(newArchId)
                                val archivedPeriod = AccountingPeriodEntity(
                                    id = newArchId,
                                    workspace = ws,
                                    periodKey = ym,
                                    startDate = "$ym-01",
                                    endDate = AccountingPeriodRepository.lastDayOfMonth(ym),
                                    status = AccountingPeriodEntity.STATUS_ARCHIVED,
                                    lastEvaluatedCalendarMonth = ym,
                                    continuedMonthsCount = 0,
                                    previousPeriodId = lastArchivedId,
                                    carryForwardStatus = AccountingPeriodEntity.CF_NOT_APPLICABLE,
                                    carryForwardAmount = 0.0,
                                    carryForwardVariance = 0.0,
                                    createdAt = now,
                                    closedAt = now
                                )
                                periodDao.insert(archivedPeriod)
                                restoredPeriods++
                                periodIdMap[legacyKey] = newArchId
                                autoArchivedIncomingPeriodIds.add(newArchId)
                                lastArchivedId = newArchId
                            } else {
                                val currentActive = periodDao.getActivePeriod(ws)
                                if (currentActive != null && currentActive.periodKey >= ym) {
                                    periodIdMap[legacyKey] = currentActive.id
                                } else if (currentActive != null) {
                                    val activeLastEval = AccountingPeriodRepository.normalizeYearMonth(
                                        currentActive.lastEvaluatedCalendarMonth
                                    ) ?: currentActive.periodKey
                                    if (currentActive.continuedMonthsCount > 0 && activeLastEval >= ym) {
                                        periodIdMap[legacyKey] = currentActive.id
                                    } else {
                                        val prevMetrics = AccountingPeriodRepository.computePeriodMetrics(
                                            dao.getTransactionsByPeriodList(currentActive.id).map { it.toDomain() }
                                        )
                                        val prevWalletSnap = serializeWalletSnapshot(
                                            AccountingPeriodRepository.computeWalletPoishaTotals(localTxs.map { it.toDomain() })
                                        )
                                        val archivedOld = currentActive.copy(
                                            status = AccountingPeriodEntity.STATUS_ARCHIVED,
                                            endDate = currentActive.endDate
                                                ?: AccountingPeriodRepository.lastDayOfMonth(currentActive.periodKey),
                                            archivedOpeningBalance = MoneyMath.toBdt(prevMetrics.openingPoisha),
                                            archivedIncome = MoneyMath.toBdt(prevMetrics.earnedIncomePoisha),
                                            archivedExpense = MoneyMath.toBdt(prevMetrics.expensePoisha),
                                            archivedBalance = MoneyMath.toBdt(prevMetrics.availableBalancePoisha),
                                            archivedWalletSnapshotJson = prevWalletSnap,
                                            closedAt = currentActive.closedAt ?: now
                                        )
                                        periodDao.update(archivedOld)
                                        lastArchivedId = archivedOld.id
                                        val newActiveId = generateUniqueBaselineIdFromSet(ws, ym, usedPeriodIds)
                                        usedPeriodIds.add(newActiveId)
                                        periodDao.insert(
                                            AccountingPeriodEntity(
                                                id = newActiveId,
                                                workspace = ws,
                                                periodKey = ym,
                                                startDate = "$ym-01",
                                                endDate = null,
                                                status = AccountingPeriodEntity.STATUS_ACTIVE,
                                                lastEvaluatedCalendarMonth = ym,
                                                continuedMonthsCount = 0,
                                                previousPeriodId = lastArchivedId,
                                                carryForwardStatus = AccountingPeriodEntity.CF_NONE,
                                                carryForwardAmount = 0.0,
                                                carryForwardVariance = 0.0,
                                                createdAt = now,
                                                closedAt = null
                                            )
                                        )
                                        restoredPeriods++
                                        periodIdMap[legacyKey] = newActiveId
                                    }
                                } else {
                                    val newActiveId = generateUniqueBaselineIdFromSet(ws, ym, usedPeriodIds)
                                    usedPeriodIds.add(newActiveId)
                                    periodDao.insert(
                                        AccountingPeriodEntity(
                                            id = newActiveId,
                                            workspace = ws,
                                            periodKey = ym,
                                            startDate = "$ym-01",
                                            endDate = null,
                                            status = AccountingPeriodEntity.STATUS_ACTIVE,
                                            lastEvaluatedCalendarMonth = ym,
                                            continuedMonthsCount = 0,
                                            previousPeriodId = lastArchivedId,
                                            carryForwardStatus = AccountingPeriodEntity.CF_NONE,
                                            carryForwardAmount = 0.0,
                                            carryForwardVariance = 0.0,
                                            createdAt = now,
                                            closedAt = null
                                        )
                                    )
                                    restoredPeriods++
                                    periodIdMap[legacyKey] = newActiveId
                                }
                            }
                        }
                    }
                }

                // Restore transactions mapped to final period IDs
                val existingTx = dao.getAllTransactionsList()
                val existingIds = existingTx.map { it.id }.toMutableSet()
                val existingKeys = existingTx.map { txDedupKey(it) }.toMutableSet()
                val existingCfPeriods = existingTx
                    .filter { it.isCarryForward || TransactionType.fromString(it.type) == TransactionType.OPENING_BALANCE }
                    .map { it.periodId }
                    .toMutableSet()

                val toInsertTx = mutableListOf<TransactionEntity>()

                for (ptx in parsedTransactions) {
                    val mappedPeriodId = if (isV14) {
                        periodIdMap[ptx.periodId]
                            ?: throw IllegalStateException("Missing period mapping for ${ptx.periodId}")
                    } else {
                        val txMonth = AccountingPeriodRepository.normalizeYearMonth(ptx.date) ?: currentMonth
                        periodIdMap["LEGACY_${ptx.workspace}_$txMonth"]
                            ?: throw IllegalStateException("Missing legacy baseline period for ${ptx.workspace} $txMonth")
                    }

                    val mappedSourcePeriodId = ptx.sourcePeriodId?.let { origSrc ->
                        periodIdMap[origSrc] ?: origSrc
                    }

                    if (ptx.isCarryForward) {
                        val rewrittenCfId = AccountingPeriodRepository.carryForwardTransactionId(mappedPeriodId)
                        if (existingCfPeriods.contains(mappedPeriodId) || existingIds.contains(rewrittenCfId)) {
                            continue
                        }
                        val cfEntity = TransactionEntity(
                            id = rewrittenCfId,
                            type = TransactionType.OPENING_BALANCE.value,
                            amount = ptx.amount,
                            category = ptx.category.ifBlank { AccountingPeriodRepository.CARRY_FORWARD_CATEGORY },
                            accountCode = ptx.accountCode.ifBlank { AccountingPeriodRepository.CARRY_FORWARD_ACCOUNT },
                            toAccountCode = null,
                            date = ptx.date,
                            description = ptx.description ?: AccountingPeriodRepository.CARRY_FORWARD_DESCRIPTION,
                            createdAt = ptx.createdAt,
                            isSynced = false,
                            syncStatus = SyncStatus.LOCAL_ONLY.name,
                            workspace = ptx.workspace,
                            periodId = mappedPeriodId,
                            isCarryForward = true,
                            sourcePeriodId = mappedSourcePeriodId
                        )
                        toInsertTx.add(cfEntity)
                        existingIds.add(rewrittenCfId)
                        existingCfPeriods.add(mappedPeriodId)
                        if (ptx.workspace == "BUSINESS") restoredBusinessTx++ else restoredPersonalTx++
                    } else {
                        val candidate = TransactionEntity(
                            id = ptx.id,
                            type = ptx.type,
                            amount = ptx.amount,
                            category = ptx.category,
                            accountCode = ptx.accountCode,
                            toAccountCode = ptx.toAccountCode,
                            date = ptx.date,
                            description = ptx.description,
                            createdAt = ptx.createdAt,
                            isSynced = ptx.isSynced,
                            syncStatus = ptx.syncStatus,
                            workspace = ptx.workspace,
                            periodId = mappedPeriodId,
                            isCarryForward = false,
                            sourcePeriodId = null
                        )
                        val key = txDedupKey(candidate)
                        if (!existingIds.contains(candidate.id) && !existingKeys.contains(key)) {
                            toInsertTx.add(candidate)
                            existingIds.add(candidate.id)
                            existingKeys.add(key)
                            if (ptx.workspace == "BUSINESS") restoredBusinessTx++ else restoredPersonalTx++
                        }
                    }
                }

                if (toInsertTx.isNotEmpty()) {
                    dao.insertAll(toInsertTx)
                    restoredTx = toInsertTx.size
                }

                // Compute archived metrics for any incoming ACTIVE periods that were auto-archived
                for (archId in autoArchivedIncomingPeriodIds) {
                    val archPeriod = periodDao.getPeriodById(archId) ?: continue
                    val periodTxs = dao.getTransactionsByPeriodList(archId).map { it.toDomain() }
                    val metrics = AccountingPeriodRepository.computePeriodMetrics(periodTxs)
                    val wsTxs = dao.getTransactionsByWorkspaceList(archPeriod.workspace).map { it.toDomain() }
                    val snapshotJson = serializeWalletSnapshot(
                        AccountingPeriodRepository.computeWalletPoishaTotals(wsTxs)
                    )
                    periodDao.update(
                        archPeriod.copy(
                            archivedOpeningBalance = MoneyMath.toBdt(metrics.openingPoisha),
                            archivedIncome = MoneyMath.toBdt(metrics.earnedIncomePoisha),
                            archivedExpense = MoneyMath.toBdt(metrics.expensePoisha),
                            archivedBalance = MoneyMath.toBdt(metrics.availableBalancePoisha),
                            archivedWalletSnapshotJson = snapshotJson
                        )
                    )
                }

                // Link preserved empty current-month placeholders to newly restored archived history
                // without silently creating any positive carry-forward transaction.
                for ((ws, placeholderId) in preservedEmptyPlaceholderIds) {
                    val placeholder = periodDao.getPeriodById(placeholderId) ?: continue
                    val latestArchived = periodDao.getArchivedPeriods(ws).firstOrNull() ?: continue
                    val hasPositivePrev = MoneyMath.isPositive(latestArchived.archivedBalance)
                    periodDao.update(
                        placeholder.copy(
                            previousPeriodId = latestArchived.id,
                            carryForwardStatus = if (hasPositivePrev) {
                                AccountingPeriodEntity.CF_PENDING
                            } else {
                                AccountingPeriodEntity.CF_NOT_APPLICABLE
                            },
                            carryForwardAmount = 0.0,
                            carryForwardVariance = 0.0
                        )
                    )
                }

                // If a workspace restored ONLY archived periods and has no ACTIVE period yet, create one
                val allDbPeriodsAfter = periodDao.getAllPeriodsList()
                val allWorkspacesWithPeriods = (allDbPeriodsAfter.map { it.workspace } + touchedWorkspaces).toSet()
                for (ws in allWorkspacesWithPeriods) {
                    val activeCount = periodDao.getActiveCountByWorkspace(ws)
                    if (activeCount == 0 && allDbPeriodsAfter.any { it.workspace == ws }) {
                        val latestArchived = periodDao.getArchivedPeriods(ws).firstOrNull()
                        val newActiveId = generateUniqueBaselineId(ws, currentMonth, periodDao)
                        val hasPositivePrev = latestArchived != null && MoneyMath.isPositive(latestArchived.archivedBalance)
                        periodDao.insert(
                            AccountingPeriodEntity(
                                id = newActiveId,
                                workspace = ws,
                                periodKey = currentMonth,
                                startDate = "$currentMonth-01",
                                endDate = null,
                                status = AccountingPeriodEntity.STATUS_ACTIVE,
                                lastEvaluatedCalendarMonth = currentMonth,
                                continuedMonthsCount = 0,
                                previousPeriodId = latestArchived?.id,
                                carryForwardStatus = if (hasPositivePrev) {
                                    AccountingPeriodEntity.CF_PENDING
                                } else {
                                    AccountingPeriodEntity.CF_NOT_APPLICABLE
                                },
                                carryForwardAmount = 0.0,
                                carryForwardVariance = 0.0,
                                createdAt = now,
                                closedAt = null
                            )
                        )
                        restoredPeriods++
                    }
                }

                // Pre-commit referential integrity & single ACTIVE invariant verification
                val verifiedPeriods = periodDao.getAllPeriodsList()
                val validPeriodIds = verifiedPeriods.map { it.id }.toSet()
                val verifiedWorkspaces = verifiedPeriods.map { it.workspace }.toSet()
                for (ws in verifiedWorkspaces) {
                    val count = periodDao.getActiveCountByWorkspace(ws)
                    check(count == 1) {
                        "Single ACTIVE period invariant violated for workspace $ws (found $count)"
                    }
                }
                for (tx in dao.getAllTransactionsList()) {
                    check(tx.periodId.isNotBlank() && validPeriodIds.contains(tx.periodId)) {
                        "Referential integrity violation: transaction ${tx.id} references missing periodId ${tx.periodId}"
                    }
                    val srcId = tx.sourcePeriodId
                    if (srcId != null) {
                        check(validPeriodIds.contains(srcId)) {
                            "Referential integrity violation: transaction ${tx.id} references missing sourcePeriodId $srcId"
                        }
                    }
                }

                // Restore Savings Goals atomically inside the same transaction
                if (parsedGoals.isNotEmpty()) {
                    val existingGoals = goalDao.getAllGoalsList()
                    val existingGoalIds = existingGoals.map { it.id }.toSet()
                    val existingGoalKeys = existingGoals.map {
                        "${Workspace.fromId(it.workspace).id}_${it.name.lowercase(Locale.US).trim()}"
                    }.toSet()

                    val toInsertGoals = parsedGoals.filter { goal ->
                        val goalKey = "${Workspace.fromId(goal.workspace).id}_${goal.name.lowercase(Locale.US).trim()}"
                        !existingGoalIds.contains(goal.id) && !existingGoalKeys.contains(goalKey)
                    }
                    if (toInsertGoals.isNotEmpty()) {
                        goalDao.insertAll(toInsertGoals)
                        restoredGoals = toInsertGoals.size
                    }
                }

                // Ensure default accounts are always seeded (for v1.3, v1.4 & v1.5 compatibility)
                accountDao.insertAllIgnore(FinancialAccountEntity.defaultSeedEntities(now))

                // Restore financial accounts (v1.5)
                if (parsedAccounts.isNotEmpty()) {
                    for (acc in parsedAccounts) {
                        val existing = accountDao.getAccountById(acc.id)
                        if (existing == null) {
                            accountDao.insert(acc)
                            restoredAccounts++
                        } else if (existing.isLegacyDefault && acc.isLegacyDefault) {
                            val localUntouched = existing.openingBalance == 0.0 &&
                                existing.nickname.isNullOrBlank() &&
                                existing.lastDigits.isNullOrBlank() &&
                                !existing.isArchived
                            val incomingCustomized = acc.openingBalance != 0.0 ||
                                !acc.nickname.isNullOrBlank() ||
                                !acc.lastDigits.isNullOrBlank() ||
                                acc.isArchived
                            if (localUntouched && incomingCustomized) {
                                accountDao.update(
                                    existing.copy(
                                        nickname = acc.nickname,
                                        lastDigits = acc.lastDigits,
                                        openingBalance = acc.openingBalance,
                                        openingBalanceDate = acc.openingBalanceDate,
                                        isArchived = acc.isArchived,
                                        colorHex = acc.colorHex ?: existing.colorHex,
                                        updatedAt = now
                                    )
                                )
                                restoredAccounts++
                            }
                        }
                    }
                }

                // Restore debt records & repayments (v1.5)
                if (parsedDebts.isNotEmpty()) {
                    val existingDebtIds = debtDao.getAllDebtsList().map { it.id }.toSet()
                    val newDebts = parsedDebts.filter { !existingDebtIds.contains(it.id) }
                    if (newDebts.isNotEmpty()) {
                        debtDao.insertAllDebts(newDebts)
                        restoredDebts = newDebts.size
                    }
                }

                if (parsedRepayments.isNotEmpty()) {
                    val existingDebtMap = debtDao.getAllDebtsList().associateBy { it.id }
                    val existingRepaymentIds = debtDao.getAllRepaymentsList().map { it.id }.toSet()
                    val candidateRepayments = parsedRepayments.filter { rep ->
                        !existingRepaymentIds.contains(rep.id) && existingDebtMap.containsKey(rep.debtId)
                    }
                    if (candidateRepayments.isNotEmpty()) {
                        // Guard against cumulative overpayment after merge
                        val byDebtId = candidateRepayments.groupBy { it.debtId }
                        for ((debtId, reps) in byDebtId) {
                            val parent = existingDebtMap.getValue(debtId)
                            val existingPaidPoisha = debtDao.getRepaymentsForDebtList(debtId)
                                .sumOf { MoneyMath.toPoisha(it.amount) }
                            val incomingPaidPoisha = reps.sumOf { MoneyMath.toPoisha(it.amount) }
                            val maxPoisha = MoneyMath.toPoisha(parent.originalAmount)
                            check(existingPaidPoisha + incomingPaidPoisha <= maxPoisha) {
                                "Restoring repayments for debt '$debtId' would exceed original amount"
                            }
                        }
                        debtDao.insertAllRepayments(candidateRepayments)
                        restoredRepayments = candidateRepayments.size
                    }
                }
            }

            // ------------------------------------------------------------------
            // STAGE 3: Apply profile, preferences, settings & categories ONLY
            // after database transaction has committed safely
            // ------------------------------------------------------------------
            val session = EncryptedSessionManager.getInstance(context)
            var restoredCat = 0
            var profileRestored = false
            var settingsRestored = false
            var smartSpendingRestored = false

            var restoredAvatarPath: String? = null
            val photoBytes = binaryFilesMap["profile_photo.jpg"]
                ?: binaryFilesMap.entries.firstOrNull { it.key.endsWith(".jpg") || it.key.endsWith(".png") }?.value

            if (photoBytes != null && photoBytes.isNotEmpty()) {
                try {
                    val avatarFile = File(context.filesDir, "user_avatar_${System.currentTimeMillis()}.jpg")
                    context.filesDir.listFiles { _, name -> name.startsWith("user_avatar") }?.forEach { it.delete() }
                    avatarFile.writeBytes(photoBytes)
                    restoredAvatarPath = avatarFile.absolutePath
                    session.updateProfileAvatar(restoredAvatarPath)
                } catch (e: Exception) {
                    Log.w(TAG, "Profile photo extraction note: ${e.message}")
                }
            }

            parsedProfileObj?.let { obj ->
                val name = obj.optString("name", "AJ SRABON").ifBlank { "AJ SRABON" }
                val email = obj.optString("email", "ashrafuzzamansrabon@gmail.com")
                val phone = obj.optString("phone", "+8801XXXXXXXXX")
                session.saveUserProfile(name, email, phone, restoredAvatarPath)
                profileRestored = true
            }

            parsedSettingsObj?.let { obj ->
                if (obj.has("language")) session.setLanguage(obj.getString("language"))
                if (obj.has("themeMode")) session.setTheme(obj.getString("themeMode"))
                if (obj.has("activeWorkspace")) session.setWorkspace(Workspace.fromId(obj.getString("activeWorkspace")))
                if (obj.has("isBalanceHidden")) session.setBalanceHidden(obj.getBoolean("isBalanceHidden"))
                if (obj.has("notificationsEnabled")) session.setNotificationsEnabled(obj.getBoolean("notificationsEnabled"))
                if (obj.has("expenseRemindersEnabled")) session.setExpenseReminders(obj.getBoolean("expenseRemindersEnabled"))
                if (obj.has("monthlySummaryEnabled")) session.setMonthlySummaryEnabled(obj.getBoolean("monthlySummaryEnabled"))
                if (obj.has("appLockEnabled")) session.setAppLockEnabled(obj.getBoolean("appLockEnabled"))
                com.ajyra.amarhishab.notifications.ExpenseReminderScheduler.syncSchedule(context)
                settingsRestored = true
            }

            parsedSmartObj?.let { obj ->
                val planner = SpendingPlannerManager.getInstance(context)
                if (obj.has("personalMonthlyLimit")) {
                    planner.setMonthlyLimit(Workspace.PERSONAL, obj.getDouble("personalMonthlyLimit"))
                }
                if (obj.has("businessMonthlyLimit")) {
                    planner.setMonthlyLimit(Workspace.BUSINESS, obj.getDouble("businessMonthlyLimit"))
                }
                if (obj.has("personalRecurringLimit")) {
                    planner.setRecurringLimitEnabled(Workspace.PERSONAL, obj.getBoolean("personalRecurringLimit"))
                }
                if (obj.has("businessRecurringLimit")) {
                    planner.setRecurringLimitEnabled(Workspace.BUSINESS, obj.getBoolean("businessRecurringLimit"))
                }
                smartSpendingRestored = true
            }

            parsedCategoriesArray?.let { catArray ->
                val categoryManager = CategoryManager.getInstance(context)
                for (i in 0 until catArray.length()) {
                    val obj = catArray.getJSONObject(i)
                    val id = obj.optString("id", "")
                    val nameEn = obj.optString("nameEn", "")
                    val nameBn = obj.optString("nameBn", nameEn)
                    val typeStr = obj.optString("type", "EXPENSE")
                    val type = if (typeStr.equals("INCOME", ignoreCase = true)) TransactionType.INCOME else TransactionType.EXPENSE
                    val iconName = obj.optString("iconName", "Category")
                    val colorHex = obj.optLong("colorHex", if (type == TransactionType.INCOME) 0xFF00897BL else 0xFFE65100L)
                    val workspace = obj.optString("workspace", "ALL")

                    val targetName = nameEn.ifBlank { nameBn }
                    if (targetName.isNotBlank() && !categoryManager.isDuplicateName(targetName, type)) {
                        categoryManager.addCategory(
                            name = targetName,
                            type = type,
                            colorHex = colorHex,
                            iconName = iconName,
                            workspace = workspace,
                            customId = id.takeIf { it.isNotBlank() },
                            nameBn = nameBn.takeIf { it.isNotBlank() }
                        )
                        restoredCat++
                    }
                }
            }

            RestoreResult(
                success = true,
                transactionsRestored = restoredTx,
                personalTransactionsRestored = restoredPersonalTx,
                businessTransactionsRestored = restoredBusinessTx,
                categoriesRestored = restoredCat,
                goalsRestored = restoredGoals,
                profileRestored = profileRestored,
                settingsRestored = settingsRestored,
                smartSpendingRestored = smartSpendingRestored,
                budgetsRestored = 0,
                recurringRestored = 0,
                remindersRestored = 0,
                periodsRestored = restoredPeriods,
                accountsRestored = restoredAccounts,
                debtsRestored = restoredDebts,
                repaymentsRestored = restoredRepayments
            )
        } catch (e: Exception) {
            RestoreResult(
                success = false,
                errorMessage = e.message ?: "Failed to safely restore backup"
            )
        }
    }

    private fun parseAndValidatePeriods(jsonStr: String): List<ParsedBackupPeriod> {
        val arr = JSONArray(jsonStr)
        val result = mutableListOf<ParsedBackupPeriod>()
        val seenIds = mutableSetOf<String>()
        val activeWsSeen = mutableSetOf<String>()

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optNullableString("id")
                ?: throw IllegalArgumentException("Period at index $i has blank id")
            if (!seenIds.add(id)) {
                throw IllegalArgumentException("Duplicate accounting period id in backup: $id")
            }

            val rawWs = obj.optNullableString("workspace")
                ?: throw IllegalArgumentException("Period $id missing workspace")
            val ws = when {
                rawWs.equals("PERSONAL", ignoreCase = true) -> Workspace.PERSONAL.id
                rawWs.equals("BUSINESS", ignoreCase = true) -> Workspace.BUSINESS.id
                else -> throw IllegalArgumentException("Invalid period workspace for $id: $rawWs")
            }

            val periodKey = obj.optNullableString("periodKey")
                ?: throw IllegalArgumentException("Period $id missing periodKey")
            val startDate = obj.optNullableString("startDate")
                ?: throw IllegalArgumentException("Period $id missing startDate")
            val endDate = obj.optNullableString("endDate")

            val status = obj.optNullableString("status")?.uppercase(Locale.US)
                ?: throw IllegalArgumentException("Period $id missing status")
            if (status !in validPeriodStatuses) {
                throw IllegalArgumentException("Invalid status for period $id: $status")
            }
            if (status == AccountingPeriodEntity.STATUS_ACTIVE && !activeWsSeen.add(ws)) {
                throw IllegalArgumentException("Multiple ACTIVE periods in backup for workspace $ws")
            }

            val lastEval = obj.optNullableString("lastEvaluatedCalendarMonth") ?: periodKey
            val continuedCount = obj.optInt("continuedMonthsCount", 0)
            if (continuedCount < 0) {
                throw IllegalArgumentException("Negative continuedMonthsCount for period $id")
            }

            val previousPeriodId = obj.optNullableString("previousPeriodId")
            val cfStatus = obj.optNullableString("carryForwardStatus")?.uppercase(Locale.US)
                ?: AccountingPeriodEntity.CF_NONE
            if (cfStatus !in validCarryForwardStatuses) {
                throw IllegalArgumentException("Invalid carryForwardStatus for period $id: $cfStatus")
            }

            val cfAmount = requireFiniteDouble(obj, "carryForwardAmount", 0.0, id)
            val cfVariance = requireFiniteDouble(obj, "carryForwardVariance", 0.0, id)
            val archOpening = requireFiniteDouble(obj, "archivedOpeningBalance", 0.0, id)
            val archIncome = requireFiniteDouble(obj, "archivedIncome", 0.0, id)
            val archExpense = requireFiniteDouble(obj, "archivedExpense", 0.0, id)
            val archBalance = requireFiniteDouble(obj, "archivedBalance", 0.0, id)
            val walletSnapshot = obj.optNullableString("archivedWalletSnapshotJson")
            val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            val closedAt = obj.optNullableLong("closedAt")

            result.add(
                ParsedBackupPeriod(
                    id = id,
                    workspace = ws,
                    periodKey = periodKey,
                    startDate = startDate,
                    endDate = endDate,
                    status = status,
                    lastEvaluatedCalendarMonth = lastEval,
                    continuedMonthsCount = continuedCount,
                    previousPeriodId = previousPeriodId,
                    carryForwardStatus = cfStatus,
                    carryForwardAmount = MoneyMath.normalizeBdt(cfAmount),
                    carryForwardVariance = MoneyMath.normalizeBdt(cfVariance),
                    archivedOpeningBalance = MoneyMath.toBdt(MoneyMath.toPoisha(archOpening)),
                    archivedIncome = MoneyMath.normalizeBdt(archIncome),
                    archivedExpense = MoneyMath.normalizeBdt(archExpense),
                    archivedBalance = MoneyMath.normalizeBdt(archBalance),
                    archivedWalletSnapshotJson = walletSnapshot,
                    createdAt = createdAt,
                    closedAt = closedAt
                )
            )
        }

        // Validate previousPeriodId references & workspace boundaries
        val byId = result.associateBy { it.id }
        for (p in result) {
            val prevId = p.previousPeriodId ?: continue
            val prev = byId[prevId]
                ?: throw IllegalArgumentException("Dangling previousPeriodId '$prevId' on period '${p.id}'")
            if (prev.workspace != p.workspace) {
                throw IllegalArgumentException("Cross-workspace previousPeriodId '${p.id}' -> '$prevId'")
            }
        }

        return result
    }

    private fun topologicalSortPeriods(periods: List<ParsedBackupPeriod>): List<ParsedBackupPeriod> {
        val byId = periods.associateBy { it.id }
        val state = mutableMapOf<String, Int>() // 0/absent=unvisited, 1=visiting, 2=visited
        val ordered = mutableListOf<ParsedBackupPeriod>()

        fun dfs(p: ParsedBackupPeriod) {
            when (state[p.id]) {
                2 -> return
                1 -> throw IllegalArgumentException("Cycle detected in accounting period chain at '${p.id}'")
            }
            state[p.id] = 1
            val prevId = p.previousPeriodId
            if (prevId != null) {
                val parent = byId[prevId]
                    ?: throw IllegalArgumentException("Missing parent period '$prevId'")
                dfs(parent)
            }
            state[p.id] = 2
            ordered.add(p)
        }

        for (p in periods) {
            if (state[p.id] != 2) {
                dfs(p)
            }
        }
        return ordered
    }

    private fun parseAndValidateTransactions(
        txJsonStr: String,
        isV14: Boolean,
        periodsById: Map<String, ParsedBackupPeriod>
    ): List<ParsedBackupTransaction> {
        val txArray = JSONArray(txJsonStr)
        val result = mutableListOf<ParsedBackupTransaction>()
        val todayDefault = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        for (i in 0 until txArray.length()) {
            val obj = txArray.getJSONObject(i)
            val id = obj.optNullableString("id") ?: UUID.randomUUID().toString()
            if (!obj.has("amount") || obj.isNull("amount")) {
                throw IllegalArgumentException("Corrupted transaction at index $i: missing amount")
            }
            val rawAmount = obj.getDouble("amount")
            if (!rawAmount.isFinite() || rawAmount < 0.0 || MoneyMath.toPoishaOrNull(rawAmount) == null) {
                throw IllegalArgumentException("Corrupted transaction '$id': invalid amount $rawAmount")
            }
            val normalizedAmount = MoneyMath.normalizeBdt(rawAmount)

            val rawDate = obj.optNullableString("date") ?: todayDefault
            val typeStr = obj.optNullableString("type") ?: "EXPENSE"
            val typeEnum = TransactionType.fromString(typeStr)
            if (typeEnum == TransactionType.UNKNOWN) {
                throw IllegalArgumentException("Invalid transaction type '$typeStr' on transaction '$id'")
            }

            val category = obj.optNullableString("category") ?: "Other"
            val accountCode = obj.optNullableString("accountCode")
                ?: obj.optNullableString("account")
                ?: "cash"
            val toAccountCode = obj.optNullableString("toAccountCode")
            val desc = obj.optNullableString("description") ?: obj.optNullableString("note")
            val createdAt = obj.optLong("createdAt", obj.optLong("timestamp", System.currentTimeMillis()))

            val wsRaw = obj.optNullableString("workspace") ?: "PERSONAL"
            val normalizedWs = if (wsRaw.equals("BUSINESS", ignoreCase = true)) {
                Workspace.BUSINESS.id
            } else if (wsRaw.equals("PERSONAL", ignoreCase = true)) {
                Workspace.PERSONAL.id
            } else if (isV14) {
                throw IllegalArgumentException("Invalid workspace '$wsRaw' on transaction '$id'")
            } else {
                Workspace.PERSONAL.id
            }

            val isCarryForward = obj.optBoolean("isCarryForward", false) ||
                typeEnum == TransactionType.OPENING_BALANCE
            val periodId = obj.optNullableString("periodId") ?: ""
            val sourcePeriodId = obj.optNullableString("sourcePeriodId")

            if (isV14) {
                if (periodId.isBlank()) {
                    throw IllegalArgumentException("Transaction '$id' is missing periodId in v1.4 backup")
                }
                val targetPeriod = periodsById[periodId]
                    ?: throw IllegalArgumentException("Dangling periodId '$periodId' on transaction '$id'")
                if (targetPeriod.workspace != normalizedWs) {
                    throw IllegalArgumentException("Transaction '$id' workspace '$normalizedWs' mismatches period workspace '${targetPeriod.workspace}'")
                }
                if (sourcePeriodId != null) {
                    val srcPeriod = periodsById[sourcePeriodId]
                        ?: throw IllegalArgumentException("Dangling sourcePeriodId '$sourcePeriodId' on transaction '$id'")
                    if (srcPeriod.workspace != normalizedWs) {
                        throw IllegalArgumentException("Transaction '$id' sourcePeriodId workspace mismatch")
                    }
                }
            }

            val resolvedSyncStatus: String
            val resolvedIsSynced: Boolean
            if (isCarryForward) {
                resolvedSyncStatus = SyncStatus.LOCAL_ONLY.name
                resolvedIsSynced = false
            } else {
                val parsedStatus = SyncStatus.fromStringOrNull(obj.optNullableString("syncStatus"))
                if (parsedStatus != null && parsedStatus != SyncStatus.PENDING_DELETE) {
                    resolvedSyncStatus = parsedStatus.name
                    resolvedIsSynced = obj.optBoolean("isSynced", parsedStatus == SyncStatus.SYNCED)
                } else {
                    resolvedSyncStatus = SyncStatus.SYNCED.name
                    resolvedIsSynced = false
                }
            }

            result.add(
                ParsedBackupTransaction(
                    id = id,
                    type = typeEnum.value,
                    typeEnum = typeEnum,
                    amount = normalizedAmount,
                    category = category,
                    accountCode = accountCode,
                    toAccountCode = toAccountCode,
                    date = rawDate,
                    description = desc,
                    createdAt = createdAt,
                    isSynced = resolvedIsSynced,
                    syncStatus = resolvedSyncStatus,
                    workspace = normalizedWs,
                    periodId = periodId,
                    isCarryForward = isCarryForward,
                    sourcePeriodId = sourcePeriodId
                )
            )
        }
        return result
    }

    private fun parseGoals(goalJsonStr: String): List<SavingsGoalEntity> {
        val goalArray = JSONArray(goalJsonStr)
        val result = mutableListOf<SavingsGoalEntity>()
        for (i in 0 until goalArray.length()) {
            val obj = goalArray.getJSONObject(i)
            val id = obj.optNullableString("id") ?: UUID.randomUUID().toString()
            val name = obj.getString("name")
            val targetAmount = obj.getDouble("targetAmount")
            val savedAmount = obj.optDouble("savedAmount", 0.0)
            if (!targetAmount.isFinite() || !savedAmount.isFinite()) {
                throw IllegalArgumentException("Corrupted savings goal '$id'")
            }
            val ws = Workspace.fromId(obj.optNullableString("workspace")).id
            result.add(
                SavingsGoalEntity(
                    id = id,
                    name = name,
                    targetAmount = targetAmount,
                    savedAmount = savedAmount,
                    targetDate = obj.getString("targetDate"),
                    description = obj.optNullableString("description"),
                    iconCategory = obj.optNullableString("iconCategory"),
                    isActiveOnDashboard = obj.optBoolean("isActiveOnDashboard", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    workspace = ws
                )
            )
        }
        return result
    }

    private fun parseAndValidateAccounts(jsonStr: String): List<FinancialAccountEntity> {
        val arr = JSONArray(jsonStr)
        val result = mutableListOf<FinancialAccountEntity>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optNullableString("id")
                ?: throw IllegalArgumentException("Account at index $i has blank id")
            if (!seenIds.add(id)) {
                throw IllegalArgumentException("Duplicate account id in backup: $id")
            }
            val rawWs = obj.optNullableString("workspace")
                ?: throw IllegalArgumentException("Account $id missing workspace")
            val ws = when {
                rawWs.equals("PERSONAL", ignoreCase = true) -> Workspace.PERSONAL.id
                rawWs.equals("BUSINESS", ignoreCase = true) -> Workspace.BUSINESS.id
                else -> throw IllegalArgumentException("Invalid workspace '$rawWs' on account '$id'")
            }
            val name = obj.optNullableString("name")
                ?: throw IllegalArgumentException("Account $id has blank name")
            val rawCat = obj.optNullableString("categoryType")
                ?: throw IllegalArgumentException("Account $id missing categoryType")
            val catEnum = AccountCategoryType.fromCodeOrNull(rawCat)
                ?: throw IllegalArgumentException("Invalid categoryType '$rawCat' on account '$id'")
            val providerName = obj.optNullableString("providerName") ?: catEnum.titleEn
            val openingBalance = requireFiniteDouble(obj, "openingBalance", 0.0, id)
            if (openingBalance < 0.0) {
                throw IllegalArgumentException("Negative openingBalance on account '$id'")
            }
            val sanitizedLastDigits = obj.optNullableString("lastDigits")
                ?.filter { it.isDigit() }
                ?.takeLast(4)
                ?.takeIf { it.isNotBlank() }

            result.add(
                FinancialAccountEntity(
                    id = id,
                    workspace = ws,
                    name = name,
                    categoryType = catEnum.code,
                    providerName = providerName,
                    nickname = obj.optNullableString("nickname"),
                    lastDigits = sanitizedLastDigits,
                    openingBalance = MoneyMath.normalizeBdt(openingBalance),
                    openingBalanceDate = obj.optNullableString("openingBalanceDate"),
                    isArchived = obj.optBoolean("isArchived", false),
                    isLegacyDefault = obj.optBoolean("isLegacyDefault", false),
                    legacyCode = obj.optNullableString("legacyCode"),
                    colorHex = obj.optNullableLong("colorHex"),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        return result
    }

    private fun parseAndValidateDebts(jsonStr: String): List<DebtRecordEntity> {
        val arr = JSONArray(jsonStr)
        val result = mutableListOf<DebtRecordEntity>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optNullableString("id")
                ?: throw IllegalArgumentException("Debt at index $i has blank id")
            if (!seenIds.add(id)) {
                throw IllegalArgumentException("Duplicate debt id in backup: $id")
            }
            val rawWs = obj.optNullableString("workspace")
                ?: throw IllegalArgumentException("Debt $id missing workspace")
            val ws = when {
                rawWs.equals("PERSONAL", ignoreCase = true) -> Workspace.PERSONAL.id
                rawWs.equals("BUSINESS", ignoreCase = true) -> Workspace.BUSINESS.id
                else -> throw IllegalArgumentException("Invalid workspace '$rawWs' on debt '$id'")
            }
            val rawDir = obj.optNullableString("direction")
                ?: throw IllegalArgumentException("Debt $id missing direction")
            val dirEnum = DebtDirection.fromCodeOrNull(rawDir)
                ?: throw IllegalArgumentException("Invalid debt direction '$rawDir' on debt '$id'")
            val personName = obj.optNullableString("personName")
                ?: throw IllegalArgumentException("Debt $id has blank personName")
            if (!obj.has("originalAmount") || obj.isNull("originalAmount")) {
                throw IllegalArgumentException("Debt $id missing originalAmount")
            }
            val amount = requireFiniteDouble(obj, "originalAmount", 0.0, id)
            if (amount <= 0.0) {
                throw IllegalArgumentException("Non-positive originalAmount on debt '$id'")
            }
            val accountId = obj.optNullableString("accountId")
                ?: throw IllegalArgumentException("Debt $id missing accountId")
            val date = obj.optNullableString("date")
                ?: throw IllegalArgumentException("Debt $id missing date")

            result.add(
                DebtRecordEntity(
                    id = id,
                    workspace = ws,
                    direction = dirEnum.code,
                    personName = personName,
                    personPhone = obj.optNullableString("personPhone"),
                    originalAmount = MoneyMath.normalizeBdt(amount),
                    accountId = accountId,
                    date = date,
                    dueDate = obj.optNullableString("dueDate"),
                    note = obj.optNullableString("note"),
                    isArchived = obj.optBoolean("isArchived", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        return result
    }

    private fun parseAndValidateRepayments(
        jsonStr: String,
        debts: List<DebtRecordEntity>
    ): List<DebtRepaymentEntity> {
        val arr = JSONArray(jsonStr)
        val result = mutableListOf<DebtRepaymentEntity>()
        val seenIds = mutableSetOf<String>()
        val debtsById = debts.associateBy { it.id }
        val paidPoishaByDebt = mutableMapOf<String, Long>()

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optNullableString("id")
                ?: throw IllegalArgumentException("Repayment at index $i has blank id")
            if (!seenIds.add(id)) {
                throw IllegalArgumentException("Duplicate repayment id in backup: $id")
            }
            val debtId = obj.optNullableString("debtId")
                ?: throw IllegalArgumentException("Repayment $id missing debtId")
            val parentDebt = debtsById[debtId]
                ?: throw IllegalArgumentException("Dangling debtId '$debtId' on repayment '$id'")
            val rawWs = obj.optNullableString("workspace")
                ?: throw IllegalArgumentException("Repayment $id missing workspace")
            val ws = when {
                rawWs.equals("PERSONAL", ignoreCase = true) -> Workspace.PERSONAL.id
                rawWs.equals("BUSINESS", ignoreCase = true) -> Workspace.BUSINESS.id
                else -> throw IllegalArgumentException("Invalid workspace '$rawWs' on repayment '$id'")
            }
            if (ws != parentDebt.workspace) {
                throw IllegalArgumentException("Cross-workspace repayment '$id' for debt '$debtId'")
            }
            if (!obj.has("amount") || obj.isNull("amount")) {
                throw IllegalArgumentException("Repayment $id missing amount")
            }
            val amount = requireFiniteDouble(obj, "amount", 0.0, id)
            if (amount <= 0.0) {
                throw IllegalArgumentException("Non-positive amount on repayment '$id'")
            }
            val newSum = (paidPoishaByDebt[debtId] ?: 0L) + MoneyMath.toPoisha(amount)
            val maxPoisha = MoneyMath.toPoisha(parentDebt.originalAmount)
            if (newSum > maxPoisha) {
                throw IllegalArgumentException("Repayments exceed originalAmount for debt '$debtId'")
            }
            paidPoishaByDebt[debtId] = newSum

            val accountId = obj.optNullableString("accountId")
                ?: throw IllegalArgumentException("Repayment $id missing accountId")
            val date = obj.optNullableString("date")
                ?: throw IllegalArgumentException("Repayment $id missing date")

            result.add(
                DebtRepaymentEntity(
                    id = id,
                    debtId = debtId,
                    workspace = ws,
                    amount = MoneyMath.normalizeBdt(amount),
                    accountId = accountId,
                    date = date,
                    note = obj.optNullableString("note"),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
        return result
    }

    private fun requireFiniteDouble(obj: JSONObject, key: String, defaultVal: Double, contextId: String): Double {
        if (!obj.has(key) || obj.isNull(key)) return defaultVal
        val v = obj.getDouble(key)
        if (!v.isFinite() || MoneyMath.toPoishaOrNull(v) == null) {
            throw IllegalArgumentException("Non-finite $key on period '$contextId': $v")
        }
        return v
    }

    private fun deterministicRemappedPeriodId(
        period: ParsedBackupPeriod,
        workspace: String,
        usedIds: Set<String>
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${period.id}|$workspace|${period.periodKey}|${period.startDate}|${period.createdAt}".toByteArray(StandardCharsets.UTF_8))
        val shortHash = digest.take(4).joinToString("") { "%02x".format(it) }
        val baseCandidate = "${period.id}_r_$shortHash"
        if (!usedIds.contains(baseCandidate)) return baseCandidate
        var suffix = 1
        while (usedIds.contains("${baseCandidate}_$suffix")) {
            suffix++
        }
        return "${baseCandidate}_$suffix"
    }

    private suspend fun generateUniqueBaselineId(
        ws: String,
        periodKey: String,
        periodDao: AccountingPeriodDao
    ): String {
        val baseId = "${ws}_$periodKey"
        if (periodDao.getPeriodById(baseId) == null) return baseId
        var idx = 1
        while (periodDao.getPeriodById("${baseId}_$idx") != null) {
            idx++
        }
        return "${baseId}_$idx"
    }

    private fun generateUniqueBaselineIdFromSet(
        ws: String,
        periodKey: String,
        usedIds: Set<String>
    ): String {
        val baseId = "${ws}_$periodKey"
        if (!usedIds.contains(baseId)) return baseId
        var idx = 1
        while (usedIds.contains("${baseId}_$idx")) {
            idx++
        }
        return "${baseId}_$idx"
    }

    private fun txDedupKey(tx: TransactionEntity): String {
        return "${tx.date.trim()}_${MoneyMath.toPoisha(tx.amount)}_${tx.type.trim().uppercase(Locale.US)}_${tx.category.trim().lowercase(Locale.US)}_${tx.accountCode.trim().lowercase(Locale.US)}_${tx.workspace.trim().uppercase(Locale.US)}_${tx.periodId}"
    }

    private fun serializeWalletSnapshot(totals: com.ajyra.amarhishab.data.repository.WalletPoishaTotals): String {
        return String.format(
            Locale.US,
            """{"cash":%.2f,"bkash":%.2f,"nagad":%.2f,"bank":%.2f,"total":%.2f}""",
            MoneyMath.toBdt(totals.cashPoisha),
            MoneyMath.toBdt(totals.bkashPoisha),
            MoneyMath.toBdt(totals.nagadPoisha),
            MoneyMath.toBdt(totals.bankPoisha),
            MoneyMath.toBdt(totals.totalPoisha)
        )
    }

    private fun isUnsafeZipPath(entryName: String): Boolean {
        val normalized = entryName.replace('\\', '/')
        return normalized.startsWith("/") ||
            normalized.contains("../") ||
            normalized == ".." ||
            normalized.endsWith("/..")
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key, "")
        return value.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return optLong(key)
    }
}
