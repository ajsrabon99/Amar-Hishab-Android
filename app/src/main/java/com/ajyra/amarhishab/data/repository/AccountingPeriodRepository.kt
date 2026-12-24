package com.ajyra.amarhishab.data.repository

import androidx.room.withTransaction
import com.ajyra.amarhishab.data.local.AccountingPeriodDao
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.TransactionDao
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.utils.DateUtils
import com.ajyra.amarhishab.utils.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed class MonthEvaluationResult {
    data class NoAction(val activePeriod: AccountingPeriodEntity) : MonthEvaluationResult()
    data class NeedsMonthTransitionChoice(
        val activePeriod: AccountingPeriodEntity,
        val currentCalendarMonth: String
    ) : MonthEvaluationResult()

    data class NeedsCarryForwardDecision(
        val activePeriod: AccountingPeriodEntity,
        val previousPeriod: AccountingPeriodEntity,
        val availableBalance: Double
    ) : MonthEvaluationResult()
}

data class StartNewMonthResult(
    val archivedPeriod: AccountingPeriodEntity,
    val newActivePeriod: AccountingPeriodEntity,
    val requiresCarryForwardDecision: Boolean,
    val availableCarryForwardAmount: Double
)

sealed class ArchivedTransactionMutation {
    abstract val periodId: String

    data class AddTransaction(
        override val periodId: String,
        val transaction: Transaction
    ) : ArchivedTransactionMutation()

    data class UpdateTransaction(
        override val periodId: String,
        val updatedTransaction: Transaction
    ) : ArchivedTransactionMutation()

    data class DeleteTransaction(
        override val periodId: String,
        val transactionId: String
    ) : ArchivedTransactionMutation()
}

enum class ReconciliationMode {
    SYNC_FOLLOWING_MONTHS,
    SAVE_ONLY_THIS_MONTH
}

data class ImpactedPeriodPreview(
    val periodId: String,
    val periodKey: String,
    val status: String,
    val currentOpeningBalance: Double,
    val proposedOpeningBalance: Double,
    val ownIncome: Double,
    val ownExpense: Double,
    val currentFinalBalance: Double,
    val proposedFinalBalance: Double,
    val acceptedCarryForwardAmount: Double,
    val proposedVarianceIfUnsynced: Double
)

data class ReconciliationPreview(
    val targetPeriodId: String,
    val targetPeriodKey: String,
    val oldTargetOpeningBalance: Double,
    val newTargetOpeningBalance: Double,
    val oldTargetIncome: Double,
    val newTargetIncome: Double,
    val oldTargetExpense: Double,
    val newTargetExpense: Double,
    val oldTargetBalance: Double,
    val newTargetBalance: Double,
    val deltaAmount: Double,
    val impactedPeriods: List<ImpactedPeriodPreview>
) {
    val requiresConfirmation: Boolean
        get() = impactedPeriods.isNotEmpty()
}

data class ReconciliationResult(
    val updatedTargetPeriod: AccountingPeriodEntity,
    val updatedChildPeriods: List<AccountingPeriodEntity>,
    val mode: ReconciliationMode,
    val appliedVariance: Double
)

data class PeriodPoishaMetrics(
    val openingPoisha: Long,
    val earnedIncomePoisha: Long,
    val expensePoisha: Long,
    val availableBalancePoisha: Long,
    val savedPoisha: Long
)

data class WalletPoishaTotals(
    val cashPoisha: Long,
    val bkashPoisha: Long,
    val nagadPoisha: Long,
    val bankPoisha: Long,
    val totalPoisha: Long
)

class AccountingPeriodRepository(
    private val database: AmarHishabDatabase,
    private val clockYearMonth: () -> String = { currentCalendarMonthString() },
    private val clockTodayIso: () -> String = { DateUtils.todayDateString() },
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val periodDao: AccountingPeriodDao = database.accountingPeriodDao()
    private val transactionDao: TransactionDao = database.transactionDao()
    private val workspaceMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(workspace: String): Mutex {
        val ws = normalizeWorkspace(workspace)
        return workspaceMutexes.computeIfAbsent(ws) { Mutex() }
    }

    fun normalizeWorkspace(workspace: String?): String = Workspace.fromId(workspace).id

    fun observeActivePeriod(workspace: String): Flow<AccountingPeriodEntity?> =
        periodDao.observeActivePeriod(normalizeWorkspace(workspace))

    fun observeArchivedPeriods(workspace: String): Flow<List<AccountingPeriodEntity>> =
        periodDao.observeArchivedPeriods(normalizeWorkspace(workspace))

    fun observePeriods(workspace: String): Flow<List<AccountingPeriodEntity>> =
        periodDao.observePeriodsByWorkspace(normalizeWorkspace(workspace))

    suspend fun getActivePeriod(workspace: String): AccountingPeriodEntity? = withContext(Dispatchers.IO) {
        periodDao.getActivePeriod(normalizeWorkspace(workspace))
    }

    suspend fun getPeriodById(periodId: String): AccountingPeriodEntity? = withContext(Dispatchers.IO) {
        periodDao.getPeriodById(periodId)
    }

    suspend fun getArchivedPeriods(workspace: String): List<AccountingPeriodEntity> = withContext(Dispatchers.IO) {
        periodDao.getArchivedPeriods(normalizeWorkspace(workspace))
    }

    suspend fun resolvePeriodForDate(workspace: String, dateIso: String): AccountingPeriodEntity = withContext(Dispatchers.IO) {
        val ws = normalizeWorkspace(workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                val active = ensureActivePeriodLocked(ws)
                if (dateIso >= active.startDate) {
                    return@withTransaction active
                }
                val archived = periodDao.getArchivedPeriods(ws)
                val matchingArchived = archived.firstOrNull { period ->
                    val end = period.endDate ?: lastDayOfMonth(period.periodKey)
                    dateIso >= period.startDate && dateIso <= end
                }
                matchingArchived ?: active
            }
        }
    }

    suspend fun ensureActivePeriod(workspace: String): AccountingPeriodEntity = withContext(Dispatchers.IO) {
        val ws = normalizeWorkspace(workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                ensureActivePeriodLocked(ws)
            }
        }
    }

    suspend fun evaluateMonthTransition(workspace: String): MonthEvaluationResult = withContext(Dispatchers.IO) {
        val ws = normalizeWorkspace(workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                val active = ensureActivePeriodLocked(ws)

                // Check persisted pending carry-forward decision first (survives process restart)
                if (active.carryForwardStatus == AccountingPeriodEntity.CF_PENDING) {
                    val prev = active.previousPeriodId?.let { periodDao.getPeriodById(it) }
                    if (prev != null && MoneyMath.isPositive(prev.archivedBalance)) {
                        return@withTransaction MonthEvaluationResult.NeedsCarryForwardDecision(
                            activePeriod = active,
                            previousPeriod = prev,
                            availableBalance = MoneyMath.normalizeBdt(prev.archivedBalance)
                        )
                    } else {
                        // Self-heal invalid or non-positive pending state
                        val healed = active.copy(
                            carryForwardStatus = AccountingPeriodEntity.CF_NOT_APPLICABLE,
                            carryForwardAmount = 0.0
                        )
                        periodDao.update(healed)
                    }
                }

                val refreshedActive = periodDao.getPeriodById(active.id) ?: active
                val currentMonth = normalizeYearMonth(clockYearMonth()) ?: currentCalendarMonthString()
                val lastEvaluated = normalizeYearMonth(refreshedActive.lastEvaluatedCalendarMonth) ?: refreshedActive.periodKey

                if (currentMonth > lastEvaluated) {
                    MonthEvaluationResult.NeedsMonthTransitionChoice(
                        activePeriod = refreshedActive,
                        currentCalendarMonth = currentMonth
                    )
                } else {
                    MonthEvaluationResult.NoAction(refreshedActive)
                }
            }
        }
    }

    suspend fun continuePreviousPeriod(workspace: String): AccountingPeriodEntity = withContext(Dispatchers.IO) {
        val ws = normalizeWorkspace(workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                val active = ensureActivePeriodLocked(ws)
                val currentMonth = normalizeYearMonth(clockYearMonth()) ?: currentCalendarMonthString()
                val lastEvaluated = normalizeYearMonth(active.lastEvaluatedCalendarMonth) ?: active.periodKey

                if (currentMonth > lastEvaluated) {
                    val updated = active.copy(
                        lastEvaluatedCalendarMonth = currentMonth,
                        continuedMonthsCount = active.continuedMonthsCount + 1
                    )
                    periodDao.update(updated)
                    updated
                } else {
                    active
                }
            }
        }
    }

    suspend fun startNewMonth(workspace: String): StartNewMonthResult = withContext(Dispatchers.IO) {
        val ws = normalizeWorkspace(workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                val active = ensureActivePeriodLocked(ws)

                // Idempotency guard: if a pending carry-forward period already exists on active,
                // return the existing transition result rather than archiving again.
                if (active.carryForwardStatus == AccountingPeriodEntity.CF_PENDING && active.previousPeriodId != null) {
                    val prev = periodDao.getPeriodById(active.previousPeriodId)
                    if (prev != null) {
                        val balPositive = MoneyMath.isPositive(prev.archivedBalance)
                        return@withTransaction StartNewMonthResult(
                            archivedPeriod = prev,
                            newActivePeriod = active,
                            requiresCarryForwardDecision = balPositive,
                            availableCarryForwardAmount = if (balPositive) MoneyMath.normalizeBdt(prev.archivedBalance) else 0.0
                        )
                    }
                }

                val currentMonth = normalizeYearMonth(clockYearMonth()) ?: currentCalendarMonthString()
                val periodTxs = transactionDao.getTransactionsByPeriodList(active.id).map { it.toDomain() }
                val metrics = computePeriodMetrics(periodTxs)

                val allWsTxs = transactionDao.getTransactionsByWorkspaceList(ws).map { it.toDomain() }
                val walletTotals = computeWalletPoishaTotals(allWsTxs)
                val snapshotJson = serializeWalletSnapshot(walletTotals)

                val archivedEndDate = resolveArchivedEndDate(
                    active = active,
                    currentCalendarMonth = currentMonth,
                    todayIso = clockTodayIso()
                )

                val archivedPeriod = active.copy(
                    endDate = archivedEndDate,
                    status = AccountingPeriodEntity.STATUS_ARCHIVED,
                    archivedOpeningBalance = MoneyMath.toBdt(metrics.openingPoisha),
                    archivedIncome = MoneyMath.toBdt(metrics.earnedIncomePoisha),
                    archivedExpense = MoneyMath.toBdt(metrics.expensePoisha),
                    archivedBalance = MoneyMath.toBdt(metrics.availableBalancePoisha),
                    archivedWalletSnapshotJson = snapshotJson,
                    closedAt = clockMillis()
                )
                periodDao.update(archivedPeriod)

                val hasPositiveBalance = metrics.availableBalancePoisha > 0L
                val newPeriodId = generateUniquePeriodId(ws, currentMonth)
                val newActivePeriod = AccountingPeriodEntity(
                    id = newPeriodId,
                    workspace = ws,
                    periodKey = currentMonth,
                    startDate = "$currentMonth-01",
                    endDate = null,
                    status = AccountingPeriodEntity.STATUS_ACTIVE,
                    lastEvaluatedCalendarMonth = currentMonth,
                    continuedMonthsCount = 0,
                    previousPeriodId = archivedPeriod.id,
                    carryForwardStatus = if (hasPositiveBalance) {
                        AccountingPeriodEntity.CF_PENDING
                    } else {
                        AccountingPeriodEntity.CF_NOT_APPLICABLE
                    },
                    carryForwardAmount = 0.0,
                    carryForwardVariance = 0.0,
                    createdAt = clockMillis(),
                    closedAt = null
                )
                periodDao.insert(newActivePeriod)

                StartNewMonthResult(
                    archivedPeriod = archivedPeriod,
                    newActivePeriod = newActivePeriod,
                    requiresCarryForwardDecision = hasPositiveBalance,
                    availableCarryForwardAmount = if (hasPositiveBalance) {
                        MoneyMath.toBdt(metrics.availableBalancePoisha)
                    } else {
                        0.0
                    }
                )
            }
        }
    }

    suspend fun acceptCarryForward(workspace: String): AccountingPeriodEntity = withContext(Dispatchers.IO) {
        val ws = normalizeWorkspace(workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                val target = periodDao.getPendingCarryForwardPeriod(ws)
                    ?: ensureActivePeriodLocked(ws)

                val cfId = carryForwardTransactionId(target.id)
                val existingCf = transactionDao.getTransactionById(cfId)
                if (target.carryForwardStatus == AccountingPeriodEntity.CF_ACCEPTED &&
                    existingCf != null &&
                    existingCf.syncStatus != SyncStatus.PENDING_DELETE.name
                ) {
                    return@withTransaction target
                }
                if (target.carryForwardStatus == AccountingPeriodEntity.CF_DECLINED) {
                    return@withTransaction target
                }

                val prevPeriod = target.previousPeriodId?.let { periodDao.getPeriodById(it) }
                val prevBalancePoisha = prevPeriod?.let { MoneyMath.toPoisha(it.archivedBalance) } ?: 0L
                if (prevPeriod == null || prevBalancePoisha <= 0L) {
                    val notApplicable = target.copy(
                        carryForwardStatus = AccountingPeriodEntity.CF_NOT_APPLICABLE,
                        carryForwardAmount = 0.0,
                        carryForwardVariance = 0.0
                    )
                    periodDao.update(notApplicable)
                    return@withTransaction notApplicable
                }

                val amountBdt = MoneyMath.toBdt(prevBalancePoisha)
                val cfEntity = TransactionEntity(
                    id = cfId,
                    type = TransactionType.OPENING_BALANCE.value,
                    amount = amountBdt,
                    category = CARRY_FORWARD_CATEGORY,
                    accountCode = CARRY_FORWARD_ACCOUNT,
                    toAccountCode = null,
                    date = target.startDate,
                    description = CARRY_FORWARD_DESCRIPTION,
                    createdAt = existingCf?.createdAt ?: clockMillis(),
                    isSynced = false,
                    syncStatus = SyncStatus.LOCAL_ONLY.name,
                    workspace = ws,
                    periodId = target.id,
                    isCarryForward = true,
                    sourcePeriodId = prevPeriod.id
                )
                transactionDao.insert(cfEntity)

                val updatedTarget = target.copy(
                    carryForwardStatus = AccountingPeriodEntity.CF_ACCEPTED,
                    carryForwardAmount = amountBdt,
                    carryForwardVariance = 0.0
                )
                periodDao.update(updatedTarget)
                updatedTarget
            }
        }
    }

    suspend fun declineCarryForward(workspace: String): AccountingPeriodEntity = withContext(Dispatchers.IO) {
        val ws = normalizeWorkspace(workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                val target = periodDao.getPendingCarryForwardPeriod(ws)
                    ?: ensureActivePeriodLocked(ws)

                if (target.carryForwardStatus == AccountingPeriodEntity.CF_DECLINED ||
                    target.carryForwardStatus == AccountingPeriodEntity.CF_ACCEPTED
                ) {
                    return@withTransaction target
                }

                val updated = target.copy(
                    carryForwardStatus = AccountingPeriodEntity.CF_DECLINED,
                    carryForwardAmount = 0.0,
                    carryForwardVariance = 0.0
                )
                periodDao.update(updated)
                updated
            }
        }
    }

    suspend fun previewArchivedMutation(
        mutation: ArchivedTransactionMutation
    ): ReconciliationPreview = withContext(Dispatchers.IO) {
        val targetPeriod = periodDao.getPeriodById(mutation.periodId)
            ?: throw IllegalArgumentException("Period not found: ${mutation.periodId}")
        require(targetPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            "Period ${targetPeriod.id} is not archived"
        }

        val ws = normalizeWorkspace(targetPeriod.workspace)
        mutexFor(ws).withLock {
            val currentTxs = transactionDao.getTransactionsByPeriodList(targetPeriod.id).map { it.toDomain() }
            val simulatedTxs = applyMutationInMemory(currentTxs, mutation)

            val oldMetrics = computePeriodMetrics(currentTxs)
            val newMetrics = computePeriodMetrics(simulatedTxs)
            val deltaPoisha = MoneyMath.subtractPoisha(newMetrics.availableBalancePoisha, oldMetrics.availableBalancePoisha)

            val impacted = mutableListOf<ImpactedPeriodPreview>()
            var parentPeriod = targetPeriod
            var parentProposedBalancePoisha = newMetrics.availableBalancePoisha
            var parentCurrentBalancePoisha = oldMetrics.availableBalancePoisha

            while (true) {
                val child = periodDao.getChildPeriod(parentPeriod.id) ?: break
                if (child.carryForwardStatus != AccountingPeriodEntity.CF_ACCEPTED) {
                    break
                }

                val childTxs = transactionDao.getTransactionsByPeriodList(child.id).map { it.toDomain() }
                val childCurrentMetrics = computePeriodMetrics(childTxs)
                val lockedAcceptedPoisha = MoneyMath.toPoisha(child.carryForwardAmount)

                // Parent's negative/zero closing balance clamps carry-forward into child at 0,
                // while preserving child's own positive net income.
                val proposedChildOpeningPoisha = maxOf(0L, parentProposedBalancePoisha)
                val childOwnNetPoisha = MoneyMath.subtractPoisha(
                    childCurrentMetrics.earnedIncomePoisha,
                    childCurrentMetrics.expensePoisha
                )
                val proposedChildBalancePoisha = MoneyMath.addPoisha(proposedChildOpeningPoisha, childOwnNetPoisha)

                val varianceIfUnsyncedPoisha = if (parentPeriod.id == targetPeriod.id) {
                    MoneyMath.subtractPoisha(parentProposedBalancePoisha, lockedAcceptedPoisha)
                } else {
                    0L
                }

                impacted.add(
                    ImpactedPeriodPreview(
                        periodId = child.id,
                        periodKey = child.periodKey,
                        status = child.status,
                        currentOpeningBalance = MoneyMath.toBdt(childCurrentMetrics.openingPoisha),
                        proposedOpeningBalance = MoneyMath.toBdt(proposedChildOpeningPoisha),
                        ownIncome = MoneyMath.toBdt(childCurrentMetrics.earnedIncomePoisha),
                        ownExpense = MoneyMath.toBdt(childCurrentMetrics.expensePoisha),
                        currentFinalBalance = MoneyMath.toBdt(childCurrentMetrics.availableBalancePoisha),
                        proposedFinalBalance = MoneyMath.toBdt(proposedChildBalancePoisha),
                        acceptedCarryForwardAmount = MoneyMath.toBdt(lockedAcceptedPoisha),
                        proposedVarianceIfUnsynced = MoneyMath.toBdt(varianceIfUnsyncedPoisha)
                    )
                )

                parentPeriod = child
                parentProposedBalancePoisha = proposedChildBalancePoisha
                parentCurrentBalancePoisha = childCurrentMetrics.availableBalancePoisha
            }

            ReconciliationPreview(
                targetPeriodId = targetPeriod.id,
                targetPeriodKey = targetPeriod.periodKey,
                oldTargetOpeningBalance = MoneyMath.toBdt(oldMetrics.openingPoisha),
                newTargetOpeningBalance = MoneyMath.toBdt(newMetrics.openingPoisha),
                oldTargetIncome = MoneyMath.toBdt(oldMetrics.earnedIncomePoisha),
                newTargetIncome = MoneyMath.toBdt(newMetrics.earnedIncomePoisha),
                oldTargetExpense = MoneyMath.toBdt(oldMetrics.expensePoisha),
                newTargetExpense = MoneyMath.toBdt(newMetrics.expensePoisha),
                oldTargetBalance = MoneyMath.toBdt(oldMetrics.availableBalancePoisha),
                newTargetBalance = MoneyMath.toBdt(newMetrics.availableBalancePoisha),
                deltaAmount = MoneyMath.toBdt(deltaPoisha),
                impactedPeriods = impacted
            )
        }
    }

    suspend fun commitArchivedMutation(
        mutation: ArchivedTransactionMutation,
        mode: ReconciliationMode
    ): ReconciliationResult = withContext(Dispatchers.IO) {
        val initialPeriod = periodDao.getPeriodById(mutation.periodId)
            ?: throw IllegalArgumentException("Period not found: ${mutation.periodId}")
        require(initialPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
            "Period ${initialPeriod.id} is not archived"
        }

        val ws = normalizeWorkspace(initialPeriod.workspace)
        mutexFor(ws).withLock {
            database.withTransaction {
                val targetPeriod = periodDao.getPeriodById(mutation.periodId)
                    ?: throw IllegalStateException("Period missing inside transaction: ${mutation.periodId}")
                require(targetPeriod.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
                    "Period ${targetPeriod.id} is not archived"
                }

                applyMutationToDatabaseLocked(targetPeriod, mutation)

                val targetTxs = transactionDao.getTransactionsByPeriodList(targetPeriod.id).map { it.toDomain() }
                val targetMetrics = computePeriodMetrics(targetTxs)

                val allWsTxs = transactionDao.getTransactionsByWorkspaceList(ws).map { it.toDomain() }
                val walletSnapshot = serializeWalletSnapshot(computeWalletPoishaTotals(allWsTxs))

                val updatedTarget = targetPeriod.copy(
                    archivedOpeningBalance = MoneyMath.toBdt(targetMetrics.openingPoisha),
                    archivedIncome = MoneyMath.toBdt(targetMetrics.earnedIncomePoisha),
                    archivedExpense = MoneyMath.toBdt(targetMetrics.expensePoisha),
                    archivedBalance = MoneyMath.toBdt(targetMetrics.availableBalancePoisha),
                    archivedWalletSnapshotJson = walletSnapshot
                )
                periodDao.update(updatedTarget)

                val updatedChildren = mutableListOf<AccountingPeriodEntity>()
                var appliedVariance = 0.0

                when (mode) {
                    ReconciliationMode.SAVE_ONLY_THIS_MONTH -> {
                        val immediateChild = periodDao.getChildPeriod(updatedTarget.id)
                        if (immediateChild != null && immediateChild.carryForwardStatus == AccountingPeriodEntity.CF_ACCEPTED) {
                            // Recalculate signed variance directly against the locked accepted carry-forward amount
                            val lockedAcceptedPoisha = MoneyMath.toPoisha(immediateChild.carryForwardAmount)
                            val variancePoisha = MoneyMath.subtractPoisha(
                                targetMetrics.availableBalancePoisha,
                                lockedAcceptedPoisha
                            )
                            appliedVariance = MoneyMath.toBdt(variancePoisha)
                            val updatedChild = immediateChild.copy(carryForwardVariance = appliedVariance)
                            periodDao.update(updatedChild)
                            updatedChildren.add(updatedChild)
                        }
                    }

                    ReconciliationMode.SYNC_FOLLOWING_MONTHS -> {
                        var currentParent = updatedTarget
                        var parentNewBalancePoisha = targetMetrics.availableBalancePoisha

                        while (true) {
                            val child = periodDao.getChildPeriod(currentParent.id) ?: break
                            if (child.carryForwardStatus != AccountingPeriodEntity.CF_ACCEPTED) {
                                break
                            }

                            val newOpeningPoisha = maxOf(0L, parentNewBalancePoisha)
                            val newOpeningBdt = MoneyMath.toBdt(newOpeningPoisha)
                            val cfId = carryForwardTransactionId(child.id)
                            val existingCf = transactionDao.getTransactionById(cfId)

                            val updatedCfEntity = TransactionEntity(
                                id = cfId,
                                type = TransactionType.OPENING_BALANCE.value,
                                amount = newOpeningBdt,
                                category = CARRY_FORWARD_CATEGORY,
                                accountCode = CARRY_FORWARD_ACCOUNT,
                                toAccountCode = null,
                                date = child.startDate,
                                description = CARRY_FORWARD_DESCRIPTION,
                                createdAt = existingCf?.createdAt ?: clockMillis(),
                                isSynced = false,
                                syncStatus = SyncStatus.LOCAL_ONLY.name,
                                workspace = ws,
                                periodId = child.id,
                                isCarryForward = true,
                                sourcePeriodId = currentParent.id
                            )
                            transactionDao.insert(updatedCfEntity)

                            val childTxs = transactionDao.getTransactionsByPeriodList(child.id).map { it.toDomain() }
                            val childMetrics = computePeriodMetrics(childTxs)

                            val updatedChild = if (child.status == AccountingPeriodEntity.STATUS_ARCHIVED) {
                                child.copy(
                                    carryForwardAmount = newOpeningBdt,
                                    carryForwardVariance = 0.0,
                                    archivedOpeningBalance = MoneyMath.toBdt(childMetrics.openingPoisha),
                                    archivedIncome = MoneyMath.toBdt(childMetrics.earnedIncomePoisha),
                                    archivedExpense = MoneyMath.toBdt(childMetrics.expensePoisha),
                                    archivedBalance = MoneyMath.toBdt(childMetrics.availableBalancePoisha)
                                )
                            } else {
                                child.copy(
                                    carryForwardAmount = newOpeningBdt,
                                    carryForwardVariance = 0.0
                                )
                            }
                            periodDao.update(updatedChild)
                            updatedChildren.add(updatedChild)

                            currentParent = updatedChild
                            parentNewBalancePoisha = childMetrics.availableBalancePoisha
                        }
                    }
                }

                ReconciliationResult(
                    updatedTargetPeriod = updatedTarget,
                    updatedChildPeriods = updatedChildren,
                    mode = mode,
                    appliedVariance = appliedVariance
                )
            }
        }
    }

    private suspend fun ensureActivePeriodLocked(ws: String): AccountingPeriodEntity {
        val allWsPeriods = periodDao.getPeriodsByWorkspace(ws)
        val activePeriods = allWsPeriods.filter { it.status == AccountingPeriodEntity.STATUS_ACTIVE }
        if (activePeriods.size == 1) {
            return activePeriods.first()
        }
        if (activePeriods.size > 1) {
            // Defensive self-healing if multiple ACTIVE rows ever appeared: keep most recent active.
            val primary = activePeriods.maxByOrNull { it.createdAt } ?: activePeriods.first()
            for (extra in activePeriods) {
                if (extra.id != primary.id) {
                    val extraMetrics = computePeriodMetrics(
                        transactionDao.getTransactionsByPeriodList(extra.id).map { it.toDomain() }
                    )
                    periodDao.update(
                        extra.copy(
                            status = AccountingPeriodEntity.STATUS_ARCHIVED,
                            endDate = extra.endDate ?: lastDayOfMonth(extra.lastEvaluatedCalendarMonth),
                            archivedOpeningBalance = MoneyMath.toBdt(extraMetrics.openingPoisha),
                            archivedIncome = MoneyMath.toBdt(extraMetrics.earnedIncomePoisha),
                            archivedExpense = MoneyMath.toBdt(extraMetrics.expensePoisha),
                            archivedBalance = MoneyMath.toBdt(extraMetrics.availableBalancePoisha),
                            closedAt = extra.closedAt ?: clockMillis()
                        )
                    )
                }
            }
            return primary
        }

        // No ACTIVE period exists yet for this workspace: create baseline active period.
        val currentMonth = normalizeYearMonth(clockYearMonth()) ?: currentCalendarMonthString()
        val wsTxs = transactionDao.getTransactionsByWorkspaceList(ws)
        val unassignedDates = wsTxs
            .filter { it.periodId.isBlank() }
            .mapNotNull { normalizeYearMonth(it.date) }
            .minOrNull()

        val anchorMonth = unassignedDates ?: currentMonth
        val periodId = generateUniquePeriodId(ws, anchorMonth)
        val baseline = AccountingPeriodEntity(
            id = periodId,
            workspace = ws,
            periodKey = anchorMonth,
            startDate = "$anchorMonth-01",
            endDate = null,
            status = AccountingPeriodEntity.STATUS_ACTIVE,
            lastEvaluatedCalendarMonth = anchorMonth,
            continuedMonthsCount = 0,
            previousPeriodId = null,
            carryForwardStatus = AccountingPeriodEntity.CF_NONE,
            carryForwardAmount = 0.0,
            carryForwardVariance = 0.0,
            createdAt = clockMillis(),
            closedAt = null
        )
        periodDao.insert(baseline)

        // Attach any unassigned legacy rows in this workspace to the baseline period.
        for (tx in wsTxs) {
            if (tx.periodId.isBlank()) {
                transactionDao.update(tx.copy(workspace = ws, periodId = periodId))
            }
        }
        return baseline
    }

    private fun applyMutationInMemory(
        currentTxs: List<Transaction>,
        mutation: ArchivedTransactionMutation
    ): List<Transaction> {
        return when (mutation) {
            is ArchivedTransactionMutation.AddTransaction -> {
                require(mutation.transaction.type != TransactionType.OPENING_BALANCE && !mutation.transaction.isCarryForward) {
                    "Cannot add carry-forward transactions directly"
                }
                currentTxs + mutation.transaction.copy(periodId = mutation.periodId)
            }

            is ArchivedTransactionMutation.UpdateTransaction -> {
                val existing = currentTxs.firstOrNull { it.id == mutation.updatedTransaction.id }
                    ?: throw IllegalArgumentException("Transaction not found in period ${mutation.periodId}: ${mutation.updatedTransaction.id}")
                require(!existing.isCarryForward && existing.type != TransactionType.OPENING_BALANCE) {
                    "Carry-forward row cannot be edited directly"
                }
                require(mutation.updatedTransaction.type != TransactionType.OPENING_BALANCE && !mutation.updatedTransaction.isCarryForward) {
                    "Cannot change transaction into carry-forward"
                }
                currentTxs.map { tx ->
                    if (tx.id == existing.id) {
                        mutation.updatedTransaction.copy(
                            workspace = existing.workspace,
                            periodId = existing.periodId,
                            isCarryForward = false,
                            sourcePeriodId = null
                        )
                    } else {
                        tx
                    }
                }
            }

            is ArchivedTransactionMutation.DeleteTransaction -> {
                val existing = currentTxs.firstOrNull { it.id == mutation.transactionId }
                    ?: throw IllegalArgumentException("Transaction not found in period ${mutation.periodId}: ${mutation.transactionId}")
                require(!existing.isCarryForward && existing.type != TransactionType.OPENING_BALANCE) {
                    "Carry-forward row cannot be deleted directly"
                }
                currentTxs.filterNot { it.id == mutation.transactionId }
            }
        }
    }

    private suspend fun applyMutationToDatabaseLocked(
        targetPeriod: AccountingPeriodEntity,
        mutation: ArchivedTransactionMutation
    ) {
        val ws = normalizeWorkspace(targetPeriod.workspace)
        when (mutation) {
            is ArchivedTransactionMutation.AddTransaction -> {
                val tx = mutation.transaction
                require(tx.type != TransactionType.OPENING_BALANCE && !tx.isCarryForward) {
                    "Cannot add carry-forward transactions directly"
                }
                val id = tx.id.ifBlank { UUID.randomUUID().toString() }
                val entity = TransactionEntity.fromDomain(
                    tx.copy(
                        id = id,
                        workspace = ws,
                        periodId = targetPeriod.id,
                        isCarryForward = false,
                        sourcePeriodId = null,
                        isSynced = false,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                )
                transactionDao.insert(entity)
            }

            is ArchivedTransactionMutation.UpdateTransaction -> {
                val existing = transactionDao.getTransactionById(mutation.updatedTransaction.id)
                    ?: throw IllegalArgumentException("Transaction not found: ${mutation.updatedTransaction.id}")
                require(existing.periodId == targetPeriod.id) {
                    "Transaction ${existing.id} does not belong to period ${targetPeriod.id}"
                }
                require(!existing.isCarryForward && existing.type != TransactionType.OPENING_BALANCE.value) {
                    "Carry-forward row cannot be edited directly"
                }
                require(mutation.updatedTransaction.type != TransactionType.OPENING_BALANCE && !mutation.updatedTransaction.isCarryForward) {
                    "Cannot convert transaction into carry-forward"
                }
                val nextStatus = if (existing.syncStatus == SyncStatus.PENDING_CREATE.name) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                }
                val entity = TransactionEntity.fromDomain(
                    mutation.updatedTransaction.copy(
                        id = existing.id,
                        workspace = existing.workspace,
                        periodId = existing.periodId,
                        createdAt = existing.createdAt,
                        isCarryForward = false,
                        sourcePeriodId = null,
                        isSynced = false,
                        syncStatus = nextStatus
                    )
                )
                transactionDao.update(entity)
            }

            is ArchivedTransactionMutation.DeleteTransaction -> {
                val existing = transactionDao.getTransactionById(mutation.transactionId)
                    ?: throw IllegalArgumentException("Transaction not found: ${mutation.transactionId}")
                require(existing.periodId == targetPeriod.id) {
                    "Transaction ${existing.id} does not belong to period ${targetPeriod.id}"
                }
                require(!existing.isCarryForward && existing.type != TransactionType.OPENING_BALANCE.value) {
                    "Carry-forward row cannot be deleted directly"
                }
                if (existing.syncStatus == SyncStatus.PENDING_CREATE.name ||
                    existing.syncStatus == SyncStatus.LOCAL_ONLY.name
                ) {
                    transactionDao.deleteById(existing.id)
                } else {
                    transactionDao.markPendingDelete(existing.id)
                }
            }
        }
    }

    private suspend fun generateUniquePeriodId(ws: String, periodKey: String): String {
        val baseId = "${ws}_$periodKey"
        if (periodDao.getPeriodById(baseId) == null) {
            return baseId
        }
        return "${ws}_${periodKey}_${UUID.randomUUID().toString().take(8)}"
    }

    private fun resolveArchivedEndDate(
        active: AccountingPeriodEntity,
        currentCalendarMonth: String,
        todayIso: String
    ): String {
        val activeLastMonth = normalizeYearMonth(active.lastEvaluatedCalendarMonth) ?: active.periodKey
        val candidate = if (activeLastMonth == currentCalendarMonth && todayIso >= active.startDate) {
            todayIso
        } else {
            lastDayOfMonth(activeLastMonth)
        }
        return if (candidate < active.startDate) active.startDate else candidate
    }

    private fun serializeWalletSnapshot(totals: WalletPoishaTotals): String {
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

    companion object {
        const val CARRY_FORWARD_CATEGORY = "carry_forward"
        const val CARRY_FORWARD_ACCOUNT = "ALL"
        const val CARRY_FORWARD_DESCRIPTION = "Previous Month Balance Carry Forward"

        fun carryForwardTransactionId(periodId: String): String = "cf_$periodId"

        fun computePeriodMetrics(transactions: List<Transaction>): PeriodPoishaMetrics {
            var openingPoisha = 0L
            var earnedIncomePoisha = 0L
            var expensePoisha = 0L

            for (tx in transactions) {
                if (tx.syncStatus == SyncStatus.PENDING_DELETE) continue
                val amountPoisha = MoneyMath.toPoisha(tx.amount)
                if (tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE) {
                    openingPoisha = MoneyMath.addPoisha(openingPoisha, amountPoisha)
                } else {
                    when (tx.type) {
                        TransactionType.INCOME -> {
                            earnedIncomePoisha = MoneyMath.addPoisha(earnedIncomePoisha, amountPoisha)
                        }
                        TransactionType.EXPENSE -> {
                            expensePoisha = MoneyMath.addPoisha(expensePoisha, amountPoisha)
                        }
                        TransactionType.TRANSFER, TransactionType.OPENING_BALANCE, TransactionType.UNKNOWN -> Unit
                    }
                }
            }

            val savedPoisha = MoneyMath.subtractPoisha(earnedIncomePoisha, expensePoisha)
            val availableBalancePoisha = MoneyMath.subtractPoisha(
                MoneyMath.addPoisha(openingPoisha, earnedIncomePoisha),
                expensePoisha
            )
            return PeriodPoishaMetrics(
                openingPoisha = openingPoisha,
                earnedIncomePoisha = earnedIncomePoisha,
                expensePoisha = expensePoisha,
                availableBalancePoisha = availableBalancePoisha,
                savedPoisha = savedPoisha
            )
        }

        fun computeWalletPoishaTotals(transactions: List<Transaction>): WalletPoishaTotals {
            var cashPoisha = 0L
            var bkashPoisha = 0L
            var nagadPoisha = 0L
            var bankPoisha = 0L

            for (tx in transactions) {
                if (tx.syncStatus == SyncStatus.PENDING_DELETE) continue
                if (tx.isCarryForward || tx.type == TransactionType.OPENING_BALANCE || tx.type == TransactionType.UNKNOWN) {
                    continue
                }

                val amountPoisha = MoneyMath.toPoisha(tx.amount)
                when (tx.type) {
                    TransactionType.INCOME -> {
                        when (AccountType.fromCodeOrNull(tx.accountCode) ?: AccountType.CASH) {
                            AccountType.CASH -> cashPoisha = MoneyMath.addPoisha(cashPoisha, amountPoisha)
                            AccountType.BKASH -> bkashPoisha = MoneyMath.addPoisha(bkashPoisha, amountPoisha)
                            AccountType.NAGAD -> nagadPoisha = MoneyMath.addPoisha(nagadPoisha, amountPoisha)
                            AccountType.BANK -> bankPoisha = MoneyMath.addPoisha(bankPoisha, amountPoisha)
                        }
                    }

                    TransactionType.EXPENSE -> {
                        when (AccountType.fromCodeOrNull(tx.accountCode) ?: AccountType.CASH) {
                            AccountType.CASH -> cashPoisha = MoneyMath.subtractPoisha(cashPoisha, amountPoisha)
                            AccountType.BKASH -> bkashPoisha = MoneyMath.subtractPoisha(bkashPoisha, amountPoisha)
                            AccountType.NAGAD -> nagadPoisha = MoneyMath.subtractPoisha(nagadPoisha, amountPoisha)
                            AccountType.BANK -> bankPoisha = MoneyMath.subtractPoisha(bankPoisha, amountPoisha)
                        }
                    }

                    TransactionType.TRANSFER -> {
                        when (AccountType.fromCodeOrNull(tx.accountCode) ?: AccountType.CASH) {
                            AccountType.CASH -> cashPoisha = MoneyMath.subtractPoisha(cashPoisha, amountPoisha)
                            AccountType.BKASH -> bkashPoisha = MoneyMath.subtractPoisha(bkashPoisha, amountPoisha)
                            AccountType.NAGAD -> nagadPoisha = MoneyMath.subtractPoisha(nagadPoisha, amountPoisha)
                            AccountType.BANK -> bankPoisha = MoneyMath.subtractPoisha(bankPoisha, amountPoisha)
                        }
                        val destCode = tx.toAccountCode
                        if (!destCode.isNullOrBlank()) {
                            when (AccountType.fromCodeOrNull(destCode) ?: AccountType.CASH) {
                                AccountType.CASH -> cashPoisha = MoneyMath.addPoisha(cashPoisha, amountPoisha)
                                AccountType.BKASH -> bkashPoisha = MoneyMath.addPoisha(bkashPoisha, amountPoisha)
                                AccountType.NAGAD -> nagadPoisha = MoneyMath.addPoisha(nagadPoisha, amountPoisha)
                                AccountType.BANK -> bankPoisha = MoneyMath.addPoisha(bankPoisha, amountPoisha)
                            }
                        }
                    }

                    TransactionType.OPENING_BALANCE, TransactionType.UNKNOWN -> Unit
                }
            }

            val totalPoisha = MoneyMath.addPoisha(
                MoneyMath.addPoisha(cashPoisha, bkashPoisha),
                MoneyMath.addPoisha(nagadPoisha, bankPoisha)
            )
            return WalletPoishaTotals(
                cashPoisha = cashPoisha,
                bkashPoisha = bkashPoisha,
                nagadPoisha = nagadPoisha,
                bankPoisha = bankPoisha,
                totalPoisha = totalPoisha
            )
        }

        fun currentCalendarMonthString(): String {
            val cal = Calendar.getInstance()
            return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }

        fun normalizeYearMonth(input: String?): String? {
            if (input.isNullOrBlank()) return null
            val trimmed = input.trim()
            if (trimmed.length < 7) return null
            val prefix = trimmed.substring(0, 7)
            return if (Regex("^\\d{4}-\\d{2}$").matches(prefix)) prefix else null
        }

        fun lastDayOfMonth(yearMonth: String): String {
            val ym = normalizeYearMonth(yearMonth) ?: currentCalendarMonthString()
            val year = ym.substring(0, 4).toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
            val month = ym.substring(5, 7).toIntOrNull() ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            return String.format(Locale.US, "%04d-%02d-%02d", year, month, maxDay)
        }
    }
}
