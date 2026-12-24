package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.ArchivedTransactionMutation
import com.ajyra.amarhishab.data.repository.ReconciliationMode
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SequentialArchiveCascadeTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private var fakeMonth = "2026-08"
    private var fakeToday = "2026-08-15"
    private var fakeMillis = 1700000000000L
    private lateinit var repo: AccountingPeriodRepository

    private lateinit var m1: AccountingPeriodEntity
    private lateinit var m2: AccountingPeriodEntity
    private lateinit var m3: AccountingPeriodEntity

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeMonth = "2026-08"
        fakeToday = "2026-08-15"
        repo = AccountingPeriodRepository(
            database = db,
            clockYearMonth = { fakeMonth },
            clockTodayIso = { fakeToday },
            clockMillis = { ++fakeMillis }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun setupChainM1M2M3(m3AcceptsCf: Boolean = true) {
        // M1 (2026-08): Income 1500, Expense 500 -> Final 1000
        val p1 = repo.ensureActivePeriod("PERSONAL")
        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "m1-inc",
                    type = TransactionType.INCOME.value,
                    amount = 1500.0,
                    category = "salary",
                    accountCode = "bank",
                    date = "2026-08-05",
                    workspace = "PERSONAL",
                    periodId = p1.id
                ),
                TransactionEntity(
                    id = "m1-exp",
                    type = TransactionType.EXPENSE.value,
                    amount = 500.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-08-10",
                    workspace = "PERSONAL",
                    periodId = p1.id
                )
            )
        )

        // Start M2 (2026-09), accept M1's 1000 -> M2 own Income 2000, Expense 500 -> Final 2500
        fakeMonth = "2026-09"
        fakeToday = "2026-09-05"
        m1 = repo.startNewMonth("PERSONAL").archivedPeriod
        val p2 = repo.acceptCarryForward("PERSONAL")
        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "m2-inc",
                    type = TransactionType.INCOME.value,
                    amount = 2000.0,
                    category = "salary",
                    accountCode = "bank",
                    date = "2026-09-05",
                    workspace = "PERSONAL",
                    periodId = p2.id
                ),
                TransactionEntity(
                    id = "m2-exp",
                    type = TransactionType.EXPENSE.value,
                    amount = 500.0,
                    category = "rent",
                    accountCode = "cash",
                    date = "2026-09-10",
                    workspace = "PERSONAL",
                    periodId = p2.id
                )
            )
        )

        // Start M3 (2026-10)
        fakeMonth = "2026-10"
        fakeToday = "2026-10-05"
        m2 = repo.startNewMonth("PERSONAL").archivedPeriod
        m3 = if (m3AcceptsCf) repo.acceptCarryForward("PERSONAL") else repo.declineCarryForward("PERSONAL")
    }

    @Test
    fun `preview computes cascade without DB writes and cancel mutates nothing`() = runBlocking {
        setupChainM1M2M3(m3AcceptsCf = true)

        val preview = repo.previewArchivedMutation(
            ArchivedTransactionMutation.UpdateTransaction(
                periodId = m1.id,
                updatedTransaction = Transaction(
                    id = "m1-exp",
                    type = TransactionType.EXPENSE,
                    amount = 750.0, // Was 500 -> M1 drops 1000 -> 750
                    category = "food",
                    accountCode = "cash",
                    date = "2026-08-10",
                    workspace = "PERSONAL",
                    periodId = m1.id
                )
            )
        )

        assertEquals(1000.0, preview.oldTargetBalance, 0.0)
        assertEquals(750.0, preview.newTargetBalance, 0.0)
        assertEquals(-250.0, preview.deltaAmount, 0.0)
        assertEquals(2, preview.impactedPeriods.size)

        // M2 impacted: 1000 -> 750 opening, 2500 -> 2250 final
        assertEquals(m2.id, preview.impactedPeriods[0].periodId)
        assertEquals(1000.0, preview.impactedPeriods[0].currentOpeningBalance, 0.0)
        assertEquals(750.0, preview.impactedPeriods[0].proposedOpeningBalance, 0.0)
        assertEquals(2250.0, preview.impactedPeriods[0].proposedFinalBalance, 0.0)
        assertEquals(-250.0, preview.impactedPeriods[0].proposedVarianceIfUnsynced, 0.0)

        // M3 impacted: 2500 -> 2250 opening
        assertEquals(m3.id, preview.impactedPeriods[1].periodId)
        assertEquals(2500.0, preview.impactedPeriods[1].currentOpeningBalance, 0.0)
        assertEquals(2250.0, preview.impactedPeriods[1].proposedOpeningBalance, 0.0)

        // Cancel (no commit) -> DB must be completely untouched
        assertEquals(500.0, db.transactionDao().getTransactionById("m1-exp")!!.amount, 0.0)
        assertEquals(1000.0, db.accountingPeriodDao().getPeriodById(m1.id)!!.archivedBalance, 0.0)
        assertEquals(1000.0, db.transactionDao().getCarryForwardForPeriod(m2.id)!!.amount, 0.0)
        assertEquals(2500.0, db.transactionDao().getCarryForwardForPeriod(m3.id)!!.amount, 0.0)
    }

    @Test
    fun `cascade stops at DECLINED boundary while syncing accepted prefix atomically`() = runBlocking {
        setupChainM1M2M3(m3AcceptsCf = false)

        val preview = repo.previewArchivedMutation(
            ArchivedTransactionMutation.UpdateTransaction(
                periodId = m1.id,
                updatedTransaction = Transaction(
                    id = "m1-exp",
                    type = TransactionType.EXPENSE,
                    amount = 700.0, // M1: 1000 -> 800
                    category = "food",
                    accountCode = "cash",
                    date = "2026-08-10",
                    workspace = "PERSONAL",
                    periodId = m1.id
                )
            )
        )

        // M3 declined CF so cascade stops at M2
        assertEquals(1, preview.impactedPeriods.size)
        assertEquals(m2.id, preview.impactedPeriods[0].periodId)

        val commitRes = repo.commitArchivedMutation(
            ArchivedTransactionMutation.UpdateTransaction(
                periodId = m1.id,
                updatedTransaction = Transaction(
                    id = "m1-exp",
                    type = TransactionType.EXPENSE,
                    amount = 700.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-08-10",
                    workspace = "PERSONAL",
                    periodId = m1.id
                )
            ),
            ReconciliationMode.SYNC_FOLLOWING_MONTHS
        )

        assertEquals(800.0, commitRes.updatedTargetPeriod.archivedBalance, 0.0)
        assertEquals(1, commitRes.updatedChildPeriods.size)
        assertEquals(2300.0, commitRes.updatedChildPeriods[0].archivedBalance, 0.0)
        assertEquals(800.0, db.transactionDao().getCarryForwardForPeriod(m2.id)!!.amount, 0.0)
        assertEquals(null, db.transactionDao().getCarryForwardForPeriod(m3.id))
    }

    @Test
    fun `parent falling zero or negative clamps child opening to 0 while preserving child positive own income`() = runBlocking {
        setupChainM1M2M3(m3AcceptsCf = true)

        // Increase M1 expense from 500 to 1700 -> M1 final balance = 1500 - 1700 = -200
        val mutation = ArchivedTransactionMutation.UpdateTransaction(
            periodId = m1.id,
            updatedTransaction = Transaction(
                id = "m1-exp",
                type = TransactionType.EXPENSE,
                amount = 1700.0,
                category = "food",
                accountCode = "cash",
                date = "2026-08-10",
                workspace = "PERSONAL",
                periodId = m1.id
            )
        )

        val preview = repo.previewArchivedMutation(mutation)
        assertEquals(-200.0, preview.newTargetBalance, 0.0)
        // M2 opening clamps to 0.0 (not -200!), and M2 own net (2000 - 500 = 1500) keeps M2 final balance = 1500.0
        assertEquals(0.0, preview.impactedPeriods[0].proposedOpeningBalance, 0.0)
        assertEquals(1500.0, preview.impactedPeriods[0].proposedFinalBalance, 0.0)
        // M3 receives M2's positive 1500.0
        assertEquals(1500.0, preview.impactedPeriods[1].proposedOpeningBalance, 0.0)

        val result = repo.commitArchivedMutation(mutation, ReconciliationMode.SYNC_FOLLOWING_MONTHS)
        assertEquals(-200.0, result.updatedTargetPeriod.archivedBalance, 0.0)
        val m2After = db.accountingPeriodDao().getPeriodById(m2.id)!!
        val m3After = db.accountingPeriodDao().getPeriodById(m3.id)!!
        assertEquals(AccountingPeriodEntity.CF_ACCEPTED, m2After.carryForwardStatus)
        assertEquals(0.0, m2After.carryForwardAmount, 0.0)
        assertEquals(1500.0, m2After.archivedBalance, 0.0)
        assertEquals(0.0, db.transactionDao().getCarryForwardForPeriod(m2.id)!!.amount, 0.0)
        assertEquals(1500.0, m3After.carryForwardAmount, 0.0)
        assertEquals(1500.0, db.transactionDao().getCarryForwardForPeriod(m3.id)!!.amount, 0.0)
    }

    @Test
    fun `save only this month preserves downstream carry forward and recalculates signed variance against locked amount on repeated edits`() = runBlocking {
        setupChainM1M2M3(m3AcceptsCf = true)

        // Edit #1: M1 final 1000 -> 750
        repo.commitArchivedMutation(
            ArchivedTransactionMutation.UpdateTransaction(
                periodId = m1.id,
                updatedTransaction = Transaction(
                    id = "m1-exp",
                    type = TransactionType.EXPENSE,
                    amount = 750.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-08-10",
                    workspace = "PERSONAL",
                    periodId = m1.id
                )
            ),
            ReconciliationMode.SAVE_ONLY_THIS_MONTH
        )

        var m2After = db.accountingPeriodDao().getPeriodById(m2.id)!!
        assertEquals(1000.0, m2After.carryForwardAmount, 0.0)
        assertEquals(1000.0, db.transactionDao().getCarryForwardForPeriod(m2.id)!!.amount, 0.0)
        assertEquals(2500.0, m2After.archivedBalance, 0.0)
        assertEquals(-250.0, m2After.carryForwardVariance, 0.0) // 750 - 1000 = -250

        // Edit #2 (repeated edit!): M1 final 750 -> 1200 (expense 750 -> 300)
        repo.commitArchivedMutation(
            ArchivedTransactionMutation.UpdateTransaction(
                periodId = m1.id,
                updatedTransaction = Transaction(
                    id = "m1-exp",
                    type = TransactionType.EXPENSE,
                    amount = 300.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-08-10",
                    workspace = "PERSONAL",
                    periodId = m1.id
                )
            ),
            ReconciliationMode.SAVE_ONLY_THIS_MONTH
        )

        m2After = db.accountingPeriodDao().getPeriodById(m2.id)!!
        assertEquals(1000.0, m2After.carryForwardAmount, 0.0) // Locked CF unchanged
        assertEquals(200.0, m2After.carryForwardVariance, 0.0) // Recalculated directly vs 1000 (1200 - 1000 = +200), NOT cumulative!

        // Edit #3: Sync following months clears variance and updates M2 & M3
        val synced = repo.commitArchivedMutation(
            ArchivedTransactionMutation.UpdateTransaction(
                periodId = m1.id,
                updatedTransaction = Transaction(
                    id = "m1-exp",
                    type = TransactionType.EXPENSE,
                    amount = 300.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-08-10",
                    workspace = "PERSONAL",
                    periodId = m1.id
                )
            ),
            ReconciliationMode.SYNC_FOLLOWING_MONTHS
        )
        assertEquals(0.0, synced.appliedVariance, 0.0)
        assertEquals(0.0, db.accountingPeriodDao().getPeriodById(m2.id)!!.carryForwardVariance, 0.0)
        assertEquals(1200.0, db.accountingPeriodDao().getPeriodById(m2.id)!!.carryForwardAmount, 0.0)
        assertEquals(2700.0, db.accountingPeriodDao().getPeriodById(m3.id)!!.carryForwardAmount, 0.0)
    }
}
