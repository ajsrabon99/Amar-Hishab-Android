package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.repository.ArchivedTransactionMutation
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.data.repository.ReconciliationMode
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.network.NetworkResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortOption {
    DATE_DESC,
    DATE_ASC,
    AMOUNT_DESC,
    AMOUNT_ASC
}

data class TransactionFilters(
    val type: TransactionType? = null,
    val category: String? = null,
    val account: String? = null,
    val searchQuery: String? = null,
    val sortOption: SortOption? = null,
    val startDate: String? = null,
    val endDate: String? = null
)

class TransactionsViewModel(
    private val financeRepository: FinanceRepository
) : ViewModel() {

    val allTransactions: Flow<List<Transaction>> = financeRepository.getAllTransactions()

    val activePeriod: StateFlow<AccountingPeriodEntity?> = financeRepository.observeActivePeriod()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val periods: StateFlow<List<AccountingPeriodEntity>> = financeRepository.observePeriods()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val archivedPeriods: StateFlow<List<AccountingPeriodEntity>> = financeRepository.observeArchivedPeriods()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val accounts: StateFlow<List<FinancialAccount>> = financeRepository.observeAllAccounts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    // null means active accounting period
    private val _selectedPeriodId = MutableStateFlow<String?>(null)
    val selectedPeriodId: StateFlow<String?> = _selectedPeriodId.asStateFlow()

    private val _unlockedPeriodIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedPeriodIds: StateFlow<Set<String>> = _unlockedPeriodIds.asStateFlow()

    private val _filters = MutableStateFlow(TransactionFilters())
    val filters: StateFlow<TransactionFilters> = _filters.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _reconciliationState = MutableStateFlow<ArchivedReconciliationUiState>(ArchivedReconciliationUiState.Idle)
    val reconciliationState: StateFlow<ArchivedReconciliationUiState> = _reconciliationState.asStateFlow()

    init {
        // Reset period selection, unlocks, and any reconciliation dialog on workspace switch
        viewModelScope.launch {
            var lastWorkspace = financeRepository.activeWorkspace.value
            financeRepository.activeWorkspace.collect { ws ->
                if (ws != lastWorkspace) {
                    lastWorkspace = ws
                    _selectedPeriodId.value = null
                    _unlockedPeriodIds.value = emptySet()
                    _reconciliationState.value = ArchivedReconciliationUiState.Idle
                }
            }
        }
    }

    val selectedPeriod: StateFlow<AccountingPeriodEntity?> = combine(
        periods,
        activePeriod,
        _selectedPeriodId
    ) { allPeriods, active, selectedId ->
        if (selectedId.isNullOrBlank()) {
            active
        } else {
            allPeriods.firstOrNull { it.id == selectedId } ?: active
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    val isViewingArchivedPeriod: StateFlow<Boolean> = selectedPeriod
        .map { it?.status == AccountingPeriodEntity.STATUS_ARCHIVED }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = false
        )

    val isSelectedPeriodUnlocked: StateFlow<Boolean> = combine(
        selectedPeriod,
        _unlockedPeriodIds
    ) { period, unlockedIds ->
        when {
            period == null -> true
            period.status != AccountingPeriodEntity.STATUS_ARCHIVED -> true
            else -> unlockedIds.contains(period.id)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = true
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val periodTransactions: StateFlow<List<Transaction>> = combine(
        _selectedPeriodId,
        activePeriod,
        periods
    ) { selectedId, active, allPeriods ->
        val validSelection = if (!selectedId.isNullOrBlank() && allPeriods.any { it.id == selectedId }) {
            selectedId
        } else {
            active?.id
        }
        validSelection
    }.flatMapLatest { targetPeriodId ->
        if (targetPeriodId.isNullOrBlank()) {
            financeRepository.getActivePeriodTransactions()
        } else {
            financeRepository.getTransactionsByPeriod(targetPeriodId)
        }
    }.map { list ->
        list.filter { it.syncStatus != SyncStatus.PENDING_DELETE }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val filteredTransactions: StateFlow<List<Transaction>> = combine(
        periodTransactions,
        _filters,
        accounts
    ) { list, filter, wsAccounts ->
        var res = list.filter { it.syncStatus != SyncStatus.PENDING_DELETE }

        if (filter.type != null) {
            res = res.filter { it.type == filter.type }
        }
        if (!filter.category.isNullOrBlank()) {
            res = res.filter { it.category.equals(filter.category, ignoreCase = true) }
        }
        if (!filter.account.isNullOrBlank()) {
            val matchedFilterAcc = FinancialAccountRepository.resolveAccount(filter.account, wsAccounts)
            val validRefs = buildSet {
                add(filter.account.lowercase())
                if (matchedFilterAcc != null) {
                    add(matchedFilterAcc.id.lowercase())
                    matchedFilterAcc.legacyCode?.takeIf { it.isNotBlank() }?.let { add(it.lowercase()) }
                }
            }
            res = res.filter {
                it.accountCode.lowercase() in validRefs ||
                    (!it.toAccountCode.isNullOrBlank() && it.toAccountCode.lowercase() in validRefs)
            }
        }
        if (!filter.startDate.isNullOrBlank()) {
            res = res.filter { it.date >= filter.startDate }
        }
        if (!filter.endDate.isNullOrBlank()) {
            res = res.filter { it.date <= filter.endDate }
        }
        if (!filter.searchQuery.isNullOrBlank()) {
            val q = filter.searchQuery.lowercase()
            res = res.filter {
                val accDisplay = FinancialAccountRepository.resolveAccountDisplayName(it.accountCode, wsAccounts, false).lowercase()
                it.category.lowercase().contains(q) ||
                    it.accountCode.lowercase().contains(q) ||
                    accDisplay.contains(q) ||
                    (it.description?.lowercase()?.contains(q) == true)
            }
        }
        when (filter.sortOption ?: SortOption.DATE_DESC) {
            SortOption.DATE_DESC -> res.sortedWith(
                compareByDescending<Transaction> { it.date }.thenByDescending { it.createdAt }
            )
            SortOption.DATE_ASC -> res.sortedWith(
                compareBy<Transaction> { it.date }.thenBy { it.createdAt }
            )
            SortOption.AMOUNT_DESC -> res.sortedByDescending { it.amount }
            SortOption.AMOUNT_ASC -> res.sortedBy { it.amount }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    fun selectPeriod(periodId: String?) {
        _selectedPeriodId.value = periodId?.takeIf { it.isNotBlank() }
    }

    fun selectActivePeriod() {
        _selectedPeriodId.value = null
    }

    fun unlockArchivedPeriod(periodId: String) {
        if (periodId.isNotBlank()) {
            _unlockedPeriodIds.value = _unlockedPeriodIds.value + periodId
        }
    }

    fun lockArchivedPeriod(periodId: String) {
        if (periodId.isNotBlank()) {
            _unlockedPeriodIds.value = _unlockedPeriodIds.value - periodId
        }
    }

    fun isPeriodUnlocked(periodId: String): Boolean {
        val period = periods.value.firstOrNull { it.id == periodId }
        if (period != null && period.status != AccountingPeriodEntity.STATUS_ARCHIVED) return true
        return _unlockedPeriodIds.value.contains(periodId)
    }

    fun isOpeningBalanceEntry(tx: Transaction): Boolean {
        return tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE
    }

    fun canModifyTransaction(tx: Transaction): Boolean {
        if (isOpeningBalanceEntry(tx)) return false
        val period = periods.value.firstOrNull { it.id == tx.periodId }
        if (period?.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            return _unlockedPeriodIds.value.contains(period.id)
        }
        return true
    }

    fun setFilterType(type: TransactionType?) {
        _filters.value = _filters.value.copy(type = type)
    }

    fun setFilterCategory(cat: String?) {
        _filters.value = _filters.value.copy(category = cat)
    }

    fun setFilterAccount(acc: String?) {
        _filters.value = _filters.value.copy(account = acc)
    }

    fun setSearchQuery(query: String) {
        _filters.value = _filters.value.copy(searchQuery = query)
    }

    fun setSortOption(sort: SortOption) {
        _filters.value = _filters.value.copy(sortOption = sort)
    }

    fun setDateRange(startDate: String?, endDate: String?) {
        _filters.value = _filters.value.copy(
            startDate = startDate?.takeIf { it.isNotBlank() },
            endDate = endDate?.takeIf { it.isNotBlank() }
        )
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            deleteTransactionSuspending(id)
        }
    }

    suspend fun deleteTransactionSuspending(id: String) {
        val existing = financeRepository.getTransactionById(id)
        if (existing == null) {
            financeRepository.deleteTransaction(id)
            return
        }
        if (isOpeningBalanceEntry(existing)) {
            _actionMessage.value = "Carry-forward opening balance cannot be modified or deleted."
            return
        }

        val period = existing.periodId.takeIf { it.isNotBlank() }?.let { financeRepository.getPeriodById(it) }
        if (period != null && period.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            if (!_unlockedPeriodIds.value.contains(period.id)) {
                _actionMessage.value = "Archived period is read-only. Unlock it first to make changes."
                return
            }
            previewArchivedDeleteSuspending(existing)
            return
        }

        when (val res = financeRepository.deleteTransaction(id)) {
            is NetworkResult.Success -> _actionMessage.value = "Transaction deleted"
            is NetworkResult.Error -> _actionMessage.value = res.messageEn
            NetworkResult.Loading -> Unit
        }
    }

    fun requestArchivedDelete(tx: Transaction) {
        viewModelScope.launch {
            previewArchivedDeleteSuspending(tx)
        }
    }

    suspend fun previewArchivedDeleteSuspending(tx: Transaction) {
        if (isOpeningBalanceEntry(tx)) {
            _actionMessage.value = "Carry-forward opening balance cannot be modified or deleted."
            return
        }
        val periodId = tx.periodId
        val period = financeRepository.getPeriodById(periodId)
        if (period == null || period.status != AccountingPeriodEntity.STATUS_ARCHIVED) {
            deleteTransactionSuspending(tx.id)
            return
        }
        if (!_unlockedPeriodIds.value.contains(periodId)) {
            _actionMessage.value = "Archived period is read-only. Unlock it first to make changes."
            return
        }
        try {
            val mutation = ArchivedTransactionMutation.DeleteTransaction(periodId = periodId, transactionId = tx.id)
            val preview = financeRepository.previewArchivedMutation(mutation)
            if (preview != null) {
                _reconciliationState.value = ArchivedReconciliationUiState.Confirming(
                    mutation = mutation,
                    preview = preview,
                    originalTransaction = tx
                )
            } else {
                _reconciliationState.value = ArchivedReconciliationUiState.Error(
                    messageEn = "Reconciliation preview is unavailable.",
                    messageBn = "সমন্বয় প্রিভিউ পাওয়া যায়নি।"
                )
            }
        } catch (e: Exception) {
            _reconciliationState.value = ArchivedReconciliationUiState.Error(
                messageEn = e.message ?: "Failed to preview archived delete.",
                messageBn = "আর্কাইভ করা লেনদেন মুছে ফেলার প্রিভিউ ব্যর্থ হয়েছে।"
            )
        }
    }

    fun confirmArchivedMutation(mode: ReconciliationMode) {
        viewModelScope.launch {
            confirmArchivedMutationSuspending(mode)
        }
    }

    suspend fun confirmArchivedMutationSuspending(mode: ReconciliationMode) {
        val current = _reconciliationState.value as? ArchivedReconciliationUiState.Confirming ?: return
        _reconciliationState.value = ArchivedReconciliationUiState.Committing
        try {
            val result = financeRepository.commitArchivedMutation(current.mutation, mode)
            if (result != null) {
                _reconciliationState.value = ArchivedReconciliationUiState.Completed(result)
                _actionMessage.value = when (mode) {
                    ReconciliationMode.SYNC_FOLLOWING_MONTHS -> "Saved & synced following months."
                    ReconciliationMode.SAVE_ONLY_THIS_MONTH -> "Saved changes for this archived month."
                }
            } else {
                _reconciliationState.value = ArchivedReconciliationUiState.Error(
                    messageEn = "Failed to commit archived change.",
                    messageBn = "আর্কাইভ করা পরিবর্তন সংরক্ষণ করা যায়নি।"
                )
            }
        } catch (e: Exception) {
            _reconciliationState.value = ArchivedReconciliationUiState.Error(
                messageEn = e.message ?: "Failed to commit archived change.",
                messageBn = "আর্কাইভ করা পরিবর্তন সংরক্ষণ ব্যর্থ হয়েছে।"
            )
        }
    }

    fun cancelArchivedMutation() {
        _reconciliationState.value = ArchivedReconciliationUiState.Idle
    }

    fun resetReconciliationState() {
        _reconciliationState.value = ArchivedReconciliationUiState.Idle
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }
}

