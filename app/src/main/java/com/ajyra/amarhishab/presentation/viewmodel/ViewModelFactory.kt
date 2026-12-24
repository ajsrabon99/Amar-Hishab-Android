package com.ajyra.amarhishab.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.DebtRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.network.AmarHishabApiService
import com.ajyra.amarhishab.network.ApiClient

class ViewModelFactory(private val context: Context) : ViewModelProvider.Factory {

    private val sessionManager: EncryptedSessionManager by lazy {
        EncryptedSessionManager.getInstance(context)
    }

    private val apiService: AmarHishabApiService by lazy {
        ApiClient.create(context)
    }

    private val database: AmarHishabDatabase by lazy {
        AmarHishabDatabase.getInstance(context)
    }

    private val accountingPeriodRepository: AccountingPeriodRepository by lazy {
        AccountingPeriodRepository(database)
    }

    private val financialAccountRepository: FinancialAccountRepository by lazy {
        FinancialAccountRepository(database)
    }

    private val debtRepository: DebtRepository by lazy {
        DebtRepository(database = database, appContext = context.applicationContext)
    }

    private val financeRepository: FinanceRepository by lazy {
        FinanceRepository(
            transactionDao = database.transactionDao(),
            apiService = apiService,
            savingsGoalDao = database.savingsGoalDao(),
            sessionManager = sessionManager,
            database = database,
            periodRepository = accountingPeriodRepository,
            accountDao = database.financialAccountDao(),
            debtDao = database.debtDao(),
            appContext = context.applicationContext
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(DashboardViewModel::class.java) -> {
                DashboardViewModel(financeRepository, sessionManager) as T
            }
            modelClass.isAssignableFrom(SavingsGoalsViewModel::class.java) -> {
                SavingsGoalsViewModel(financeRepository) as T
            }
            modelClass.isAssignableFrom(TransactionsViewModel::class.java) -> {
                TransactionsViewModel(financeRepository) as T
            }
            modelClass.isAssignableFrom(AddTransactionViewModel::class.java) -> {
                AddTransactionViewModel(financeRepository) as T
            }
            modelClass.isAssignableFrom(TransferViewModel::class.java) -> {
                TransferViewModel(financeRepository) as T
            }
            modelClass.isAssignableFrom(ReportsViewModel::class.java) -> {
                ReportsViewModel(financeRepository) as T
            }
            modelClass.isAssignableFrom(ProfileViewModel::class.java) -> {
                ProfileViewModel(financeRepository, sessionManager) as T
            }
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                SettingsViewModel(
                    sessionManager = sessionManager,
                    notificationRepository = com.ajyra.amarhishab.data.local.NotificationRepository.getInstance(context),
                    onReminderConfigChanged = {
                        com.ajyra.amarhishab.notifications.NotificationScheduler.syncAll(context.applicationContext)
                    }
                ) as T
            }
            modelClass.isAssignableFrom(NotificationViewModel::class.java) -> {
                NotificationViewModel(com.ajyra.amarhishab.data.local.NotificationRepository.getInstance(context)) as T
            }
            modelClass.isAssignableFrom(NotificationCenterViewModel::class.java) -> {
                NotificationCenterViewModel(appContext = context.applicationContext) as T
            }
            modelClass.isAssignableFrom(SmartSpendingViewModel::class.java) -> {
                SmartSpendingViewModel(
                    spendingPlannerManager = com.ajyra.amarhishab.data.local.SpendingPlannerManager.getInstance(context),
                    financeRepository = financeRepository,
                    sessionManager = sessionManager
                ) as T
            }
            modelClass.isAssignableFrom(PeriodTransitionViewModel::class.java) -> {
                PeriodTransitionViewModel(
                    periodRepository = accountingPeriodRepository,
                    sessionManager = sessionManager
                ) as T
            }
            modelClass.isAssignableFrom(AccountManagementViewModel::class.java) -> {
                AccountManagementViewModel(
                    accountRepository = financialAccountRepository,
                    debtRepository = debtRepository,
                    financeRepository = financeRepository,
                    sessionManager = sessionManager
                ) as T
            }
            modelClass.isAssignableFrom(DebtViewModel::class.java) -> {
                DebtViewModel(
                    debtRepository = debtRepository,
                    financeRepository = financeRepository,
                    sessionManager = sessionManager
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
