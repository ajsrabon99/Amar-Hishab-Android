package com.ajyra.amarhishab

import android.content.Context
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.presentation.viewmodel.PeriodDialogState
import com.ajyra.amarhishab.presentation.viewmodel.PeriodTransitionViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MonthTransitionNavigationTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private var fakeMonth = "2026-10"
    private var fakeToday = "2026-10-15"
    private var fakeMillis = 1700000000000L

    private fun newPeriodRepo(): AccountingPeriodRepository {
        return AccountingPeriodRepository(
            database = db,
            clockYearMonth = { fakeMonth },
            clockTodayIso = { fakeToday },
            clockMillis = { ++fakeMillis }
        )
    }

    private fun idleUntil(timeoutMs: Long = 3000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Timed out waiting for expected state", condition())
    }

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sessionManager = EncryptedSessionManager.getInstance(context)
        sessionManager.setWorkspace(Workspace.PERSONAL)
        SpendingPlannerManager.resetForTesting()
        fakeMonth = "2026-10"
        fakeToday = "2026-10-15"
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `evaluateTransition deduplicates repeated calls recovers CF_PENDING and isolates workspaces`() = runBlocking {
        val repo = newPeriodRepo()
        val pOct = repo.ensureActivePeriod("PERSONAL")
        val bOct = repo.ensureActivePeriod("BUSINESS")

        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "p-inc-1",
                    type = TransactionType.INCOME.value,
                    amount = 1200.0,
                    category = "salary",
                    accountCode = AccountType.CASH.code,
                    date = "2026-10-10",
                    workspace = "PERSONAL",
                    periodId = pOct.id
                ),
                TransactionEntity(
                    id = "b-inc-1",
                    type = TransactionType.INCOME.value,
                    amount = 5000.0,
                    category = "sales",
                    accountCode = AccountType.BANK.code,
                    date = "2026-10-12",
                    workspace = "BUSINESS",
                    periodId = bOct.id
                )
            )
        )

        val vm = PeriodTransitionViewModel(repo, sessionManager)
        vm.evaluateTransitionSuspending("PERSONAL")
        assertTrue(vm.dialogState.value is PeriodDialogState.None)

        // Advance calendar to November -> MonthTransitionChoice appears once
        fakeMonth = "2026-11"
        fakeToday = "2026-11-02"
        vm.evaluateTransitionSuspending("PERSONAL")
        val firstDialog = vm.dialogState.value
        assertTrue(firstDialog is PeriodDialogState.MonthTransitionChoice)
        assertEquals("PERSONAL", (firstDialog as PeriodDialogState.MonthTransitionChoice).workspace)

        // Repeated resume/evaluate in same month preserves exact same state without duplicate emission
        vm.evaluateTransitionSuspending("PERSONAL")
        assertSame(firstDialog, vm.dialogState.value)

        // Switching to BUSINESS clears PERSONAL's choice and evaluates BUSINESS independently
        sessionManager.setWorkspace(Workspace.BUSINESS)
        vm.onWorkspaceSwitched(Workspace.BUSINESS)
        idleUntil {
            val st = vm.dialogState.value
            st is PeriodDialogState.MonthTransitionChoice && st.workspace == "BUSINESS"
        }
        val bizDialog = vm.dialogState.value as PeriodDialogState.MonthTransitionChoice
        assertEquals(bOct.id, bizDialog.activePeriod.id)

        // BUSINESS continues previous accounting -> clears BUSINESS dialog and leaves PERSONAL needing transition
        vm.continuePreviousPeriodSuspending("BUSINESS")
        assertTrue(vm.dialogState.value is PeriodDialogState.None)
        val bAfterContinue = repo.getActivePeriod("BUSINESS")!!
        assertEquals(1, bAfterContinue.continuedMonthsCount)
        assertEquals("2026-11", bAfterContinue.lastEvaluatedCalendarMonth)

        // Switch back to PERSONAL -> start new month -> CarryForwardDecision appears
        sessionManager.setWorkspace(Workspace.PERSONAL)
        vm.evaluateTransitionSuspending("PERSONAL")
        assertTrue(vm.dialogState.value is PeriodDialogState.MonthTransitionChoice)
        vm.startNewMonthSuspending("PERSONAL")
        val cfDialog = vm.dialogState.value as? PeriodDialogState.CarryForwardDecision
        assertEquals(1200.0, cfDialog?.availableBalance ?: 0.0, 0.001)

        // Simulate app restart BEFORE deciding carry-forward -> new VM recovers CarryForwardDecision from CF_PENDING
        val vmAfterRestart = PeriodTransitionViewModel(newPeriodRepo(), sessionManager)
        vmAfterRestart.evaluateTransitionSuspending("PERSONAL")
        val recoveredCf = vmAfterRestart.dialogState.value as? PeriodDialogState.CarryForwardDecision
        assertEquals(1200.0, recoveredCf?.availableBalance ?: 0.0, 0.001)

        // Accept carry-forward -> creates CF transaction and clears dialog
        vmAfterRestart.acceptCarryForwardSuspending("PERSONAL")
        assertTrue(vmAfterRestart.dialogState.value is PeriodDialogState.None)
        val pActive = repo.getActivePeriod("PERSONAL")!!
        assertEquals(AccountingPeriodEntity.CF_ACCEPTED, pActive.carryForwardStatus)
        assertEquals(1200.0, db.transactionDao().getCarryForwardForPeriod(pActive.id)!!.amount, 0.001)
    }

    @Test
    fun `negative or zero balance startNewMonth skips CF dialog and lifecycle observer disposes cleanly`() = runBlocking {
        val repo = newPeriodRepo()
        val pOct = repo.ensureActivePeriod("PERSONAL")
        db.transactionDao().insert(
            TransactionEntity(
                id = "oct-exp-only",
                type = TransactionType.EXPENSE.value,
                amount = 400.0,
                category = "food",
                accountCode = AccountType.CASH.code,
                date = "2026-10-08",
                workspace = "PERSONAL",
                periodId = pOct.id
            )
        )

        val vm = PeriodTransitionViewModel(repo, sessionManager)

        // Attach lifecycle observer exactly like AppNavigation
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.evaluateTransition()
            }
        }
        owner.registry.addObserver(observer)
        assertEquals(1, owner.registry.observerCount)

        fakeMonth = "2026-11"
        fakeToday = "2026-11-03"
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        idleUntil { vm.dialogState.value is PeriodDialogState.MonthTransitionChoice }

        // Negative available balance (-400.0) -> skips CarryForwardDecision dialog directly
        vm.startNewMonthSuspending("PERSONAL")
        assertTrue(vm.dialogState.value is PeriodDialogState.None)
        val novActive = repo.getActivePeriod("PERSONAL")!!
        assertEquals(AccountingPeriodEntity.CF_NOT_APPLICABLE, novActive.carryForwardStatus)
        assertNull(db.transactionDao().getCarryForwardForPeriod(novActive.id))

        // Cleanup removes observer cleanly
        owner.registry.removeObserver(observer)
        assertEquals(0, owner.registry.observerCount)
    }
}
