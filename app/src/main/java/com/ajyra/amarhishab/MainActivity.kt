package com.ajyra.amarhishab

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.ajyra.amarhishab.ads.AdMobAdsManager
import com.ajyra.amarhishab.ads.AdMobConsentManager
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.notifications.ExpenseReminderScheduler
import com.ajyra.amarhishab.notifications.NotificationDispatcher
import com.ajyra.amarhishab.notifications.NotificationScheduler
import com.ajyra.amarhishab.presentation.navigation.AppNavigation
import com.ajyra.amarhishab.presentation.navigation.Screen
import com.ajyra.amarhishab.presentation.screens.AnimatedSplashScreen
import com.ajyra.amarhishab.presentation.screens.AppLockScreen
import com.ajyra.amarhishab.ui.theme.AmarHishabTheme
import com.ajyra.amarhishab.updates.InAppUpdateManager
import com.ajyra.amarhishab.updates.InAppUpdateOverlay
import com.ajyra.amarhishab.utils.BiometricHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val deepLinkRequestFlow = MutableStateFlow<Pair<Int, String>?>(null)
    private var deepLinkSequence = 0

    private lateinit var inAppUpdateManager: InAppUpdateManager
    private lateinit var inAppUpdateLauncher: ActivityResultLauncher<IntentSenderRequest>

    private fun extractDestinationRoute(intent: Intent?): String? {
        val dest = intent?.getStringExtra(ExpenseReminderScheduler.EXTRA_DESTINATION)
        val dataStr = intent?.data?.toString() ?: ""
        return when {
            dest == "notification_center" || dataStr.contains("notification_center") -> "notification_center"
            dest == Screen.Notifications.route || dataStr.contains("notifications") -> Screen.Notifications.route
            dest == Screen.SmartSpending.route -> Screen.SmartSpending.route
            dest == Screen.SavingsGoals.route -> Screen.SavingsGoals.route
            dest == Screen.DebtDashboard.route || (dest != null && dest.startsWith("debt_detail/")) -> dest
            dest == Screen.Account.route -> Screen.Account.route
            dest == Screen.Transactions.route -> Screen.Transactions.route
            dest != null && dest.startsWith("add_transaction/") -> dest
            dest == "settings" || dataStr.contains("settings") -> Screen.Settings.route
            else -> null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        inAppUpdateManager = InAppUpdateManager(applicationContext)
        inAppUpdateManager.attach()
        inAppUpdateLauncher = registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            inAppUpdateManager.onActivityResult(
                resultCode = result.resultCode,
                resultOkCode = Activity.RESULT_OK,
                resultCanceledCode = Activity.RESULT_CANCELED
            )
        }

        com.ajyra.amarhishab.analytics.AnalyticsManager.initialize(applicationContext)
        // Gather UMP consent first; initialize AdMob only when consent permits.
        AdMobConsentManager.gatherConsent(this) {
            AdMobAdsManager.initializeIfAllowed(
                context = applicationContext,
                canRequestAds = true
            )
        }

        val sessionManager = EncryptedSessionManager.getInstance(applicationContext)
        extractDestinationRoute(intent)?.let { route ->
            deepLinkRequestFlow.value = (++deepLinkSequence) to route
        }

        setContent {
            val themeMode by sessionManager.themeMode.collectAsState()
            val language by sessionManager.language.collectAsState()
            val isBengali = language == "bn"

            var isSplashFinished by remember { mutableStateOf(false) }
            val isAppLockEnabled = remember { sessionManager.isAppLockEnabled() }
            var isUnlocked by remember { mutableStateOf(!isAppLockEnabled) }
            val deepLinkRequest by deepLinkRequestFlow.collectAsState()
            val updateUiState by inAppUpdateManager.uiState.collectAsState()

            // Android 13+ Notification Permission Launcher
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { isGranted ->
                sessionManager.setNotificationsEnabled(isGranted)
                ExpenseReminderScheduler.syncSchedule(applicationContext)
                if (isGranted) {
                    com.ajyra.amarhishab.data.local.NotificationRepository.getInstance(applicationContext)
                        .triggerFirstLaunchWelcomeNotificationOnce()
                }
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val isAlreadyGranted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        android.Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!isAlreadyGranted) {
                        try {
                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } catch (e: Exception) {
                            Log.e("MainActivity", "Failed to launch notification permission request", e)
                        }
                    } else if (sessionManager.areNotificationsEnabled()) {
                        com.ajyra.amarhishab.data.local.NotificationRepository.getInstance(applicationContext)
                            .triggerFirstLaunchWelcomeNotificationOnce()
                    }
                } else if (sessionManager.areNotificationsEnabled()) {
                    com.ajyra.amarhishab.data.local.NotificationRepository.getInstance(applicationContext)
                        .triggerFirstLaunchWelcomeNotificationOnce()
                }
                ExpenseReminderScheduler.syncSchedule(applicationContext)
                // Schedule/prompt official Telegram community notification once for user
                com.ajyra.amarhishab.data.local.NotificationRepository.getInstance(applicationContext)
                    .triggerTelegramCommunityNotificationOnce()
            }

            fun triggerBiometricUnlock() {
                if (BiometricHelper.isBiometricAvailable(this@MainActivity)) {
                    BiometricHelper.showBiometricPrompt(
                        activity = this@MainActivity,
                        title = if (isBengali) "আমার হিসাব আনলক করুন" else "Unlock Amar Hishab",
                        subtitle = if (isBengali) "বায়োমেট্রিক বা স্ক্রিন লক দিয়ে নিশ্চিত করুন" else "Confirm with biometric or device lock",
                        onSuccess = {
                            isUnlocked = true
                        },
                        onError = {
                            // User cancelled or failed; stay locked
                        }
                    )
                } else {
                    isUnlocked = true
                }
            }

            LaunchedEffect(isSplashFinished) {
                if (isSplashFinished && !isUnlocked) {
                    triggerBiometricUnlock()
                }
            }

            // Check Google Play In-App Updates once per session after splash & unlock complete.
            LaunchedEffect(isSplashFinished, isUnlocked) {
                if (isSplashFinished && isUnlocked) {
                    inAppUpdateManager.checkForUpdate()
                }
            }

            AmarHishabTheme(themeSetting = themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Crossfade(
                        targetState = Pair(isSplashFinished, isUnlocked),
                        animationSpec = tween(350),
                        label = "app_root_crossfade"
                    ) { (splashDone, unlocked) ->
                        when {
                            !splashDone -> {
                                AnimatedSplashScreen(
                                    onSplashFinished = {
                                        isSplashFinished = true
                                    }
                                )
                            }
                            !unlocked -> {
                                AppLockScreen(
                                    isBengali = isBengali,
                                    onUnlockClick = {
                                        triggerBiometricUnlock()
                                    }
                                )
                            }
                            else -> {
                                AppNavigation(
                                    initialDestination = deepLinkRequest?.second,
                                    deepLinkTrigger = deepLinkRequest?.first ?: 0,
                                    onDeepLinkHandled = {
                                        deepLinkRequestFlow.value = null
                                    }
                                )
                            }
                        }
                    }

                    if (isSplashFinished && isUnlocked) {
                        InAppUpdateOverlay(
                            state = updateUiState,
                            isBengali = isBengali,
                            onUpdateNow = {
                                inAppUpdateManager.startSelectedUpdate(inAppUpdateLauncher)
                            },
                            onMaybeLater = {
                                inAppUpdateManager.postponeUpdate()
                            },
                            onRestartAndInstall = {
                                inAppUpdateManager.completeFlexibleUpdate()
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        NotificationScheduler.syncAll(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { NotificationDispatcher.flushDeferredIfOutsideQuietHours(applicationContext) }
        }
        if (::inAppUpdateManager.isInitialized && ::inAppUpdateLauncher.isInitialized) {
            inAppUpdateManager.onResumeCheck(inAppUpdateLauncher)
        }
    }

    override fun onDestroy() {
        if (::inAppUpdateManager.isInitialized) {
            inAppUpdateManager.release()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDestinationRoute(intent)?.let { route ->
            deepLinkRequestFlow.value = (++deepLinkSequence) to route
        }
    }
}
