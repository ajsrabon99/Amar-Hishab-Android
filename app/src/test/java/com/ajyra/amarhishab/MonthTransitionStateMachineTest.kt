package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.MonthEvaluationResult
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.TransactionType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MonthTransitionStateMachineTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private var fakeYearMonth = "2026-10"
    private var fakeToday = "2026-10-15"
    private var fakeTime = 1700000000000L

    private fun newRepo(): AccountingPeriodRepository {
        return AccountingPeriodRepository(
            database = db,
            clockYearMonth = { fakeYearMonth },
            clockTodayIso = { fakeToday },
            clockMillis = { ++fakeTime }
        )
    }

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeYearMonth = "2026-10"
        fakeToday = "2026-10-15"
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `continue previous accounting keeps same period id and start date and updates evaluation`() = runBlocking {
        val repo = newRepo()
        val initial = repo.ensureActivePeriod("PERSONAL")
        assertEquals("2026-10", initial.periodKey)
        assertEquals("2026-10-01", initial.startDate)

        // Advance calendar across skipped months (Oct -> Jan)
        fakeYearMonth = "2027-01"
        fakeToday = "2027-01-04"

        val eval = repo.evaluateMonthTransition("PERSONAL")
        assertTrue(eval is MonthEvaluationResult.NeedsMonthTransitionChoice)
        assertEquals("2027-01", (eval as MonthEvaluationResult.NeedsMonthTransitionChoice).currentCalendarMonth)

        val continued = repo.continuePreviousPeriod("PERSONAL")
        assertEquals(initial.id, continued.id)
        assertEquals(initial.startDate, continued.startDate)
        assertEquals(initial.periodKey, continued.periodKey)
        assertEquals("2027-01", continued.lastEvaluatedCalendarMonth)
        assertEquals(1, continued.continuedMonthsCount)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))
        assertEquals(0, db.accountingPeriodDao().getArchivedPeriods("PERSONAL").size)

        // Idempotent re-evaluation in same month
        assertTrue(repo.evaluateMonthTransition("PERSONAL") is MonthEvaluationResult.NoAction)
    }

    @Test
    fun `start new month with positive balance triggers persisted carry-forward surviving process restart`() = runBlocking {
        val repo1 = newRepo()
        val octPeriod = repo1.ensureActivePeriod("PERSONAL")

        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "tx-inc",
                    type = TransactionType.INCOME.value,
                    amount = 2500.50,
                    category = "salary",
                    accountCode = "bank",
                    date = "2026-10-05",
                    workspace = "PERSONAL",
                    periodId = octPeriod.id
                ),
                TransactionEntity(
                    id = "tx-exp",
                    type = TransactionType.EXPENSE.value,
                    amount = 500.25,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-10-10",
                    workspace = "PERSONAL",
                    periodId = octPeriod.id
                )
            )
        )

        // Advance calendar to November and start new month
        fakeYearMonth = "2026-11"
        fakeToday = "2026-11-02"

        val result = repo1.startNewMonth("PERSONAL")
        assertEquals(AccountingPeriodEntity.STATUS_ARCHIVED, result.archivedPeriod.status)
        assertEquals("2026-10-31", result.archivedPeriod.endDate)
        assertEquals(2000.25, result.archivedPeriod.archivedBalance, 0.0)
        assertEquals(2500.50, result.archivedPeriod.archivedIncome, 0.0)
        assertEquals(500.25, result.archivedPeriod.archivedExpense, 0.0)
        assertTrue(result.requiresCarryForwardDecision)
        assertEquals(2000.25, result.availableCarryForwardAmount, 0.0)
        assertEquals(AccountingPeriodEntity.CF_PENDING, result.newActivePeriod.carryForwardStatus)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))

        // Simulate app restart by instantiating a brand-new repository against same Room DB
        val repoAfterRestart = newRepo()
        val recoveredEval = repoAfterRestart.evaluateMonthTransition("PERSONAL")
        assertTrue(recoveredEval is MonthEvaluationResult.NeedsCarryForwardDecision)
        val pending = recoveredEval as MonthEvaluationResult.NeedsCarryForwardDecision
        assertEquals(result.newActivePeriod.id, pending.activePeriod.id)
        assertEquals(result.archivedPeriod.id, pending.previousPeriod.id)
        assertEquals(2000.25, pending.availableBalance, 0.0)

        // Repeated startNewMonth while CF_PENDING must not archive or duplicate active period
        val duplicateStart = repoAfterRestart.startNewMonth("PERSONAL")
        assertEquals(result.newActivePeriod.id, duplicateStart.newActivePeriod.id)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))

        // Accept carry-forward twice -> idempotent single deterministic row
        val accepted = repoAfterRestart.acceptCarryForward("PERSONAL")
        repoAfterRestart.acceptCarryForward("PERSONAL")

        assertEquals(AccountingPeriodEntity.CF_ACCEPTED, accepted.carryForwardStatus)
        assertEquals(2000.25, accepted.carryForwardAmount, 0.0)
        val cfId = "cf_${accepted.id}"
        val cfRow = db.transactionDao().getTransactionById(cfId)
        assertNotNull(cfRow)
        assertEquals(TransactionType.OPENING_BALANCE.value, cfRow!!.type)
        assertEquals("ALL", cfRow.accountCode)
        assertTrue(cfRow.isCarryForward)
        assertEquals(result.archivedPeriod.id, cfRow.sourcePeriodId)
        assertEquals(SyncStatus.LOCAL_ONLY.name, cfRow.syncStatus)
        assertFalse(cfRow.isSynced)
        assertEquals("2026-11-01", cfRow.date)
        assertEquals(1, db.transactionDao().getTransactionsByPeriodList(accepted.id).size)
    }

    @Test
    fun `zero or negative archived balance sets NOT_APPLICABLE and inserts no carry-forward`() = runBlocking {
        val repo = newRepo()
        val octPeriod = repo.ensureActivePeriod("PERSONAL")

        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "tx-1",
                    type = TransactionType.INCOME.value,
                    amount = 500.0,
                    category = "salary",
                    accountCode = "cash",
                    date = "2026-10-02",
                    workspace = "PERSONAL",
                    periodId = octPeriod.id
                ),
                TransactionEntity(
                    id = "tx-2",
                    type = TransactionType.EXPENSE.value,
                    amount = 800.0,
                    category = "rent",
                    accountCode = "cash",
                    date = "2026-10-05",
                    workspace = "PERSONAL",
                    periodId = octPeriod.id
                )
            )
        )

        fakeYearMonth = "2026-11"
        val res = repo.startNewMonth("PERSONAL")
        assertEquals(-300.0, res.archivedPeriod.archivedBalance, 0.0)
        assertFalse(res.requiresCarryForwardDecision)
        assertEquals(0.0, res.availableCarryForwardAmount, 0.0)
        assertEquals(AccountingPeriodEntity.CF_NOT_APPLICABLE, res.newActivePeriod.carryForwardStatus)
        assertNull(db.transactionDao().getCarryForwardForPeriod(res.newActivePeriod.id))
        assertTrue(repo.evaluateMonthTransition("PERSONAL") is MonthEvaluationResult.NoAction)
    }

    @Test
    fun `decline carry-forward persists DECLINED and skipped months create no phantom periods`() = runBlocking {
        val repo = newRepo()
        val augPeriod = repo.ensureActivePeriod("PERSONAL")
        db.transactionDao().insert(
            TransactionEntity(
                id = "tx-aug",
                type = TransactionType.INCOME.value,
                amount = 1000.0,
                category = "salary",
                accountCode = "cash",
                date = "2026-10-10",
                workspace = "PERSONAL",
                periodId = augPeriod.id
            )
        )

        // Jump 3 calendar months forward: 2026-10 -> 2027-01
        fakeYearMonth = "2027-01"
        val startResult = repo.startNewMonth("PERSONAL")
        assertEquals("2027-01", startResult.newActivePeriod.periodKey)
        assertEquals(1, db.accountingPeriodDao().getArchivedPeriods("PERSONAL").size)
        assertEquals(2, db.accountingPeriodDao().getPeriodsByWorkspace("PERSONAL").size) // Only Oct (archived) + Jan (active)

        val declined = repo.declineCarryForward("PERSONAL")
        assertEquals(AccountingPeriodEntity.CF_DECLINED, declined.carryForwardStatus)
        assertEquals(0.0, declined.carryForwardAmount, 0.0)
        assertNull(db.transactionDao().getCarryForwardForPeriod(declined.id))

        // Calling accept after decline must not silently override DECLINED
        val afterDeclineAttempt = repo.acceptCarryForward("PERSONAL")
        assertEquals(AccountingPeriodEntity.CF_DECLINED, afterDeclineAttempt.carryForwardStatus)
        assertNull(db.transactionDao().getCarryForwardForPeriod(declined.id))

        // Survives restart without prompt
        assertTrue(newRepo().evaluateMonthTransition("PERSONAL") is MonthEvaluationResult.NoAction)
    }

    @Test
    fun `workspace isolation and concurrent ensureActivePeriod preserve single active invariant`() = runBlocking {
        val repo = newRepo()
        val personalDeferred = (1..5).map { async { repo.ensureActivePeriod("PERSONAL") } }
        val businessDeferred = (1..5).map { async { repo.ensureActivePeriod("BUSINESS") } }
        val personalResults = personalDeferred.awaitAll()
        val businessResults = businessDeferred.awaitAll()

        assertEquals(1, personalResults.map { it.id }.toSet().size)
        assertEquals(1, businessResults.map { it.id }.toSet().size)
        assertNotEquals(personalResults.first().id, businessResults.first().id)
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("PERSONAL"))
        assertEquals(1, db.accountingPeriodDao().getActiveCountByWorkspace("BUSINESS"))

        // Advance calendar and start new month ONLY in PERSONAL; BUSINESS stays untouched
        fakeYearMonth = "2026-11"
        val pEval = repo.evaluateMonthTransition("PERSONAL")
        val bEval = repo.evaluateMonthTransition("BUSINESS")
        assertTrue(pEval is MonthEvaluationResult.NeedsMonthTransitionChoice)
        assertTrue(bEval is MonthEvaluationResult.NeedsMonthTransitionChoice)

        repo.startNewMonth("PERSONAL")
        val pActive = repo.getActivePeriod("PERSONAL")!!
        val bActive = repo.getActivePeriod("BUSINESS")!!
        assertEquals("2026-11", pActive.periodKey)
        assertEquals("2026-10", bActive.periodKey)
        assertEquals(1, db.accountingPeriodDao().getArchivedPeriods("PERSONAL").size)
        assertEquals(0, db.accountingPeriodDao().getArchivedPeriods("BUSINESS").size)
    }
}
