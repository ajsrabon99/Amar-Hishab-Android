package com.ajyra.amarhishab.ads

import com.ajyra.amarhishab.BuildConfig

/**
 * Exact banner ad placements preserved 1:1.
 */
enum class AdPlacement(val testTag: String) {
    HOME("admob_banner_home"),
    TRANSACTIONS("admob_banner_transactions"),
    REPORTS("admob_banner_reports"),
    SAVINGS_GOALS("admob_banner_savings_goals"),
    ACCOUNT("admob_banner_account"),
    PROFILE("admob_banner_profile"),
    IMPORT_DATA("admob_banner_import_data")
}

/**
 * Strictly restricted voluntary, opt-in Rewarded Ad placements.
 * Rewarded Ads are prohibited anywhere else in the application.
 *
 * Neither placement may gate normal financial operations or reward cash/balance.
 */
enum class RewardedPlacement(val testTag: String) {
    SAVINGS_GOAL_SAVE_MONEY("rewarded_opt_in_savings_goal"),
    BACKUP_RESTORE("rewarded_opt_in_backup_restore")
}

/**
 * Centralized Google AdMob configuration for Amar Hishab.
 *
 * Allowed ad formats ONLY:
 * - Adaptive Banner Ads (7 existing placements)
 * - Voluntary, opt-in Rewarded Ads (2 strictly scoped non-monetary contexts)
 *
 * Prohibited: interstitial, app open, rewarded interstitial, splash, or return ads.
 *
 * Official Google test IDs are used strictly when `BuildConfig.DEBUG == true`.
 * Production IDs are used strictly when `BuildConfig.DEBUG == false`.
 */
object AdMobConfig {
    const val PLACEHOLDER_MANIFEST_APP_ID = "ca-app-pub-0000000000000000~0000000000"

    // Real Production AdMob Credentials (used ONLY when BuildConfig.DEBUG == false).
    const val PRODUCTION_APP_ID = "ca-app-pub-6208705517596475~3431483621"
    const val PRODUCTION_BANNER_AD_UNIT_ID = "ca-app-pub-6208705517596475/3511374677"
    const val PRODUCTION_REWARDED_AD_UNIT_ID = "ca-app-pub-6208705517596475/7664420211"

    // Official Google AdMob Test IDs (used ONLY in debug/development builds).
    const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val TEST_ADAPTIVE_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/9214589741"
    const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    // All 7 existing Banner placements share the configured production Banner Ad Unit ID.
    val PRODUCTION_BANNER_AD_UNIT_IDS: Map<AdPlacement, String> = mapOf(
        AdPlacement.HOME to PRODUCTION_BANNER_AD_UNIT_ID,
        AdPlacement.TRANSACTIONS to PRODUCTION_BANNER_AD_UNIT_ID,
        AdPlacement.REPORTS to PRODUCTION_BANNER_AD_UNIT_ID,
        AdPlacement.SAVINGS_GOALS to PRODUCTION_BANNER_AD_UNIT_ID,
        AdPlacement.ACCOUNT to PRODUCTION_BANNER_AD_UNIT_ID,
        AdPlacement.PROFILE to PRODUCTION_BANNER_AD_UNIT_ID,
        AdPlacement.IMPORT_DATA to PRODUCTION_BANNER_AD_UNIT_ID
    )

    // Strictly limited to the two approved opt-in Rewarded Ad placements.
    val PRODUCTION_REWARDED_AD_UNIT_IDS: Map<RewardedPlacement, String> = mapOf(
        RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY to PRODUCTION_REWARDED_AD_UNIT_ID,
        RewardedPlacement.BACKUP_RESTORE to PRODUCTION_REWARDED_AD_UNIT_ID
    )

    private val APP_ID_REGEX = Regex("^ca-app-pub-\\d{16}~\\d{10}$")
    private val AD_UNIT_ID_REGEX = Regex("^ca-app-pub-\\d{16}/\\d{10}$")

    fun isConfiguredProductionAppId(appId: String): Boolean {
        val trimmed = appId.trim()
        return APP_ID_REGEX.matches(trimmed) &&
            trimmed != TEST_APP_ID &&
            trimmed != PLACEHOLDER_MANIFEST_APP_ID
    }

    fun isConfiguredProductionAdUnitId(adUnitId: String): Boolean {
        val trimmed = adUnitId.trim()
        return AD_UNIT_ID_REGEX.matches(trimmed) &&
            trimmed != TEST_ADAPTIVE_BANNER_AD_UNIT_ID &&
            trimmed != TEST_REWARDED_AD_UNIT_ID &&
            !trimmed.startsWith("ca-app-pub-0000000000000000/")
    }

    fun isAppIdUsableForBuild(
        appId: String = BuildConfig.ADMOB_APP_ID,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ): Boolean {
        return if (isDebugBuild) {
            APP_ID_REGEX.matches(appId.trim())
        } else {
            isConfiguredProductionAppId(appId)
        }
    }

    /**
     * Resolves the banner ad unit ID for the given [placement].
     * - Debug builds always receive Google's official Adaptive Banner test unit ID.
     * - Release builds receive ONLY a validated, non-test production unit ID.
     */
    fun resolveBannerAdUnitId(
        placement: AdPlacement,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        productionUnitIds: Map<AdPlacement, String> = PRODUCTION_BANNER_AD_UNIT_IDS
    ): String? {
        if (isDebugBuild) {
            return TEST_ADAPTIVE_BANNER_AD_UNIT_ID
        }
        val configured = productionUnitIds[placement]?.trim().orEmpty()
        return if (isConfiguredProductionAdUnitId(configured)) configured else null
    }

    /**
     * Resolves the rewarded ad unit ID for one of the two approved opt-in placements.
     * - Debug builds always receive Google's official Rewarded test unit ID.
     * - Release builds receive ONLY a validated, non-test production unit ID.
     */
    fun resolveRewardedAdUnitId(
        placement: RewardedPlacement,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        productionUnitIds: Map<RewardedPlacement, String> = PRODUCTION_REWARDED_AD_UNIT_IDS
    ): String? {
        if (isDebugBuild) {
            return TEST_REWARDED_AD_UNIT_ID
        }
        val configured = productionUnitIds[placement]?.trim().orEmpty()
        return if (isConfiguredProductionAdUnitId(configured)) configured else null
    }
}
