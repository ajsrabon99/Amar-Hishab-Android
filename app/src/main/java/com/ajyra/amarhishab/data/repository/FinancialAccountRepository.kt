package com.ajyra.amarhishab.data.repository

import androidx.room.withTransaction
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.DebtDao
import com.ajyra.amarhishab.data.local.DebtRecordEntity
import com.ajyra.amarhishab.data.local.DebtRepaymentEntity
import com.ajyra.amarhishab.data.local.FinancialAccountDao
import com.ajyra.amarhishab.data.local.FinancialAccountEntity
import com.ajyra.amarhishab.data.local.TransactionDao
import com.ajyra.amarhishab.model.AccountBalanceSummary
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.AccountDependencySummary
import com.ajyra.amarhishab.model.AccountHistoryEntry
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

sealed class DeleteAccountOutcome {
    object PermanentlyDeleted : DeleteAccountOutcome()
    data class BlockedByDependencies(val summary: AccountDependencySummary) : DeleteAccountOutcome()
}

class FinancialAccountRepository(
    private val database: AmarHishabDatabase,
    private val accountDao: FinancialAccountDao = database.financialAccountDao(),
    private val transactionDao: TransactionDao = database.transactionDao(),
    private val debtDao: DebtDao = database.debtDao()
) {

    suspend fun ensureDefaultAccountsSeeded(): Unit = withContext(Dispatchers.IO) {
        accountDao.insertAllIgnore(FinancialAccountEntity.defaultSeedEntities())
    }

    fun observeAccounts(workspace: String): Flow<List<FinancialAccount>> {
        val ws = Workspace.fromId(workspace).id
        return accountDao.observeAccountsByWorkspace(ws).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeActiveAccounts(workspace: String): Flow<List<FinancialAccount>> {
        val ws = Workspace.fromId(workspace).id
        return accountDao.observeActiveAccountsByWorkspace(ws).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeAccountsWithBalances(workspace: String): Flow<List<AccountBalanceSummary>> {
        val ws = Workspace.fromId(workspace).id
        return combine(
            accountDao.observeAccountsByWorkspace(ws),
            transactionDao.getTransactionsByWorkspace(ws),
            debtDao.observeDebtsByWorkspace(ws),
            debtDao.observeRepaymentsByWorkspace(ws)
        ) { accEntities, txEntities, debtEntities, repaymentEntities ->
            val domainAccounts = if (accEntities.isEmpty()) {
                FinancialAccountEntity.defaultSeedEntities()
                    .filter { it.workspace == ws }
                    .map { it.toDomain() }
            } else {
                accEntities.map { it.toDomain() }
            }
            computeAccountBalances(
                accounts = domainAccounts,
                transactions = txEntities.map { it.toDomain() },
                debts = debtEntities,
                repayments = repaymentEntities
            )
        }
    }

    suspend fun getAccountById(accountId: String): FinancialAccount? = withContext(Dispatchers.IO) {
        accountDao.getAccountById(accountId)?.toDomain()
    }

    suspend fun getWorkspaceAccountsList(workspace: String): List<FinancialAccount> = withContext(Dispatchers.IO) {
        val ws = Workspace.fromId(workspace).id
        ensureDefaultAccountsSeeded()
        accountDao.getAccountsByWorkspaceList(ws).map { it.toDomain() }
    }

    suspend fun resolveAccountInWorkspace(workspace: String, rawCodeOrId: String?): FinancialAccount? =
        withContext(Dispatchers.IO) {
            if (rawCodeOrId.isNullOrBlank()) return@withContext null
            val ws = Workspace.fromId(workspace).id
            ensureDefaultAccountsSeeded()
            val accounts = accountDao.getAccountsByWorkspaceList(ws).map { it.toDomain() }
            resolveAccount(rawCodeOrId, accounts)
        }

    suspend fun createAccount(
        workspace: String,
        name: String,
        categoryType: AccountCategoryType,
        providerName: String,
        nickname: String? = null,
        lastDigits: String? = null,
        openingBalance: Double = 0.0,
        openingBalanceDate: String? = null,
        colorHex: Long? = null
    ): NetworkResult<FinancialAccount> = withContext(Dispatchers.IO) {
        val ws = Workspace.fromId(workspace).id
        ensureDefaultAccountsSeeded()

        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter an account name.",
                messageBn = "অনুগ্রহ করে অ্যাকাউন্টের নাম লিখুন।"
            )
        }
        val trimmedProvider = providerName.trim().ifBlank { categoryType.titleEn }
        val sanitizedDigitsResult = validateAndSanitizeLastDigits(lastDigits)
        if (sanitizedDigitsResult is NetworkResult.Error) {
            return@withContext sanitizedDigitsResult
        }
        val cleanLastDigits = (sanitizedDigitsResult as NetworkResult.Success).data

        val openingPoisha = if (openingBalance == 0.0) {
            0L
        } else {
            MoneyMath.toPoishaOrNull(openingBalance) ?: return@withContext NetworkResult.Error(
                messageEn = "Please enter a valid non-negative opening balance.",
                messageBn = "অনুগ্রহ করে সঠিক প্রারম্ভিক ব্যালেন্স লিখুন।"
            )
        }
        if (openingPoisha < 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Opening balance cannot be negative.",
                messageBn = "প্রারম্ভিক ব্যালেন্স ঋণাত্মক হতে পারবে না।"
            )
        }

        val cleanNickname = nickname?.trim()?.takeIf { it.isNotBlank() }
        val existing = accountDao.getAccountsByWorkspaceList(ws)
        val duplicateName = existing.any {
            it.name.equals(trimmedName, ignoreCase = true) &&
                (it.nickname ?: "").equals(cleanNickname ?: "", ignoreCase = true) &&
                !it.isArchived
        }
        if (duplicateName) {
            return@withContext NetworkResult.Error(
                messageEn = "An active account with this name already exists. Add a nickname to distinguish them.",
                messageBn = "এই নামে একটি সক্রিয় অ্যাকাউন্ট ইতিমধ্যে রয়েছে। আলাদা করতে একটি ডাকনাম যোগ করুন।"
            )
        }

        val now = System.currentTimeMillis()
        val id = "acc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = FinancialAccountEntity(
            id = id,
            workspace = ws,
            name = trimmedName,
            categoryType = categoryType.code,
            providerName = trimmedProvider,
            nickname = cleanNickname,
            lastDigits = cleanLastDigits,
            openingBalance = MoneyMath.toBdt(openingPoisha),
            openingBalanceDate = if (openingPoisha > 0L) openingBalanceDate else null,
            isArchived = false,
            isLegacyDefault = false,
            legacyCode = null,
            colorHex = colorHex,
            createdAt = now,
            updatedAt = now
        )
        accountDao.insert(entity)
        NetworkResult.Success(entity.toDomain())
    }

    suspend fun updateAccount(
        accountId: String,
        name: String,
        categoryType: AccountCategoryType,
        providerName: String,
        nickname: String?,
        lastDigits: String?,
        openingBalance: Double,
        colorHex: Long? = null
    ): NetworkResult<FinancialAccount> = withContext(Dispatchers.IO) {
        val existing = accountDao.getAccountById(accountId) ?: return@withContext NetworkResult.Error(
            messageEn = "Account not found.",
            messageBn = "অ্যাকাউন্ট পাওয়া যায়নি।"
        )
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return@withContext NetworkResult.Error(
                messageEn = "Please enter an account name.",
                messageBn = "অনুগ্রহ করে অ্যাকাউন্টের নাম লিখুন।"
            )
        }
        val sanitizedDigitsResult = validateAndSanitizeLastDigits(lastDigits)
        if (sanitizedDigitsResult is NetworkResult.Error) {
            return@withContext sanitizedDigitsResult
        }
        val cleanLastDigits = (sanitizedDigitsResult as NetworkResult.Success).data

        val openingPoisha = if (openingBalance == 0.0) {
            0L
        } else {
            MoneyMath.toPoishaOrNull(openingBalance) ?: return@withContext NetworkResult.Error(
                messageEn = "Invalid opening balance.",
                messageBn = "সঠিক প্রারম্ভিক ব্যালেন্স লিখুন।"
            )
        }
        if (openingPoisha < 0L) {
            return@withContext NetworkResult.Error(
                messageEn = "Opening balance cannot be negative.",
                messageBn = "প্রারম্ভিক ব্যালেন্স ঋণাত্মক হতে পারবে না।"
            )
        }

        val updated = existing.copy(
            name = trimmedName,
            categoryType = categoryType.code,
            providerName = providerName.trim().ifBlank { categoryType.titleEn },
            nickname = nickname?.trim()?.takeIf { it.isNotBlank() },
            lastDigits = cleanLastDigits,
            openingBalance = MoneyMath.toBdt(openingPoisha),
            colorHex = colorHex ?: existing.colorHex,
            updatedAt = System.currentTimeMillis()
        )
        accountDao.update(updated)
        NetworkResult.Success(updated.toDomain())
    }

    suspend fun setAccountArchived(accountId: String, archived: Boolean): NetworkResult<Unit> =
        withContext(Dispatchers.IO) {
            val existing = accountDao.getAccountById(accountId) ?: return@withContext NetworkResult.Error(
                messageEn = "Account not found.",
                messageBn = "অ্যাকাউন্ট পাওয়া যায়নি।"
            )
            if (archived) {
                val activeCount = accountDao.getAccountsByWorkspaceList(existing.workspace)
                    .count { !it.isArchived && it.id != existing.id }
                if (activeCount <= 0) {
                    return@withContext NetworkResult.Error(
                        messageEn = "At least one active account must remain in this workspace.",
                        messageBn = "এই ওয়ার্কস্পেসে অন্তত একটি সক্রিয় অ্যাকাউন্ট থাকতে হবে।"
                    )
                }
            }
            accountDao.setArchived(accountId, archived, System.currentTimeMillis())
            NetworkResult.Success(Unit)
        }

    suspend fun getAccountDependencies(accountId: String): AccountDependencySummary = withContext(Dispatchers.IO) {
        val acc = accountDao.getAccountById(accountId)
            ?: return@withContext AccountDependencySummary(accountId = accountId)
        computeDependenciesInternal(acc)
    }

    suspend fun permanentlyDeleteAccountIfUnused(accountId: String): NetworkResult<DeleteAccountOutcome> =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val acc = accountDao.getAccountById(accountId)
                    ?: return@withTransaction NetworkResult.Error(
                        messageEn = "Account not found.",
                        messageBn = "অ্যাকাউন্ট পাওয়া যায়নি।"
                    )
                val activeRemaining = accountDao.getAccountsByWorkspaceList(acc.workspace)
                    .count { !it.isArchived && it.id != acc.id }
                if (activeRemaining <= 0) {
                    return@withTransaction NetworkResult.Error(
                        messageEn = "At least one active account must remain in this workspace.",
                        messageBn = "এই ওয়ার্কস্পেসে অন্তত একটি সক্রিয় অ্যাকাউন্ট থাকতে হবে।"
                    )
                }

                val deps = computeDependenciesInternal(acc)
                if (deps.hasDependencies) {
                    NetworkResult.Success(DeleteAccountOutcome.BlockedByDependencies(deps))
                } else {
                    accountDao.deleteById(acc.id)
                    NetworkResult.Success(DeleteAccountOutcome.PermanentlyDeleted)
                }
            }
        }

    fun observeAccountHistory(workspace: String, accountId: String): Flow<List<AccountHistoryEntry>> {
        val ws = Workspace.fromId(workspace).id
        return combine(
            accountDao.observeAccountsByWorkspace(ws),
            transactionDao.getTransactionsByWorkspace(ws),
            debtDao.observeDebtsByWorkspace(ws),
            debtDao.observeRepaymentsByWorkspace(ws)
        ) { accounts, txs, debts, repayments ->
            val account = accounts.firstOrNull { it.id == accountId } ?: return@combine emptyList()
            val refSet = buildRefSet(account)
            val entries = mutableListOf<AccountHistoryEntry>()
            val debtMap = debts.associateBy { it.id }

            for (txEntity in txs) {
                if (txEntity.syncStatus == SyncStatus.PENDING_DELETE.name) continue
                val tx = txEntity.toDomain()
                if (tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE || tx.type == TransactionType.UNKNOWN) continue

                val srcMatch = tx.accountCode.lowercase() in refSet
                val dstMatch = !tx.toAccountCode.isNullOrBlank() && tx.toAccountCode.lowercase() in refSet

                when (tx.type) {
                    TransactionType.INCOME -> if (srcMatch) {
                        entries += AccountHistoryEntry.TransactionEntry(tx, isPositiveForAccount = true)
                    }
                    TransactionType.EXPENSE -> if (srcMatch) {
                        entries += AccountHistoryEntry.TransactionEntry(tx, isPositiveForAccount = false)
                    }
                    TransactionType.TRANSFER -> {
                        if (srcMatch) {
                            entries += AccountHistoryEntry.TransactionEntry(tx, isPositiveForAccount = false)
                        }
                        if (dstMatch) {
                            entries += AccountHistoryEntry.TransactionEntry(tx, isPositiveForAccount = true)
                        }
                    }
                    TransactionType.OPENING_BALANCE, TransactionType.UNKNOWN -> Unit
                }
            }

            for (debtEntity in debts) {
                if (debtEntity.accountId.lowercase() in refSet) {
                    val debt = debtEntity.toDomain()
                    entries += AccountHistoryEntry.DebtPrincipalEntry(
                        debt = debt,
                        isPositiveForAccount = debt.direction == DebtDirection.BORROWED
                    )
                }
            }

            for (repEntity in repayments) {
                if (repEntity.accountId.lowercase() in refSet) {
                    val parent = debtMap[repEntity.debtId]
                    val direction = DebtDirection.fromCode(parent?.direction)
                    entries += AccountHistoryEntry.DebtRepaymentEntry(
                        repayment = repEntity.toDomain(),
                        personName = parent?.personName ?: "",
                        direction = direction,
                        isPositiveForAccount = direction == DebtDirection.LENT
                    )
                }
            }

            entries.sortedWith(compareByDescending<AccountHistoryEntry> { it.date }.thenByDescending { it.createdAt })
        }
    }

    private suspend fun computeDependenciesInternal(acc: FinancialAccountEntity): AccountDependencySummary {
        val refs = buildRefSet(acc)
        val txs = transactionDao.getTransactionsByWorkspaceList(acc.workspace)
        var regularTxCount = 0
        var transferOutCount = 0
        var transferInCount = 0
        for (tx in txs) {
            if (tx.syncStatus == SyncStatus.PENDING_DELETE.name) continue
            val isSrc = tx.accountCode.lowercase() in refs
            val isDst = !tx.toAccountCode.isNullOrBlank() && tx.toAccountCode.lowercase() in refs
            if (tx.type.equals(TransactionType.TRANSFER.value, ignoreCase = true)) {
                if (isSrc) transferOutCount++
                if (isDst) transferInCount++
            } else {
                if (isSrc || isDst) regularTxCount++
            }
        }
        val debts = debtDao.getDebtsByWorkspaceList(acc.workspace)
        val debtCount = debts.count { it.accountId.lowercase() in refs }
        val repayments = debtDao.getRepaymentsByWorkspaceList(acc.workspace)
        val repaymentCount = repayments.count { it.accountId.lowercase() in refs }
        val hasOpening = MoneyMath.toPoisha(acc.openingBalance) != 0L

        return AccountDependencySummary(
            accountId = acc.id,
            transactionCount = regularTxCount,
            transferOutCount = transferOutCount,
            transferInCount = transferInCount,
            debtCount = debtCount,
            repaymentCount = repaymentCount,
            hasOpeningBalance = hasOpening
        )
    }

    private fun buildRefSet(acc: FinancialAccountEntity): Set<String> {
        val set = mutableSetOf(acc.id.lowercase())
        if (!acc.legacyCode.isNullOrBlank()) {
            set += acc.legacyCode.lowercase()
        }
        return set
    }

    companion object {
        private val SENSITIVE_KEYWORDS = listOf("pin", "pass", "password", "cvv", "otp", "secret")

        fun validateAndSanitizeLastDigits(raw: String?): NetworkResult<String?> {
            if (raw.isNullOrBlank()) return NetworkResult.Success(null)
            val trimmed = raw.trim()
            val lower = trimmed.lowercase()
            if (SENSITIVE_KEYWORDS.any { lower.contains(it) }) {
                return NetworkResult.Error(
                    messageEn = "Never store PINs, passwords, or full bank account numbers.",
                    messageBn = "কখনোই পিন, পাসওয়ার্ড বা সম্পূর্ণ ব্যাংক অ্যাকাউন্ট নম্বর সংরক্ষণ করবেন না।"
                )
            }
            if (trimmed.length > 6 || trimmed.count { it.isDigit() } > 4) {
                return NetworkResult.Error(
                    messageEn = "For security, only enter up to 4 masked last digits (e.g. 4821), never full account numbers or PINs.",
                    messageBn = "নিরাপত্তার জন্য সম্পূর্ণ অ্যাকাউন্ট নম্বর বা পিন নয়, শুধুমাত্র শেষ ৪টি সংখ্যা (যেমন 4821) দিন।"
                )
            }
            return NetworkResult.Success(trimmed)
        }

        fun resolveAccount(codeOrId: String?, accounts: List<FinancialAccount>): FinancialAccount? {
            if (codeOrId.isNullOrBlank() || accounts.isEmpty()) return null
            val trimmed = codeOrId.trim()
            return accounts.firstOrNull { it.id.equals(trimmed, ignoreCase = true) }
                ?: accounts.firstOrNull { !it.legacyCode.isNullOrBlank() && it.legacyCode.equals(trimmed, ignoreCase = true) }
        }

        fun resolveAccountDisplayName(
            codeOrId: String?,
            accounts: List<FinancialAccount>,
            isBengali: Boolean
        ): String {
            if (codeOrId.isNullOrBlank()) return if (isBengali) "ক্যাশ" else "Cash"
            val matched = resolveAccount(codeOrId, accounts)
            if (matched != null) {
                return if (matched.isLegacyDefault && matched.legacyCode != null && matched.nickname.isNullOrBlank()) {
                    val legacyType = AccountType.fromCodeOrNull(matched.legacyCode)
                    if (legacyType != null && matched.name == legacyType.nameEn || matched.name == "Bank Account") {
                        if (isBengali) legacyType?.displayNameBn ?: matched.displayTitle
                        else legacyType?.displayNameEn ?: matched.displayTitle
                    } else {
                        matched.displayTitle
                    }
                } else {
                    matched.displayTitle
                }
            }
            val legacy = AccountType.fromCodeOrNull(codeOrId)
            return if (legacy != null) {
                if (isBengali) legacy.displayNameBn else legacy.displayNameEn
            } else {
                codeOrId
            }
        }

        fun storageIdentifierForAccount(account: FinancialAccount): String {
            return account.legacyCode?.takeIf { it.isNotBlank() } ?: account.id
        }

        fun computeAccountBalances(
            accounts: List<FinancialAccount>,
            transactions: List<Transaction>,
            debts: List<DebtRecordEntity>,
            repayments: List<DebtRepaymentEntity>
        ): List<AccountBalanceSummary> {
            val balancePoishaMap = LinkedHashMap<String, Long>()
            val txCountMap = LinkedHashMap<String, Int>()
            for (acc in accounts) {
                balancePoishaMap[acc.id] = MoneyMath.toPoisha(acc.openingBalance)
                txCountMap[acc.id] = 0
            }

            fun resolveTargetAccount(rawCode: String?): FinancialAccount? {
                return resolveAccount(rawCode, accounts)
                    ?: accounts.firstOrNull { it.legacyCode == "cash" }
                    ?: accounts.firstOrNull()
            }

            for (tx in transactions) {
                if (tx.syncStatus == SyncStatus.PENDING_DELETE) continue
                if (tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE || tx.type == TransactionType.UNKNOWN) {
                    continue
                }
                val amountPoisha = MoneyMath.toPoisha(tx.amount)
                val srcAcc = resolveTargetAccount(tx.accountCode)
                when (tx.type) {
                    TransactionType.INCOME -> if (srcAcc != null) {
                        balancePoishaMap[srcAcc.id] = MoneyMath.addPoisha(balancePoishaMap[srcAcc.id] ?: 0L, amountPoisha)
                        txCountMap[srcAcc.id] = (txCountMap[srcAcc.id] ?: 0) + 1
                    }
                    TransactionType.EXPENSE -> if (srcAcc != null) {
                        balancePoishaMap[srcAcc.id] = MoneyMath.subtractPoisha(balancePoishaMap[srcAcc.id] ?: 0L, amountPoisha)
                        txCountMap[srcAcc.id] = (txCountMap[srcAcc.id] ?: 0) + 1
                    }
                    TransactionType.TRANSFER -> {
                        if (srcAcc != null) {
                            balancePoishaMap[srcAcc.id] = MoneyMath.subtractPoisha(balancePoishaMap[srcAcc.id] ?: 0L, amountPoisha)
                            txCountMap[srcAcc.id] = (txCountMap[srcAcc.id] ?: 0) + 1
                        }
                        if (!tx.toAccountCode.isNullOrBlank()) {
                            val dstAcc = resolveTargetAccount(tx.toAccountCode)
                            if (dstAcc != null) {
                                balancePoishaMap[dstAcc.id] = MoneyMath.addPoisha(balancePoishaMap[dstAcc.id] ?: 0L, amountPoisha)
                                txCountMap[dstAcc.id] = (txCountMap[dstAcc.id] ?: 0) + 1
                            }
                        }
                    }
                    TransactionType.OPENING_BALANCE, TransactionType.UNKNOWN -> Unit
                }
            }

            val debtDirectionById = mutableMapOf<String, DebtDirection>()
            for (debt in debts) {
                val direction = DebtDirection.fromCode(debt.direction)
                debtDirectionById[debt.id] = direction
                val acc = resolveTargetAccount(debt.accountId) ?: continue
                val principalPoisha = MoneyMath.toPoisha(debt.originalAmount)
                balancePoishaMap[acc.id] = if (direction == DebtDirection.LENT) {
                    MoneyMath.subtractPoisha(balancePoishaMap[acc.id] ?: 0L, principalPoisha)
                } else {
                    MoneyMath.addPoisha(balancePoishaMap[acc.id] ?: 0L, principalPoisha)
                }
                txCountMap[acc.id] = (txCountMap[acc.id] ?: 0) + 1
            }

            for (rep in repayments) {
                val direction = debtDirectionById[rep.debtId] ?: continue
                val acc = resolveTargetAccount(rep.accountId) ?: continue
                val repPoisha = MoneyMath.toPoisha(rep.amount)
                balancePoishaMap[acc.id] = if (direction == DebtDirection.LENT) {
                    MoneyMath.addPoisha(balancePoishaMap[acc.id] ?: 0L, repPoisha)
                } else {
                    MoneyMath.subtractPoisha(balancePoishaMap[acc.id] ?: 0L, repPoisha)
                }
                txCountMap[acc.id] = (txCountMap[acc.id] ?: 0) + 1
            }

            return accounts.map { acc ->
                val p = balancePoishaMap[acc.id] ?: 0L
                AccountBalanceSummary(
                    account = acc,
                    balance = MoneyMath.toBdt(p),
                    balancePoisha = p,
                    transactionCount = txCountMap[acc.id] ?: 0
                )
            }
        }
    }
}
