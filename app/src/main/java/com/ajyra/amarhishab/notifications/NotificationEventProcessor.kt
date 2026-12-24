package com.ajyra.amarhishab.notifications

import android.content.Context
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.FinancialAccountEntity
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.DebtRepository
import com.ajyra.amarhishab.data.repository.FinancialAccountRepository
import com.ajyra.amarhishab.data.service.DataBackupService
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.NotificationType
import com.ajyra.amarhishab.model.SavingsGoal
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.presentation.navigation.Screen
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object NotificationEventProcessor {

    private const val ONE_DAY_MS = 24L * 3600_000L

    suspend fun onTransactionMutated(
        context: Context,
        transaction: Transaction,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        if (transaction.isCarryForward || transaction.type == TransactionType.OPENING_BALANCE) return
        val appContext = context.applicationContext
        val workspace = Workspace.fromId(transaction.workspace)
        val db = AmarHishabDatabase.getInstance(appContext)
        val periodRepo = AccountingPeriodRepository(db)
        val activePeriod = periodRepo.getActivePeriod(workspace.id)
        val periodId = transaction.periodId.ifBlank { activePeriod?.id.orEmpty() }
        val wsTransactions = db.transactionDao().getTransactionsByWorkspaceList(workspace.id).map { it.toDomain() }

        if (transaction.type == TransactionType.EXPENSE && transaction.toAccountCode == null) {
            evaluateMonthlyBudgetAlert(
                context = appContext,
                workspace = workspace,
                periodId = periodId,
                workspaceTransactions = wsTransactions,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
            evaluateUnusualSpending(
                context = appContext,
                triggerTx = transaction,
                workspace = workspace,
                workspaceTransactions = wsTransactions,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
        }

        evaluateAccountActivity(
            context = appContext,
            triggerTx = transaction,
            workspace = workspace,
            workspaceTransactions = wsTransactions,
            db = db,
            nowMillis = nowMillis,
            zoneId = zoneId
        )
    }

    suspend fun evaluateMonthlyBudgetAlert(
        context: Context,
        workspace: Workspace,
        periodId: String,
        workspaceTransactions: List<Transaction>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        val prefRepo = NotificationPreferenceRepository.getInstance(appContext)
        val prefs = prefRepo.refresh()
        if (!prefs.isCategoryEnabled(NotificationCategory.MONTHLY_BUDGET_ALERT)) return

        val planner = SpendingPlannerManager.getInstance(appContext)
        if (!planner.isLimitConfigured(workspace)) return
        val monthlyLimit = planner.getMonthlyLimit(workspace)
        if (monthlyLimit <= 0.0) return

        val effectivePeriodId = periodId.ifBlank {
            val zdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
            String.format("%04d-%02d", zdt.year, zdt.monthValue)
        }

        val activeExpenses = workspaceTransactions.filter { tx ->
            tx.type == TransactionType.EXPENSE &&
                !tx.isCarryForward &&
                tx.syncStatus != SyncStatus.PENDING_DELETE &&
                tx.toAccountCode == null &&
                (if (periodId.isNotBlank()) tx.periodId == periodId else true)
        }

        val totalSpentPoisha = MoneyMath.sumToPoisha(activeExpenses.map { it.amount })
        val limitPoisha = MoneyMath.toPoisha(monthlyLimit).coerceAtLeast(1L)
        val pctUsed = ((totalSpentPoisha.toDouble() / limitPoisha.toDouble()) * 100.0).toInt()
        val spentBdt = MoneyMath.toBdt(totalSpentPoisha)
        val remainingBdt = MoneyMath.toBdt(maxOf(0L, MoneyMath.subtractPoisha(limitPoisha, totalSpentPoisha)))

        val todayStr = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().toString()
        val isBn = EncryptedSessionManager.getInstance(appContext).getSavedLanguage() == "bn"
        val spentFmt = CurrencyFormatter.format(spentBdt, isBn)
        val limitFmt = CurrencyFormatter.format(monthlyLimit, isBn)
        val remFmt = CurrencyFormatter.format(remainingBdt, isBn)

        when (prefs.budgetAlertFrequency) {
            BudgetAlertFrequency.EXCEEDED_ONLY -> {
                if (pctUsed < 100) return
                val lastCrossed = prefRepo.getLastBudgetThresholdCrossed(workspace.id, effectivePeriodId)
                if (lastCrossed >= 100) return
                prefRepo.setLastBudgetThresholdCrossed(workspace.id, effectivePeriodId, 100)
                NotificationDispatcher.dispatch(
                    context = appContext,
                    notification = AppNotification(
                        id = "budget_${workspace.id}_${effectivePeriodId}_100",
                        titleEn = "${workspace.titleEn} Budget Exceeded",
                        titleBn = "${workspace.titleBn} বাজেট অতিক্রম করেছে",
                        messageEn = "You've spent $spentFmt ($pctUsed%) against your $limitFmt monthly limit.",
                        messageBn = "আপনার মাসিক সীমা $limitFmt-এর বিপরীতে $spentFmt ($pctUsed%) খরচ হয়েছে।",
                        timestamp = nowMillis,
                        type = NotificationType.MONTHLY_SUMMARY,
                        actionUrl = Screen.SmartSpending.route,
                        category = NotificationCategory.MONTHLY_BUDGET_ALERT,
                        workspace = workspace.id,
                        referenceType = "period",
                        referenceId = effectivePeriodId,
                        dedupKey = "budget_${workspace.id}_${effectivePeriodId}_100",
                        priority = NotificationPriorityLevel.HIGH,
                        redactedSummaryEn = "Monthly budget limit exceeded",
                        redactedSummaryBn = "মাসিক বাজেট সতর্কতা"
                    ),
                    cooldownMillis = 6L * 3600_000L,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }

            BudgetAlertFrequency.DAILY_DIGEST_OVER_80 -> {
                if (pctUsed < 80) return
                NotificationDispatcher.dispatch(
                    context = appContext,
                    notification = AppNotification(
                        id = "budget_digest_${workspace.id}_${effectivePeriodId}_$todayStr",
                        titleEn = "${workspace.titleEn} Budget Digest ($pctUsed%)",
                        titleBn = "${workspace.titleBn} বাজেট আপডেট ($pctUsed%)",
                        messageEn = "Spent $spentFmt of $limitFmt budget. Remaining: $remFmt.",
                        messageBn = "বাজেট $limitFmt-এর মধ্যে $spentFmt খরচ হয়েছে। অবশিষ্ট: $remFmt।",
                        timestamp = nowMillis,
                        type = NotificationType.MONTHLY_SUMMARY,
                        actionUrl = Screen.SmartSpending.route,
                        category = NotificationCategory.MONTHLY_BUDGET_ALERT,
                        workspace = workspace.id,
                        referenceType = "period",
                        referenceId = effectivePeriodId,
                        dedupKey = "budget_digest_${workspace.id}_${effectivePeriodId}_$todayStr",
                        priority = if (pctUsed >= 100) NotificationPriorityLevel.HIGH else NotificationPriorityLevel.DEFAULT,
                        redactedSummaryEn = "Monthly budget update available",
                        redactedSummaryBn = "মাসিক বাজেট আপডেট"
                    ),
                    cooldownMillis = 20L * 3600_000L,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }

            BudgetAlertFrequency.THRESHOLD_MILESTONES -> {
                val crossedMilestone = when {
                    pctUsed >= 100 -> 100
                    pctUsed >= 95 -> 95
                    pctUsed >= 80 -> 80
                    pctUsed >= 50 -> 50
                    else -> 0
                }
                if (crossedMilestone == 0) return
                val lastCrossed = prefRepo.getLastBudgetThresholdCrossed(workspace.id, effectivePeriodId)
                if (crossedMilestone <= lastCrossed) return
                prefRepo.setLastBudgetThresholdCrossed(workspace.id, effectivePeriodId, crossedMilestone)

                val (titleEn, titleBn) = if (crossedMilestone >= 100) {
                    "${workspace.titleEn} Budget Exceeded ($pctUsed%)" to "${workspace.titleBn} বাজেট অতিক্রম করেছে ($pctUsed%)"
                } else {
                    "${workspace.titleEn} Budget Reached $crossedMilestone%" to "${workspace.titleBn} বাজেট $crossedMilestone% ছুঁয়েছে"
                }
                NotificationDispatcher.dispatch(
                    context = appContext,
                    notification = AppNotification(
                        id = "budget_${workspace.id}_${effectivePeriodId}_$crossedMilestone",
                        titleEn = titleEn,
                        titleBn = titleBn,
                        messageEn = "Spent $spentFmt of your $limitFmt monthly limit. Remaining: $remFmt.",
                        messageBn = "আপনার মাসিক বাজেট $limitFmt-এর মধ্যে $spentFmt খরচ হয়েছে। অবশিষ্ট: $remFmt।",
                        timestamp = nowMillis,
                        type = NotificationType.MONTHLY_SUMMARY,
                        actionUrl = Screen.SmartSpending.route,
                        category = NotificationCategory.MONTHLY_BUDGET_ALERT,
                        workspace = workspace.id,
                        referenceType = "period",
                        referenceId = effectivePeriodId,
                        dedupKey = "budget_${workspace.id}_${effectivePeriodId}_$crossedMilestone",
                        priority = if (crossedMilestone >= 95) NotificationPriorityLevel.HIGH else NotificationPriorityLevel.DEFAULT,
                        redactedSummaryEn = "Monthly budget threshold reached",
                        redactedSummaryBn = "মাসিক বাজেট সতর্কতা"
                    ),
                    cooldownMillis = 0L,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }
        }
    }

    fun evaluateUnusualSpending(
        context: Context,
        triggerTx: Transaction,
        workspace: Workspace,
        workspaceTransactions: List<Transaction>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        val prefs = NotificationPreferenceRepository.getInstance(appContext).refresh()
        if (!prefs.isCategoryEnabled(NotificationCategory.UNUSUAL_SPENDING_ALERT)) return

        val category = triggerTx.category.trim().lowercase()
        val priorSameCategory = workspaceTransactions.filter { tx ->
            tx.id != triggerTx.id &&
                tx.type == TransactionType.EXPENSE &&
                !tx.isCarryForward &&
                tx.syncStatus != SyncStatus.PENDING_DELETE &&
                tx.toAccountCode == null &&
                tx.category.trim().equals(category, ignoreCase = true)
        }
        // Baseline minimum >= 5 historical expenses before flagging anomalies
        if (priorSameCategory.size < 5) return

        val avgBdt = MoneyMath.sumBdt(priorSameCategory.map { it.amount }) / priorSameCategory.size.toDouble()
        if (avgBdt <= 0.0) return

        val threshold = avgBdt * prefs.unusualSpendingSensitivity.multiplier
        if (triggerTx.amount < threshold) return

        val todayStr = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().toString()
        val isBn = EncryptedSessionManager.getInstance(appContext).getSavedLanguage() == "bn"
        val amtFmt = CurrencyFormatter.format(triggerTx.amount, isBn)
        val avgFmt = CurrencyFormatter.format(avgBdt, isBn)
        val cleanCat = triggerTx.category.replaceFirstChar { it.uppercase() }

        NotificationDispatcher.dispatch(
            context = appContext,
            notification = AppNotification(
                id = "unusual_${workspace.id}_${category}_$todayStr",
                titleEn = "Higher $cleanCat spending noticed",
                titleBn = "$cleanCat খাতে স্বাভাবিকের চেয়ে বেশি ব্যয়",
                messageEn = "Your $cleanCat expense ($amtFmt) in ${workspace.titleEn} is noticeably above your recent average ($avgFmt).",
                messageBn = "${workspace.titleBn}-এ আপনার $cleanCat ব্যয় ($amtFmt) সাম্প্রতিক গড় ($avgFmt)-এর চেয়ে বেশি।",
                timestamp = nowMillis,
                type = NotificationType.TRANSACTION,
                actionUrl = Screen.Transactions.route,
                category = NotificationCategory.UNUSUAL_SPENDING_ALERT,
                workspace = workspace.id,
                referenceType = "transaction",
                referenceId = triggerTx.id,
                dedupKey = "unusual_${workspace.id}_${category}_$todayStr",
                priority = NotificationPriorityLevel.DEFAULT,
                redactedSummaryEn = "Spending pattern insight available",
                redactedSummaryBn = "খরচের ধরন সংক্রান্ত তথ্য রয়েছে"
            ),
            cooldownMillis = ONE_DAY_MS,
            nowMillis = nowMillis,
            zoneId = zoneId
        )
    }

    suspend fun evaluateAccountActivity(
        context: Context,
        triggerTx: Transaction,
        workspace: Workspace,
        workspaceTransactions: List<Transaction>,
        db: AmarHishabDatabase,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        val prefs = NotificationPreferenceRepository.getInstance(appContext).refresh()
        if (!prefs.isCategoryEnabled(NotificationCategory.ACCOUNT_ACTIVITY_ALERT)) return

        val isBn = EncryptedSessionManager.getInstance(appContext).getSavedLanguage() == "bn"
        val amtFmt = CurrencyFormatter.format(triggerTx.amount, isBn)

        val rawAccounts = db.financialAccountDao().getAccountsByWorkspaceList(workspace.id).let { list ->
            if (list.isEmpty()) {
                FinancialAccountEntity.defaultSeedEntities().filter { it.workspace == workspace.id }.map { it.toDomain() }
            } else {
                list.map { it.toDomain() }
            }
        }
        val sourceAcc = FinancialAccountRepository.resolveAccount(triggerTx.accountCode, rawAccounts)
        val sourceLabel = sourceAcc?.displayTitle ?: triggerTx.accountCode

        // 1. Large Transaction Alerts
        if (triggerTx.amount >= prefs.largeTransactionThresholdBdt) {
            val shouldAlert = when (triggerTx.type) {
                TransactionType.EXPENSE -> prefs.alertOnLargeExpense
                TransactionType.INCOME -> prefs.alertOnLargeIncome
                TransactionType.TRANSFER -> prefs.alertOnLargeTransfer
                else -> false
            }
            if (shouldAlert) {
                val (titleEn, titleBn, msgEn, msgBn) = when (triggerTx.type) {
                    TransactionType.INCOME -> listOf(
                        "Large Income Recorded",
                        "বড় আয় যুক্ত হয়েছে",
                        "$amtFmt was added to $sourceLabel (${workspace.titleEn}).",
                        "$sourceLabel অ্যাকাউন্টে $amtFmt আয় যুক্ত হয়েছে (${workspace.titleBn})।"
                    )
                    TransactionType.TRANSFER -> {
                        val destAcc = FinancialAccountRepository.resolveAccount(triggerTx.toAccountCode, rawAccounts)
                        val destLabel = destAcc?.displayTitle ?: (triggerTx.toAccountCode ?: "")
                        listOf(
                            "Large Account Transfer",
                            "বড় অঙ্কের ট্রান্সফার সম্পন্ন",
                            "Transferred $amtFmt from $sourceLabel to $destLabel (${workspace.titleEn}).",
                            "$sourceLabel থেকে $destLabel-এ $amtFmt ট্রান্সফার হয়েছে (${workspace.titleBn})।"
                        )
                    }
                    else -> listOf(
                        "Large Expense Recorded",
                        "বড় খরচ রেকর্ড হয়েছে",
                        "Recorded $amtFmt from $sourceLabel (${workspace.titleEn}).",
                        "$sourceLabel থেকে $amtFmt খরচ রেকর্ড হয়েছে (${workspace.titleBn})।"
                    )
                }
                NotificationDispatcher.dispatch(
                    context = appContext,
                    notification = AppNotification(
                        id = "activity_tx_${triggerTx.id}",
                        titleEn = titleEn,
                        titleBn = titleBn,
                        messageEn = msgEn,
                        messageBn = msgBn,
                        timestamp = nowMillis,
                        type = NotificationType.TRANSACTION,
                        actionUrl = Screen.Transactions.route,
                        category = NotificationCategory.ACCOUNT_ACTIVITY_ALERT,
                        workspace = workspace.id,
                        referenceType = "transaction",
                        referenceId = triggerTx.id,
                        dedupKey = "activity_tx_${triggerTx.id}",
                        priority = NotificationPriorityLevel.HIGH,
                        redactedSummaryEn = "Account activity recorded",
                        redactedSummaryBn = "নতুন অ্যাকাউন্ট লেনদেন হয়েছে"
                    ),
                    cooldownMillis = 60_000L,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }
        }

        // 2. Low Balance Alert after Expense or Transfer out
        if (prefs.alertOnLowBalance &&
            (triggerTx.type == TransactionType.EXPENSE || triggerTx.type == TransactionType.TRANSFER) &&
            sourceAcc != null && !sourceAcc.isArchived
        ) {
            val debts = db.debtDao().getDebtsByWorkspaceList(workspace.id)
            val repayments = db.debtDao().getRepaymentsByWorkspaceList(workspace.id)
            val balances = FinancialAccountRepository.computeAccountBalances(
                accounts = rawAccounts,
                transactions = workspaceTransactions,
                debts = debts,
                repayments = repayments
            )
            val accSummary = balances.firstOrNull { it.account.id == sourceAcc.id }
            if (accSummary != null && accSummary.balance <= prefs.lowBalanceThresholdBdt) {
                val balFmt = CurrencyFormatter.format(accSummary.balance, isBn)
                val todayStr = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().toString()
                NotificationDispatcher.dispatch(
                    context = appContext,
                    notification = AppNotification(
                        id = "low_bal_${sourceAcc.id}_$todayStr",
                        titleEn = "Low Balance: ${sourceAcc.displayTitle}",
                        titleBn = "কম ব্যালেন্স: ${sourceAcc.displayTitle}",
                        messageEn = "${sourceAcc.displayTitle} balance is down to $balFmt in ${workspace.titleEn}.",
                        messageBn = "${workspace.titleBn}-এ ${sourceAcc.displayTitle}-এর ব্যালেন্স কমে $balFmt হয়েছে।",
                        timestamp = nowMillis,
                        type = NotificationType.TRANSACTION,
                        actionUrl = Screen.Account.route,
                        category = NotificationCategory.ACCOUNT_ACTIVITY_ALERT,
                        workspace = workspace.id,
                        referenceType = "account",
                        referenceId = sourceAcc.id,
                        dedupKey = "low_bal_${sourceAcc.id}_$todayStr",
                        priority = NotificationPriorityLevel.DEFAULT,
                        redactedSummaryEn = "Account balance threshold alert",
                        redactedSummaryBn = "অ্যাকাউন্ট ব্যালেন্স সতর্কতা"
                    ),
                    cooldownMillis = ONE_DAY_MS,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }
        }
    }

    suspend fun evaluateOverdueDebts(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        val prefs = NotificationPreferenceRepository.getInstance(appContext).refresh()
        if (!prefs.isCategoryEnabled(NotificationCategory.OVERDUE_DEBT_REMINDER)) return

        val db = AmarHishabDatabase.getInstance(appContext)
        val todayLocal = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val todayIso = todayLocal.toString()
        val isBn = EncryptedSessionManager.getInstance(appContext).getSavedLanguage() == "bn"
        val cooldownMs = prefs.overdueDebtInterval.days * ONE_DAY_MS

        for (ws in Workspace.entries) {
            val debts = db.debtDao().getDebtsByWorkspaceList(ws.id).map { it.toDomain() }
                .filter { !it.isArchived && !it.dueDate.isNullOrBlank() }
            if (debts.isEmpty()) continue
            val repayments = db.debtDao().getRepaymentsByWorkspaceList(ws.id).map { it.toDomain() }
            val accounts = db.financialAccountDao().getAccountsByWorkspaceList(ws.id).map { it.toDomain() }
            val summaries = DebtRepository.buildDebtSummaries(debts, repayments, accounts, todayIso, isBn)

            for (summary in summaries) {
                val debt = summary.debt
                val dueLocal = runCatching { LocalDate.parse(debt.dueDate) }.getOrNull() ?: continue
                if (!dueLocal.isBefore(todayLocal) || summary.remainingPoisha <= 0L) continue
                val overdueDays = ChronoUnit.DAYS.between(dueLocal, todayLocal).toInt().coerceAtLeast(1)
                val remFmt = CurrencyFormatter.format(summary.remainingAmount, isBn)
                val directionEn = if (debt.direction.code == "LENT") "to receive from" else "to repay"
                val directionBn = if (debt.direction.code == "LENT") "পাওনা" else "পরিশোধযোগ্য"

                NotificationDispatcher.dispatch(
                    context = appContext,
                    notification = AppNotification(
                        id = "overdue_debt_${debt.id}_$todayIso",
                        titleEn = "Overdue Debt: ${debt.personName}",
                        titleBn = "মেয়াদোত্তীর্ণ ধার: ${debt.personName}",
                        messageEn = "$remFmt $directionEn ${debt.personName} is $overdueDays day(s) overdue (${ws.titleEn}).",
                        messageBn = "${debt.personName}-এর কাছে $remFmt $directionBn $overdueDays দিন মেয়াদোত্তীর্ণ হয়েছে (${ws.titleBn})।",
                        timestamp = nowMillis,
                        type = NotificationType.EXPENSE_REMINDER,
                        actionUrl = Screen.DebtDetail.createRoute(debt.id),
                        category = NotificationCategory.OVERDUE_DEBT_REMINDER,
                        workspace = ws.id,
                        referenceType = "debt",
                        referenceId = debt.id,
                        dedupKey = "overdue_debt_${debt.id}",
                        priority = NotificationPriorityLevel.HIGH,
                        redactedSummaryEn = "Overdue debt reminder",
                        redactedSummaryBn = "মেয়াদোত্তীর্ণ ধার রিমাইন্ডার"
                    ),
                    cooldownMillis = cooldownMs,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }
        }
    }

    suspend fun evaluateSavingsGoals(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        val prefs = NotificationPreferenceRepository.getInstance(appContext).refresh()
        if (!prefs.isCategoryEnabled(NotificationCategory.SAVINGS_GOAL_ALERT)) return

        val db = AmarHishabDatabase.getInstance(appContext)
        val goals = db.savingsGoalDao().getAllGoalsList().map { it.toDomain() }
        if (goals.isEmpty()) return

        val todayLocal = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val todayIso = todayLocal.toString()
        val isBn = EncryptedSessionManager.getInstance(appContext).getSavedLanguage() == "bn"

        for (goal in goals) {
            evaluateGoalProgressAndDeadline(appContext, goal, prefs, todayIso, todayLocal, nowMillis, zoneId, isBn)
        }
    }

    private fun evaluateGoalProgressAndDeadline(
        context: Context,
        goal: SavingsGoal,
        prefs: NotificationPreferencesState,
        todayIso: String,
        todayLocal: LocalDate,
        nowMillis: Long,
        zoneId: ZoneId,
        isBn: Boolean
    ) {
        val ws = Workspace.fromId(goal.workspace)
        val pct = goal.progressPercentage

        // 1. Milestones (25, 50, 75, 100)
        if (prefs.savingsMilestonesEnabled && goal.targetAmount > 0.0) {
            val milestone = when {
                goal.isCompleted || pct >= 100.0 -> 100
                pct >= 75.0 -> 75
                pct >= 50.0 -> 50
                pct >= 25.0 -> 25
                else -> 0
            }
            if (milestone > 0) {
                val savedFmt = CurrencyFormatter.format(goal.savedAmount, isBn)
                val targetFmt = CurrencyFormatter.format(goal.targetAmount, isBn)
                val (tEn, tBn, mEn, mBn) = if (milestone == 100) {
                    listOf(
                        "Goal Completed: ${goal.name}",
                        "সঞ্চয় লক্ষ্য পূর্ণ: ${goal.name}",
                        "Congratulations! You reached $savedFmt of $targetFmt (${ws.titleEn}).",
                        "অভিনন্দন! আপনার ${goal.name} লক্ষ্যে $savedFmt / $targetFmt পূর্ণ হয়েছে (${ws.titleBn})।"
                    )
                } else {
                    listOf(
                        "Savings Goal $milestone%: ${goal.name}",
                        "সঞ্চয় লক্ষ্য $milestone%: ${goal.name}",
                        "You've saved $savedFmt toward $targetFmt in ${ws.titleEn}.",
                        "${ws.titleBn}-এ $targetFmt লক্ষ্যের দিকে $savedFmt সঞ্চিত হয়েছে।"
                    )
                }
                NotificationDispatcher.dispatch(
                    context = context,
                    notification = AppNotification(
                        id = "goal_milestone_${goal.id}_$milestone",
                        titleEn = tEn,
                        titleBn = tBn,
                        messageEn = mEn,
                        messageBn = mBn,
                        timestamp = nowMillis,
                        type = NotificationType.SYSTEM,
                        actionUrl = Screen.SavingsGoals.route,
                        category = NotificationCategory.SAVINGS_GOAL_ALERT,
                        workspace = ws.id,
                        referenceType = "goal",
                        referenceId = goal.id,
                        dedupKey = "goal_milestone_${goal.id}_$milestone",
                        priority = NotificationPriorityLevel.DEFAULT,
                        redactedSummaryEn = "Savings goal progress update",
                        redactedSummaryBn = "সঞ্চয় লক্ষ্য অগ্রগতি"
                    ),
                    cooldownMillis = 365L * ONE_DAY_MS,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
            }
        }

        // 2. Deadlines (not yet completed)
        if (!goal.isCompleted && goal.targetAmount > 0.0) {
            val targetLocal = runCatching { LocalDate.parse(goal.targetDate) }.getOrNull() ?: return
            val daysRemaining = ChronoUnit.DAYS.between(todayLocal, targetLocal).toInt()
            val shouldNotifyDeadline = when (prefs.savingsDeadlineMode) {
                SavingsDeadlineMode.SEVEN_THREE_ONE -> daysRemaining in setOf(7, 3, 1, 0) || daysRemaining < 0
                SavingsDeadlineMode.THREE_DAYS_BEFORE -> daysRemaining == 3 || daysRemaining == 0
                SavingsDeadlineMode.DAILY_LAST_3_DAYS -> daysRemaining <= 3
            }
            if (!shouldNotifyDeadline) return

            val remFmt = CurrencyFormatter.format(goal.remainingAmount, isBn)
            val (titleEn, titleBn, msgEn, msgBn, dedupKey) = when {
                daysRemaining < 0 -> listOf(
                    "Goal Deadline Passed: ${goal.name}",
                    "সঞ্চয় লক্ষ্যের মেয়াদ শেষ: ${goal.name}",
                    "Target date passed with $remFmt remaining (${ws.titleEn}).",
                    "লক্ষ্যের তারিখ পেরিয়ে গেছে, এখনও $remFmt বাকি (${ws.titleBn})।",
                    "goal_deadline_${goal.id}_overdue_$todayIso"
                )
                daysRemaining == 0 -> listOf(
                    "Goal Due Today: ${goal.name}",
                    "আজ সঞ্চয় লক্ষ্যের শেষ দিন: ${goal.name}",
                    "Today is the target date with $remFmt remaining.",
                    "আজই নির্ধারিত তারিখ, এখনও $remFmt বাকি রয়েছে।",
                    "goal_deadline_${goal.id}_d0"
                )
                else -> listOf(
                    "$daysRemaining Day(s) Left: ${goal.name}",
                    "$daysRemaining দিন বাকি: ${goal.name}",
                    "$remFmt left to reach your target by ${goal.targetDate}.",
                    "${goal.targetDate} তারিখের মধ্যে লক্ষ্য পূরণে $remFmt বাকি আছে।",
                    "goal_deadline_${goal.id}_d$daysRemaining"
                )
            }
            NotificationDispatcher.dispatch(
                context = context,
                notification = AppNotification(
                    id = dedupKey,
                    titleEn = titleEn,
                    titleBn = titleBn,
                    messageEn = msgEn,
                    messageBn = msgBn,
                    timestamp = nowMillis,
                    type = NotificationType.EXPENSE_REMINDER,
                    actionUrl = Screen.SavingsGoals.route,
                    category = NotificationCategory.SAVINGS_GOAL_ALERT,
                    workspace = ws.id,
                    referenceType = "goal",
                    referenceId = goal.id,
                    dedupKey = dedupKey,
                    priority = NotificationPriorityLevel.DEFAULT,
                    redactedSummaryEn = "Savings goal deadline reminder",
                    redactedSummaryBn = "সঞ্চয় লক্ষ্য সময়সীমা রিমাইন্ডার"
                ),
                cooldownMillis = if (daysRemaining < 0) 7L * ONE_DAY_MS else 20L * 3600_000L,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
        }
    }

    suspend fun evaluateBackupReminder(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        val prefs = NotificationPreferenceRepository.getInstance(appContext).refresh()
        if (!prefs.isCategoryEnabled(NotificationCategory.BACKUP_REMINDER)) return
        if (prefs.backupSnoozedUntilMillis > nowMillis) return

        val db = AmarHishabDatabase.getInstance(appContext)
        val totalTx = db.transactionDao().getCount()
        val totalGoals = db.savingsGoalDao().getCount()
        if (totalTx == 0 && totalGoals == 0) return

        val lastVerifiedBackup = DataBackupService.getVerifiedLastBackupTime(appContext)
        val intervalMs = prefs.backupReminderIntervalDays * ONE_DAY_MS
        val elapsedMs = if (lastVerifiedBackup > 0L) nowMillis - lastVerifiedBackup else Long.MAX_VALUE
        if (elapsedMs < intervalMs) return

        val msgEn = if (lastVerifiedBackup > 0L) {
            val days = (elapsedMs / ONE_DAY_MS).toInt().coerceAtLeast(prefs.backupReminderIntervalDays)
            "It has been $days days since your last verified backup. Export a ZIP backup to keep your offline data safe."
        } else {
            "You have $totalTx financial entries with no verified ZIP backup yet. Back up safely anytime in Settings."
        }
        val msgBn = if (lastVerifiedBackup > 0L) {
            val days = (elapsedMs / ONE_DAY_MS).toInt().coerceAtLeast(prefs.backupReminderIntervalDays)
            "শেষ ব্যাকআপের পর $days দিন পার হয়েছে। আপনার হিসাব সুরক্ষিত রাখতে একটি ZIP ব্যাকআপ নিন।"
        } else {
            "আপনার $totalTx টি লেনদেন রয়েছে কিন্তু এখনও কোনো ZIP ব্যাকআপ নেওয়া হয়নি। সেটিংস থেকে ব্যাকআপ নিন।"
        }

        val todayIso = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().toString()
        NotificationDispatcher.dispatch(
            context = appContext,
            notification = AppNotification(
                id = "backup_reminder_$todayIso",
                titleEn = "Back Up Your Amar Hishab Data",
                titleBn = "আপনার হিসাবের ব্যাকআপ নিন",
                messageEn = msgEn,
                messageBn = msgBn,
                timestamp = nowMillis,
                type = NotificationType.SYSTEM,
                actionUrl = Screen.Settings.route,
                category = NotificationCategory.BACKUP_REMINDER,
                dedupKey = "backup_reminder",
                priority = NotificationPriorityLevel.DEFAULT,
                redactedSummaryEn = "Backup reminder",
                redactedSummaryBn = "ব্যাকআপ রিমাইন্ডার"
            ),
            cooldownMillis = minOf(intervalMs, 7L * ONE_DAY_MS),
            nowMillis = nowMillis,
            zoneId = zoneId
        )
    }

    suspend fun runPeriodicChecks(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        NotificationDispatcher.flushDeferredIfOutsideQuietHours(appContext, nowMillis, zoneId)
        evaluateOverdueDebts(appContext, nowMillis, zoneId)
        evaluateSavingsGoals(appContext, nowMillis, zoneId)
        evaluateBackupReminder(appContext, nowMillis, zoneId)
    }
}
