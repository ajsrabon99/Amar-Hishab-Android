package com.ajyra.amarhishab.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.annotation.VisibleForTesting
import com.ajyra.amarhishab.BuildConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

interface AdMobBannerHandle {
    val view: View
    fun load()
    fun pause()
    fun resume()
    fun destroy()
}

/**
 * Banner-only AdMob gateway interface.
 * Strictly prohibits interstitial, app open, rewarded, rewarded interstitial,
 * splash, and return-to-app ad APIs.
 */
interface AdMobGateway {
    fun initializeSdk(
        context: Context,
        onComplete: () -> Unit
    )

    fun createBanner(
        context: Context,
        adUnitId: String,
        adWidthDp: Int,
        placement: AdPlacement,
        onLoaded: () -> Unit,
        onFailed: (errorCode: Int, errorMessage: String?) -> Unit,
        onImpression: () -> Unit = {},
        onClick: () -> Unit = {}
    ): AdMobBannerHandle
}

internal enum class AdMobFailureCategory {
    NO_FILL,
    NETWORK_ERROR,
    INVALID_REQUEST,
    SDK_ERROR
}

private class RealAdMobGateway : AdMobGateway {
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

    private fun resolveBannerContext(context: Context): Context {
        var current: Context? = context
        var depth = 0
        while (current is ContextWrapper && depth < 12) {
            if (current is Activity) return current
            current = current.baseContext
            depth++
        }
        return context
    }

    override fun initializeSdk(
        context: Context,
        onComplete: () -> Unit
    ) {
        if (isRobolectricRuntime()) {
            onComplete()
            return
        }
        val appContext = context.applicationContext ?: context
        Thread {
            try {
                MobileAds.initialize(appContext) {
                    runOnMain { onComplete() }
                }
            } catch (t: Throwable) {
                Log.e(
                    AdMobAdsManager.LOG_TAG,
                    "event=SDK_INIT_EXCEPTION message=${t.message ?: t.javaClass.simpleName}",
                    t
                )
            }
        }.start()
    }

    override fun createBanner(
        context: Context,
        adUnitId: String,
        adWidthDp: Int,
        placement: AdPlacement,
        onLoaded: () -> Unit,
        onFailed: (errorCode: Int, errorMessage: String?) -> Unit,
        onImpression: () -> Unit,
        onClick: () -> Unit
    ): AdMobBannerHandle {
        val bannerContext = resolveBannerContext(context)
        val safeWidthDp = adWidthDp.coerceAtLeast(320)
        val closed = AtomicBoolean(false)

        val adView = AdView(bannerContext).apply {
            this.adUnitId = adUnitId
            val adaptiveSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                bannerContext,
                safeWidthDp
            )
            setAdSize(adaptiveSize)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    if (closed.get()) return
                    Log.i(
                        AdMobAdsManager.LOG_TAG,
                        "event=BANNER_LOADED placement=${placement.name} sizeDp=$safeWidthDp buildType=${BuildConfig.BUILD_TYPE}"
                    )
                    runOnMain {
                        if (!closed.get()) onLoaded()
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    if (closed.get()) return
                    val category = AdMobAdsManager.classifyErrorCode(adError.code)
                    Log.w(
                        AdMobAdsManager.LOG_TAG,
                        "event=BANNER_LOAD_FAILED placement=${placement.name} code=${adError.code} category=$category message=${adError.message}"
                    )
                    runOnMain {
                        if (!closed.get()) onFailed(adError.code, adError.message)
                    }
                }

                override fun onAdImpression() {
                    Log.i(
                        AdMobAdsManager.LOG_TAG,
                        "event=BANNER_IMPRESSION placement=${placement.name}"
                    )
                    runOnMain {
                        if (!closed.get()) onImpression()
                    }
                }

                override fun onAdClicked() {
                    Log.i(
                        AdMobAdsManager.LOG_TAG,
                        "event=BANNER_CLICK placement=${placement.name}"
                    )
                    runOnMain {
                        if (!closed.get()) onClick()
                    }
                }
            }
        }

        return object : AdMobBannerHandle {
            override val view: View get() = adView

            override fun load() {
                runOnMain {
                    if (!closed.get()) {
                        try {
                            Log.i(
                                AdMobAdsManager.LOG_TAG,
                                "event=BANNER_REQUEST placement=${placement.name} widthDp=$safeWidthDp buildType=${BuildConfig.BUILD_TYPE}"
                            )
                            adView.loadAd(AdRequest.Builder().build())
                        } catch (t: Throwable) {
                            Log.e(
                                AdMobAdsManager.LOG_TAG,
                                "event=BANNER_REQUEST_EXCEPTION placement=${placement.name} message=${t.message ?: t.javaClass.simpleName}",
                                t
                            )
                            onFailed(-1, t.message)
                        }
                    }
                }
            }

            override fun pause() {
                runOnMain {
                    if (!closed.get()) {
                        try {
                            adView.pause()
                        } catch (_: Throwable) {
                        }
                    }
                }
            }

            override fun resume() {
                runOnMain {
                    if (!closed.get()) {
                        try {
                            adView.resume()
                        } catch (_: Throwable) {
                        }
                    }
                }
            }

            override fun destroy() {
                if (!closed.compareAndSet(false, true)) return
                runOnMain {
                    try {
                        adView.visibility = View.GONE
                        adView.destroy()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }
}

/**
 * Coordinates Google AdMob Banner-only SDK initialization and runtime state.
 * Guarantees:
 * - Single initialization guarded by AtomicBoolean.
 * - Gated on UMP consent (`canRequestAds`).
 * - Blocks initialization in release builds if placeholder App ID has not been replaced.
 */
object AdMobAdsManager {
    const val LOG_TAG = "AmarHishab-AdMob"

    private val initializeRequested = AtomicBoolean(false)
    private val isInitializedState = MutableStateFlow(false)

    val isInitializedFlow: StateFlow<Boolean> = isInitializedState.asStateFlow()

    @Volatile
    private var gateway: AdMobGateway = RealAdMobGateway()

    fun isInitialized(): Boolean = isInitializedState.value

    internal fun classifyErrorCode(errorCode: Int): AdMobFailureCategory {
        return when (errorCode) {
            AdRequest.ERROR_CODE_NO_FILL -> AdMobFailureCategory.NO_FILL
            AdRequest.ERROR_CODE_NETWORK_ERROR -> AdMobFailureCategory.NETWORK_ERROR
            AdRequest.ERROR_CODE_INVALID_REQUEST -> AdMobFailureCategory.INVALID_REQUEST
            else -> AdMobFailureCategory.SDK_ERROR
        }
    }

    fun initializeIfAllowed(
        context: Context,
        canRequestAds: Boolean = AdMobConsentManager.canRequestAds(),
        appId: String = BuildConfig.ADMOB_APP_ID,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ) {
        if (!canRequestAds) {
            Log.i(LOG_TAG, "event=SDK_INIT_DEFERRED reason=ump_consent_not_ready")
            return
        }
        if (!AdMobConfig.isAppIdUsableForBuild(appId = appId, isDebugBuild = isDebugBuild)) {
            Log.w(
                LOG_TAG,
                "event=SDK_INIT_SKIPPED reason=placeholder_or_invalid_app_id isDebugBuild=$isDebugBuild"
            )
            return
        }
        if (!initializeRequested.compareAndSet(false, true)) {
            return
        }

        val startMs = SystemClock.elapsedRealtime()
        Log.i(
            LOG_TAG,
            "event=SDK_INIT_START buildType=${BuildConfig.BUILD_TYPE} isDebugBuild=$isDebugBuild bannerOnly=true"
        )
        try {
            val appContext = context.applicationContext ?: context
            gateway.initializeSdk(appContext) {
                isInitializedState.value = true
                val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
                Log.i(LOG_TAG, "event=SDK_INIT_COMPLETE elapsedMs=$elapsedMs")
            }
        } catch (t: Throwable) {
            initializeRequested.set(false)
            isInitializedState.value = false
            Log.e(
                LOG_TAG,
                "event=SDK_INIT_FAILED message=${t.message ?: t.javaClass.simpleName}",
                t
            )
        }
    }

    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            false
        }
    }

    internal fun getGateway(): AdMobGateway = gateway

    @VisibleForTesting
    fun setGatewayForTesting(customGateway: AdMobGateway) {
        gateway = customGateway
    }

    @VisibleForTesting
    fun resetForTesting() {
        gateway = RealAdMobGateway()
        initializeRequested.set(false)
        isInitializedState.value = false
    }
}
