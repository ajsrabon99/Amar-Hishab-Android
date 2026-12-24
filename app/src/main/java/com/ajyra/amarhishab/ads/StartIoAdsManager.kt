package com.ajyra.amarhishab.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ClientCertRequest
import android.webkit.HttpAuthHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.VisibleForTesting
import com.ajyra.amarhishab.BuildConfig
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.ads.banner.BannerListener
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean

interface StartIoBannerViewHandle {
    val view: View
    fun load()
    fun pause()
    fun resume()
    fun close()
}

interface StartIoGateway {
    fun initializeSdk(
        context: Context,
        appId: String,
        isDebugBuild: Boolean,
        onComplete: () -> Unit
    )

    fun createBanner(
        context: Context,
        onReceive: () -> Unit,
        onFail: () -> Unit,
        onImpression: () -> Unit = {},
        onClick: () -> Unit = {}
    ): StartIoBannerViewHandle
}

internal enum class StartIoFailureCategory {
    NO_FILL,
    NETWORK_ERROR,
    RENDER_ERROR,
    SDK_ERROR
}

/**
 * Delegating WebViewClient that preserves Start.io's internal MRAID/click-guard WebViewClient
 * behavior while unconditionally catching onRenderProcessGone (both didCrash=true and OS/emulator
 * code -1 kills where didCrash=false, which Start.io's internal client otherwise returns false for).
 */
internal class SafeBannerWebViewClient(
    private val delegate: WebViewClient?,
    private val onRenderProcessCrashed: (WebView?) -> Unit
) : WebViewClient() {

    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        onRenderProcessCrashed(view)
        return true
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        return delegate?.shouldOverrideUrlLoading(view, request) ?: false
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
        return delegate?.shouldOverrideUrlLoading(view, url) ?: false
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        delegate?.onPageStarted(view, url, favicon)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        delegate?.onPageFinished(view, url)
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        delegate?.onPageCommitVisible(view, url)
    }

    override fun onLoadResource(view: WebView?, url: String?) {
        delegate?.onLoadResource(view, url)
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        return delegate?.shouldInterceptRequest(view, request)
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun shouldInterceptRequest(view: WebView?, url: String?): WebResourceResponse? {
        return delegate?.shouldInterceptRequest(view, url)
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        delegate?.onReceivedError(view, request, error)
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onReceivedError(
        view: WebView?,
        errorCode: Int,
        description: String?,
        failingUrl: String?
    ) {
        delegate?.onReceivedError(view, errorCode, description, failingUrl)
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        delegate?.onReceivedHttpError(view, request, errorResponse)
    }

    override fun onReceivedSslError(
        view: WebView?,
        handler: SslErrorHandler?,
        error: SslError?
    ) {
        if (delegate != null) {
            delegate.onReceivedSslError(view, handler, error)
        } else {
            handler?.cancel()
        }
    }

    override fun onReceivedClientCertRequest(view: WebView?, request: ClientCertRequest?) {
        if (delegate != null) {
            delegate.onReceivedClientCertRequest(view, request)
        } else {
            super.onReceivedClientCertRequest(view, request)
        }
    }

    override fun onReceivedHttpAuthRequest(
        view: WebView?,
        handler: HttpAuthHandler?,
        host: String?,
        realm: String?
    ) {
        if (delegate != null) {
            delegate.onReceivedHttpAuthRequest(view, handler, host, realm)
        } else {
            super.onReceivedHttpAuthRequest(view, handler, host, realm)
        }
    }

    override fun onFormResubmission(view: WebView?, dontResend: Message?, resend: Message?) {
        if (delegate != null) {
            delegate.onFormResubmission(view, dontResend, resend)
        } else {
            super.onFormResubmission(view, dontResend, resend)
        }
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        delegate?.doUpdateVisitedHistory(view, url, isReload)
    }

    override fun onUnhandledKeyEvent(view: WebView?, event: KeyEvent?) {
        delegate?.onUnhandledKeyEvent(view, event)
    }

    override fun onScaleChanged(view: WebView?, oldScale: Float, newScale: Float) {
        delegate?.onScaleChanged(view, oldScale, newScale)
    }

    override fun onSafeBrowsingHit(
        view: WebView?,
        request: WebResourceRequest?,
        threatType: Int,
        callback: SafeBrowsingResponse?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && delegate != null) {
            delegate.onSafeBrowsingHit(view, request, threatType, callback)
        } else {
            super.onSafeBrowsingHit(view, request, threatType, callback)
        }
    }
}

internal object TeardownWebViewClient : WebViewClient() {
    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        return true
    }
}

private class RealStartIoGateway : StartIoGateway {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val destroyedWebViews = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
    )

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

    @Suppress("DEPRECATION")
    override fun initializeSdk(
        context: Context,
        appId: String,
        isDebugBuild: Boolean,
        onComplete: () -> Unit
    ) {
        if (isRobolectricRuntime()) {
            onComplete()
            return
        }
        val appContext = context.applicationContext ?: context
        val sdkVersion = try {
            StartAppSDK.getVersion()
        } catch (_: Throwable) {
            "unknown"
        }

        val isAppDebuggable = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

        // Enforce explicit test mode in Debug builds and live production mode in Release builds.
        StartAppSDK.setTestAdsEnabled(isDebugBuild)
        Log.i(
            StartIoAdsManager.LOG_TAG,
            "event=SDK_INIT_START buildType=${BuildConfig.BUILD_TYPE} versionName=${BuildConfig.VERSION_NAME} versionCode=${BuildConfig.VERSION_CODE} debuggable=$isAppDebuggable packageName=${appContext.packageName} appId=$appId sdkVersion=$sdkVersion testAdsEnabled=$isDebugBuild bannerOnly=true"
        )

        StartAppSDK.initParams(appContext, appId)
            .setReturnAdsEnabled(false)
            .setCallback { onComplete() }
            .init()

        // Enforce banner-only monetization across the entire app.
        StartAppSDK.enableReturnAds(false)
        StartAppAd.disableSplash()
        StartAppAd.disableAutoInterstitial()
        StartAppSDK.setTestAdsEnabled(isDebugBuild)
    }

    override fun createBanner(
        context: Context,
        onReceive: () -> Unit,
        onFail: () -> Unit,
        onImpression: () -> Unit,
        onClick: () -> Unit
    ): StartIoBannerViewHandle {
        val bannerContext = resolveBannerContext(context)
        val hasActivityContext = bannerContext is Activity
        val metrics = bannerContext.resources.displayMetrics
        val widthPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 320f, metrics).toInt()
        val heightPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 50f, metrics).toInt()

        if (!hasActivityContext) {
            Log.w(
                StartIoAdsManager.LOG_TAG,
                "event=BANNER_CONTEXT_WARNING hasActivityContext=false contextClass=${bannerContext.javaClass.simpleName}"
            )
        } else {
            Log.i(
                StartIoAdsManager.LOG_TAG,
                "event=BANNER_CREATE hasActivityContext=true targetPx=${widthPx}x$heightPx testMode=${StartIoAdsManager.isTestModeEnabled()}"
            )
        }

        val closed = AtomicBoolean(false)
        lateinit var banner: Banner

        val handleRenderCrash: (WebView?) -> Unit = { crashedView ->
            if (closed.compareAndSet(false, true)) {
                runOnMain {
                    try {
                        banner.visibility = View.GONE
                        banner.hideBanner()
                    } catch (_: Throwable) {
                    }
                    safeDestroyWebView(crashedView)
                    Log.e(
                        StartIoAdsManager.LOG_TAG,
                        "event=BANNER_RENDER_ERROR category=RENDER_ERROR message=WebView renderer process terminated"
                    )
                    onFail()
                }
            } else {
                runOnMain {
                    safeDestroyWebView(crashedView)
                }
            }
        }

        banner = Banner(bannerContext, object : BannerListener {
            override fun onReceiveAd(adView: View) {
                if (closed.get()) return
                runOnMain {
                    if (closed.get()) return@runOnMain
                    installSafeWebViewClient(banner.getWebView(), handleRenderCrash)
                    installSafeWebViewClient(banner.getTwoPartWebView(), handleRenderCrash)
                    try {
                        banner.visibility = View.VISIBLE
                        banner.showBanner()
                        banner.requestLayout()
                    } catch (t: Throwable) {
                        Log.w(
                            StartIoAdsManager.LOG_TAG,
                            "event=BANNER_SHOW_WARNING message=${t.message ?: t.javaClass.simpleName}"
                        )
                    }
                    val primaryWebView = try { banner.getWebView() } catch (_: Throwable) { null }
                    Log.i(
                        StartIoAdsManager.LOG_TAG,
                        "event=BANNER_LOADED buildType=${BuildConfig.BUILD_TYPE} size=${banner.width}x${banner.height} attached=${banner.isAttachedToWindow} shown=${banner.isShown} visibility=${banner.visibility} webViewAttached=${primaryWebView?.isAttachedToWindow ?: false} testMode=${StartIoAdsManager.isTestModeEnabled()}"
                    )
                    onReceive()
                }
            }

            override fun onFailedToReceiveAd(adView: View?) {
                val reason = try {
                    banner.errorMessage
                } catch (_: Throwable) {
                    null
                }
                val category = StartIoAdsManager.classifyFailureReason(reason)
                Log.w(
                    StartIoAdsManager.LOG_TAG,
                    "event=BANNER_LOAD_FAILED buildType=${BuildConfig.BUILD_TYPE} packageName=${bannerContext.packageName} appId=${StartIoAdsManager.APP_ID} category=$category testMode=${StartIoAdsManager.isTestModeEnabled()} sdkCallbackCompleted=${StartIoAdsManager.isSdkCallbackCompleted()} attached=${banner.isAttachedToWindow} shown=${banner.isShown} size=${banner.width}x${banner.height} message=${reason ?: "none"}"
                )
                runOnMain {
                    if (!closed.get()) {
                        onFail()
                    }
                }
            }

            override fun onImpression(adView: View?) {
                Log.i(
                    StartIoAdsManager.LOG_TAG,
                    "event=BANNER_IMPRESSION testMode=${StartIoAdsManager.isTestModeEnabled()} attached=${banner.isAttachedToWindow} shown=${banner.isShown} size=${banner.width}x${banner.height}"
                )
                runOnMain {
                    if (!closed.get()) {
                        onImpression()
                    }
                }
            }

            override fun onClick(adView: View?) {
                Log.i(
                    StartIoAdsManager.LOG_TAG,
                    "event=BANNER_CLICK testMode=${StartIoAdsManager.isTestModeEnabled()}"
                )
                runOnMain {
                    if (!closed.get()) {
                        onClick()
                    }
                }
            }
        }).apply {
            minimumWidth = widthPx
            minimumHeight = heightPx
            layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
        }

        installSafeWebViewClient(banner.getWebView(), handleRenderCrash)

        return object : StartIoBannerViewHandle {
            override val view: View get() = banner

            override fun load() {
                runOnMain {
                    if (!closed.get()) {
                        Log.i(
                            StartIoAdsManager.LOG_TAG,
                            "event=BANNER_REQUEST buildType=${BuildConfig.BUILD_TYPE} packageName=${bannerContext.packageName} appId=${StartIoAdsManager.APP_ID} sizeDp=320x50 viewPx=${banner.width}x${banner.height} attached=${banner.isAttachedToWindow} shown=${banner.isShown} sdkCallbackCompleted=${StartIoAdsManager.isSdkCallbackCompleted()} testMode=${StartIoAdsManager.isTestModeEnabled()}"
                        )
                        try {
                            banner.loadAd(320, 50)
                        } catch (t: Throwable) {
                            Log.e(
                                StartIoAdsManager.LOG_TAG,
                                "event=BANNER_REQUEST_EXCEPTION message=${t.message ?: t.javaClass.simpleName}",
                                t
                            )
                            onFail()
                        }
                    }
                }
            }

            override fun pause() {
                runOnMain {
                    if (!closed.get()) {
                        try {
                            banner.hideBanner()
                        } catch (t: Throwable) {
                            Log.w(
                                StartIoAdsManager.LOG_TAG,
                                "event=BANNER_PAUSE_WARNING message=${t.message ?: t.javaClass.simpleName}"
                            )
                        }
                    }
                }
            }

            override fun resume() {
                runOnMain {
                    if (!closed.get()) {
                        try {
                            banner.showBanner()
                        } catch (t: Throwable) {
                            Log.w(
                                StartIoAdsManager.LOG_TAG,
                                "event=BANNER_RESUME_WARNING message=${t.message ?: t.javaClass.simpleName}"
                            )
                        }
                    }
                }
            }

            override fun close() {
                if (!closed.compareAndSet(false, true)) return
                runOnMain {
                    try {
                        banner.visibility = View.GONE
                        banner.hideBanner()
                    } catch (_: Throwable) {
                    }
                    val primaryWebView = try { banner.getWebView() } catch (_: Throwable) { null }
                    val twoPartWebView = try { banner.getTwoPartWebView() } catch (_: Throwable) { null }
                    safePauseWebView(primaryWebView)
                    safePauseWebView(twoPartWebView)
                    // Allow BannerStandard.onDetachedFromWindow & OMID AdSession.finish()
                    // to complete cleanly before destroying Chromium WebViews.
                    mainHandler.postDelayed({
                        safeDestroyWebView(primaryWebView)
                        safeDestroyWebView(twoPartWebView)
                    }, 350L)
                }
            }
        }
    }

    private fun installSafeWebViewClient(
        webView: WebView?,
        onRenderCrash: (WebView?) -> Unit
    ) {
        if (webView == null || destroyedWebViews.contains(webView)) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                val existing = webView.webViewClient
                if (existing !is SafeBannerWebViewClient && existing !== TeardownWebViewClient) {
                    webView.webViewClient = SafeBannerWebViewClient(existing, onRenderCrash)
                }
            }
        } catch (t: Throwable) {
            Log.w(
                StartIoAdsManager.LOG_TAG,
                "event=WEBVIEW_CLIENT_WRAP_WARNING message=${t.message ?: t.javaClass.simpleName}"
            )
        }
    }

    private fun safePauseWebView(webView: WebView?) {
        if (webView == null || destroyedWebViews.contains(webView)) return
        try {
            webView.stopLoading()
            webView.onPause()
            webView.webViewClient = TeardownWebViewClient
            webView.webChromeClient = null
        } catch (_: Throwable) {
        }
    }

    private fun safeDestroyWebView(webView: WebView?) {
        if (webView == null || !destroyedWebViews.add(webView)) return
        try {
            webView.stopLoading()
            webView.onPause()
            webView.webViewClient = TeardownWebViewClient
            webView.webChromeClient = null
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.clearHistory()
            webView.destroy()
        } catch (_: Throwable) {
        }
    }
}

object StartIoAdsManager {
    const val LOG_TAG = "AmarHishab-StartIO"
    const val LOG_INIT = LOG_TAG
    const val LOG_REQUEST = LOG_TAG
    const val LOG_LOAD = LOG_TAG
    const val LOG_IMPRESSION = LOG_TAG
    const val LOG_CLICK = LOG_TAG
    const val LOG_ERROR = LOG_TAG

    const val APP_ID = "211226167"

    private val initialized = AtomicBoolean(false)
    private val sdkCallbackCompletedState = MutableStateFlow(false)

    val sdkCallbackCompletedFlow: StateFlow<Boolean> = sdkCallbackCompletedState.asStateFlow()

    @Volatile
    private var sdkCallbackCompleted = false

    @Volatile
    private var testModeEnabled: Boolean = BuildConfig.DEBUG

    @Volatile
    private var gateway: StartIoGateway = RealStartIoGateway()

    fun isInitialized(): Boolean = initialized.get()

    fun isSdkCallbackCompleted(): Boolean = sdkCallbackCompleted

    fun isTestModeEnabled(): Boolean = testModeEnabled

    internal fun classifyFailureReason(errorMessage: String?): StartIoFailureCategory {
        val msg = errorMessage?.lowercase().orEmpty()
        return when {
            msg.contains("no fill") ||
                msg.contains("empty") ||
                msg.contains("no ad") ||
                msg.contains("ad rules") ||
                msg.contains("204") -> StartIoFailureCategory.NO_FILL

            msg.contains("network") ||
                msg.contains("timeout") ||
                msg.contains("connect") ||
                msg.contains("host") ||
                msg.contains("internet") ||
                msg.contains("ssl") -> StartIoFailureCategory.NETWORK_ERROR

            msg.contains("not enough room") ||
                msg.contains("size") ||
                msg.contains("webview") ||
                msg.contains("render") -> StartIoFailureCategory.RENDER_ERROR

            else -> StartIoFailureCategory.SDK_ERROR
        }
    }

    fun initialize(context: Context, isDebugBuild: Boolean = BuildConfig.DEBUG) {
        if (!initialized.compareAndSet(false, true)) {
            return
        }
        testModeEnabled = isDebugBuild
        val initStartElapsedMs = SystemClock.elapsedRealtime()
        try {
            val appContext = context.applicationContext ?: context
            gateway.initializeSdk(appContext, APP_ID, isDebugBuild) {
                sdkCallbackCompleted = true
                sdkCallbackCompletedState.value = true
                val elapsedMs = (SystemClock.elapsedRealtime() - initStartElapsedMs).coerceAtLeast(0L)
                Log.i(
                    LOG_TAG,
                    "event=SDK_INIT_COMPLETE appId=$APP_ID testMode=$testModeEnabled elapsedMs=$elapsedMs"
                )
            }
        } catch (t: Throwable) {
            initialized.set(false)
            sdkCallbackCompleted = false
            sdkCallbackCompletedState.value = false
            Log.e(
                LOG_TAG,
                "event=SDK_INIT_FAILED appId=$APP_ID testMode=$testModeEnabled message=${t.message ?: t.javaClass.simpleName}",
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

    internal fun getGateway(): StartIoGateway = gateway

    @VisibleForTesting
    fun setGatewayForTesting(customGateway: StartIoGateway) {
        gateway = customGateway
    }

    @VisibleForTesting
    fun resetForTesting(resetInitialized: Boolean = true) {
        gateway = RealStartIoGateway()
        if (resetInitialized) {
            initialized.set(false)
            sdkCallbackCompleted = false
            sdkCallbackCompletedState.value = false
            testModeEnabled = BuildConfig.DEBUG
        }
    }
}
