package com.ajyra.amarhishab.ads

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.ajyra.amarhishab.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.OnUserEarnedRewardListener
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Purely non-monetary badge & supporter milestone storage backed by SharedPreferences.
 *
 * CRITICAL GUARANTEE: Never modifies Room Database, transactions, account balances,
 * savings goal amounts, or any financial records.
 */
class RewardBadgeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSaverBadgePoints(): Int = prefs.getInt(KEY_SAVER_BADGE_POINTS, 0)

    fun getDataGuardianBadgePoints(): Int = prefs.getInt(KEY_GUARDIAN_BADGE_POINTS, 0)

    fun incrementBadgeFor(placement: RewardedPlacement): Int {
        val key = when (placement) {
            RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY -> KEY_SAVER_BADGE_POINTS
            RewardedPlacement.BACKUP_RESTORE -> KEY_GUARDIAN_BADGE_POINTS
        }
        val updated = prefs.getInt(key, 0) + 1
        prefs.edit().putInt(key, updated).apply()
        return updated
    }

    @VisibleForTesting
    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "amar_hishab_reward_badges"
        private const val KEY_SAVER_BADGE_POINTS = "saver_milestone_points"
        private const val KEY_GUARDIAN_BADGE_POINTS = "data_guardian_points"
    }
}

interface RewardedAdHandle {
    fun show(
        activity: Activity,
        onShowed: () -> Unit,
        onDismissed: () -> Unit,
        onFailedToShow: (errorCode: Int, errorMessage: String?) -> Unit,
        onUserEarnedReward: (rewardType: String, rewardAmount: Int) -> Unit
    )
}

interface RewardedAdGateway {
    fun loadRewardedAd(
        context: Context,
        adUnitId: String,
        placement: RewardedPlacement,
        onLoaded: (RewardedAdHandle) -> Unit,
        onFailedToLoad: (errorCode: Int, errorMessage: String?) -> Unit
    )
}

private class RealRewardedAdGateway : RewardedAdGateway {
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun isRobolectricRuntime(): Boolean {
        return "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    }

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }

    override fun loadRewardedAd(
        context: Context,
        adUnitId: String,
        placement: RewardedPlacement,
        onLoaded: (RewardedAdHandle) -> Unit,
        onFailedToLoad: (errorCode: Int, errorMessage: String?) -> Unit
    ) {
        if (isRobolectricRuntime()) {
            onFailedToLoad(-1, "Skipped in Robolectric runtime")
            return
        }
        val appContext = context.applicationContext ?: context
        runOnMain {
            try {
                RewardedAd.load(
                    appContext,
                    adUnitId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(rewardedAd: RewardedAd) {
                            Log.i(
                                AdMobRewardedManager.LOG_TAG,
                                "event=REWARDED_LOADED placement=${placement.name} buildType=${BuildConfig.BUILD_TYPE}"
                            )
                            onLoaded(object : RewardedAdHandle {
                                override fun show(
                                    activity: Activity,
                                    onShowed: () -> Unit,
                                    onDismissed: () -> Unit,
                                    onFailedToShow: (Int, String?) -> Unit,
                                    onUserEarnedReward: (String, Int) -> Unit
                                ) {
                                    rewardedAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                                        override fun onAdShowedFullScreenContent() {
                                            Log.i(
                                                AdMobRewardedManager.LOG_TAG,
                                                "event=REWARDED_SHOWED placement=${placement.name}"
                                            )
                                            onShowed()
                                        }

                                        override fun onAdDismissedFullScreenContent() {
                                            Log.i(
                                                AdMobRewardedManager.LOG_TAG,
                                                "event=REWARDED_DISMISSED placement=${placement.name}"
                                            )
                                            onDismissed()
                                        }

                                        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                                            Log.w(
                                                AdMobRewardedManager.LOG_TAG,
                                                "event=REWARDED_SHOW_FAILED placement=${placement.name} code=${adError.code} message=${adError.message}"
                                            )
                                            onFailedToShow(adError.code, adError.message)
                                        }
                                    }

                                    rewardedAd.show(
                                        activity,
                                        OnUserEarnedRewardListener { rewardItem ->
                                            Log.i(
                                                AdMobRewardedManager.LOG_TAG,
                                                "event=REWARDED_EARNED placement=${placement.name} type=${rewardItem.type} amount=${rewardItem.amount}"
                                            )
                                            onUserEarnedReward(rewardItem.type, rewardItem.amount)
                                        }
                                    )
                                }
                            })
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            Log.w(
                                AdMobRewardedManager.LOG_TAG,
                                "event=REWARDED_LOAD_FAILED placement=${placement.name} code=${loadAdError.code} message=${loadAdError.message}"
                            )
                            onFailedToLoad(loadAdError.code, loadAdError.message)
                        }
                    }
                )
            } catch (t: Throwable) {
                Log.e(
                    AdMobRewardedManager.LOG_TAG,
                    "event=REWARDED_LOAD_EXCEPTION placement=${placement.name} message=${t.message ?: t.javaClass.simpleName}",
                    t
                )
                onFailedToLoad(-1, t.message)
            }
        }
    }
}

sealed interface RewardedShowResult {
    data class RewardEarned(val placement: RewardedPlacement, val totalBadgePoints: Int) : RewardedShowResult
    data object DismissedWithoutReward : RewardedShowResult
    data class Unavailable(val reason: String) : RewardedShowResult
}

/**
 * Coordinates voluntary, opt-in Google AdMob Rewarded Ads strictly for:
 * 1. [RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY]
 * 2. [RewardedPlacement.BACKUP_RESTORE]
 *
 * Guarantees:
 * - Never blocks Save Money or Restore Backup operations.
 * - Grants purely non-monetary supporter badges ONLY via [OnUserEarnedRewardListener].
 * - Never treats ad dismissal as a completed reward.
 * - Prevents duplicate rewards per ad impression using [AtomicBoolean].
 * - Gated on UMP consent, initialized AdMob SDK, online state, and valid ad unit ID.
 */
object AdMobRewardedManager {
    const val LOG_TAG = "AmarHishab-Rewarded"

    private val isLoading = AtomicBoolean(false)
    private val isShowing = AtomicBoolean(false)

    private val isAdReadyState = MutableStateFlow(false)
    val isAdReadyFlow: StateFlow<Boolean> = isAdReadyState.asStateFlow()

    @Volatile
    private var loadedAd: RewardedAdHandle? = null

    @Volatile
    private var loadedPlacement: RewardedPlacement? = null

    @Volatile
    private var gateway: RewardedAdGateway = RealRewardedAdGateway()

    fun isAdReady(): Boolean = loadedAd != null

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        var depth = 0
        while (current is android.content.ContextWrapper && depth < 12) {
            if (current is Activity) return current
            current = current.baseContext
            depth++
        }
        return null
    }

    fun canOfferOptIn(
        context: Context,
        placement: RewardedPlacement,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ): Boolean {
        val unitId = AdMobConfig.resolveRewardedAdUnitId(placement, isDebugBuild = isDebugBuild)
        return unitId != null &&
            AdMobConsentManager.canRequestAds() &&
            AdMobAdsManager.isInitialized() &&
            AdMobAdsManager.isNetworkAvailable(context)
    }

    /**
     * Loads a rewarded ad asynchronously for one of the two approved placements.
     */
    fun loadAd(
        context: Context,
        placement: RewardedPlacement,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        onLoaded: () -> Unit = {},
        onFailed: (errorCode: Int, errorMessage: String?) -> Unit = { _, _ -> }
    ) {
        if (!AdMobConsentManager.canRequestAds()) {
            onFailed(-1, "UMP consent not granted")
            return
        }
        if (!AdMobAdsManager.isInitialized()) {
            onFailed(-1, "AdMob SDK not initialized")
            return
        }
        if (!AdMobAdsManager.isNetworkAvailable(context)) {
            onFailed(-1, "No network connection")
            return
        }
        val adUnitId = AdMobConfig.resolveRewardedAdUnitId(placement, isDebugBuild = isDebugBuild)
        if (adUnitId == null) {
            onFailed(-1, "Rewarded ad unit ID not configured")
            return
        }
        if (loadedAd != null && loadedPlacement == placement) {
            onLoaded()
            return
        }
        if (!isLoading.compareAndSet(false, true)) {
            return
        }

        gateway.loadRewardedAd(
            context = context.applicationContext ?: context,
            adUnitId = adUnitId,
            placement = placement,
            onLoaded = { handle ->
                isLoading.set(false)
                loadedAd = handle
                loadedPlacement = placement
                isAdReadyState.value = true
                onLoaded()
            },
            onFailedToLoad = { code, message ->
                isLoading.set(false)
                loadedAd = null
                loadedPlacement = null
                isAdReadyState.value = false
                onFailed(code, message)
            }
        )
    }

    /**
     * Shows a voluntary opt-in rewarded ad. If not yet preloaded, loads it asynchronously first.
     * Never grants a reward on dismissal; grants ONLY inside `OnUserEarnedRewardListener`,
     * strictly once per ad view.
     */
    fun loadAndShowOptIn(
        activity: Activity,
        placement: RewardedPlacement,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        onResult: (RewardedShowResult) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onResult(RewardedShowResult.Unavailable("Activity no longer active"))
            return
        }
        if (!canOfferOptIn(activity, placement, isDebugBuild = isDebugBuild)) {
            onResult(RewardedShowResult.Unavailable("Rewarded ad unavailable right now"))
            return
        }
        if (!isShowing.compareAndSet(false, true)) {
            onResult(RewardedShowResult.Unavailable("An ad is already being shown"))
            return
        }

        val readyHandle = loadedAd
        if (readyHandle != null && loadedPlacement == placement) {
            loadedAd = null
            loadedPlacement = null
            isAdReadyState.value = false
            showHandle(activity, readyHandle, placement, onResult)
            return
        }

        loadAd(
            context = activity,
            placement = placement,
            isDebugBuild = isDebugBuild,
            onLoaded = {
                val handle = loadedAd
                loadedAd = null
                loadedPlacement = null
                isAdReadyState.value = false
                if (handle == null || activity.isFinishing || activity.isDestroyed) {
                    isShowing.set(false)
                    onResult(RewardedShowResult.Unavailable("Rewarded ad unavailable right now"))
                } else {
                    showHandle(activity, handle, placement, onResult)
                }
            },
            onFailed = { _, message ->
                isShowing.set(false)
                onResult(RewardedShowResult.Unavailable(message ?: "Ad failed to load"))
            }
        )
    }

    private fun showHandle(
        activity: Activity,
        handle: RewardedAdHandle,
        placement: RewardedPlacement,
        onResult: (RewardedShowResult) -> Unit
    ) {
        val rewardGranted = AtomicBoolean(false)
        val resultDelivered = AtomicBoolean(false)
        var latestTotalPoints = 0

        try {
            handle.show(
                activity = activity,
                onShowed = {
                    // Track impression via RewardedAd callbacks
                },
                onDismissed = {
                    isShowing.set(false)
                    if (resultDelivered.compareAndSet(false, true)) {
                        if (rewardGranted.get()) {
                            onResult(RewardedShowResult.RewardEarned(placement, latestTotalPoints))
                        } else {
                            // Never treat dismissal without OnUserEarnedRewardListener as a reward.
                            onResult(RewardedShowResult.DismissedWithoutReward)
                        }
                    }
                },
                onFailedToShow = { _, message ->
                    isShowing.set(false)
                    if (resultDelivered.compareAndSet(false, true)) {
                        onResult(RewardedShowResult.Unavailable(message ?: "Failed to show ad"))
                    }
                },
                onUserEarnedReward = { _, _ ->
                    // Prevent duplicate rewards for the same ad impression.
                    if (rewardGranted.compareAndSet(false, true)) {
                        latestTotalPoints = RewardBadgeStore(activity).incrementBadgeFor(placement)
                    }
                }
            )
        } catch (t: Throwable) {
            isShowing.set(false)
            if (resultDelivered.compareAndSet(false, true)) {
                onResult(RewardedShowResult.Unavailable(t.message ?: t.javaClass.simpleName))
            }
        }
    }

    @VisibleForTesting
    fun setGatewayForTesting(customGateway: RewardedAdGateway) {
        gateway = customGateway
    }

    @VisibleForTesting
    fun resetForTesting() {
        gateway = RealRewardedAdGateway()
        isLoading.set(false)
        isShowing.set(false)
        loadedAd = null
        loadedPlacement = null
        isAdReadyState.value = false
    }
}
