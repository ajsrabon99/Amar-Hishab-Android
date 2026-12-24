package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.repository.ArchivedTransactionMutation
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.ReconciliationMode
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed class SaveState {
    object Idle : SaveState()
    object Saving : SaveState()
    object Success : SaveState()
    data class Error(val messageEn: String, val messageBn: String) : SaveState()
}

class AddTransactionViewModel(
    private val financeRepository: FinanceRepository
) : ViewModel() {

    private val _saveState = MutableStateFlow<SaveState>(SaveState.Idle)
    val saveState: StateFlow<SaveState> = _saveState.asStateFlow()

    private val _reconciliationState = MutableStateFlow<ArchivedReconciliationUiState>(ArchivedReconciliationUiState.Idle)
    val reconciliationState: StateFlow<ArchivedReconciliationUiState> = _reconciliationState.asStateFlow()

    val activePeriod: StateFlow<AccountingPeriodEntity?> = financeRepository.observeActivePeriod()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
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

    suspend fun getPeriodById(periodId: String): AccountingPeriodEntity? {
        return periodId.takeIf { it.isNotBlank() }?.let { financeRepository.getPeriodById(it) }
    }

    fun saveTransaction(
        type: TransactionType,
        amountStr: String,
        category: String,
        accountCode: String,
        dateStr: String = DateUtils.todayDateString(),
        description: String? = null,
        targetPeriodId: String? = null
    ) {
        viewModelScope.launch {
            saveTransactionSuspending(
                type = type,
                amountStr = amountStr,
                category = category,
                accountCode = accountCode,
                dateStr = dateStr,
                description = description,
                targetPeriodId = targetPeriodId
            )
        }
    }

    suspend fun saveTransactionSuspending(
        type: TransactionType,
        amountStr: String,
        category: String,
        accountCode: String,
        dateStr: String = DateUtils.todayDateString(),
        description: String? = null,
        targetPeriodId: String? = null
    ) {
        if (type == TransactionType.OPENING_BALANCE || type == TransactionType.UNKNOWN) {
            _saveState.value = SaveState.Error(
                messageEn = "Opening balance and unsupported transaction types cannot be created manually.",
                messageBn = "প্রারম্ভিক জের বা অসমর্থিত লেনদেন সরাসরি তৈরি করা যায় না।"
            )
            return
        }

        val amountPoisha = InputValidation.parsePositivePoishaOrNull(amountStr)
        if (amountPoisha == null) {
            _saveState.value = SaveState.Error(
                messageEn = "Please enter a valid positive amount with up to 2 decimal places.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি এবং সর্বোচ্চ ২ দশমিক স্থান পর্যন্ত সঠিক টাকা লিখুন।"
            )
            return
        }

        val validDate = InputValidation.validateIsoDateOrNull(dateStr)
        if (validDate == null) {
            _saveState.value = SaveState.Error(
                messageEn = "Please enter a valid date in YYYY-MM-DD format.",
                messageBn = "অনুগ্রহ করে YYYY-MM-DD ফরম্যাটে সঠিক তারিখ লিখুন।"
            )
            return
        }

        if (type != TransactionType.TRANSFER && category.isBlank()) {
            _saveState.value = SaveState.Error(
                messageEn = "Please select a category.",
                messageBn = "অনুগ্রহ করে একটি খাত নির্বাচন করুন।"
            )
            return
        }

        val normalizedAmount = MoneyMath.toBdt(amountPoisha)
        val workspaceId = financeRepository.getActiveWorkspaceId()
        val resolvedAccount = financeRepository.resolveAccountStorageCode(accountCode, workspaceId)
            ?: AccountType.fromCodeOrNull(accountCode)?.code
            ?: run {
                _saveState.value = SaveState.Error(
                    messageEn = "Please select a valid active account.",
                    messageBn = "অনুগ্রহ করে একটি সঠিক সক্রিয় অ্যাকাউন্ট নির্বাচন করুন।"
                )
                return
            }

        _saveState.value = SaveState.Saving

        val resolvedPeriod = if (!targetPeriodId.isNullOrBlank()) {
            val explicit = financeRepository.getPeriodById(targetPeriodId)
            if (explicit == null || explicit.workspace != workspaceId) {
                _saveState.value = SaveState.Error(
                    messageEn = "Selected accounting period is not valid for this workspace.",
                    messageBn = "নির্বাচিত হিসাবকালটি এই ওয়ার্কস্পেসের জন্য প্রযোজ্য নয়।"
                )
                return
            }
            explicit
        } else {
            financeRepository.resolvePeriodForDate(validDate, workspaceId)
        }

        if (resolvedPeriod != null && resolvedPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            val draftTx = Transaction(
                id = UUID.randomUUID().toString(),
                type = type,
                amount = normalizedAmount,
                category = category,
                accountCode = resolvedAccount,
                toAccountCode = null,
                date = validDate,
                description = description,
                workspace = workspaceId,
                periodId = resolvedPeriod.id,
                isCarryForward = false,
                sourcePeriodId = null,
                isSynced = false,
                syncStatus = SyncStatus.PENDING_CREATE
            )
            val mutation = ArchivedTransactionMutation.AddTransaction(
                periodId = resolvedPeriod.id,
                transaction = draftTx
            )
            try {
                val preview = financeRepository.previewArchivedMutation(mutation)
                if (preview != null) {
                    _saveState.value = SaveState.Idle
                    _reconciliationState.value = ArchivedReconciliationUiState.Confirming(mutation, preview)
                } else {
                    _saveState.value = SaveState.Error(
                        messageEn = "Unable to preview archived period impact.",
                        messageBn = "আর্কাইভ করা হিসাবকালের প্রভাব প্রিভিউ করা যায়নি।"
                    )
                }
            } catch (e: Exception) {
                _saveState.value = SaveState.Error(
                    messageEn = e.message ?: "Failed to preview archived addition.",
                    messageBn = "আর্কাইভ করা মাসে লেনদেন যোগের প্রিভিউ ব্যর্থ হয়েছে।"
                )
            }
            return
        }

        when (val res = financeRepository.addTransaction(
            type = type,
            amount = normalizedAmount,
            category = category,
            accountCode = resolvedAccount,
            date = validDate,
            description = description,
            workspace = workspaceId,
            targetPeriodId = resolvedPeriod?.id
        )) {
            is NetworkResult.Success -> _saveState.value = SaveState.Success
            is NetworkResult.Error -> _saveState.value = SaveState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> Unit
        }
    }

    suspend fun getTransactionById(id: String): Transaction? {
        return financeRepository.getTransactionById(id)
    }

    fun updateTransaction(
        id: String,
        type: TransactionType,
        amountStr: String,
        category: String,
        accountCode: String,
        toAccountCode: String? = null,
        dateStr: String,
        description: String? = null,
        targetPeriodId: String? = null
    ) {
        viewModelScope.launch {
            updateTransactionSuspending(
                id = id,
                type = type,
                amountStr = amountStr,
                category = category,
                accountCode = accountCode,
                toAccountCode = toAccountCode,
                dateStr = dateStr,
                description = description,
                targetPeriodId = targetPeriodId
            )
        }
    }

    suspend fun updateTransactionSuspending(
        id: String,
        type: TransactionType,
        amountStr: String,
        category: String,
        accountCode: String,
        toAccountCode: String? = null,
        dateStr: String,
        description: String? = null,
        targetPeriodId: String? = null
    ) {
        if (type == TransactionType.OPENING_BALANCE || type == TransactionType.UNKNOWN) {
            _saveState.value = SaveState.Error(
                messageEn = "Opening balance and unsupported transaction types cannot be set manually.",
                messageBn = "প্রারম্ভিক জের বা অসমর্থিত লেনদেন নির্ধারণ করা যাবে না।"
            )
            return
        }

        val amountPoisha = InputValidation.parsePositivePoishaOrNull(amountStr)
        if (amountPoisha == null) {
            _saveState.value = SaveState.Error(
                messageEn = "Please enter a valid positive amount with up to 2 decimal places.",
                messageBn = "অনুগ্রহ করে শূন্যের বেশি এবং সর্বোচ্চ ২ দশমিক স্থান পর্যন্ত সঠিক টাকা লিখুন।"
            )
            return
        }

        val validDate = InputValidation.validateIsoDateOrNull(dateStr)
        if (validDate == null) {
            _saveState.value = SaveState.Error(
                messageEn = "Please enter a valid date in YYYY-MM-DD format.",
                messageBn = "অনুগ্রহ করে YYYY-MM-DD ফরম্যাটে সঠিক তারিখ লিখুন।"
            )
            return
        }

        if (type != TransactionType.TRANSFER && category.isBlank()) {
            _saveState.value = SaveState.Error(
                messageEn = "Please select a category.",
                messageBn = "অনুগ্রহ করে একটি খাত নির্বাচন করুন।"
            )
            return
        }

        val existing = financeRepository.getTransactionById(id)
        if (existing == null) {
            _saveState.value = SaveState.Error(
                messageEn = "Transaction not found.",
                messageBn = "লেনদেনটি খুঁজে পাওয়া যায়নি।"
            )
            return
        }
        if (existing.isCarryForward || existing.type == TransactionType.OPENING_BALANCE) {
            _saveState.value = SaveState.Error(
                messageEn = "Carry-forward opening balance cannot be modified directly.",
                messageBn = "পূর্ববর্তী মাসের জের সরাসরি পরিবর্তন করা যাবে না।"
            )
            return
        }

        val existingPeriod = existing.periodId.takeIf { it.isNotBlank() }?.let { financeRepository.getPeriodById(it) }
        val resolvedPeriodId = if (!targetPeriodId.isNullOrBlank() && targetPeriodId != existing.periodId) {
            val targetPeriod = financeRepository.getPeriodById(targetPeriodId)
            if (targetPeriod == null || targetPeriod.workspace != existing.workspace) {
                _saveState.value = SaveState.Error(
                    messageEn = "Target accounting period is not permitted.",
                    messageBn = "নির্বাচিত হিসাবকালে স্থানান্তর অনুমোদিত নয়।"
                )
                return
            }
            if (existingPeriod?.status == AccountingPeriodEntity.STATUS_ARCHIVED ||
                targetPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED
            ) {
                _saveState.value = SaveState.Error(
                    messageEn = "Transactions cannot be moved across archived period boundaries.",
                    messageBn = "আর্কাইভ করা হিসাবকালের লেনদেন অন্য সময়ে স্থানান্তর করা যাবে না।"
                )
                return
            }
            targetPeriod.id
        } else {
            existing.periodId
        }

        val targetPeriod = resolvedPeriodId.takeIf { it.isNotBlank() }?.let { financeRepository.getPeriodById(it) }
        val normalizedAmount = MoneyMath.toBdt(amountPoisha)
        val resolvedAccount = financeRepository.resolveAccountStorageCode(accountCode, existing.workspace)
            ?: AccountType.fromCodeOrNull(accountCode)?.code
            ?: existing.accountCode
        val finalCategory = if (type == TransactionType.TRANSFER) "transfer" else category

        if (targetPeriod != null && targetPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            val updatedDomain = existing.copy(
                type = type,
                amount = normalizedAmount,
                category = finalCategory,
                accountCode = resolvedAccount,
                toAccountCode = toAccountCode,
                date = validDate,
                description = description,
                isCarryForward = false,
                sourcePeriodId = null
            )
            val mutation = ArchivedTransactionMutation.UpdateTransaction(
                periodId = targetPeriod.id,
                updatedTransaction = updatedDomain
            )
            _saveState.value = SaveState.Saving
            try {
                val preview = financeRepository.previewArchivedMutation(mutation)
                if (preview != null) {
                    _saveState.value = SaveState.Idle
                    _reconciliationState.value = ArchivedReconciliationUiState.Confirming(
                        mutation = mutation,
                        preview = preview,
                        originalTransaction = existing
                    )
                } else {
                    _saveState.value = SaveState.Error(
                        messageEn = "Unable to preview archived period impact.",
                        messageBn = "আর্কাইভ করা হিসাবকালের প্রভাব প্রিভিউ করা যায়নি।"
                    )
                }
            } catch (e: Exception) {
                _saveState.value = SaveState.Error(
                    messageEn = e.message ?: "Failed to preview archived update.",
                    messageBn = "আর্কাইভ করা লেনদেন পরিবর্তনের প্রিভিউ ব্যর্থ হয়েছে।"
                )
            }
            return
        }

        _saveState.value = SaveState.Saving
        when (val res = financeRepository.updateTransaction(
            id = id,
            type = type,
            amount = normalizedAmount,
            category = finalCategory,
            accountCode = resolvedAccount,
            toAccountCode = toAccountCode,
            date = validDate,
            description = description,
            targetPeriodId = resolvedPeriodId.ifBlank { null }
        )) {
            is NetworkResult.Success -> _saveState.value = SaveState.Success
            is NetworkResult.Error -> _saveState.value = SaveState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> Unit
        }
    }

    fun confirmReconciliation(mode: ReconciliationMode) {
        viewModelScope.launch {
            confirmReconciliationSuspending(mode)
        }
    }

    suspend fun confirmReconciliationSuspending(mode: ReconciliationMode) {
        val current = _reconciliationState.value as? ArchivedReconciliationUiState.Confirming ?: return
        _reconciliationState.value = ArchivedReconciliationUiState.Committing
        _saveState.value = SaveState.Saving
        try {
            val result = financeRepository.commitArchivedMutation(current.mutation, mode)
            if (result != null) {
                _reconciliationState.value = ArchivedReconciliationUiState.Completed(result)
                _saveState.value = SaveState.Success
            } else {
                _reconciliationState.value = ArchivedReconciliationUiState.Idle
                _saveState.value = SaveState.Error(
                    messageEn = "Failed to save archived change.",
                    messageBn = "আর্কাইভ করা পরিবর্তন সংরক্ষণ করা যায়নি।"
                )
            }
        } catch (e: Exception) {
            _reconciliationState.value = ArchivedReconciliationUiState.Idle
            _saveState.value = SaveState.Error(
                messageEn = e.message ?: "Failed to save archived change.",
                messageBn = "আর্কাইভ করা পরিবর্তন সংরক্ষণ ব্যর্থ হয়েছে।"
            )
        }
    }

    fun cancelReconciliation() {
        _reconciliationState.value = ArchivedReconciliationUiState.Idle
        _saveState.value = SaveState.Idle
    }

    fun resetState() {
        _saveState.value = SaveState.Idle
        _reconciliationState.value = ArchivedReconciliationUiState.Idle
    }
}

