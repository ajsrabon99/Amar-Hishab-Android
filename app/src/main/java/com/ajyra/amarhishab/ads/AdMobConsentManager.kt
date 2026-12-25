package com.ajyra.amarhishab.ads

import android.app.Activity
import android.os.Build
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

interface UmpConsentGateway {
    fun canRequestAds(activity: Activity): Boolean
    fun isPrivacyOptionsRequired(activity: Activity): Boolean
    fun requestConsentInfoUpdateAndShowFormIfRequired(
        activity: Activity,
        onComplete: (canRequestAds: Boolean, privacyOptionsRequired: Boolean, errorMessage: String?) -> Unit
    )
    fun showPrivacyOptionsForm(
        activity: Activity,
        onDismissed: (canRequestAds: Boolean, privacyOptionsRequired: Boolean, errorMessage: String?) -> Unit
    )
}

private class RealUmpConsentGateway : UmpConsentGateway {

    private fun isRobolectricRuntime(): Boolean {
        return "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    }

    override fun canRequestAds(activity: Activity): Boolean {
        if (isRobolectricRuntime()) return false
        return try {
            UserMessagingPlatform.getConsentInformation(activity).canRequestAds()
        } catch (_: Throwable) {
            false
        }
    }

    override fun isPrivacyOptionsRequired(activity: Activity): Boolean {
        if (isRobolectricRuntime()) return false
        return try {
            val status = UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus
            status == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        } catch (_: Throwable) {
            false
        }
    }

    override fun requestConsentInfoUpdateAndShowFormIfRequired(
        activity: Activity,
        onComplete: (canRequestAds: Boolean, privacyOptionsRequired: Boolean, errorMessage: String?) -> Unit
    ) {
        if (isRobolectricRuntime()) {
            onComplete(false, false, "Skipped in Robolectric runtime")
            return
        }
        try {
            val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
            val params = ConsentRequestParameters.Builder().build()

            consentInformation.requestConsentInfoUpdate(
                activity,
                params,
                {
                    if (activity.isFinishing || activity.isDestroyed) {
                        onComplete(
                            consentInformation.canRequestAds(),
                            consentInformation.privacyOptionsRequirementStatus ==
                                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED,
                            null
                        )
                        return@requestConsentInfoUpdate
                    }
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        onComplete(
                            consentInformation.canRequestAds(),
                            consentInformation.privacyOptionsRequirementStatus ==
                                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED,
                            formError?.message
                        )
                    }
                },
                { requestConsentError ->
                    // Fall back to cached consent status from a previous session if available.
                    onComplete(
                        consentInformation.canRequestAds(),
                        consentInformation.privacyOptionsRequirementStatus ==
                            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED,
                        requestConsentError.message
                    )
                }
            )
        } catch (t: Throwable) {
            onComplete(false, false, t.message ?: t.javaClass.simpleName)
        }
    }

    override fun showPrivacyOptionsForm(
        activity: Activity,
        onDismissed: (canRequestAds: Boolean, privacyOptionsRequired: Boolean, errorMessage: String?) -> Unit
    ) {
        if (isRobolectricRuntime()) {
            onDismissed(false, false, "Skipped in Robolectric runtime")
            return
        }
        try {
            val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                onDismissed(
                    consentInformation.canRequestAds(),
                    consentInformation.privacyOptionsRequirementStatus ==
                        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED,
                    formError?.message
                )
            }
        } catch (t: Throwable) {
            onDismissed(false, false, t.message ?: t.javaClass.simpleName)
        }
    }
}

/**
 * Manages Google User Messaging Platform (UMP) consent gathering and privacy options.
 * Gates AdMob initialization and ad loading so ads are only requested when UMP permits.
 */
object AdMobConsentManager {
    const val LOG_TAG = "AmarHishab-UMP"

    private val isRequestInFlight = AtomicBoolean(false)
    private val canRequestAdsState = MutableStateFlow(false)
    private val isPrivacyOptionsRequiredState = MutableStateFlow(false)

    val canRequestAdsFlow: StateFlow<Boolean> = canRequestAdsState.asStateFlow()
    val isPrivacyOptionsRequiredFlow: StateFlow<Boolean> = isPrivacyOptionsRequiredState.asStateFlow()

    @Volatile
    private var gateway: UmpConsentGateway = RealUmpConsentGateway()

    fun canRequestAds(): Boolean = canRequestAdsState.value

    fun isPrivacyOptionsRequired(): Boolean = isPrivacyOptionsRequiredState.value

    /**
     * Checks and gathers user consent when required (e.g., EEA/UK/Switzerland).
     * Invokes [onConsentReady] when `canRequestAds == true`.
     */
    fun gatherConsent(
        activity: Activity,
        onConsentReady: () -> Unit = {}
    ) {
        // Check cached consent immediately so returning users with valid consent initialize smoothly.
        val cachedCanRequest = try {
            gateway.canRequestAds(activity)
        } catch (_: Throwable) {
            false
        }
        val cachedPrivacyRequired = try {
            gateway.isPrivacyOptionsRequired(activity)
        } catch (_: Throwable) {
            false
        }
        canRequestAdsState.value = cachedCanRequest
        isPrivacyOptionsRequiredState.value = cachedPrivacyRequired
        if (cachedCanRequest) {
            onConsentReady()
        }

        if (!isRequestInFlight.compareAndSet(false, true)) {
            return
        }

        gateway.requestConsentInfoUpdateAndShowFormIfRequired(activity) { canRequest, privacyRequired, errorMsg ->
            isRequestInFlight.set(false)
            canRequestAdsState.value = canRequest
            isPrivacyOptionsRequiredState.value = privacyRequired
            if (errorMsg != null) {
                Log.w(LOG_TAG, "event=CONSENT_UPDATE_WARNING message=$errorMsg canRequestAds=$canRequest privacyOptionsRequired=$privacyRequired")
            } else {
                Log.i(LOG_TAG, "event=CONSENT_UPDATE_COMPLETE canRequestAds=$canRequest privacyOptionsRequired=$privacyRequired")
            }
            if (canRequest) {
                onConsentReady()
            }
        }
    }

    /**
     * Re-opens Google's UMP privacy options form so users can update consent preferences.
     * Should only be exposed in Settings when [isPrivacyOptionsRequiredFlow] emits `true`.
     */
    fun showPrivacyOptionsForm(
        activity: Activity,
        onFinished: (errorMessage: String?) -> Unit = {}
    ) {
        gateway.showPrivacyOptionsForm(activity) { canRequest, privacyRequired, errorMsg ->
            canRequestAdsState.value = canRequest
            isPrivacyOptionsRequiredState.value = privacyRequired
            if (errorMsg != null) {
                Log.w(LOG_TAG, "event=PRIVACY_OPTIONS_WARNING message=$errorMsg")
            } else {
                Log.i(LOG_TAG, "event=PRIVACY_OPTIONS_DISMISSED canRequestAds=$canRequest privacyOptionsRequired=$privacyRequired")
            }
            onFinished(errorMsg)
        }
    }

    @VisibleForTesting
    fun setGatewayForTesting(customGateway: UmpConsentGateway) {
        gateway = customGateway
    }

    @VisibleForTesting
    fun setStateForTesting(canRequestAds: Boolean, privacyOptionsRequired: Boolean) {
        canRequestAdsState.value = canRequestAds
        isPrivacyOptionsRequiredState.value = privacyOptionsRequired
    }

    @VisibleForTesting
    fun resetForTesting() {
        gateway = RealUmpConsentGateway()
        isRequestInFlight.set(false)
        canRequestAdsState.value = false
        isPrivacyOptionsRequiredState.value = false
    }
}
