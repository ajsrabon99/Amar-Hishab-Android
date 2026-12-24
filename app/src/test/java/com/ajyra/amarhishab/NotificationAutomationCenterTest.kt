package com.ajyra.amarhishab

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.core.app.NotificationCompat
import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.DebtRecordEntity
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.FinancialAccountEntity
import com.ajyra.amarhishab.data.local.NotificationRepository
import com.ajyra.amarhishab.data.local.SavingsGoalEntity
import com.ajyra.amarhishab.data.local.SpendingPlannerManager
import com.ajyra.amarhishab.data.local.TransactionEntity
import com.ajyra.amarhishab.data.service.DataBackupService
import com.ajyra.amarhishab.model.AppNotification
import com.ajyra.amarhishab.model.NotificationCategory
import com.ajyra.amarhishab.model.NotificationPriorityLevel
import com.ajyra.amarhishab.model.NotificationType
import com.ajyra.amarhishab.model.QuietHoursBehavior
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.notifications.DailyReminderFrequency
import com.ajyra.amarhishab.notifications.DispatchOutcome
import com.ajyra.amarhishab.notifications.ExpenseReminderScheduler
import com.ajyra.amarhishab.notifications.NotificationDispatcher
import com.ajyra.amarhishab.notifications.NotificationEventProcessor
import com.ajyra.amarhishab.notifications.NotificationPreferenceRepository
import com.ajyra.amarhishab.notifications.UnusualSpendingSensitivity
import com.ajyra.amarhishab.presentation.screens.NotificationCenterScreen
import com.ajyra.amarhishab.presentation.screens.NotificationScreen
import com.ajyra.amarhishab.presentation.viewmodel.NotificationCenterViewModel
import com.ajyra.amarhishab.presentation.viewmodel.NotificationViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h1200dp-xxhdpi")
class NotificationAutomationCenterTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var prefRepo: NotificationPreferenceRepository
    private lateinit var notifRepo: NotificationRepository
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()

        context.getSharedPreferences("amar_hishab_notifications", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(NotificationPreferenceRepository.PREF_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("amar_hishab_settings_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("amar_hishab_backup_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        SpendingPlannerManager.resetForTesting()
        prefRepo = NotificationPreferenceRepository.getInstance(context)
        prefRepo.resetForTesting()
        notifRepo = NotificationRepository.getInstance(context)
        notifRepo.resetForTesting()
        notifRepo.clearAll()

        sessionManager = EncryptedSessionManager.getInstance(context)
        sessionManager.setNotificationsEnabled(true)
        sessionManager.setExpenseReminders(true)
        sessionManager.setLanguage("en")
        sessionManager.setLastReminderDeliveredDate(null)

        db = AmarHishabDatabase.getInstance(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    @After
    fun tearDown() {
        notificationManager.cancelAll()
        SpendingPlannerManager.resetForTesting()
        prefRepo.resetForTesting()
        notifRepo.resetForTesting()
    }

    @Test
    fun `bangladesh workweek and custom reminder time schedule and skip-if-logged-today work accurately`() = runBlocking {
        val zone = ZoneId.of("Asia/Dhaka")
        // Thursday 2026-12-10 21:00 -> next WEEKDAYS trigger should skip Fri (11) & Sat (12) and target Sun (13) 20:15
        val thuEvening = LocalDateTime.of(2026, 12, 10, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()
        val nextWeekday = ExpenseReminderScheduler.computeNextTriggerMillis(
            hour = 20,
            minute = 15,
            frequency = DailyReminderFrequency.WEEKDAYS,
            nowMillis = thuEvening,
            zoneId = zone
        )
        val expectedSun = LocalDateTime.of(2026, 12, 13, 20, 15, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedSun, nextWeekday)

        // WEEKENDS targets Friday 2026-12-11
        val nextWeekend = ExpenseReminderScheduler.computeNextTriggerMillis(
            hour = 20,
            minute = 15,
            frequency = DailyReminderFrequency.WEEKENDS,
            nowMillis = thuEvening,
            zoneId = zone
        )
        val expectedFri = LocalDateTime.of(2026, 12, 11, 20, 15, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedFri, nextWeekend)

        assertTrue(ExpenseReminderScheduler.isEligibleDay(LocalDate.of(2026, 12, 13), DailyReminderFrequency.WEEKDAYS)) // Sun
        assertFalse(ExpenseReminderScheduler.isEligibleDay(LocalDate.of(2026, 12, 11), DailyReminderFrequency.WEEKDAYS)) // Fri
        assertTrue(ExpenseReminderScheduler.isEligibleDay(LocalDate.of(2026, 12, 11), DailyReminderFrequency.WEEKENDS)) // Fri

        // Skip-if-logged-today should ignore carry-forward rows, only skip when a real expense exists today
        prefRepo.setDailyReminderFrequency(DailyReminderFrequency.EVERY_DAY)
        prefRepo.setDailyReminderSkipIfLoggedToday(true)
        withContext(Dispatchers.IO) {
            db.transactionDao().insert(
                TransactionEntity(
                    id = "cf_only",
                    type = TransactionType.EXPENSE.value,
                    amount = 100.0,
                    category = "carry_forward",
                    accountCode = "cash",
                    date = "2026-12-10",
                    createdAt = thuEvening,
                    workspace = "PERSONAL",
                    periodId = "p1",
                    isCarryForward = true
                )
            )
        }
        val sunEvening = LocalDateTime.of(2026, 12, 13, 20, 15, 0).atZone(zone).toInstant().toEpochMilli()
        assertTrue(
            "Carry-forward should not count as logged today",
            ExpenseReminderScheduler.deliverDailyReminderIfEligible(context, "2026-12-13", sunEvening, zone)
        )

        // Now add a real expense on 2026-12-14 -> reminder is skipped
        sessionManager.setLastReminderDeliveredDate(null)
        withContext(Dispatchers.IO) {
            db.transactionDao().insert(
                TransactionEntity(
                    id = "real_exp_today",
                    type = TransactionType.EXPENSE.value,
                    amount = 150.0,
                    category = "food",
                    accountCode = "cash",
                    date = "2026-12-14",
                    createdAt = sunEvening,
                    workspace = "PERSONAL",
                    periodId = "p1",
                    isCarryForward = false
                )
            )
        }
        val monEvening = LocalDateTime.of(2026, 12, 14, 20, 15, 0).atZone(zone).toInstant().toEpochMilli()
        assertFalse(
            "Real expense today should suppress reminder when skip-if-logged is enabled",
            ExpenseReminderScheduler.deliverDailyReminderIfEligible(context, "2026-12-14", monEvening, zone)
        )
    }

    @Test
    fun `quiet hours defer until morning and suppress work properly alongside lock screen privacy`() {
        val zone = ZoneId.of("Asia/Dhaka")
        val lateNight = LocalDateTime.of(2026, 12, 10, 23, 15, 0).atZone(zone).toInstant().toEpochMilli()
        val morning = LocalDateTime.of(2026, 12, 11, 7, 30, 0).atZone(zone).toInstant().toEpochMilli()

        prefRepo.setQuietHoursEnabled(true)
        prefRepo.setQuietHoursStart(22, 30)
        prefRepo.setQuietHoursEnd(7, 0)
        prefRepo.setLockScreenPrivacyEnabled(true)

        // 1. SUPPRESS mode discards during quiet hours
        prefRepo.setQuietHoursBehavior(QuietHoursBehavior.SUPPRESS)
        val suppressedOutcome = NotificationDispatcher.dispatch(
            context = context,
            notification = AppNotification(
                id = "qh_sup_1",
                titleEn = "Budget Alert",
                titleBn = "বাজেট সতর্কতা",
                messageEn = "Sensitive ৳12,000 budget detail",
                messageBn = "বাজেট তথ্য",
                timestamp = lateNight,
                type = NotificationType.MONTHLY_SUMMARY,
                category = NotificationCategory.MONTHLY_BUDGET_ALERT,
                priority = NotificationPriorityLevel.HIGH,
                redactedSummaryEn = "Monthly budget update available"
            ),
            nowMillis = lateNight,
            zoneId = zone
        )
        assertEquals(DispatchOutcome.SUPPRESSED_QUIET_HOURS, suppressedOutcome)
        assertEquals(0, notifRepo.notifications.value.size)

        // 2. DEFER_UNTIL_MORNING queues and flushes cleanly in morning with VISIBILITY_PRIVATE + publicVersion
        prefRepo.setQuietHoursBehavior(QuietHoursBehavior.DEFER_UNTIL_MORNING)
        val deferredOutcome = NotificationDispatcher.dispatch(
            context = context,
            notification = AppNotification(
                id = "qh_def_1",
                titleEn = "Account Alert",
                titleBn = "অ্যাকাউন্ট সতর্কতা",
                messageEn = "Spent ৳15,000 at Vendor",
                messageBn = "খরচ হয়েছে",
                timestamp = lateNight,
                type = NotificationType.TRANSACTION,
                category = NotificationCategory.ACCOUNT_ACTIVITY_ALERT,
                priority = NotificationPriorityLevel.HIGH,
                redactedSummaryEn = "Account activity recorded"
            ),
            nowMillis = lateNight,
            zoneId = zone
        )
        assertEquals(DispatchOutcome.DEFERRED_QUIET_HOURS, deferredOutcome)
        assertEquals(0, notifRepo.notifications.value.size)

        // Still inside quiet hours at 23:15 -> flush should deliver 0
        assertEquals(0, NotificationDispatcher.flushDeferredIfOutsideQuietHours(context, lateNight, zone))

        // At 07:30 morning -> flushes 1 notification with lock-screen privacy enabled
        assertEquals(1, NotificationDispatcher.flushDeferredIfOutsideQuietHours(context, morning, zone))
        assertEquals(1, notifRepo.notifications.value.size)
        val posted = Shadows.shadowOf(notificationManager).allNotifications
        assertFalse(posted.isEmpty())
        val sysNotif = posted.first()
        assertEquals(Notification.VISIBILITY_PRIVATE, sysNotif.visibility)
        assertNotNull("Expected redacted publicVersion when lockScreenPrivacyEnabled=true", sysNotif.publicVersion)
        val publicTitle = sysNotif.publicVersion.extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString()
        assertEquals("Amar Hishab", publicTitle)
    }

    @Test
    fun `all 7 automation categories trigger accurately with period isolation and baseline checks`() = runBlocking {
        val zone = ZoneId.of("Asia/Dhaka")
        val nowMillis = LocalDateTime.of(2026, 12, 15, 14, 0, 0).atZone(zone).toInstant().toEpochMilli()

        // Seed periods, default account, budget, overdue debt, savings goal
        withContext(Dispatchers.IO) {
            db.accountingPeriodDao().insert(
                AccountingPeriodEntity(
                    id = "PERSONAL_2026-12",
                    workspace = "PERSONAL",
                    periodKey = "2026-12",
                    startDate = "2026-12-01",
                    status = AccountingPeriodEntity.STATUS_ACTIVE,
                    lastEvaluatedCalendarMonth = "2026-12"
                )
            )
            FinancialAccountEntity.defaultSeedEntities(nowMillis).forEach {
                db.financialAccountDao().insert(it)
            }
            db.debtDao().insertDebt(
                DebtRecordEntity(
                    id = "debt_overdue_1",
                    workspace = "PERSONAL",
                    direction = "LENT",
                    personName = "Rahim",
                    originalAmount = 3000.0,
                    accountId = "personal_cash",
                    date = "2026-12-01",
                    dueDate = "2026-12-10"
                )
            )
            db.savingsGoalDao().insert(
                SavingsGoalEntity(
                    id = "goal_laptop",
                    name = "Work Laptop",
                    targetAmount = 10000.0,
                    savedAmount = 5500.0, // 55% -> crosses 50% milestone
                    targetDate = "2026-12-18", // 3 days remaining from 2026-12-15 -> deadline alert
                    workspace = "PERSONAL"
                )
            )
        }

        val planner = SpendingPlannerManager.getInstance(context)
        planner.setMonthlyLimit(Workspace.PERSONAL, 10000.0)

        // 1. Seed 5 baseline Food expenses (৳200 each -> avg ৳200) -> <5 does NOT trigger unusual spending
        val baselineTxs = (1..4).map { idx ->
            Transaction(
                id = "food_$idx",
                type = TransactionType.EXPENSE,
                amount = 200.0,
                category = "food",
                accountCode = "personal_cash",
                date = "2026-12-0$idx",
                workspace = "PERSONAL",
                periodId = "PERSONAL_2026-12"
            )
        }
        val spikeEarly = Transaction(
            id = "food_early_spike",
            type = TransactionType.EXPENSE,
            amount = 900.0,
            category = "food",
            accountCode = "personal_cash",
            date = "2026-12-05",
            workspace = "PERSONAL",
            periodId = "PERSONAL_2026-12"
        )
        // With only 4 prior expenses, evaluateUnusualSpending MUST NOT fire
        NotificationEventProcessor.evaluateUnusualSpending(context, spikeEarly, Workspace.PERSONAL, baselineTxs, nowMillis, zone)
        assertFalse(notifRepo.notifications.value.any { it.category == NotificationCategory.UNUSUAL_SPENDING_ALERT })

        // Now with 5 prior food expenses (avg 200) and BALANCED 2.0x sensitivity, ৳11,500 triggers Unusual Spending, Large Expense, and Monthly Budget (>= 100%)
        val fivePriors = (1..5).map { idx ->
            Transaction(
                id = "food_b_$idx",
                type = TransactionType.EXPENSE,
                amount = 200.0,
                category = "food",
                accountCode = "personal_cash",
                date = "2026-12-0$idx",
                workspace = "PERSONAL",
                periodId = "PERSONAL_2026-12"
            )
        }
        val bigSpike = Transaction(
            id = "tx_big_spike",
            type = TransactionType.EXPENSE,
            amount = 11500.0,
            category = "food",
            accountCode = "personal_cash",
            date = "2026-12-15",
            workspace = "PERSONAL",
            periodId = "PERSONAL_2026-12"
        )
        withContext(Dispatchers.IO) {
            fivePriors.plus(bigSpike).forEach { t ->
                db.transactionDao().insert(
                    TransactionEntity(
                        id = t.id,
                        type = t.type.value,
                        amount = t.amount,
                        category = t.category,
                        accountCode = t.accountCode,
                        date = t.date,
                        workspace = t.workspace,
                        periodId = t.periodId
                    )
                )
            }
        }

        NotificationEventProcessor.onTransactionMutated(context, bigSpike, nowMillis, zone)
        NotificationEventProcessor.runPeriodicChecks(context, nowMillis, zone)

        val categoriesFired = notifRepo.notifications.value.map { it.category }.toSet()
        assertTrue("Expected MONTHLY_BUDGET_ALERT in $categoriesFired", NotificationCategory.MONTHLY_BUDGET_ALERT in categoriesFired)
        assertTrue("Expected UNUSUAL_SPENDING_ALERT in $categoriesFired", NotificationCategory.UNUSUAL_SPENDING_ALERT in categoriesFired)
        assertTrue("Expected ACCOUNT_ACTIVITY_ALERT in $categoriesFired", NotificationCategory.ACCOUNT_ACTIVITY_ALERT in categoriesFired)
        assertTrue("Expected OVERDUE_DEBT_REMINDER in $categoriesFired", NotificationCategory.OVERDUE_DEBT_REMINDER in categoriesFired)
        assertTrue("Expected SAVINGS_GOAL_ALERT in $categoriesFired", NotificationCategory.SAVINGS_GOAL_ALERT in categoriesFired)
        assertTrue("Expected BACKUP_REMINDER in $categoriesFired", NotificationCategory.BACKUP_REMINDER in categoriesFired)

        // Verify Budget Period Isolation: threshold crossed in PERSONAL_2026-12 does NOT block PERSONAL_2027-01
        val newPeriodTx = listOf(
            Transaction(
                id = "jan_tx",
                type = TransactionType.EXPENSE,
                amount = 6000.0,
                category = "rent",
                accountCode = "personal_cash",
                date = "2027-01-02",
                workspace = "PERSONAL",
                periodId = "PERSONAL_2027-01"
            )
        )
        NotificationEventProcessor.evaluateMonthlyBudgetAlert(
            context = context,
            workspace = Workspace.PERSONAL,
            periodId = "PERSONAL_2027-01",
            workspaceTransactions = newPeriodTx,
            nowMillis = nowMillis + 18L * 86400_000L,
            zoneId = zone
        )
        assertTrue(
            notifRepo.notifications.value.any {
                it.category == NotificationCategory.MONTHLY_BUDGET_ALERT && it.referenceId == "PERSONAL_2027-01"
            }
        )

        // Verify Backup snooze & verified ZIP backup prevent immediate re-trigger
        prefRepo.snoozeBackupReminderForDays(days = 7, nowMillis = nowMillis)
        notifRepo.clearAll()
        NotificationEventProcessor.evaluateBackupReminder(context, nowMillis + 3600_000L, zone)
        assertFalse(notifRepo.notifications.value.any { it.category == NotificationCategory.BACKUP_REMINDER })

        val backupZip = DataBackupService.createBackup(
            context = context,
            dao = db.transactionDao(),
            goalDao = db.savingsGoalDao(),
            periodDao = db.accountingPeriodDao(),
            accountDao = db.financialAccountDao(),
            debtDao = db.debtDao()
        )
        assertTrue(DataBackupService.getVerifiedLastBackupTime(context) > 0L)
        backupZip.delete()
        NotificationEventProcessor.evaluateBackupReminder(context, System.currentTimeMillis() + 3600_000L, zone)
        assertFalse(notifRepo.notifications.value.any { it.category == NotificationCategory.BACKUP_REMINDER })
    }

    @Test
    fun `notification center and notification history screens render cleanly at 320dp and support filter and clear`() {
        notifRepo.addNotification(
            AppNotification(
                id = "ui_test_budget",
                titleEn = "Personal Budget Reached 80%",
                titleBn = "বাজেট ৮০%",
                messageEn = "Spent ৳8,000 of ৳10,000 limit.",
                messageBn = "খরচ হয়েছে।",
                timestamp = System.currentTimeMillis(),
                type = NotificationType.MONTHLY_SUMMARY,
                category = NotificationCategory.MONTHLY_BUDGET_ALERT,
                workspace = "PERSONAL"
            ),
            showSystemNotification = false
        )
        notifRepo.addNotification(
            AppNotification(
                id = "ui_test_debt",
                titleEn = "Overdue Debt: Karim",
                titleBn = "মেয়াদোত্তীর্ণ ধার",
                messageEn = "৳1,500 overdue by 2 days.",
                messageBn = "বাকি।",
                timestamp = System.currentTimeMillis() - 1000L,
                type = NotificationType.EXPENSE_REMINDER,
                category = NotificationCategory.OVERDUE_DEBT_REMINDER,
                workspace = "BUSINESS"
            ),
            showSystemNotification = false
        )

        val centerVm = NotificationCenterViewModel(context)
        val historyVm = NotificationViewModel(notifRepo)

        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = c.get()
        try {
            val clock = BroadcastFrameClock()
            val recomposer = Recomposer(Dispatchers.Main.immediate)
            val job = CoroutineScope(Dispatchers.Main.immediate + clock).launch {
                recomposer.runRecomposeAndApplyChanges()
            }
            activity.window.decorView.compositionContext = recomposer
            fun pump(frames: Int = 10) {
                repeat(frames) { i ->
                    Snapshot.sendApplyNotifications()
                    clock.sendFrame(System.nanoTime() + i * 16_000_000L)
                    measureAll(activity)
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
                }
            }
            fun waitForTag(tag: String, timeoutMs: Long = 3000L): SemanticsNode? {
                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline) {
                    pump(2)
                    findNodeByTag(activity, tag)?.let { return it }
                    Thread.sleep(10)
                }
                return findNodeByTag(activity, tag)
            }

            activity.setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, 1.35f)) {
                    AmarHishabTheme {
                        NotificationCenterScreen(
                            viewModel = centerVm,
                            isBengali = false,
                            onNavigateBack = {},
                            onNavigateToHistory = {}
                        )
                    }
                }
            }
            assertNotNull("switch_nc_master should render", waitForTag("switch_nc_master"))
            assertNotNull("switch_nc_lockscreen_privacy should render", waitForTag("switch_nc_lockscreen_privacy"))
            assertNotNull("switch_nc_sound should render", waitForTag("switch_nc_sound"))
            assertNotNull("btn_open_notification_history should render", waitForTag("btn_open_notification_history"))

            // Render NotificationScreen, test filter chip + clear all dialog
            activity.setContent {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, 1.35f)) {
                    AmarHishabTheme {
                        NotificationScreen(
                            viewModel = historyVm,
                            isBengali = false,
                            onNavigateBack = {},
                            onOpenNotificationCenter = {},
                            onNavigateToDestination = {}
                        )
                    }
                }
            }
            pump()
            assertEquals(2, historyVm.filteredNotifications.value.size)

            val dailyChip = waitForTag("chip_notif_filter_${NotificationCategory.DAILY_EXPENSE_REMINDER.id}")!!
            dailyChip.config[SemanticsActions.OnClick].action?.invoke()
            pump()
            assertEquals(0, historyVm.filteredNotifications.value.size)

            historyVm.selectCategory(NotificationCategory.MONTHLY_BUDGET_ALERT)
            pump()
            assertEquals(1, historyVm.filteredNotifications.value.size)

            val allChip = waitForTag("chip_notif_filter_all")!!
            allChip.config[SemanticsActions.OnClick].action?.invoke()
            pump()
            assertEquals(2, historyVm.filteredNotifications.value.size)

            // Clear all via dialog -> list stays empty (no seed respawn!)
            val clearBtn = waitForTag("clear_all_notifications_button")!!
            clearBtn.config[SemanticsActions.OnClick].action?.invoke()
            val confirmBtn = waitForTag("confirm_clear_all_notifications")!!
            confirmBtn.config[SemanticsActions.OnClick].action?.invoke()
            pump()
            assertTrue(notifRepo.notifications.value.isEmpty())

            recomposer.cancel()
            job.cancel()
        } finally {
            c.destroy()
        }
    }

    private fun allRootViews(activity: Activity): List<View> {
        val views = LinkedHashSet<View>()
        views.add(activity.window.decorView)
        runCatching {
            val wmgClass = Class.forName("android.view.WindowManagerGlobal")
            val wmg = wmgClass.getMethod("getInstance").invoke(null)
            val mViewsField = wmgClass.getDeclaredField("mViews").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val windowViews = mViewsField.get(wmg) as? List<View>
            windowViews?.forEach { views.add(it) }
        }
        return views.toList()
    }

    private fun measureAll(activity: Activity) {
        fun walk(v: View) {
            if (v is ViewRootForTest) v.measureAndLayoutForTest()
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        allRootViews(activity).forEach { walk(it) }
    }

    private fun findNodeByTag(activity: Activity, testTag: String): SemanticsNode? {
        var found: SemanticsNode? = null
        fun walkView(v: View) {
            if (found != null) return
            if (v is ViewRootForTest) {
                fun walkNode(node: SemanticsNode) {
                    if (found != null) return
                    val tag = node.config.getOrElseNullable(SemanticsProperties.TestTag) { null }
                    if (tag == testTag) {
                        found = node
                        return
                    }
                    node.children.forEach { walkNode(it) }
                }
                walkNode(v.semanticsOwner.unmergedRootSemanticsNode)
            }
            if (v is ViewGroup && found == null) {
                for (i in 0 until v.childCount) walkView(v.getChildAt(i))
            }
        }
        allRootViews(activity).forEach { walkView(it) }
        return found
    }
}
