package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.DebtRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.DebtFilterType
import com.ajyra.amarhishab.model.DebtOverviewSummary
import com.ajyra.amarhishab.model.DebtRecordWithSummary
import com.ajyra.amarhishab.model.DebtStatus
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class DebtActionState {
    object Idle : DebtActionState()
    object Processing : DebtActionState()
    data class Saved(val debtId: String) : DebtActionState()
    object RepaymentRecorded : DebtActionState()
    object RepaymentReversed : DebtActionState()
    object ArchivedToggled : DebtActionState()
    object Deleted : DebtActionState()
    data class Error(val messageEn: String, val messageBn: String) : DebtActionState()
}

class DebtViewModel(
    private val debtRepository: DebtRepository,
    private val financeRepository: FinanceRepository,
    private val sessionManager: EncryptedSessionManager? = null
) : ViewModel() {

    val activeWorkspace: StateFlow<Workspace> = sessionManager?.currentWorkspace
        ?: financeRepository.activeWorkspace

    private val _selectedFilter = MutableStateFlow(DebtFilterType.ALL)
    val selectedFilter: StateFlow<DebtFilterType> = _selectedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showArchived = MutableStateFlow(false)
    val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    private val _actionState = MutableStateFlow<DebtActionState>(DebtActionState.Idle)
    val actionState: StateFlow<DebtActionState> = _actionState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val allDebtSummaries: StateFlow<List<DebtRecordWithSummary>> = activeWorkspace
        .flatMapLatest { ws -> debtRepository.observeDebtSummaries(ws.id) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val filteredDebts: StateFlow<List<DebtRecordWithSummary>> = combine(
        allDebtSummaries,
        _selectedFilter,
        _searchQuery,
        _showArchived
    ) { list, filter, query, includeArchived ->
        var result = if (includeArchived) list else list.filter { !it.debt.isArchived }
        result = when (filter) {
            DebtFilterType.ALL -> result
            DebtFilterType.LENT -> result.filter { it.debt.direction == DebtDirection.LENT }
            DebtFilterType.BORROWED -> result.filter { it.debt.direction == DebtDirection.BORROWED }
            DebtFilterType.ACTIVE -> result.filter {
                it.status == DebtStatus.ACTIVE || it.status == DebtStatus.PARTIALLY_SETTLED
            }
            DebtFilterType.SETTLED -> result.filter { it.status == DebtStatus.FULLY_SETTLED }
            DebtFilterType.OVERDUE -> result.filter { it.status == DebtStatus.OVERDUE }
        }
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isNotBlank()) {
            result = result.filter {
                it.debt.personName.lowercase().contains(cleanQuery) ||
                    (it.debt.note?.lowercase()?.contains(cleanQuery) == true) ||
                    it.accountDisplayName.lowercase().contains(cleanQuery)
            }
        }
        result
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val overview: StateFlow<DebtOverviewSummary> = allDebtSummaries
        .map { DebtRepository.computeOverview(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DebtOverviewSummary()
        )

    val activeAccounts: StateFlow<List<FinancialAccount>> = financeRepository.observeActiveAccounts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val allAccounts: StateFlow<List<FinancialAccount>> = financeRepository.observeAllAccounts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun setFilter(filter: DebtFilterType) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setShowArchived(show: Boolean) {
        _showArchived.value = show
    }

    suspend fun getDebtWithSummary(debtId: String): DebtRecordWithSummary? {
        return debtRepository.getDebtWithSummary(debtId)
    }

    fun createDebt(
        direction: DebtDirection,
        personName: String,
        amountStr: String,
        accountId: String,
        dateStr: String = DateUtils.todayDateString(),
        dueDateStr: String? = null,
        personPhone: String? = null,
        note: String? = null
    ) {
        viewModelScope.launch {
            createDebtSuspending(
                direction = direction,
                personName = personName,
                amountStr = amountStr,
                accountId = accountId,
                dateStr = dateStr,
                dueDateStr = dueDateStr,
                personPhone = personPhone,
                note = note
            )
        }
    }

    suspend fun createDebtSuspending(
        direction: DebtDirection,
        personName: String,
        amountStr: String,
        accountId: String,
        dateStr: String = DateUtils.todayDateString(),
        dueDateStr: String? = null,
        personPhone: String? = null,
        note: String? = null
    ): DebtActionState {
        if (personName.trim().isBlank()) {
            val err = DebtActionState.Error(
                messageEn = "Please enter the person's name.",
                messageBn = "অনুগ্রহ করে ব্যক্তির নাম লিখুন।"
            )
            _actionState.value = err
            return err
        }
        val amountPoisha = InputValidation.parsePositivePoishaOrNull(amountStr)
        if (amountPoisha == null) {
            val err = DebtActionState.Error(
                messageEn = "Please enter a valid positive amount with up to 2 decimal places.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি এবং সর্বোচ্চ ২ দশমিক স্থান পর্যন্ত সঠিক টাকা লিখুন।"
            )
            _actionState.value = err
            return err
        }
        val validDate = InputValidation.validateIsoDateOrNull(dateStr)
        if (validDate == null) {
            val err = DebtActionState.Error(
                messageEn = "Please enter a valid date in YYYY-MM-DD format.",
                messageBn = "অনুগ্রহ করে YYYY-MM-DD ফরম্যাটে সঠিক তারিখ লিখুন।"
            )
            _actionState.value = err
            return err
        }
        val validDueDate = if (!dueDateStr.isNullOrBlank()) {
            InputValidation.validateIsoDateOrNull(dueDateStr) ?: run {
                val err = DebtActionState.Error(
                    messageEn = "Please enter a valid due date in YYYY-MM-DD format.",
                    messageBn = "অনুগ্রহ করে YYYY-MM-DD ফরম্যাটে পরিশোধের সঠিক তারিখ লিখুন।"
                )
                _actionState.value = err
                return err
            }
        } else {
            null
        }

        _actionState.value = DebtActionState.Processing
        val result = when (
            val res = debtRepository.createDebt(
                workspace = activeWorkspace.value.id,
                direction = direction,
                personName = personName,
                amount = MoneyMath.toBdt(amountPoisha),
                accountId = accountId,
                date = validDate,
                dueDate = validDueDate,
                personPhone = personPhone,
                note = note
            )
        ) {
            is NetworkResult.Success -> DebtActionState.Saved(res.data.id)
            is NetworkResult.Error -> DebtActionState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> DebtActionState.Processing
        }
        _actionState.value = result
        return result
    }

    fun updateDebt(
        debtId: String,
        direction: DebtDirection,
        personName: String,
        amountStr: String,
        accountId: String,
        dateStr: String,
        dueDateStr: String? = null,
        personPhone: String? = null,
        note: String? = null
    ) {
        viewModelScope.launch {
            updateDebtSuspending(
                debtId = debtId,
                direction = direction,
                personName = personName,
                amountStr = amountStr,
                accountId = accountId,
                dateStr = dateStr,
                dueDateStr = dueDateStr,
                personPhone = personPhone,
                note = note
            )
        }
    }

    suspend fun updateDebtSuspending(
        debtId: String,
        direction: DebtDirection,
        personName: String,
        amountStr: String,
        accountId: String,
        dateStr: String,
        dueDateStr: String? = null,
        personPhone: String? = null,
        note: String? = null
    ): DebtActionState {
        val amountPoisha = InputValidation.parsePositivePoishaOrNull(amountStr)
        if (amountPoisha == null) {
            val err = DebtActionState.Error(
                messageEn = "Please enter a valid positive amount with up to 2 decimal places.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি এবং সর্বোচ্চ ২ দশমিক স্থান পর্যন্ত সঠিক টাকা লিখুন।"
            )
            _actionState.value = err
            return err
        }
        val validDate = InputValidation.validateIsoDateOrNull(dateStr)
        if (validDate == null) {
            val err = DebtActionState.Error(
                messageEn = "Please enter a valid date in YYYY-MM-DD format.",
                messageBn = "অনুগ্রহ করে YYYY-MM-DD ফরম্যাটে সঠিক তারিখ লিখুন।"
            )
            _actionState.value = err
            return err
        }
        val validDueDate = if (!dueDateStr.isNullOrBlank()) {
            InputValidation.validateIsoDateOrNull(dueDateStr) ?: run {
                val err = DebtActionState.Error(
                    messageEn = "Please enter a valid due date in YYYY-MM-DD format.",
                    messageBn = "অনুগ্রহ করে YYYY-MM-DD ফরম্যাটে পরিশোধের সঠিক তারিখ লিখুন।"
                )
                _actionState.value = err
                return err
            }
        } else {
            null
        }

        _actionState.value = DebtActionState.Processing
        val result = when (
            val res = debtRepository.updateDebt(
                debtId = debtId,
                direction = direction,
                personName = personName,
                amount = MoneyMath.toBdt(amountPoisha),
                accountId = accountId,
                date = validDate,
                dueDate = validDueDate,
                personPhone = personPhone,
                note = note
            )
        ) {
            is NetworkResult.Success -> DebtActionState.Saved(res.data.id)
            is NetworkResult.Error -> DebtActionState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> DebtActionState.Processing
        }
        _actionState.value = result
        return result
    }

    fun addRepayment(
        debtId: String,
        amountStr: String,
        accountId: String,
        dateStr: String = DateUtils.todayDateString(),
        note: String? = null
    ) {
        viewModelScope.launch {
            addRepaymentSuspending(debtId, amountStr, accountId, dateStr, note)
        }
    }

    suspend fun addRepaymentSuspending(
        debtId: String,
        amountStr: String,
        accountId: String,
        dateStr: String = DateUtils.todayDateString(),
        note: String? = null
    ): DebtActionState {
        val amountPoisha = InputValidation.parsePositivePoishaOrNull(amountStr)
        if (amountPoisha == null) {
            val err = DebtActionState.Error(
                messageEn = "Please enter a valid positive repayment amount with up to 2 decimal places.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি এবং সর্বোচ্চ ২ দশমিক স্থান পর্যন্ত পরিশোধের পরিমাণ লিখুন।"
            )
            _actionState.value = err
            return err
        }
        val validDate = InputValidation.validateIsoDateOrNull(dateStr)
        if (validDate == null) {
            val err = DebtActionState.Error(
                messageEn = "Please enter a valid date in YYYY-MM-DD format.",
                messageBn = "অনুগ্রহ করে YYYY-MM-DD ফরম্যাটে সঠিক তারিখ লিখুন।"
            )
            _actionState.value = err
            return err
        }

        _actionState.value = DebtActionState.Processing
        val result = when (
            val res = debtRepository.addRepayment(
                debtId = debtId,
                amount = MoneyMath.toBdt(amountPoisha),
                accountId = accountId,
                date = validDate,
                note = note
            )
        ) {
            is NetworkResult.Success -> DebtActionState.RepaymentRecorded
            is NetworkResult.Error -> DebtActionState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> DebtActionState.Processing
        }
        _actionState.value = result
        return result
    }

    fun reverseRepayment(repaymentId: String) {
        viewModelScope.launch {
            reverseRepaymentSuspending(repaymentId)
        }
    }

    suspend fun reverseRepaymentSuspending(repaymentId: String): DebtActionState {
        _actionState.value = DebtActionState.Processing
        val result = when (val res = debtRepository.reverseRepayment(repaymentId)) {
            is NetworkResult.Success -> DebtActionState.RepaymentReversed
            is NetworkResult.Error -> DebtActionState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> DebtActionState.Processing
        }
        _actionState.value = result
        return result
    }

    fun setDebtArchived(debtId: String, archived: Boolean) {
        viewModelScope.launch {
            _actionState.value = DebtActionState.Processing
            _actionState.value = when (val res = debtRepository.setDebtArchived(debtId, archived)) {
                is NetworkResult.Success -> DebtActionState.ArchivedToggled
                is NetworkResult.Error -> DebtActionState.Error(res.messageEn, res.messageBn)
                NetworkResult.Loading -> DebtActionState.Processing
            }
        }
    }

    fun deleteDebtAndReverseEntries(debtId: String) {
        viewModelScope.launch {
            deleteDebtSuspending(debtId)
        }
    }

    suspend fun deleteDebtSuspending(debtId: String): DebtActionState {
        _actionState.value = DebtActionState.Processing
        val result = when (val res = debtRepository.deleteDebtAndReverseEntries(debtId)) {
            is NetworkResult.Success -> DebtActionState.Deleted
            is NetworkResult.Error -> DebtActionState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> DebtActionState.Processing
        }
        _actionState.value = result
        return result
    }

    fun resetActionState() {
        _actionState.value = DebtActionState.Idle
    }
}
