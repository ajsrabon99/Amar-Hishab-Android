package com.ajyra.amarhishab

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.local.NotificationRepository
import com.ajyra.amarhishab.notifications.ExpenseReminderReceiver
import com.ajyra.amarhishab.notifications.ExpenseReminderRescheduleReceiver
import com.ajyra.amarhishab.notifications.ExpenseReminderScheduler
import com.ajyra.amarhishab.notifications.ReminderScheduleOutcome
import com.ajyra.amarhishab.presentation.screens.SettingsScreen
import com.ajyra.amarhishab.presentation.viewmodel.SettingsViewModel
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExpenseReminderUnitTest {

    private lateinit var context: Context
    private lateinit var sessionManager: EncryptedSessionManager
    private lateinit var notificationRepository: NotificationRepository
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("amar_hishab_notifications", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("amar_hishab_settings_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        sessionManager = EncryptedSessionManager.getInstance(context)
        sessionManager.setNotificationsEnabled(true)
        sessionManager.setExpenseReminders(true)
        sessionManager.setLanguage("en")
        sessionManager.setLastReminderDeliveredDate(null)
        sessionManager.setLastReminderScheduledTriggerMillis(0L)

        notificationRepository = NotificationRepository.getInstance(context)
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        Shadows.shadowOf(alarmManager).scheduledAlarms.clear()
        notificationManager.cancelAll()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun `computeNext9PmTriggerMillis before 21_00 targets today 21_00_00`() {
        val zone = ZoneId.of("Asia/Dhaka")
        val morning = LocalDateTime.of(2026, 12, 10, 9, 15, 0).atZone(zone).toInstant().toEpochMilli()
        val expected = LocalDateTime.of(2026, 12, 10, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()

        val actual = ExpenseReminderScheduler.computeNext9PmTriggerMillis(morning, zone)
        assertEquals(expected, actual)
    }

    @Test
    fun `computeNext9PmTriggerMillis at or after 21_00 targets next day 21_00_00`() {
        val zone = ZoneId.of("Asia/Dhaka")
        val exactNinePm = LocalDateTime.of(2026, 12, 10, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()
        val lateNight = LocalDateTime.of(2026, 12, 10, 22, 45, 30).atZone(zone).toInstant().toEpochMilli()
        val expectedTomorrow = LocalDateTime.of(2026, 12, 11, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals(expectedTomorrow, ExpenseReminderScheduler.computeNext9PmTriggerMillis(exactNinePm, zone))
        assertEquals(expectedTomorrow, ExpenseReminderScheduler.computeNext9PmTriggerMillis(lateNight, zone))
    }

    @Test
    fun `computeNext9PmTriggerMillis preserves local 21_00 across DST spring-forward and fall-back`() {
        val nyZone = ZoneId.of("America/New_York")

        // Spring forward day: 2026-03-08 (clocks skip 2am -> 3am)
        val springMorning = LocalDateTime.of(2026, 3, 8, 8, 0, 0).atZone(nyZone).toInstant().toEpochMilli()
        val springTrigger = ExpenseReminderScheduler.computeNext9PmTriggerMillis(springMorning, nyZone)
        val springZdt = java.time.Instant.ofEpochMilli(springTrigger).atZone(nyZone)
        assertEquals(2026, springZdt.year)
        assertEquals(3, springZdt.monthValue)
        assertEquals(8, springZdt.dayOfMonth)
        assertEquals(21, springZdt.hour)
        assertEquals(0, springZdt.minute)

        // Fall back day: 2026-11-01 (clocks repeat 1am -> 2am)
        val fallMorning = LocalDateTime.of(2026, 11, 1, 8, 0, 0).atZone(nyZone).toInstant().toEpochMilli()
        val fallTrigger = ExpenseReminderScheduler.computeNext9PmTriggerMillis(fallMorning, nyZone)
        val fallZdt = java.time.Instant.ofEpochMilli(fallTrigger).atZone(nyZone)
        assertEquals(2026, fallZdt.year)
        assertEquals(11, fallZdt.monthValue)
        assertEquals(1, fallZdt.dayOfMonth)
        assertEquals(21, fallZdt.hour)
        assertEquals(0, fallZdt.minute)
    }

    @Test
    fun `syncSchedule schedules exact RTC_WAKEUP alarm when granted and never posts immediate notification`() {
        val zone = ZoneId.of("Asia/Dhaka")
        val now = LocalDateTime.of(2026, 12, 10, 14, 0, 0).atZone(zone).toInstant().toEpochMilli()
        val expectedTrigger = LocalDateTime.of(2026, 12, 10, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()

        val outcome = ExpenseReminderScheduler.syncSchedule(context, nowMillis = now, zoneId = zone)

        assertEquals(ReminderScheduleOutcome.SCHEDULED_EXACT, outcome)
        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, scheduled.size)
        assertEquals(AlarmManager.RTC_WAKEUP, scheduled[0].type)
        assertEquals(expectedTrigger, scheduled[0].triggerAtTime)
        val opIntent = Shadows.shadowOf(scheduled[0].operation).savedIntent
        assertEquals(ExpenseReminderScheduler.ACTION_DAILY_EXPENSE_REMINDER, opIntent.action)
        assertEquals(ExpenseReminderReceiver::class.java.name, opIntent.component?.className)
        assertTrue(
            "Startup/sync scheduling must NOT immediately deliver a notification",
            Shadows.shadowOf(notificationManager).allNotifications.isEmpty()
        )
    }

    @Test
    fun `syncSchedule falls back safely to inexact allow-while-idle when exact alarm denied`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val zone = ZoneId.of("Asia/Dhaka")
        val now = LocalDateTime.of(2026, 12, 10, 10, 0, 0).atZone(zone).toInstant().toEpochMilli()

        val outcome = ExpenseReminderScheduler.syncSchedule(context, nowMillis = now, zoneId = zone)

        assertEquals(ReminderScheduleOutcome.SCHEDULED_INEXACT_FALLBACK, outcome)
        val scheduled = Shadows.shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, scheduled.size)
        assertEquals(AlarmManager.RTC_WAKEUP, scheduled[0].type)
    }

    @Test
    fun `receiver posts localized reminder notification with Expense Entry deep link when permission granted`() {
        sessionManager.setLanguage("bn")
        val ninePm = LocalDateTime.of(2026, 12, 10, 21, 0, 0)
            .atZone(ZoneId.of("Asia/Dhaka"))
            .toInstant()
            .toEpochMilli()

        val delivered = ExpenseReminderScheduler.deliverDailyReminderIfEligible(
            context = context,
            todayDateIso = "2026-12-10",
            nowMillis = ninePm,
            zoneId = ZoneId.of("Asia/Dhaka")
        )

        assertTrue(delivered)
        val notifications = Shadows.shadowOf(notificationManager).allNotifications
        assertEquals(1, notifications.size)
        val posted = notifications[0]
        assertEquals("আজকের খরচ হিসাব রাখার সময় হয়েছে", posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("আমার হিসেবে"))
        assertEquals(R.drawable.ic_notification_reminder, posted.smallIcon.resId)
        assertEquals(ExpenseReminderScheduler.CHANNEL_ID, posted.channelId)

        // Verify tap deep-link opens Add Expense screen ("add_transaction/true")
        val tapIntent = Shadows.shadowOf(posted.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, tapIntent.component?.className)
        assertEquals("add_transaction/true", tapIntent.getStringExtra(ExpenseReminderScheduler.EXTRA_DESTINATION))

        // Verify channel creation
        val channel = notificationManager.getNotificationChannel(ExpenseReminderScheduler.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)

        // Verify in-app notification record stored without duplicating OS notification
        val inAppEntry = notificationRepository.notifications.value.firstOrNull { it.id == "expense_reminder_2026-12-10" }
        assertNotNull(inAppEntry)
        assertEquals("add_transaction/true", inAppEntry?.actionUrl)

        // Verify tomorrow's 9:00 PM occurrence is automatically scheduled
        val expectedNextTrigger = LocalDateTime.of(2026, 12, 11, 21, 0, 0)
            .atZone(ZoneId.of("Asia/Dhaka"))
            .toInstant()
            .toEpochMilli()
        assertEquals(1, Shadows.shadowOf(alarmManager).scheduledAlarms.size)
        assertEquals(expectedNextTrigger, Shadows.shadowOf(alarmManager).scheduledAlarms[0].triggerAtTime)
    }

    @Test
    fun `receiver deduplicates multiple deliveries on same date and resumes next day`() {
        val zone = ZoneId.of("Asia/Dhaka")
        val day1NinePm = LocalDateTime.of(2026, 12, 10, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()
        val day2NinePm = LocalDateTime.of(2026, 12, 11, 21, 0, 0).atZone(zone).toInstant().toEpochMilli()

        val firstAttempt = ExpenseReminderScheduler.deliverDailyReminderIfEligible(
            context = context,
            todayDateIso = "2026-12-10",
            nowMillis = day1NinePm,
            zoneId = zone
        )
        val duplicateAttempt = ExpenseReminderScheduler.deliverDailyReminderIfEligible(
            context = context,
            todayDateIso = "2026-12-10",
            nowMillis = day1NinePm + 5_000L,
            zoneId = zone
        )
        val nextDayAttempt = ExpenseReminderScheduler.deliverDailyReminderIfEligible(
            context = context,
            todayDateIso = "2026-12-11",
            nowMillis = day2NinePm,
            zoneId = zone
        )

        assertTrue(firstAttempt)
        assertFalse("Duplicate reminder on the same day must be suppressed", duplicateAttempt)
        assertTrue("Reminder on the next calendar day must deliver", nextDayAttempt)
        assertEquals(1, Shadows.shadowOf(notificationManager).allNotifications.size)
        val reminderRecords = notificationRepository.notifications.value.filter {
            it.id.startsWith("expense_reminder_")
        }
        assertEquals(2, reminderRecords.size)
        assertTrue(reminderRecords.any { it.id == "expense_reminder_2026-12-10" })
        assertTrue(reminderRecords.any { it.id == "expense_reminder_2026-12-11" })
    }

    @Test
    fun `receiver aborts safely when POST_NOTIFICATIONS is denied`() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val receiver = ExpenseReminderReceiver()
        receiver.onReceive(context, Intent(ExpenseReminderScheduler.ACTION_DAILY_EXPENSE_REMINDER))

        assertTrue(Shadows.shadowOf(notificationManager).allNotifications.isEmpty())
    }

    @Test
    fun `disabling notifications or expense reminder cancels pending alarm`() {
        val settingsVm = SettingsViewModel(
            sessionManager = sessionManager,
            notificationRepository = notificationRepository,
            onReminderConfigChanged = { ExpenseReminderScheduler.syncSchedule(context) }
        )

        ExpenseReminderScheduler.syncSchedule(context)
        assertEquals(1, Shadows.shadowOf(alarmManager).scheduledAlarms.size)

        // Disable daily reminder
        settingsVm.toggleExpenseReminders(false)
        assertTrue(Shadows.shadowOf(alarmManager).scheduledAlarms.isEmpty())

        // Re-enable daily reminder then disable global Push Notifications
        settingsVm.toggleExpenseReminders(true)
        assertEquals(1, Shadows.shadowOf(alarmManager).scheduledAlarms.size)

        settingsVm.toggleNotifications(false)
        assertTrue(Shadows.shadowOf(alarmManager).scheduledAlarms.isEmpty())
    }

    @Test
    fun `reschedule receiver restores 9 PM alarm after boot, time change, timezone change, replace, and exact alarm change`() {
        val rescheduleReceiver = ExpenseReminderRescheduleReceiver()
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )

        actions.forEach { action ->
            Shadows.shadowOf(alarmManager).scheduledAlarms.clear()
            rescheduleReceiver.onReceive(context, Intent(action))
            assertEquals("Action $action must reschedule reminder alarm", 1, Shadows.shadowOf(alarmManager).scheduledAlarms.size)
        }
    }

    @Test
    fun `settings screen shows exact 9 PM reminder status and permission prompt cleanly without duplicate toggles`() {
        val settingsVm = SettingsViewModel(
            sessionManager = sessionManager,
            notificationRepository = notificationRepository,
            onReminderConfigChanged = { ExpenseReminderScheduler.syncSchedule(context) }
        )

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(Dispatchers.Main.immediate)
        val job = CoroutineScope(Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }

        try {
            // Case 1: Notifications + exact alarm granted -> scheduled status
            activity.get().window.decorView.compositionContext = recomposer
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    SettingsScreen(viewModel = settingsVm, isBengali = false, onNavigateBack = {})
                }
            }
            repeat(12) { idx ->
                Snapshot.sendApplyNotifications()
                frameClock.sendFrame((idx + 1) * 16_000_000L)
                Shadows.shadowOf(activity.get().mainLooper).idleFor(Duration.ofMillis(16))
            }

            val allNodes = collectSemantics(activity.get().window.decorView)
            val allTexts = allNodes.flatMap { n ->
                n.config.getOrElseNullable(SemanticsProperties.Text) { emptyList() }?.map { it.text }.orEmpty()
            }
            // Only one "Daily Expense Reminder" row (no duplicate toggle!)
            assertEquals(1, allTexts.count { it == "Daily Expense Reminder" })
            assertTrue(allTexts.any { it == "Scheduled daily at 9:00 PM" })

            // Case 2: Deny POST_NOTIFICATIONS -> warning & Allow Notifications action button appears
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
            activity.get().setContent {
                AmarHishabTheme(themeSetting = "light") {
                    SettingsScreen(viewModel = settingsVm, isBengali = false, onNavigateBack = {})
                }
            }
            repeat(12) { idx ->
                Snapshot.sendApplyNotifications()
                frameClock.sendFrame((idx + 20) * 16_000_000L)
                Shadows.shadowOf(activity.get().mainLooper).idleFor(Duration.ofMillis(16))
            }
            val deniedNodes = collectSemantics(activity.get().window.decorView)
            assertTrue(
                deniedNodes.any { it.config.getOrElseNullable(SemanticsProperties.TestTag) { null } == "btn_grant_notification_permission" }
            )
        } finally {
            recomposer.cancel()
            job.cancel()
            activity.destroy()
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun collectSemantics(view: android.view.View): List<SemanticsNode> {
        val result = mutableListOf<SemanticsNode>()
        fun walkView(v: android.view.View) {
            if (v is ViewRootForTest) {
                v.measureAndLayoutForTest()
                fun walkNode(node: SemanticsNode) {
                    result.add(node)
                    node.children.forEach { walkNode(it) }
                }
                walkNode(v.semanticsOwner.unmergedRootSemanticsNode)
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) {
                    walkView(v.getChildAt(i))
                }
            }
        }
        walkView(view)
        return result
    }
}
