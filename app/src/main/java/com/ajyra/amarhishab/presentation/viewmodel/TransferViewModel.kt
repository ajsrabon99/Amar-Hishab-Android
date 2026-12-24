package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.model.AccountBalanceSummary
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.FinancialSummary
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TransferViewModel(
    private val financeRepository: FinanceRepository
) : ViewModel() {

    val summary: StateFlow<FinancialSummary> = financeRepository.getFinancialSummary()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = FinancialSummary()
        )

    val activeAccountBalances: StateFlow<List<AccountBalanceSummary>> = summary
        .map { sum -> sum.accountBalances.filter { !it.account.isArchived } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val activePeriod: StateFlow<AccountingPeriodEntity?> = financeRepository.observeActivePeriod()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    private val _saveState = MutableStateFlow<SaveState>(SaveState.Idle)
    val saveState: StateFlow<SaveState> = _saveState.asStateFlow()

    fun getAccountBalance(accountCodeOrId: String): Double {
        return balanceForAccountCodeOrId(summary.value, accountCodeOrId) ?: 0.0
    }

    private fun balanceForAccountCodeOrId(sum: FinancialSummary, rawCodeOrId: String): Double? {
        if (rawCodeOrId.isBlank()) return null
        val balances = sum.accountBalances
        if (balances.isNotEmpty()) {
            val matched = FinancialAccountRepository.resolveAccount(
                rawCodeOrId,
                balances.map { it.account }
            ) ?: return null
            return balances.firstOrNull { it.account.id == matched.id }?.balance
        }
        val legacyType = AccountType.fromCodeOrNull(rawCodeOrId) ?: return null
        return when (legacyType) {
            AccountType.CASH -> sum.cashBalance
            AccountType.BKASH -> sum.bkashBalance
            AccountType.NAGAD -> sum.nagadBalance
            AccountType.BANK -> sum.bankBalance
        }
    }

    fun transferMoney(
        fromAccount: String,
        toAccount: String,
        amountStr: String,
        dateStr: String = DateUtils.todayDateString(),
        description: String? = null
    ) {
        viewModelScope.launch {
            transferMoneySuspending(
                fromAccount = fromAccount,
                toAccount = toAccount,
                amountStr = amountStr,
                dateStr = dateStr,
                description = description
            )
        }
    }

    suspend fun transferMoneySuspending(
        fromAccount: String,
        toAccount: String,
        amountStr: String,
        dateStr: String = DateUtils.todayDateString(),
        description: String? = null
    ) {
        val currentSummary = financeRepository.getFinancialSummary().first()
        val balances = currentSummary.accountBalances

        val resolvedFromId: String
        val resolvedToId: String
        val fromBalanceBdt: Double

        if (balances.isNotEmpty()) {
            val accountsList = balances.map { it.account }
            val fromAcc = FinancialAccountRepository.resolveAccount(fromAccount, accountsList)
            if (fromAcc == null || fromAcc.isArchived) {
                _saveState.value = SaveState.Error(
                    messageEn = "Please select a valid active source account.",
                    messageBn = "অনুগ্রহ করে সঠিক সক্রিয় উৎস অ্যাকাউন্ট নির্বাচন করুন।"
                )
                return
            }
            val toAcc = FinancialAccountRepository.resolveAccount(toAccount, accountsList)
            if (toAcc == null || toAcc.isArchived) {
                _saveState.value = SaveState.Error(
                    messageEn = "Please select a valid active destination account.",
                    messageBn = "অনুগ্রহ করে সঠিক সক্রিয় গন্তব্য অ্যাকাউন্ট নির্বাচন করুন।"
                )
                return
            }
            if (fromAcc.id == toAcc.id) {
                _saveState.value = SaveState.Error(
                    messageEn = "Source and destination accounts must be different.",
                    messageBn = "উৎস এবং গন্তব্য অ্যাকাউন্ট ভিন্ন হতে হবে।"
                )
                return
            }
            resolvedFromId = FinancialAccountRepository.storageIdentifierForAccount(fromAcc)
            resolvedToId = FinancialAccountRepository.storageIdentifierForAccount(toAcc)
            fromBalanceBdt = balances.firstOrNull { it.account.id == fromAcc.id }?.balance ?: 0.0
        } else {
            val fromType = AccountType.fromCodeOrNull(fromAccount)
            if (fromType == null) {
                _saveState.value = SaveState.Error(
                    messageEn = "Please select a valid source account.",
                    messageBn = "অনুগ্রহ করে সঠিক উৎস অ্যাকাউন্ট নির্বাচন করুন।"
                )
                return
            }
            val toType = AccountType.fromCodeOrNull(toAccount)
            if (toType == null) {
                _saveState.value = SaveState.Error(
                    messageEn = "Please select a valid destination account.",
                    messageBn = "অনুগ্রহ করে সঠিক গন্তব্য অ্যাকাউন্ট নির্বাচন করুন।"
                )
                return
            }
            if (fromType == toType) {
                _saveState.value = SaveState.Error(
                    messageEn = "Source and destination accounts must be different.",
                    messageBn = "উৎস এবং গন্তব্য অ্যাকাউন্ট ভিন্ন হতে হবে।"
                )
                return
            }
            resolvedFromId = fromType.code
            resolvedToId = toType.code
            fromBalanceBdt = when (fromType) {
                AccountType.CASH -> currentSummary.cashBalance
                AccountType.BKASH -> currentSummary.bkashBalance
                AccountType.NAGAD -> currentSummary.nagadBalance
                AccountType.BANK -> currentSummary.bankBalance
            }
        }

        val amountPoisha = InputValidation.parsePositivePoishaOrNull(amountStr)
        if (amountPoisha == null) {
            _saveState.value = SaveState.Error(
                messageEn = "Please enter a valid positive transfer amount with up to 2 decimal places.",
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

        val fromBalancePoisha = MoneyMath.toPoisha(fromBalanceBdt)

        if (fromBalancePoisha <= 0L) {
            _saveState.value = SaveState.Error(
                messageEn = "Selected source account has zero balance (৳0). Transfers cannot be made from an empty account.",
                messageBn = "নির্বাচিত অ্যাকাউন্টে কোনো ব্যালেন্স নেই (৳০)। শূন্য ব্যালেন্সের অ্যাকাউন্ট থেকে ট্রান্সফার করা যাবে না।"
            )
            return
        }

        if (amountPoisha > fromBalancePoisha) {
            _saveState.value = SaveState.Error(
                messageEn = "Insufficient balance. Available balance is ${CurrencyFormatter.format(fromBalanceBdt, false)}.",
                messageBn = "অপর্যাপ্ত ব্যালেন্স। আপনার অ্যাকাউন্টে আছে ${CurrencyFormatter.format(fromBalanceBdt, true)}।"
            )
            return
        }

        _saveState.value = SaveState.Saving
        when (val res = financeRepository.transferMoney(
            fromAccount = resolvedFromId,
            toAccount = resolvedToId,
            amount = MoneyMath.toBdt(amountPoisha),
            date = validDate,
            description = description
        )) {
            is NetworkResult.Success -> _saveState.value = SaveState.Success
            is NetworkResult.Error -> _saveState.value = SaveState.Error(res.messageEn, res.messageBn)
            NetworkResult.Loading -> Unit
        }
    }

    fun resetState() {
        _saveState.value = SaveState.Idle
    }
}
