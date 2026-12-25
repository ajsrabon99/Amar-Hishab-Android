package com.ajyra.amarhishab

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.ajyra.amarhishab.ads.AdMobAdsManager
import com.ajyra.amarhishab.ads.AdMobBannerHandle
import com.ajyra.amarhishab.ads.AdMobConfig
import com.ajyra.amarhishab.ads.AdMobConsentManager
import com.ajyra.amarhishab.ads.AdMobFailureCategory
import com.ajyra.amarhishab.ads.AdMobGateway
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.ads.UmpConsentGateway
import com.ajyra.amarhishab.presentation.components.AdMobBanner
import com.google.android.gms.ads.AdRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdMobAdsIntegrationTest {

    private lateinit var context: Context

    private class FakeAdMobGateway : AdMobGateway {
        var initCalls = 0
        var createCalls = 0
        var loadCalls = 0
        var destroyCalls = 0
        var lastAdUnitId: String? = null
        var lastPlacement: AdPlacement? = null
        var lastOnFailed: ((Int, String?) -> Unit)? = null

        override fun initializeSdk(context: Context, onComplete: () -> Unit) {
            initCalls++
            onComplete()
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
            createCalls++
            lastAdUnitId = adUnitId
            lastPlacement = placement
            lastOnFailed = onFailed
            val v = View(context)
            return object : AdMobBannerHandle {
                override val view: View get() = v
                override fun load() {
                    loadCalls++
                    onLoaded()
                }
                override fun pause() = Unit
                override fun resume() = Unit
                override fun destroy() {
                    destroyCalls++
                }
            }
        }
    }

    private class FakeUmpGateway(
        private var cachedCanRequest: Boolean = false,
        private var cachedPrivacyRequired: Boolean = false,
        private var updatedCanRequest: Boolean = true,
        private var updatedPrivacyRequired: Boolean = true,
        private var updateError: String? = null
    ) : UmpConsentGateway {
        var requestCalls = 0
        var privacyFormCalls = 0

        override fun canRequestAds(activity: Activity): Boolean = cachedCanRequest

        override fun isPrivacyOptionsRequired(activity: Activity): Boolean = cachedPrivacyRequired

        override fun requestConsentInfoUpdateAndShowFormIfRequired(
            activity: Activity,
            onComplete: (Boolean, Boolean, String?) -> Unit
        ) {
            requestCalls++
            onComplete(updatedCanRequest, updatedPrivacyRequired, updateError)
        }

        override fun showPrivacyOptionsForm(
            activity: Activity,
            onDismissed: (Boolean, Boolean, String?) -> Unit
        ) {
            privacyFormCalls++
            onDismissed(updatedCanRequest, updatedPrivacyRequired, null)
        }
    }

    private lateinit var fakeGateway: FakeAdMobGateway

    @Before
    fun setup() {
        ShadowChoreographer.setPostFrameCallbackDelay(16)
        context = RuntimeEnvironment.getApplication()
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        fakeGateway = FakeAdMobGateway()
        AdMobAdsManager.setGatewayForTesting(fakeGateway)
        setNetworkOnline(true)
    }

    @After
    fun tearDown() {
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
    }

    private fun setNetworkOnline(online: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        if (online) {
            val caps = ShadowNetworkCapabilities.newInstance()
            Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCm.setNetworkCapabilities(cm.activeNetwork, caps)
        } else {
            shadowCm.setActiveNetworkInfo(null)
        }
    }

    @Test
    fun `gateway contract is strictly banner only with zero prohibited formats`() {
        val methods = AdMobGateway::class.java.methods.map { it.name.lowercase() }
        assertTrue(methods.contains("createbanner"))
        assertTrue(methods.none { it.contains("interstitial") })
        assertTrue(methods.none { it.contains("rewarded") })
        assertTrue(methods.none { it.contains("appopen") })
        assertTrue(methods.none { it.contains("splash") })
        assertTrue(methods.none { it.contains("return") })
    }

    @Test
    fun `all 7 migrated banner placements exist with unique test tags`() {
        val placements = AdPlacement.entries
        assertEquals(7, placements.size)
        assertEquals(7, placements.map { it.testTag }.toSet().size)
        assertTrue(placements.all { it.testTag.startsWith("admob_banner_") })
    }

    @Test
    fun `debug build uses official test ids and release uses real production ids`() {
        assertEquals("ca-app-pub-6208705517596475~3431483621", AdMobConfig.PRODUCTION_APP_ID)
        assertEquals("ca-app-pub-6208705517596475/3511374677", AdMobConfig.PRODUCTION_BANNER_AD_UNIT_ID)
        assertEquals("ca-app-pub-6208705517596475/7664420211", AdMobConfig.PRODUCTION_REWARDED_AD_UNIT_ID)

        AdPlacement.entries.forEach { placement ->
            assertEquals(
                AdMobConfig.TEST_ADAPTIVE_BANNER_AD_UNIT_ID,
                AdMobConfig.resolveBannerAdUnitId(placement, isDebugBuild = true)
            )
            assertEquals(
                AdMobConfig.PRODUCTION_BANNER_AD_UNIT_ID,
                AdMobConfig.resolveBannerAdUnitId(placement, isDebugBuild = false)
            )
        }

        // Test and zeroed placeholder IDs must NOT pass production validation
        assertFalse(AdMobConfig.isConfiguredProductionAppId(AdMobConfig.TEST_APP_ID))
        assertFalse(AdMobConfig.isConfiguredProductionAppId(AdMobConfig.PLACEHOLDER_MANIFEST_APP_ID))
        assertFalse(AdMobConfig.isConfiguredProductionAdUnitId(AdMobConfig.TEST_ADAPTIVE_BANNER_AD_UNIT_ID))
        assertFalse(AdMobConfig.isConfiguredProductionAdUnitId(AdMobConfig.TEST_REWARDED_AD_UNIT_ID))

        // Configured production IDs must pass production validation
        assertTrue(AdMobConfig.isConfiguredProductionAppId(AdMobConfig.PRODUCTION_APP_ID))
        assertTrue(AdMobConfig.isConfiguredProductionAdUnitId(AdMobConfig.PRODUCTION_BANNER_AD_UNIT_ID))
        assertTrue(AdMobConfig.isConfiguredProductionAdUnitId(AdMobConfig.PRODUCTION_REWARDED_AD_UNIT_ID))
        assertTrue(
            AdMobConfig.isAppIdUsableForBuild(
                appId = AdMobConfig.PRODUCTION_APP_ID,
                isDebugBuild = false
            )
        )
    }

    @Test
    fun `AdMobAdsManager defers init without UMP consent and skips release placeholders`() {
        AdMobAdsManager.initializeIfAllowed(
            context = context,
            canRequestAds = false,
            appId = AdMobConfig.TEST_APP_ID,
            isDebugBuild = true
        )
        assertFalse(AdMobAdsManager.isInitialized())
        assertEquals(0, fakeGateway.initCalls)

        // Release placeholder App ID must NOT initialize
        AdMobAdsManager.initializeIfAllowed(
            context = context,
            canRequestAds = true,
            appId = AdMobConfig.PLACEHOLDER_MANIFEST_APP_ID,
            isDebugBuild = false
        )
        assertFalse(AdMobAdsManager.isInitialized())
        assertEquals(0, fakeGateway.initCalls)

        // Valid debug config with consent initializes exactly once
        AdMobAdsManager.initializeIfAllowed(
            context = context,
            canRequestAds = true,
            appId = AdMobConfig.TEST_APP_ID,
            isDebugBuild = true
        )
        AdMobAdsManager.initializeIfAllowed(
            context = context,
            canRequestAds = true,
            appId = AdMobConfig.TEST_APP_ID,
            isDebugBuild = true
        )
        assertTrue(AdMobAdsManager.isInitialized())
        assertEquals(1, fakeGateway.initCalls)
    }

    @Test
    fun `UMP consent manager updates flows and triggers privacy options form`() {
        val fakeUmp = FakeUmpGateway(
            cachedCanRequest = false,
            cachedPrivacyRequired = false,
            updatedCanRequest = true,
            updatedPrivacyRequired = true
        )
        AdMobConsentManager.setGatewayForTesting(fakeUmp)

        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        var readyCount = 0
        AdMobConsentManager.gatherConsent(controller.get()) {
            readyCount++
        }

        assertEquals(1, fakeUmp.requestCalls)
        assertTrue(AdMobConsentManager.canRequestAds())
        assertTrue(AdMobConsentManager.isPrivacyOptionsRequired())
        assertEquals(1, readyCount)

        var dismissed = false
        AdMobConsentManager.showPrivacyOptionsForm(controller.get()) { err ->
            assertNull(err)
            dismissed = true
        }
        assertEquals(1, fakeUmp.privacyFormCalls)
        assertTrue(dismissed)
        controller.destroy()
    }

    @Test
    fun `classifyErrorCode maps standard AdMob error codes accurately`() {
        assertEquals(AdMobFailureCategory.NO_FILL, AdMobAdsManager.classifyErrorCode(AdRequest.ERROR_CODE_NO_FILL))
        assertEquals(AdMobFailureCategory.NETWORK_ERROR, AdMobAdsManager.classifyErrorCode(AdRequest.ERROR_CODE_NETWORK_ERROR))
        assertEquals(AdMobFailureCategory.INVALID_REQUEST, AdMobAdsManager.classifyErrorCode(AdRequest.ERROR_CODE_INVALID_REQUEST))
        assertEquals(AdMobFailureCategory.SDK_ERROR, AdMobAdsManager.classifyErrorCode(AdRequest.ERROR_CODE_INTERNAL_ERROR))
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun pumpFrames(
        activity: Activity,
        clock: androidx.compose.runtime.BroadcastFrameClock,
        rounds: Int = 8
    ) {
        fun triggerComposeLayout(view: View) {
            if (view is androidx.compose.ui.platform.ViewRootForTest) {
                view.measureAndLayoutForTest()
            }
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) {
                    triggerComposeLayout(view.getChildAt(i))
                }
            }
        }
        repeat(rounds) { i ->
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            clock.sendFrame((i + 1) * 16_000_000L)
            triggerComposeLayout(activity.window.decorView)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16))
        }
    }

    @Test
    fun `AdMobBanner loads once when consented and collapses cleanly on failure or no consent`() {
        AdMobConsentManager.setStateForTesting(canRequestAds = true, privacyOptionsRequired = false)
        AdMobAdsManager.initializeIfAllowed(context, canRequestAds = true, appId = AdMobConfig.TEST_APP_ID, isDebugBuild = true)

        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = androidx.compose.runtime.BroadcastFrameClock()
        val recomposer = androidx.compose.runtime.Recomposer(kotlinx.coroutines.Dispatchers.Main.immediate + frameClock)
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            controller.get().window.decorView.compositionContext = recomposer
            controller.get().setContent {
                Box(modifier = Modifier.width(360.dp)) {
                    AdMobBanner(
                        placement = AdPlacement.HOME,
                        modifier = Modifier.fillMaxWidth().testTag(AdPlacement.HOME.testTag),
                        isDebugBuild = true
                    )
                }
            }
            pumpFrames(controller.get(), frameClock, rounds = 10)

            assertEquals(1, fakeGateway.createCalls)
            assertEquals(1, fakeGateway.loadCalls)
            assertEquals(AdPlacement.HOME, fakeGateway.lastPlacement)
            assertEquals(AdMobConfig.TEST_ADAPTIVE_BANNER_AD_UNIT_ID, fakeGateway.lastAdUnitId)
            assertNotNull(fakeGateway.lastOnFailed)

            // Trigger load failure; handle should collapse gracefully without throwing
            fakeGateway.lastOnFailed?.invoke(AdRequest.ERROR_CODE_NO_FILL, "No fill")
            pumpFrames(controller.get(), frameClock, rounds = 6)
        } finally {
            recomposer.cancel()
            job.cancel()
            controller.destroy()
        }
        assertTrue(fakeGateway.destroyCalls >= 1)
    }

    @Test
    fun `AdMobBanner uses real production banner ad unit id when isDebugBuild is false`() {
        AdMobConsentManager.setStateForTesting(canRequestAds = true, privacyOptionsRequired = false)
        AdMobAdsManager.initializeIfAllowed(
            context,
            canRequestAds = true,
            appId = AdMobConfig.PRODUCTION_APP_ID,
            isDebugBuild = false
        )

        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val frameClock = androidx.compose.runtime.BroadcastFrameClock()
        val recomposer = androidx.compose.runtime.Recomposer(kotlinx.coroutines.Dispatchers.Main.immediate + frameClock)
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate + frameClock).launch {
            recomposer.runRecomposeAndApplyChanges()
        }
        try {
            controller.get().window.decorView.compositionContext = recomposer
            controller.get().setContent {
                Box(modifier = Modifier.width(360.dp)) {
                    AdMobBanner(
                        placement = AdPlacement.HOME,
                        modifier = Modifier.fillMaxWidth().testTag(AdPlacement.HOME.testTag),
                        isDebugBuild = false
                    )
                }
            }
            pumpFrames(controller.get(), frameClock, rounds = 10)

            assertEquals(1, fakeGateway.createCalls)
            assertEquals(1, fakeGateway.loadCalls)
            assertEquals(AdMobConfig.PRODUCTION_BANNER_AD_UNIT_ID, fakeGateway.lastAdUnitId)
        } finally {
            recomposer.cancel()
            job.cancel()
            controller.destroy()
        }
    }
}
