package com.ajyra.amarhishab.presentation.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ajyra.amarhishab.BuildConfig
import com.ajyra.amarhishab.ads.AdMobAdsManager
import com.ajyra.amarhishab.ads.AdMobBannerHandle
import com.ajyra.amarhishab.ads.AdMobConfig
import com.ajyra.amarhishab.ads.AdMobConsentManager
import com.ajyra.amarhishab.ads.AdPlacement
import kotlinx.coroutines.delay

private const val BANNER_AUTO_RETRY_FIRST_MS = 15_000L
private const val BANNER_AUTO_RETRY_SECOND_MS = 35_000L
private const val BANNER_RETRY_COOLDOWN_MS = 30_000L
private const val MAX_RETRY_ATTEMPTS_PER_SESSION = 2

private class AdMobBannerController {
    var handle: AdMobBannerHandle? = null
    var isDisposed: Boolean = false
    var hasLoadedOnce: Boolean = false
    var isPaused: Boolean = false

    fun releaseHandle() {
        try {
            handle?.destroy()
        } catch (_: Throwable) {
        }
        handle = null
        hasLoadedOnce = false
        isPaused = false
    }

    fun dispose() {
        isDisposed = true
        releaseHandle()
    }
}

/**
 * Reusable Google AdMob Adaptive Banner Composable (Banner-only monetization).
 *
 * Guarantees:
 * - Never renders in Compose previews or when UMP consent is not granted.
 * - Never requests ads when the configured release ad unit ID is still a placeholder.
 * - Adapts banner width cleanly via `BoxWithConstraints` (no hardcoded pixels).
 * - Prevents duplicate requests across recompositions.
 * - Collapses cleanly (0dp height, zero overlap) when offline or when ad loading fails.
 * - Properly pauses, resumes, and destroys the underlying `AdView` with Compose & Activity lifecycle.
 */
@Composable
fun AdMobBanner(
    placement: AdPlacement,
    modifier: Modifier = Modifier,
    isDebugBuild: Boolean = BuildConfig.DEBUG
) {
    if (LocalInspectionMode.current) {
        return
    }

    val adUnitId = remember(placement, isDebugBuild) {
        AdMobConfig.resolveBannerAdUnitId(placement = placement, isDebugBuild = isDebugBuild)
    } ?: return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val canRequestAds by AdMobConsentManager.canRequestAdsFlow.collectAsStateWithLifecycle()
    val isSdkInitialized by AdMobAdsManager.isInitializedFlow.collectAsStateWithLifecycle()
    var isOnline by remember(context) { mutableStateOf(AdMobAdsManager.isNetworkAvailable(context)) }
    var hasFailed by remember(placement) { mutableStateOf(false) }
    var retryCount by remember(placement) { mutableIntStateOf(0) }
    var lastFailElapsedMs by remember(placement) { mutableLongStateOf(0L) }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val controller = remember(placement) { AdMobBannerController() }

    // Bounded in-session retry on transient errors while online.
    LaunchedEffect(hasFailed, retryCount, isOnline, isSdkInitialized, canRequestAds) {
        if (hasFailed &&
            canRequestAds &&
            isSdkInitialized &&
            isOnline &&
            retryCount < MAX_RETRY_ATTEMPTS_PER_SESSION
        ) {
            val backoffMs = if (retryCount == 0) {
                BANNER_AUTO_RETRY_FIRST_MS
            } else {
                BANNER_AUTO_RETRY_SECOND_MS
            }
            delay(backoffMs)
            if (!controller.isDisposed && hasFailed && AdMobAdsManager.isNetworkAvailable(context)) {
                retryCount += 1
                Log.i(
                    AdMobAdsManager.LOG_TAG,
                    "event=BANNER_RETRY placement=${placement.name} reason=bounded_backoff attempt=$retryCount"
                )
                controller.releaseHandle()
                hasFailed = false
            }
        }
    }

    // Monitor connectivity transitions for clean offline -> online recovery.
    DisposableEffect(context, placement) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = if (cm != null) {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    mainHandler.post {
                        if (controller.isDisposed) return@post
                        val wasOffline = !isOnline
                        val nowOnline = AdMobAdsManager.isNetworkAvailable(context)
                        isOnline = nowOnline
                        if (wasOffline && nowOnline && hasFailed) {
                            Log.i(
                                AdMobAdsManager.LOG_TAG,
                                "event=BANNER_RETRY placement=${placement.name} reason=network_restored"
                            )
                            controller.releaseHandle()
                            hasFailed = false
                        }
                    }
                }

                override fun onLost(network: Network) {
                    mainHandler.post {
                        if (!controller.isDisposed) {
                            isOnline = AdMobAdsManager.isNetworkAvailable(context)
                        }
                    }
                }
            }
        } else {
            null
        }

        if (cm != null && callback != null) {
            try {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, callback)
            } catch (_: Throwable) {
            }
        }

        onDispose {
            if (cm != null && callback != null) {
                try {
                    cm.unregisterNetworkCallback(callback)
                } catch (_: Throwable) {
                }
            }
        }
    }

    // Sync AdView pause/resume/destroy with Activity lifecycle.
    DisposableEffect(lifecycleOwner, placement) {
        controller.isDisposed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val nowOnline = AdMobAdsManager.isNetworkAvailable(context)
                    val wasOffline = !isOnline
                    isOnline = nowOnline

                    if (hasFailed &&
                        canRequestAds &&
                        isSdkInitialized &&
                        nowOnline &&
                        (wasOffline ||
                            (retryCount < MAX_RETRY_ATTEMPTS_PER_SESSION &&
                                (SystemClock.elapsedRealtime() - lastFailElapsedMs) >= BANNER_RETRY_COOLDOWN_MS))
                    ) {
                        if (!wasOffline) retryCount += 1
                        controller.releaseHandle()
                        hasFailed = false
                    }

                    val activeHandle = controller.handle
                    if (!controller.isDisposed && activeHandle != null && controller.isPaused) {
                        controller.isPaused = false
                        activeHandle.resume()
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    val activeHandle = controller.handle
                    if (!controller.isDisposed && activeHandle != null && !controller.isPaused) {
                        controller.isPaused = true
                        activeHandle.pause()
                    }
                }

                Lifecycle.Event.ON_DESTROY -> {
                    controller.dispose()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.dispose()
        }
    }

    if (!canRequestAds || !isSdkInitialized || !isOnline || hasFailed) {
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .wrapContentHeight(),
        contentAlignment = Alignment.Center
    ) {
        val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                factory = { viewContext ->
                    try {
                        val handle = AdMobAdsManager.getGateway().createBanner(
                            context = viewContext,
                            adUnitId = adUnitId,
                            adWidthDp = widthDp,
                            placement = placement,
                            onLoaded = {
                                // Logged inside AdMobAdsManager
                            },
                            onFailed = { _, _ ->
                                lastFailElapsedMs = SystemClock.elapsedRealtime()
                                hasFailed = true
                            }
                        )
                        controller.handle = handle
                        if (!controller.hasLoadedOnce) {
                            controller.hasLoadedOnce = true
                            handle.load()
                        }
                        handle.view
                    } catch (t: Throwable) {
                        lastFailElapsedMs = SystemClock.elapsedRealtime()
                        Log.e(
                            AdMobAdsManager.LOG_TAG,
                            "event=BANNER_CREATE_FAILED placement=${placement.name} message=${t.message ?: t.javaClass.simpleName}",
                            t
                        )
                        hasFailed = true
                        View(viewContext)
                    }
                },
                update = {
                    val activeHandle = controller.handle
                    if (!controller.isDisposed && !hasFailed && activeHandle != null && !controller.hasLoadedOnce) {
                        controller.hasLoadedOnce = true
                        activeHandle.load()
                    }
                },
                onRelease = {
                    controller.dispose()
                }
            )
        }
    }
}
