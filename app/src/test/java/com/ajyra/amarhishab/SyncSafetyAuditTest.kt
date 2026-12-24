package com.ajyra.amarhishab

import android.content.Context
import androidx.room.Room
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.FinanceRepository
import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.network.AmarHishabApiService
import com.ajyra.amarhishab.network.AppVersionResponseDto
import com.ajyra.amarhishab.network.AuthResponseDto
import com.ajyra.amarhishab.network.CreateTransactionRequestDto
import com.ajyra.amarhishab.network.DashboardResponseDto
import com.ajyra.amarhishab.network.LoginRequestDto
import com.ajyra.amarhishab.network.NetworkResult
import com.ajyra.amarhishab.network.PasswordChangeRequestDto
import com.ajyra.amarhishab.network.PasswordResetRequestDto
import com.ajyra.amarhishab.network.RegisterRequestDto
import com.ajyra.amarhishab.network.ResendCodeRequestDto
import com.ajyra.amarhishab.network.TransactionDto
import com.ajyra.amarhishab.network.TransferRequestDto
import com.ajyra.amarhishab.network.VerifyCodeRequestDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncSafetyAuditTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var periodRepo: AccountingPeriodRepository
    private lateinit var fakeApi: FakeSyncApiService
    private lateinit var financeRepo: FinanceRepository

    private class FakeSyncApiService : AmarHishabApiService {
        val createdRequests = mutableListOf<CreateTransactionRequestDto>()
        val updatedIds = mutableListOf<String>()
        val deletedIds = mutableListOf<String>()
        var failDelete = false
        var failCreate = false
        var remoteList: List<TransactionDto> = emptyList()

        override suspend fun loginWithPassword(req: LoginRequestDto): AuthResponseDto = throw IOException("unused")
        override suspend fun logout(): Response<Unit> = Response.success(Unit)
        override suspend fun getMe(): AuthResponseDto = throw IOException("unused")
        override suspend fun register(req: RegisterRequestDto): AuthResponseDto = throw IOException("unused")
        override suspend fun verifyEmail(req: VerifyCodeRequestDto): AuthResponseDto = throw IOException("unused")
        override suspend fun resendCode(req: ResendCodeRequestDto): AuthResponseDto = throw IOException("unused")
        override suspend fun changePassword(req: PasswordChangeRequestDto): AuthResponseDto = throw IOException("unused")
        override suspend fun resetPassword(req: PasswordResetRequestDto): AuthResponseDto = throw IOException("unused")
        override suspend fun getDashboard(): DashboardResponseDto = throw IOException("unused")

        override suspend fun getTransactions(type: String?, category: String?, account: String?, search: String?, limit: Int?): List<TransactionDto> {
            return remoteList
        }

        override suspend fun createTransaction(req: CreateTransactionRequestDto): TransactionDto {
            if (failCreate) throw IOException("offline")
            createdRequests.add(req)
            return TransactionDto(
                id = "remote-${createdRequests.size}",
                type = req.type,
                amount = req.amount,
                category = req.category,
                account = req.account,
                toAccount = req.toAccount,
                date = req.date,
                description = req.description
            )
        }

        override suspend fun updateTransaction(id: String, req: CreateTransactionRequestDto): TransactionDto {
            updatedIds.add(id)
            return TransactionDto(id, req.type, req.amount, req.category, req.account, req.toAccount, req.date, req.description)
        }

        override suspend fun deleteTransaction(id: String): Response<Unit> {
            if (failDelete) throw IOException("offline delete")
            deletedIds.add(id)
            return Response.success(Unit)
        }

        override suspend fun transferMoney(req: TransferRequestDto): TransactionDto {
            return TransactionDto("remote-tr", "transfer", req.amount, "transfer", req.fromAccount, req.toAccount, req.date, req.description)
        }

        override suspend fun checkAppVersion(): AppVersionResponseDto = throw IOException("unused")
    }

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sessionManager = EncryptedSessionManager.getInstance(context)
        sessionManager.setWorkspace(Workspace.PERSONAL)
        fakeApi = FakeSyncApiService()
        periodRepo = AccountingPeriodRepository(db, { "2026-10" }, { "2026-10-15" })
        financeRepo = FinanceRepository(
            transactionDao = db.transactionDao(),
            apiService = fakeApi,
            savingsGoalDao = db.savingsGoalDao(),
            sessionManager = sessionManager,
            database = db,
            periodRepository = periodRepo
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `never pushes LOCAL_ONLY or OPENING_BALANCE rows during sync`() = runBlocking {
        val period = periodRepo.ensureActivePeriod("PERSONAL")
        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "cf_${period.id}",
                    type = TransactionType.OPENING_BALANCE.value,
                    amount = 1000.0,
                    category = "carry_forward",
                    accountCode = "ALL",
                    date = "2026-10-01",
                    description = "Previous Month Balance Carry Forward",
                    isSynced = false,
                    syncStatus = SyncStatus.LOCAL_ONLY.name,
                    workspace = "PERSONAL",
                    periodId = period.id,
                    isCarryForward = true,
                    sourcePeriodId = "PERSONAL_2026-09"
                ),
                TransactionEntity(
                    id = "local-real-tx",
                    type = TransactionType.EXPENSE.value,
                    amount = 250.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-10-03",
                    description = "Lunch",
                    isSynced = false,
                    syncStatus = SyncStatus.PENDING_CREATE.name,
                    workspace = "PERSONAL",
                    periodId = period.id
                )
            )
        )

        val syncRes = financeRepo.syncWithBackend()
        assertTrue(syncRes is NetworkResult.Success)
        assertEquals(1, fakeApi.createdRequests.size)
        assertEquals("food", fakeApi.createdRequests[0].category)
        assertTrue(fakeApi.createdRequests.none { it.type == TransactionType.OPENING_BALANCE.value })

        // Carry-forward remains LOCAL_ONLY & protected from update/delete
        val cfRow = db.transactionDao().getTransactionById("cf_${period.id}")!!
        assertEquals(SyncStatus.LOCAL_ONLY.name, cfRow.syncStatus)
        assertTrue(financeRepo.updateTransaction(cfRow.id, TransactionType.EXPENSE, 10.0, "food", "cash", date = "2026-10-01") is NetworkResult.Error)
        assertTrue(financeRepo.deleteTransaction(cfRow.id) is NetworkResult.Error)
        assertNotNull(db.transactionDao().getTransactionById(cfRow.id))
    }

    @Test
    fun `offline delete marks PENDING_DELETE and syncWithBackend never resurrects it`() = runBlocking {
        val period = periodRepo.ensureActivePeriod("PERSONAL")
        db.transactionDao().insert(
            TransactionEntity(
                id = "srv-tx-1",
                type = TransactionType.EXPENSE.value,
                amount = 300.0,
                category = "transport",
                accountCode = "cash",
                date = "2026-10-05",
                isSynced = true,
                syncStatus = SyncStatus.SYNCED.name,
                workspace = "PERSONAL",
                periodId = period.id
            )
        )

        // Go offline & delete
        fakeApi.failDelete = true
        financeRepo.deleteTransaction("srv-tx-1")

        // Immediately hidden from active queries, preserved as PENDING_DELETE tombstone
        assertTrue(financeRepo.getAllTransactions().first().none { it.id == "srv-tx-1" })
        assertEquals(SyncStatus.PENDING_DELETE.name, db.transactionDao().getTransactionById("srv-tx-1")?.syncStatus)

        // Subsequent sync pulls server list that still contains srv-tx-1 while delete fails
        fakeApi.remoteList = listOf(
            TransactionDto("srv-tx-1", "expense", 300.0, "transport", "cash", null, "2026-10-05", "Bus")
        )
        financeRepo.syncWithBackend()
        assertTrue("Deleted row must NEVER resurrect", financeRepo.getAllTransactions().first().none { it.id == "srv-tx-1" })
        assertEquals(SyncStatus.PENDING_DELETE.name, db.transactionDao().getTransactionById("srv-tx-1")?.syncStatus)

        // Once online delete succeeds, tombstone is purged cleanly
        fakeApi.failDelete = false
        fakeApi.remoteList = emptyList()
        financeRepo.syncWithBackend()
        assertTrue(fakeApi.deletedIds.contains("srv-tx-1"))
        assertNull(db.transactionDao().getTransactionById("srv-tx-1"))
    }

    @Test
    fun `sync never overwrites protected local states and preserves workspace and period on SYNCED while assigning new remote rows to PERSONAL active period`() = runBlocking {
        val personalActive = periodRepo.ensureActivePeriod("PERSONAL")
        val businessActive = periodRepo.ensureActivePeriod("BUSINESS")

        db.transactionDao().insertAll(
            listOf(
                TransactionEntity(
                    id = "protected-local-only",
                    type = TransactionType.INCOME.value,
                    amount = 999.0,
                    category = "local",
                    accountCode = "cash",
                    date = "2026-10-01",
                    isSynced = false,
                    syncStatus = SyncStatus.LOCAL_ONLY.name,
                    workspace = "PERSONAL",
                    periodId = personalActive.id
                ),
                TransactionEntity(
                    id = "protected-failed",
                    type = TransactionType.EXPENSE.value,
                    amount = 555.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-10-02",
                    isSynced = false,
                    syncStatus = SyncStatus.FAILED.name,
                    workspace = "PERSONAL",
                    periodId = personalActive.id
                ),
                TransactionEntity(
                    id = "synced-biz",
                    type = TransactionType.INCOME.value,
                    amount = 1000.0,
                    category = "client",
                    accountCode = "bank",
                    date = "2026-10-03",
                    isSynced = true,
                    syncStatus = SyncStatus.SYNCED.name,
                    workspace = "BUSINESS",
                    periodId = businessActive.id
                )
            )
        )

        // Fail push so protected-failed stays FAILED during remote pull
        fakeApi.failCreate = true
        fakeApi.remoteList = listOf(
            TransactionDto("protected-local-only", "expense", 1.0, "stale", "cash", null, "2026-10-01", "stale"),
            TransactionDto("protected-failed", "expense", 2.0, "stale", "cash", null, "2026-10-02", "stale"),
            TransactionDto("synced-biz", "income", 1250.0, "client", "bank", null, "2026-10-03", "Updated"),
            TransactionDto("brand-new-remote", "expense", 120.0, "bills", "bkash", null, "2026-10-04", "New remote")
        )

        // Switch active UI workspace to BUSINESS before sync to ensure remote legacy rows still go to PERSONAL
        sessionManager.setWorkspace(Workspace.BUSINESS)
        financeRepo.syncWithBackend()

        // Protected records untouched
        assertEquals(999.0, db.transactionDao().getTransactionById("protected-local-only")!!.amount, 0.0)
        assertEquals(555.0, db.transactionDao().getTransactionById("protected-failed")!!.amount, 0.0)

        // Existing SYNCED BUSINESS row updated amount while preserving BUSINESS workspace & periodId
        val bizRow = db.transactionDao().getTransactionById("synced-biz")!!
        assertEquals(1250.0, bizRow.amount, 0.0)
        assertEquals("BUSINESS", bizRow.workspace)
        assertEquals(businessActive.id, bizRow.periodId)

        // Brand-new legacy remote DTO row assigned to PERSONAL active period
        val newRemoteRow = db.transactionDao().getTransactionById("brand-new-remote")!!
        assertEquals("PERSONAL", newRemoteRow.workspace)
        assertEquals(personalActive.id, newRemoteRow.periodId)
        assertFalse(newRemoteRow.isCarryForward)
    }
}
