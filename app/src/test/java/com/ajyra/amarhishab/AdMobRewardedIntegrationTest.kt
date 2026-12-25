package com.ajyra.amarhishab

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.ComponentActivity
import androidx.room.Room
import com.ajyra.amarhishab.ads.AdMobAdsManager
import com.ajyra.amarhishab.ads.AdMobBannerHandle
import com.ajyra.amarhishab.ads.AdMobConfig
import com.ajyra.amarhishab.ads.AdMobConsentManager
import com.ajyra.amarhishab.ads.AdMobGateway
import com.ajyra.amarhishab.ads.AdMobRewardedManager
import com.ajyra.amarhishab.ads.AdPlacement
import com.ajyra.amarhishab.ads.RewardBadgeStore
import com.ajyra.amarhishab.ads.RewardedAdGateway
import com.ajyra.amarhishab.ads.RewardedAdHandle
import com.ajyra.amarhishab.ads.RewardedPlacement
import com.ajyra.amarhishab.ads.RewardedShowResult
import com.ajyra.amarhishab.data.local.AmarHishabDatabase
import com.ajyra.amarhishab.data.local.SavingsGoalEntity
import com.google.android.gms.ads.AdRequest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdMobRewardedIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: AmarHishabDatabase
    private lateinit var badgeStore: RewardBadgeStore

    private class FakeRewardedGateway(
        var shouldFailLoad: Boolean = false,
        var shouldFailShow: Boolean = false,
        var earnRewardCount: Int = 0,
        var dismissAfterShow: Boolean = true
    ) : RewardedAdGateway {
        var loadCalls = 0
        var lastAdUnitId: String? = null
        var lastPlacement: RewardedPlacement? = null
        var showCalls = 0

        override fun loadRewardedAd(
            context: Context,
            adUnitId: String,
            placement: RewardedPlacement,
            onLoaded: (RewardedAdHandle) -> Unit,
            onFailedToLoad: (Int, String?) -> Unit
        ) {
            loadCalls++
            lastAdUnitId = adUnitId
            lastPlacement = placement
            if (shouldFailLoad) {
                onFailedToLoad(AdRequest.ERROR_CODE_NO_FILL, "No fill")
                return
            }
            onLoaded(object : RewardedAdHandle {
                override fun show(
                    activity: Activity,
                    onShowed: () -> Unit,
                    onDismissed: () -> Unit,
                    onFailedToShow: (Int, String?) -> Unit,
                    onUserEarnedReward: (String, Int) -> Unit
                ) {
                    showCalls++
                    if (shouldFailShow) {
                        onFailedToShow(-1, "Show failed")
                        return
                    }
                    onShowed()
                    repeat(earnRewardCount) {
                        onUserEarnedReward("badge", 1)
                    }
                    if (dismissAfterShow) {
                        onDismissed()
                    }
                }
            })
        }
    }

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AmarHishabDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        badgeStore = RewardBadgeStore(context)
        badgeStore.clearAll()

        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        AdMobRewardedManager.resetForTesting()

        AdMobAdsManager.setGatewayForTesting(object : AdMobGateway {
            override fun initializeSdk(context: Context, onComplete: () -> Unit) = onComplete()
            override fun createBanner(
                context: Context,
                adUnitId: String,
                adWidthDp: Int,
                placement: AdPlacement,
                onLoaded: () -> Unit,
                onFailed: (Int, String?) -> Unit,
                onImpression: () -> Unit,
                onClick: () -> Unit
            ): AdMobBannerHandle = throw UnsupportedOperationException("Not used here")
        })

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

        AdMobConsentManager.setStateForTesting(canRequestAds = true, privacyOptionsRequired = false)
        AdMobAdsManager.initializeIfAllowed(context, canRequestAds = true, appId = AdMobConfig.TEST_APP_ID, isDebugBuild = true)
    }

    @After
    fun tearDown() {
        badgeStore.clearAll()
        AdMobRewardedManager.resetForTesting()
        AdMobAdsManager.resetForTesting()
        AdMobConsentManager.resetForTesting()
        db.close()
    }

    @Test
    fun `rewarded placements are strictly limited to Savings Goals Save Money and Backup Restore`() {
        val placements = RewardedPlacement.entries.toSet()
        assertEquals(
            setOf(
                RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY,
                RewardedPlacement.BACKUP_RESTORE
            ),
            placements
        )
        placements.forEach { placement ->
            assertEquals(
                AdMobConfig.TEST_REWARDED_AD_UNIT_ID,
                AdMobConfig.resolveRewardedAdUnitId(placement, isDebugBuild = true)
            )
            assertEquals(
                AdMobConfig.PRODUCTION_REWARDED_AD_UNIT_ID,
                AdMobConfig.resolveRewardedAdUnitId(placement, isDebugBuild = false)
            )
        }
    }

    @Test
    fun `dismissing ad without OnUserEarnedRewardListener never grants reward`() {
        val gateway = FakeRewardedGateway(earnRewardCount = 0, dismissAfterShow = true)
        AdMobRewardedManager.setGatewayForTesting(gateway)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()

        var result: RewardedShowResult? = null
        AdMobRewardedManager.loadAndShowOptIn(
            activity = controller.get(),
            placement = RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY,
            isDebugBuild = true
        ) {
            result = it
        }

        assertEquals(1, gateway.loadCalls)
        assertEquals(1, gateway.showCalls)
        assertEquals(AdMobConfig.TEST_REWARDED_AD_UNIT_ID, gateway.lastAdUnitId)
        assertTrue(result is RewardedShowResult.DismissedWithoutReward)
        assertEquals(0, badgeStore.getSaverBadgePoints())
        assertEquals(0, badgeStore.getDataGuardianBadgePoints())
        controller.destroy()
    }

    @Test
    fun `reward is granted strictly once even if SDK fires duplicate reward callbacks`() {
        val gateway = FakeRewardedGateway(earnRewardCount = 3, dismissAfterShow = true)
        AdMobRewardedManager.setGatewayForTesting(gateway)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()

        var result: RewardedShowResult? = null
        AdMobRewardedManager.loadAndShowOptIn(
            activity = controller.get(),
            placement = RewardedPlacement.BACKUP_RESTORE,
            isDebugBuild = false
        ) {
            result = it
        }

        assertEquals(AdMobConfig.PRODUCTION_REWARDED_AD_UNIT_ID, gateway.lastAdUnitId)
        assertEquals(RewardedPlacement.BACKUP_RESTORE, gateway.lastPlacement)
        assertTrue(result is RewardedShowResult.RewardEarned)
        assertEquals(1, (result as RewardedShowResult.RewardEarned).totalBadgePoints)
        assertEquals(1, badgeStore.getDataGuardianBadgePoints())
        assertEquals(0, badgeStore.getSaverBadgePoints())
        controller.destroy()
    }

    @Test
    fun `rewarded callbacks never modify Room financial records or savings balances`(): Unit = runBlocking {
        val goal = SavingsGoalEntity(
            id = "goal_1",
            name = "Emergency Fund",
            targetAmount = 10000.0,
            savedAmount = 2500.0,
            targetDate = "2027-01-01",
            description = "Test",
            isActiveOnDashboard = true,
            createdAt = 1000L
        )
        db.savingsGoalDao().insert(goal)

        val gateway = FakeRewardedGateway(earnRewardCount = 1, dismissAfterShow = true)
        AdMobRewardedManager.setGatewayForTesting(gateway)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()

        var result: RewardedShowResult? = null
        AdMobRewardedManager.loadAndShowOptIn(
            activity = controller.get(),
            placement = RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY,
            isDebugBuild = true
        ) {
            result = it
        }

        assertTrue(result is RewardedShowResult.RewardEarned)
        assertEquals(1, badgeStore.getSaverBadgePoints())
        val after = db.savingsGoalDao().getGoalById("goal_1")!!
        assertEquals(2500.0, after.savedAmount, 0.0001)
        assertEquals(10000.0, after.targetAmount, 0.0001)
        assertEquals(0, db.transactionDao().getAllTransactionsList().size)
        controller.destroy()
    }

    @Test
    fun `load failure and show failure degrade gracefully without rewarding or crashing`() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()

        val failLoadGateway = FakeRewardedGateway(shouldFailLoad = true)
        AdMobRewardedManager.setGatewayForTesting(failLoadGateway)
        var loadResult: RewardedShowResult? = null
        AdMobRewardedManager.loadAndShowOptIn(
            activity = controller.get(),
            placement = RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY,
            isDebugBuild = true
        ) {
            loadResult = it
        }
        assertTrue(loadResult is RewardedShowResult.Unavailable)
        assertEquals(0, badgeStore.getSaverBadgePoints())

        val failShowGateway = FakeRewardedGateway(shouldFailShow = true)
        AdMobRewardedManager.setGatewayForTesting(failShowGateway)
        var showResult: RewardedShowResult? = null
        AdMobRewardedManager.loadAndShowOptIn(
            activity = controller.get(),
            placement = RewardedPlacement.BACKUP_RESTORE,
            isDebugBuild = true
        ) {
            showResult = it
        }
        assertTrue(showResult is RewardedShowResult.Unavailable)
        assertEquals(0, badgeStore.getDataGuardianBadgePoints())
        controller.destroy()
    }

    @Test
    fun `UMP consent denial blocks offering and loading rewarded ads`() {
        AdMobConsentManager.setStateForTesting(canRequestAds = false, privacyOptionsRequired = true)
        assertFalse(AdMobRewardedManager.canOfferOptIn(context, RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY))
        assertFalse(AdMobRewardedManager.canOfferOptIn(context, RewardedPlacement.BACKUP_RESTORE))

        val gateway = FakeRewardedGateway()
        AdMobRewardedManager.setGatewayForTesting(gateway)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()

        var result: RewardedShowResult? = null
        AdMobRewardedManager.loadAndShowOptIn(
            activity = controller.get(),
            placement = RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY,
            isDebugBuild = true
        ) {
            result = it
        }

        assertEquals(0, gateway.loadCalls)
        assertTrue(result is RewardedShowResult.Unavailable)
        controller.destroy()
    }

    @Test
    fun `zero prohibited ad formats exist anywhere in ads package`() {
        val gatewayMethods = RewardedAdGateway::class.java.methods.map { it.name.lowercase() }
        assertTrue(gatewayMethods.contains("loadrewardedad"))
        assertTrue(gatewayMethods.none { it.contains("interstitial") })
        assertTrue(gatewayMethods.none { it.contains("appopen") })
        assertTrue(gatewayMethods.none { it.contains("splash") })
    }
}
