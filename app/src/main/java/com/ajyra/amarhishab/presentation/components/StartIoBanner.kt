package com.ajyra.amarhishab.presentation.components

import android.content.Context
import android.graphics.Rect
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ajyra.amarhishab.ads.StartIoAdsManager
import com.ajyra.amarhishab.ads.StartIoBannerViewHandle
import kotlinx.coroutines.delay

private const val BANNER_DWELL_DELAY_MS = 250L
private const val BANNER_MIN_WIDTH_DP = 319.5f
private const val BANNER_MIN_HEIGHT_DP = 49.5f
private const val BANNER_SDK_CALLBACK_WAIT_MS = 1_500L
private const val BANNER_AUTO_RETRY_FIRST_MS = 12_000L
private const val BANNER_AUTO_RETRY_SECOND_MS = 30_000L
private const val BANNER_RETRY_COOLDOWN_MS = 30_000L
private const val MAX_RETRY_ATTEMPTS_PER_SESSION = 2

private class BannerControllerState {
    val mainHandler = Handler(Looper.getMainLooper())
    var handle: StartIoBannerViewHandle? = null
    var isDisposed: Boolean = false
    var isVisiblyOnScreen: Boolean = false
    var hasLoadedOnce: Boolean = false
    var isPaused: Boolean = false
    var pendingDwellRunnable: Runnable? = null

    fun cancelPendingDwell() {
        val runnable = pendingDwellRunnable ?: return
        pendingDwellRunnable = null
        mainHandler.removeCallbacks(runnable)
    }

    fun releaseHandle() {
        cancelPendingDwell()
        try {
            handle?.close()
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
 * Standard Start.io Banner Ad Composable (Banner-only monetization).
 * - Renders only when Start.io SDK is initialized and network is available.
 * - Waits for async Start.io init callback completion (with bounded 1.5s fallback) so cold-start
 *   banner requests run against loaded SDK MetaData/configuration.
 * - Verifies unclipped 320dp x 50dp bounds and 250ms dwell BEFORE mounting Start.io Banner,
 *   preventing premature attach-time requests while clipped/offscreen.
 * - Executes a single clean 320x50 load upon mount, pauses/resumes smoothly across scroll and
 *   Activity lifecycle changes, and collapses cleanly on failure with bounded backoff + network
 *   recovery retries.
 */
@Composable
fun StartIoBanner(
    modifier: Modifier = Modifier
) {
    if (LocalInspectionMode.current) {
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val isSdkCallbackCompleted by StartIoAdsManager.sdkCallbackCompletedFlow.collectAsStateWithLifecycle()
    var isSdkReady by remember(context) { mutableStateOf(StartIoAdsManager.isInitialized()) }
    var isOnline by remember(context) { mutableStateOf(StartIoAdsManager.isNetworkAvailable(context)) }
    var coldInitFallbackReady by remember { mutableStateOf(isSdkCallbackCompleted) }
    var failedBeforeSdkCallback by remember { mutableStateOf(false) }
    var hasFailed by remember { mutableStateOf(false) }
    var retryCount by remember { mutableIntStateOf(0) }
    var lastFailElapsedMs by remember { mutableLongStateOf(0L) }
    var allowMountBanner by remember { mutableStateOf(false) }

    val controllerState = remember { BannerControllerState() }

    // Wait briefly on cold launch for StartAppSDK.initParams().setCallback {} so MetaData is loaded.
    LaunchedEffect(isSdkReady, isSdkCallbackCompleted) {
        if (isSdkCallbackCompleted) {
            coldInitFallbackReady = true
            if (hasFailed && failedBeforeSdkCallback && isOnline) {
                Log.i(
                    StartIoAdsManager.LOG_TAG,
                    "event=BANNER_RETRY reason=sdk_init_callback_completed"
                )
                failedBeforeSdkCallback = false
                controllerState.releaseHandle()
                allowMountBanner = false
                hasFailed = false
            }
        } else if (isSdkReady && !coldInitFallbackReady) {
            delay(BANNER_SDK_CALLBACK_WAIT_MS)
            coldInitFallbackReady = true
        }
    }

    val canMountAfterInit = isSdkCallbackCompleted || coldInitFallbackReady

    // If Box was already positioned visibly while waiting for async SDK callback, start dwell once ready.
    LaunchedEffect(canMountAfterInit, hasFailed, isOnline, allowMountBanner) {
        if (!controllerState.isDisposed &&
            isSdkReady &&
            isOnline &&
            !hasFailed &&
            canMountAfterInit &&
            !allowMountBanner &&
            controllerState.isVisiblyOnScreen &&
            controllerState.pendingDwellRunnable == null
        ) {
            val dwellRunnable = Runnable {
                controllerState.pendingDwellRunnable = null
                if (!controllerState.isDisposed &&
                    !hasFailed &&
                    controllerState.isVisiblyOnScreen &&
                    (StartIoAdsManager.isSdkCallbackCompleted() || coldInitFallbackReady)
                ) {
                    allowMountBanner = true
                }
            }
            controllerState.pendingDwellRunnable = dwellRunnable
            controllerState.mainHandler.postDelayed(dwellRunnable, BANNER_DWELL_DELAY_MS)
        }
    }

    // Bounded in-session retry if transient failure/NO_FILL happened while online.
    LaunchedEffect(hasFailed, retryCount, isOnline, isSdkReady) {
        if (hasFailed && isSdkReady && isOnline && retryCount < MAX_RETRY_ATTEMPTS_PER_SESSION) {
            val backoffMs = if (retryCount == 0) {
                BANNER_AUTO_RETRY_FIRST_MS
            } else {
                BANNER_AUTO_RETRY_SECOND_MS
            }
            delay(backoffMs)
            if (!controllerState.isDisposed && hasFailed && StartIoAdsManager.isNetworkAvailable(context)) {
                retryCount += 1
                Log.i(
                    StartIoAdsManager.LOG_TAG,
                    "event=BANNER_RETRY reason=bounded_backoff attempt=$retryCount"
                )
                controllerState.releaseHandle()
                allowMountBanner = false
                hasFailed = false
            }
        }
    }

    // Reactive network connectivity monitoring so offline->online transitions recover cleanly.
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkCallback = if (cm != null) {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    controllerState.mainHandler.post {
                        if (controllerState.isDisposed) return@post
                        val wasOffline = !isOnline
                        val nowOnline = StartIoAdsManager.isNetworkAvailable(context)
                        isOnline = nowOnline
                        if (wasOffline && nowOnline && hasFailed) {
                            Log.i(
                                StartIoAdsManager.LOG_TAG,
                                "event=BANNER_RETRY reason=network_restored"
                            )
                            controllerState.releaseHandle()
                            allowMountBanner = false
                            hasFailed = false
                        }
                    }
                }

                override fun onLost(network: Network) {
                    controllerState.mainHandler.post {
                        if (!controllerState.isDisposed) {
                            isOnline = StartIoAdsManager.isNetworkAvailable(context)
                        }
                    }
                }
            }
        } else {
            null
        }

        if (cm != null && networkCallback != null) {
            try {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, networkCallback)
            } catch (_: Throwable) {
            }
        }

        onDispose {
            if (cm != null && networkCallback != null) {
                try {
                    cm.unregisterNetworkCallback(networkCallback)
                } catch (_: Throwable) {
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        controllerState.isDisposed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isSdkReady = StartIoAdsManager.isInitialized()
                    val nowOnline = StartIoAdsManager.isNetworkAvailable(context)
                    val wasOffline = !isOnline
                    isOnline = nowOnline

                    if (hasFailed &&
                        isSdkReady &&
                        nowOnline &&
                        (wasOffline ||
                            (retryCount < MAX_RETRY_ATTEMPTS_PER_SESSION &&
                                (SystemClock.elapsedRealtime() - lastFailElapsedMs) >= BANNER_RETRY_COOLDOWN_MS))
                    ) {
                        if (!wasOffline) {
                            retryCount += 1
                        }
                        Log.i(
                            StartIoAdsManager.LOG_TAG,
                            "event=BANNER_RETRY reason=lifecycle_resume attempt=$retryCount wasOffline=$wasOffline"
                        )
                        controllerState.releaseHandle()
                        allowMountBanner = false
                        hasFailed = false
                    }

                    val handle = controllerState.handle
                    if (!controllerState.isDisposed &&
                        handle != null &&
                        controllerState.hasLoadedOnce &&
                        controllerState.isVisiblyOnScreen &&
                        controllerState.isPaused
                    ) {
                        controllerState.isPaused = false
                        try {
                            handle.resume()
                        } catch (_: Throwable) {
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    controllerState.cancelPendingDwell()
                    val handle = controllerState.handle
                    if (!controllerState.isDisposed &&
                        handle != null &&
                        controllerState.hasLoadedOnce &&
                        !controllerState.isPaused
                    ) {
                        controllerState.isPaused = true
                        try {
                            handle.pause()
                        } catch (_: Throwable) {
                        }
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    controllerState.dispose()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controllerState.dispose()
        }
    }

    if (!isSdkReady || !isOnline || hasFailed) {
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(50.dp)
            .onGloballyPositioned { coords ->
                if (controllerState.isDisposed || hasFailed) return@onGloballyPositioned

                val visible = isCoordinatesSufficientlyVisible(coords, density)
                val visibilityChanged = controllerState.isVisiblyOnScreen != visible
                controllerState.isVisiblyOnScreen = visible

                if (visibilityChanged) {
                    Log.d(
                        StartIoAdsManager.LOG_TAG,
                        "event=BANNER_VISIBILITY_CHANGED visible=$visible canMountAfterInit=$canMountAfterInit mounted=$allowMountBanner"
                    )
                }

                if (visible) {
                    if (!allowMountBanner && canMountAfterInit) {
                        if (controllerState.pendingDwellRunnable == null) {
                            val dwellRunnable = Runnable {
                                controllerState.pendingDwellRunnable = null
                                if (!controllerState.isDisposed &&
                                    !hasFailed &&
                                    controllerState.isVisiblyOnScreen &&
                                    (StartIoAdsManager.isSdkCallbackCompleted() || coldInitFallbackReady)
                                ) {
                                    allowMountBanner = true
                                }
                            }
                            controllerState.pendingDwellRunnable = dwellRunnable
                            controllerState.mainHandler.postDelayed(dwellRunnable, BANNER_DWELL_DELAY_MS)
                        }
                    } else if (allowMountBanner) {
                        val handle = controllerState.handle
                        if (handle != null && controllerState.hasLoadedOnce && controllerState.isPaused) {
                            controllerState.isPaused = false
                            try {
                                handle.resume()
                            } catch (_: Throwable) {
                            }
                        }
                    }
                } else {
                    controllerState.cancelPendingDwell()
                    val handle = controllerState.handle
                    if (handle != null && controllerState.hasLoadedOnce && !controllerState.isPaused) {
                        controllerState.isPaused = true
                        try {
                            handle.pause()
                        } catch (_: Throwable) {
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (allowMountBanner && canMountAfterInit) {
            fun tryLoadBannerIfReady(view: View) {
                val handle = controllerState.handle ?: return
                if (controllerState.isDisposed || hasFailed || controllerState.hasLoadedOnce) {
                    return
                }
                if (!view.isAttachedToWindow || !view.isShown) {
                    return
                }
                val minWidthPx = with(density) { BANNER_MIN_WIDTH_DP.dp.toPx() }
                val minHeightPx = with(density) { BANNER_MIN_HEIGHT_DP.dp.toPx() }
                if (view.width < minWidthPx || view.height < minHeightPx) {
                    return
                }
                val rect = Rect()
                val visibleInWindow = view.getGlobalVisibleRect(rect) &&
                    rect.width() >= (view.width * 0.98f).toInt() &&
                    rect.height() >= (view.height * 0.98f).toInt()
                if (!visibleInWindow) {
                    return
                }

                controllerState.hasLoadedOnce = true
                controllerState.isPaused = false
                try {
                    handle.load()
                } catch (t: Throwable) {
                    lastFailElapsedMs = SystemClock.elapsedRealtime()
                    Log.e(
                        StartIoAdsManager.LOG_TAG,
                        "event=BANNER_LOAD_EXCEPTION message=${t.message ?: t.javaClass.simpleName}",
                        t
                    )
                    hasFailed = true
                }
            }

            AndroidView(
                modifier = Modifier.requiredSize(width = 320.dp, height = 50.dp),
                factory = { viewContext ->
                    try {
                        val handle = StartIoAdsManager.getGateway().createBanner(
                            context = viewContext,
                            onReceive = {
                                failedBeforeSdkCallback = false
                            },
                            onFail = {
                                lastFailElapsedMs = SystemClock.elapsedRealtime()
                                if (!StartIoAdsManager.isSdkCallbackCompleted()) {
                                    failedBeforeSdkCallback = true
                                }
                                Log.w(
                                    StartIoAdsManager.LOG_TAG,
                                    "event=BANNER_COLLAPSE reason=load_failed attempt=$retryCount failedBeforeSdkCallback=$failedBeforeSdkCallback"
                                )
                                hasFailed = true
                            },
                            onImpression = {
                                // Logged inside StartIoAdsManager under AmarHishab-StartIO
                            },
                            onClick = {
                                // Logged inside StartIoAdsManager under AmarHishab-StartIO
                            }
                        )
                        val bannerView = handle.view
                        lateinit var layoutListener: View.OnLayoutChangeListener
                        lateinit var attachListener: View.OnAttachStateChangeListener
                        layoutListener = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                            if (!controllerState.isDisposed && !hasFailed && !controllerState.hasLoadedOnce) {
                                tryLoadBannerIfReady(v)
                            }
                            if (controllerState.isDisposed || controllerState.hasLoadedOnce) {
                                v.removeOnLayoutChangeListener(layoutListener)
                            }
                        }
                        attachListener = object : View.OnAttachStateChangeListener {
                            override fun onViewAttachedToWindow(v: View) {
                                Log.d(
                                    StartIoAdsManager.LOG_TAG,
                                    "event=BANNER_VIEW_ATTACHED size=${v.width}x${v.height} shown=${v.isShown}"
                                )
                                if (!controllerState.isDisposed && !hasFailed && !controllerState.hasLoadedOnce) {
                                    tryLoadBannerIfReady(v)
                                }
                            }

                            override fun onViewDetachedFromWindow(v: View) {
                                Log.d(
                                    StartIoAdsManager.LOG_TAG,
                                    "event=BANNER_VIEW_DETACHED size=${v.width}x${v.height}"
                                )
                                v.removeOnLayoutChangeListener(layoutListener)
                            }
                        }
                        bannerView.addOnLayoutChangeListener(layoutListener)
                        bannerView.addOnAttachStateChangeListener(attachListener)
                        controllerState.handle = handle
                        bannerView
                    } catch (t: Throwable) {
                        lastFailElapsedMs = SystemClock.elapsedRealtime()
                        Log.e(
                            StartIoAdsManager.LOG_TAG,
                            "event=BANNER_CREATE_FAILED message=${t.message ?: t.javaClass.simpleName}",
                            t
                        )
                        hasFailed = true
                        View(viewContext)
                    }
                },
                update = { view ->
                    tryLoadBannerIfReady(view)
                },
                onRelease = {
                    controllerState.dispose()
                }
            )
        }
    }
}

private fun isCoordinatesSufficientlyVisible(
    coords: LayoutCoordinates,
    density: Density
): Boolean {
    if (!coords.isAttached) return false
    val size = coords.size
    val minWidthPx = with(density) { BANNER_MIN_WIDTH_DP.dp.toPx() }
    val minHeightPx = with(density) { BANNER_MIN_HEIGHT_DP.dp.toPx() }
    if (size.width < minWidthPx || size.height < minHeightPx) return false

    val windowBounds = coords.boundsInWindow()
    val winVisibleW = (windowBounds.right - windowBounds.left).coerceAtLeast(0f)
    val winVisibleH = (windowBounds.bottom - windowBounds.top).coerceAtLeast(0f)
    if (winVisibleW < maxOf(minWidthPx, size.width * 0.98f) ||
        winVisibleH < maxOf(minHeightPx, size.height * 0.98f)
    ) {
        return false
    }

    var ancestor = coords.parentLayoutCoordinates
    while (ancestor != null) {
        val aSize = ancestor.size
        if (aSize.width > 0 && aSize.height > 0) {
            val boxInAncestor = ancestor.localBoundingBoxOf(coords, clipBounds = false)
            val clippedLeft = maxOf(0f, boxInAncestor.left)
            val clippedTop = maxOf(0f, boxInAncestor.top)
            val clippedRight = minOf(aSize.width.toFloat(), boxInAncestor.right)
            val clippedBottom = minOf(aSize.height.toFloat(), boxInAncestor.bottom)
            val clippedW = (clippedRight - clippedLeft).coerceAtLeast(0f)
            val clippedH = (clippedBottom - clippedTop).coerceAtLeast(0f)
            if (clippedW < maxOf(minWidthPx, size.width * 0.98f) ||
                clippedH < maxOf(minHeightPx, size.height * 0.98f)
            ) {
                return false
            }
        }
        ancestor = ancestor.parentLayoutCoordinates
    }
    return true
}
