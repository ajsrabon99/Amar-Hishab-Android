package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.DebtRepository
import com.ajyra.amarhishab.data.repository.DeleteAccountOutcome
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountBalanceSummary
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.AccountDependencySummary
import com.ajyra.amarhishab.model.AccountHistoryEntry
import com.ajyra.amarhishab.model.DebtOverviewSummary
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class AccountOperationState {
    object Idle : AccountOperationState()
    object Processing : AccountOperationState()
    data class Created(val account: FinancialAccount) : AccountOperationState()
    data class Updated(val account: FinancialAccount) : AccountOperationState()
    data class ArchivedToggled(val archived: Boolean) : AccountOperationState()
    object PermanentlyDeleted : AccountOperationState()
    data class DeleteBlocked(val summary: AccountDependencySummary) : AccountOperationState()
    data class Error(val messageEn: String, val messageBn: String) : AccountOperationState()
}

class AccountManagementViewModel(
    private val accountRepository: FinancialAccountRepository,
    private val debtRepository: DebtRepository,
    private val financeRepository: FinanceRepository,
    private val sessionManager: EncryptedSessionManager? = null
) : ViewModel() {

    val activeWorkspace: StateFlow<Workspace> = sessionManager?.currentWorkspace
        ?: financeRepository.activeWorkspace

    @OptIn(ExperimentalCoroutinesApi::class)
    val allAccountBalances: StateFlow<List<AccountBalanceSummary>> = activeWorkspace
        .flatMapLatest { ws -> accountRepository.observeAccountsWithBalances(ws.id) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val activeAccountBalances: StateFlow<List<AccountBalanceSummary>> = allAccountBalances
        .map { list -> list.filter { !it.account.isArchived } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val archivedAccountBalances: StateFlow<List<AccountBalanceSummary>> = allAccountBalances
        .map { list -> list.filter { it.account.isArchived } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val totalAccountsBalance: StateFlow<Double> = allAccountBalances
        .map { list -> MoneyMath.toBdt(list.fold(0L) { acc, item -> MoneyMath.addPoisha(acc, item.balancePoisha) }) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0.0
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val debtOverview: StateFlow<DebtOverviewSummary> = activeWorkspace
        .flatMapLatest { ws -> debtRepository.observeDebtOverview(ws.id) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DebtOverviewSummary()
        )

    private val _operationState = MutableStateFlow<AccountOperationState>(AccountOperationState.Idle)
    val operationState: StateFlow<AccountOperationState> = _operationState.asStateFlow()

    init {
        viewModelScope.launch {
            accountRepository.ensureDefaultAccountsSeeded()
        }
    }

    fun switchWorkspace(workspace: Workspace) {
        sessionManager?.setWorkspace(workspace)
        com.ajyra.amarhishab.analytics.AnalyticsManager.logWorkspaceSwitched(workspace == Workspace.BUSINESS)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAccountHistory(accountId: String): Flow<List<AccountHistoryEntry>> {
        return activeWorkspace.flatMapLatest { ws ->
            accountRepository.observeAccountHistory(ws.id, accountId)
        }
    }

    suspend fun getAccountDependencies(accountId: String): AccountDependencySummary {
        return accountRepository.getAccountDependencies(accountId)
    }

    fun createAccount(
        name: String,
        categoryType: AccountCategoryType,
        providerName: String,
        nickname: String?,
        lastDigits: String?,
        openingBalanceStr: String,
        colorHex: Long? = null
    ) {
        viewModelScope.launch {
            createAccountSuspending(
                name = name,
                categoryType = categoryType,
                providerName = providerName,
                nickname = nickname,
                lastDigits = lastDigits,
                openingBalanceStr = openingBalanceStr,
                colorHex = colorHex
            )
        }
    }

    suspend fun createAccountSuspending(
        name: String,
        categoryType: AccountCategoryType,
        providerName: String,
        nickname: String?,
        lastDigits: String?,
        openingBalanceStr: String,
        colorHex: Long? = null
    ): AccountOperationState {
        if (name.trim().isBlank()) {
            val err = AccountOperationState.Error(
                messageEn = "Please enter an account name.",
                messageBn = "অনুগ্রহ করে অ্যাকাউন্টের নাম লিখুন।"
            )
            _operationState.value = err
            return err
        }

        val cleanBalanceStr = openingBalanceStr.trim()
        val openingBdt: Double = if (cleanBalanceStr.isBlank()) {
            0.0
        } else {
            val parsedPoisha = if (cleanBalanceStr == "0" || cleanBalanceStr == "0.0" || cleanBalanceStr == "0.00") {
                0L
            } else {
                InputValidation.parsePositivePoishaOrNull(cleanBalanceStr)
            }
            if (parsedPoisha == null) {
                val err = AccountOperationState.Error(
                    messageEn = "Please enter a valid opening balance (0 or positive, up to 2 decimal places).",
                    messageBn = "অনুগ্রহ করে ০ বা তার বেশি সঠিক প্রারম্ভিক ব্যালেন্স (সর্বোচ্চ ২ দশমিক) লিখুন।"
                )
                _operationState.value = err
                return err
            }
            MoneyMath.toBdt(parsedPoisha)
        }

        _operationState.value = AccountOperationState.Processing
        val result = when (
            val res = accountRepository.createAccount(
                workspace = activeWorkspace.value.id,
                name = name,
                categoryType = categoryType,
                providerName = providerName,
                nickname = nickname,
                lastDigits = lastDigits,
                openingBalance = openingBdt,
                openingBalanceDate = if (openingBdt > 0.0) DateUtils.todayDateString() else null,
                colorHex = colorHex
            )
        ) {
            is NetworkResult.Success -> AccountOperationState.Created(res.data)
            is NetworkResult.Error -> AccountOperationState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> AccountOperationState.Processing
        }
        _operationState.value = result
        return result
    }

    fun updateAccount(
        accountId: String,
        name: String,
        categoryType: AccountCategoryType,
        providerName: String,
        nickname: String?,
        lastDigits: String?,
        openingBalanceStr: String,
        colorHex: Long? = null
    ) {
        viewModelScope.launch {
            updateAccountSuspending(
                accountId = accountId,
                name = name,
                categoryType = categoryType,
                providerName = providerName,
                nickname = nickname,
                lastDigits = lastDigits,
                openingBalanceStr = openingBalanceStr,
                colorHex = colorHex
            )
        }
    }

    suspend fun updateAccountSuspending(
        accountId: String,
        name: String,
        categoryType: AccountCategoryType,
        providerName: String,
        nickname: String?,
        lastDigits: String?,
        openingBalanceStr: String,
        colorHex: Long? = null
    ): AccountOperationState {
        if (name.trim().isBlank()) {
            val err = AccountOperationState.Error(
                messageEn = "Please enter an account name.",
                messageBn = "অনুগ্রহ করে অ্যাকাউন্টের নাম লিখুন।"
            )
            _operationState.value = err
            return err
        }

        val cleanBalanceStr = openingBalanceStr.trim()
        val openingBdt: Double = if (cleanBalanceStr.isBlank()) {
            0.0
        } else {
            val parsedPoisha = if (cleanBalanceStr == "0" || cleanBalanceStr == "0.0" || cleanBalanceStr == "0.00") {
                0L
            } else {
                InputValidation.parsePositivePoishaOrNull(cleanBalanceStr)
            }
            if (parsedPoisha == null) {
                val err = AccountOperationState.Error(
                    messageEn = "Please enter a valid opening balance (0 or positive, up to 2 decimal places).",
                    messageBn = "অনুগ্রহ করে ০ বা তার বেশি সঠিক প্রারম্ভিক ব্যালেন্স (সর্বোচ্চ ২ দশমিক) লিখুন।"
                )
                _operationState.value = err
                return err
            }
            MoneyMath.toBdt(parsedPoisha)
        }

        _operationState.value = AccountOperationState.Processing
        val result = when (
            val res = accountRepository.updateAccount(
                accountId = accountId,
                name = name,
                categoryType = categoryType,
                providerName = providerName,
                nickname = nickname,
                lastDigits = lastDigits,
                openingBalance = openingBdt,
                colorHex = colorHex
            )
        ) {
            is NetworkResult.Success -> AccountOperationState.Updated(res.data)
            is NetworkResult.Error -> AccountOperationState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> AccountOperationState.Processing
        }
        _operationState.value = result
        return result
    }

    fun setAccountArchived(accountId: String, archived: Boolean) {
        viewModelScope.launch {
            setAccountArchivedSuspending(accountId, archived)
        }
    }

    suspend fun setAccountArchivedSuspending(accountId: String, archived: Boolean): AccountOperationState {
        _operationState.value = AccountOperationState.Processing
        val result = when (val res = accountRepository.setAccountArchived(accountId, archived)) {
            is NetworkResult.Success -> AccountOperationState.ArchivedToggled(archived)
            is NetworkResult.Error -> AccountOperationState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> AccountOperationState.Processing
        }
        _operationState.value = result
        return result
    }

    fun attemptPermanentDelete(accountId: String) {
        viewModelScope.launch {
            attemptPermanentDeleteSuspending(accountId)
        }
    }

    suspend fun attemptPermanentDeleteSuspending(accountId: String): AccountOperationState {
        _operationState.value = AccountOperationState.Processing
        val result = when (val res = accountRepository.permanentlyDeleteAccountIfUnused(accountId)) {
            is NetworkResult.Success -> when (val outcome = res.data) {
                is DeleteAccountOutcome.PermanentlyDeleted -> AccountOperationState.PermanentlyDeleted
                is DeleteAccountOutcome.BlockedByDependencies -> AccountOperationState.DeleteBlocked(outcome.summary)
            }
            is NetworkResult.Error -> AccountOperationState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> AccountOperationState.Processing
        }
        _operationState.value = result
        return result
    }

    fun resetOperationState() {
        _operationState.value = AccountOperationState.Idle
    }
}
