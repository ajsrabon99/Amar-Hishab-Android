package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.model.DebtOverviewSummary
import com.ajyra.amarhishab.model.FinancialAccount
import com.ajyra.amarhishab.model.MonthlyReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class ReportPeriod(val titleEn: String, val titleBn: String) {
    THIS_MONTH("This Month", "চলতি মাস"),
    PREVIOUS_MONTH("Previous Month", "পূর্ববর্তী মাস"),
    THIS_YEAR("This Year", "চলতি বছর")
}

enum class ReportMode(val titleEn: String, val titleBn: String) {
    ACCOUNTING_PERIOD("Accounting Period", "হিসাবকাল"),
    CALENDAR_MONTH("Calendar Month", "ক্যালেন্ডার মাস"),
    CALENDAR_YEAR("Calendar Year", "ক্যালেন্ডার বছর")
}

private data class ReportSelection(
    val mode: ReportMode,
    val accountingPeriodId: String?,
    val year: Int,
    val month: Int
)

class ReportsViewModel(
    private val financeRepository: FinanceRepository
) : ViewModel() {

    private val calendar = Calendar.getInstance()

    private val _reportMode = MutableStateFlow(ReportMode.ACCOUNTING_PERIOD)
    val reportMode: StateFlow<ReportMode> = _reportMode.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(ReportPeriod.THIS_MONTH)
    val selectedPeriod: StateFlow<ReportPeriod> = _selectedPeriod.asStateFlow()

    private val _selectedAccountingPeriodId = MutableStateFlow<String?>(null)
    val selectedAccountingPeriodId: StateFlow<String?> = _selectedAccountingPeriodId.asStateFlow()

    private val _selectedYear = MutableStateFlow(calendar.get(Calendar.YEAR))
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _selectedMonth = MutableStateFlow(calendar.get(Calendar.MONTH) + 1)
    val selectedMonth: StateFlow<Int> = _selectedMonth.asStateFlow()

    val periods: StateFlow<List<AccountingPeriodEntity>> = financeRepository.observePeriods()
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

    val debtOverview: StateFlow<DebtOverviewSummary> = financeRepository.observeDebtOverview()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DebtOverviewSummary()
        )

    init {
        viewModelScope.launch {
            var lastWs = financeRepository.activeWorkspace.value
            financeRepository.activeWorkspace.collect { ws ->
                if (ws != lastWs) {
                    lastWs = ws
                    _selectedAccountingPeriodId.value = null
                }
            }
        }
    }

    private val selectionFlow = combine(
        _reportMode,
        _selectedAccountingPeriodId,
        _selectedYear,
        _selectedMonth
    ) { mode, periodId, year, month ->
        ReportSelection(
            mode = mode,
            accountingPeriodId = periodId,
            year = year,
            month = month
        )
    }

    val report: StateFlow<MonthlyReport> = combine(
        financeRepository.activeWorkspace,
        financeRepository.getAllTransactions(),
        financeRepository.observePeriods(),
        selectionFlow
    ) { _, _, availablePeriods, sel ->
        when (sel.mode) {
            ReportMode.ACCOUNTING_PERIOD -> {
                val targetPeriod = availablePeriods.firstOrNull { it.id == sel.accountingPeriodId }
                    ?: availablePeriods.firstOrNull { it.status == AccountingPeriodEntity.STATUS_ACTIVE }
                    ?: availablePeriods.firstOrNull()
                if (targetPeriod != null) {
                    financeRepository.getAccountingPeriodReport(targetPeriod.id)
                } else {
                    financeRepository.getMonthlyReport(sel.year, sel.month)
                }
            }
            ReportMode.CALENDAR_MONTH -> {
                financeRepository.getMonthlyReport(sel.year, sel.month)
            }
            ReportMode.CALENDAR_YEAR -> {
                financeRepository.getCalendarYearReport(sel.year)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MonthlyReport(
            month = calendar.get(Calendar.MONTH) + 1,
            year = calendar.get(Calendar.YEAR),
            income = 0.0,
            expense = 0.0,
            saved = 0.0,
            categoryBreakdown = emptyList(),
            paymentMethodBreakdown = emptyList(),
            transactionCount = 0,
            incomeBreakdown = emptyList(),
            periodLabel = "This Month"
        )
    )

    fun setReportMode(mode: ReportMode) {
        _reportMode.value = mode
        _selectedPeriod.value = when (mode) {
            ReportMode.ACCOUNTING_PERIOD -> ReportPeriod.THIS_MONTH
            ReportMode.CALENDAR_MONTH -> ReportPeriod.PREVIOUS_MONTH
            ReportMode.CALENDAR_YEAR -> ReportPeriod.THIS_YEAR
        }
    }

    fun selectAccountingPeriod(periodId: String?) {
        _selectedAccountingPeriodId.value = periodId?.takeIf { it.isNotBlank() }
        _reportMode.value = ReportMode.ACCOUNTING_PERIOD
        _selectedPeriod.value = ReportPeriod.THIS_MONTH
    }

    fun setSelectedPeriod(period: ReportPeriod) {
        _selectedPeriod.value = period
        when (period) {
            ReportPeriod.THIS_MONTH -> {
                _selectedAccountingPeriodId.value = null
                _reportMode.value = ReportMode.ACCOUNTING_PERIOD
            }
            ReportPeriod.PREVIOUS_MONTH -> {
                val prev = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
                _selectedYear.value = prev.get(Calendar.YEAR)
                _selectedMonth.value = prev.get(Calendar.MONTH) + 1
                _reportMode.value = ReportMode.CALENDAR_MONTH
            }
            ReportPeriod.THIS_YEAR -> {
                val now = Calendar.getInstance()
                _selectedYear.value = now.get(Calendar.YEAR)
                _reportMode.value = ReportMode.CALENDAR_YEAR
            }
        }
    }

    fun setSelectedMonth(month: Int) {
        _selectedMonth.value = month.coerceIn(1, 12)
        _reportMode.value = ReportMode.CALENDAR_MONTH
    }

    fun setSelectedYear(year: Int) {
        _selectedYear.value = year
        if (_reportMode.value == ReportMode.ACCOUNTING_PERIOD) {
            _reportMode.value = ReportMode.CALENDAR_YEAR
        }
    }
}

