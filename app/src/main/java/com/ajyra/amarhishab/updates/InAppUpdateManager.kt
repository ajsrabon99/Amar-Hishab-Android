package com.ajyra.amarhishab.updates

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.annotation.VisibleForTesting
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Snapshot of Google Play's AppUpdateInfo decoupled from Play Core concrete classes
 * so unit/Robolectric tests can deterministically exercise every update state.
 */
data class PlayUpdateSnapshot(
    val updateAvailability: Int,
    val availableVersionCode: Int,
    val updatePriority: Int,
    val clientVersionStalenessDays: Int?,
    val isFlexibleAllowed: Boolean,
    val isImmediateAllowed: Boolean,
    val installStatus: Int,
    val rawInfo: AppUpdateInfo? = null
)

sealed interface InAppUpdateUiState {
    data object Idle : InAppUpdateUiState
    data object Checking : InAppUpdateUiState
    data object Unavailable : InAppUpdateUiState
    data class UpdateAvailable(
        val availableVersionCode: Int,
        val updateType: Int,
        val isImmediate: Boolean,
        val priority: Int,
        val stalenessDays: Int?
    ) : InAppUpdateUiState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytesToDownload: Long,
        val progressPercent: Int
    ) : InAppUpdateUiState
    data class Downloaded(
        val availableVersionCode: Int
    ) : InAppUpdateUiState
    data class ImmediateRequiredRetry(
        val availableVersionCode: Int,
        val message: String
    ) : InAppUpdateUiState
    data class Failed(
        val message: String
    ) : InAppUpdateUiState
}

interface InAppUpdateGateway {
    fun registerInstallListener(onStateChanged: (status: Int, bytesDownloaded: Long, totalBytesToDownload: Long) -> Unit)
    fun unregisterInstallListener()
    fun queryAppUpdateInfo(
        onSuccess: (PlayUpdateSnapshot) -> Unit,
        onFailure: (Throwable) -> Unit
    )
    fun startUpdateFlowForResult(
        snapshot: PlayUpdateSnapshot,
        updateType: Int,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ): Boolean
    fun completeUpdate(
        onSuccess: () -> Unit = {},
        onFailure: (Throwable) -> Unit = {}
    )
}

private class RealInAppUpdateGateway(context: Context) : InAppUpdateGateway {
    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(context.applicationContext)
    private var listener: InstallStateUpdatedListener? = null

    private fun isRobolectricRuntime(): Boolean {
        return "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    }

    override fun registerInstallListener(
        onStateChanged: (status: Int, bytesDownloaded: Long, totalBytesToDownload: Long) -> Unit
    ) {
        if (isRobolectricRuntime()) return
        unregisterInstallListener()
        val installListener = InstallStateUpdatedListener { state ->
            onStateChanged(
                state.installStatus(),
                state.bytesDownloaded(),
                state.totalBytesToDownload()
            )
        }
        listener = installListener
        try {
            appUpdateManager.registerListener(installListener)
        } catch (t: Throwable) {
            Log.w(InAppUpdateManager.LOG_TAG, "event=REGISTER_LISTENER_WARNING message=${t.message ?: t.javaClass.simpleName}")
        }
    }

    override fun unregisterInstallListener() {
        val current = listener ?: return
        listener = null
        try {
            appUpdateManager.unregisterListener(current)
        } catch (_: Throwable) {
        }
    }

    override fun queryAppUpdateInfo(
        onSuccess: (PlayUpdateSnapshot) -> Unit,
        onFailure: (Throwable) -> Unit
    ) {
        if (isRobolectricRuntime()) {
            onFailure(IllegalStateException("Play Store unavailable in Robolectric runtime"))
            return
        }
        try {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    onSuccess(
                        PlayUpdateSnapshot(
                            updateAvailability = info.updateAvailability(),
                            availableVersionCode = info.availableVersionCode(),
                            updatePriority = info.updatePriority(),
                            clientVersionStalenessDays = info.clientVersionStalenessDays(),
                            isFlexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
                            isImmediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
                            installStatus = info.installStatus(),
                            rawInfo = info
                        )
                    )
                }
                .addOnFailureListener { error ->
                    onFailure(error)
                }
        } catch (t: Throwable) {
            onFailure(t)
        }
    }

    override fun startUpdateFlowForResult(
        snapshot: PlayUpdateSnapshot,
        updateType: Int,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ): Boolean {
        val rawInfo = snapshot.rawInfo ?: return false
        return try {
            val options = AppUpdateOptions.newBuilder(updateType).build()
            appUpdateManager.startUpdateFlowForResult(rawInfo, launcher, options)
        } catch (t: Throwable) {
            Log.e(InAppUpdateManager.LOG_TAG, "event=START_FLOW_FAILED message=${t.message ?: t.javaClass.simpleName}", t)
            false
        }
    }

    override fun completeUpdate(
        onSuccess: () -> Unit,
        onFailure: (Throwable) -> Unit
    ) {
        try {
            appUpdateManager.completeUpdate()
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { error -> onFailure(error) }
        } catch (t: Throwable) {
            onFailure(t)
        }
    }
}

/**
 * Official Google Play In-App Updates API coordinator for Amar Hishab.
 *
 * - Flexible updates: normal priority updates; user can continue using the app while downloading,
 *   sees download progress, and gets a non-blocking "Restart & Install" prompt when ready.
 * - Immediate updates: critical updates (`priority >= 4` or `stalenessDays >= 30`); resumes
 *   automatically if stalled in `DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS` on `onResume()`.
 * - Prevents duplicate checks per session and respects "Maybe Later" postponement for flexible updates.
 */
class InAppUpdateManager(
    context: Context,
    private val gateway: InAppUpdateGateway = RealInAppUpdateGateway(context),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow<InAppUpdateUiState>(InAppUpdateUiState.Idle)
    val uiState: StateFlow<InAppUpdateUiState> = _uiState.asStateFlow()

    private var latestSnapshot: PlayUpdateSnapshot? = null
    private var hasCheckedThisSession = false
    private var isCheckInFlight = false
    private var isFlowInFlight = false
    private var listenerRegistered = false

    fun attach() {
        if (listenerRegistered) return
        listenerRegistered = true
        gateway.registerInstallListener { status, bytesDownloaded, totalBytes ->
            handleInstallStateChanged(status, bytesDownloaded, totalBytes)
        }
    }

    fun release() {
        if (listenerRegistered) {
            listenerRegistered = false
            gateway.unregisterInstallListener()
        }
    }

    /**
     * Checks Google Play for an available update once per session (unless [forceCheck] is true).
     */
    fun checkForUpdate(forceCheck: Boolean = false) {
        if (!forceCheck && hasCheckedThisSession) return
        if (isCheckInFlight || isFlowInFlight) return

        isCheckInFlight = true
        hasCheckedThisSession = true
        _uiState.value = InAppUpdateUiState.Checking

        gateway.queryAppUpdateInfo(
            onSuccess = { snapshot ->
                isCheckInFlight = false
                latestSnapshot = snapshot
                evaluateUpdateSnapshot(snapshot)
            },
            onFailure = { error ->
                isCheckInFlight = false
                Log.i(LOG_TAG, "event=CHECK_UNAVAILABLE message=${error.message ?: error.javaClass.simpleName}")
                _uiState.value = InAppUpdateUiState.Unavailable
            }
        )
    }

    /**
     * Verifies during `onResume()` that neither an Immediate update nor a downloaded
     * Flexible update is stalled.
     */
    fun onResumeCheck(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        if (isCheckInFlight) return
        gateway.queryAppUpdateInfo(
            onSuccess = { snapshot ->
                latestSnapshot = snapshot
                when {
                    snapshot.updateAvailability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        val started = gateway.startUpdateFlowForResult(
                            snapshot = snapshot,
                            updateType = AppUpdateType.IMMEDIATE,
                            launcher = launcher
                        )
                        isFlowInFlight = started
                        if (!started) {
                            _uiState.value = InAppUpdateUiState.ImmediateRequiredRetry(
                                availableVersionCode = snapshot.availableVersionCode,
                                message = "An important update is in progress."
                            )
                        }
                    }

                    snapshot.installStatus == InstallStatus.DOWNLOADED -> {
                        isFlowInFlight = false
                        _uiState.value = InAppUpdateUiState.Downloaded(snapshot.availableVersionCode)
                    }
                }
            },
            onFailure = {
                // Silent when Play Store is unavailable (e.g., sideloaded build).
            }
        )
    }

    fun startSelectedUpdate(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        val currentState = _uiState.value
        val snapshot = latestSnapshot ?: return
        if (isFlowInFlight) return

        val updateType = when (currentState) {
            is InAppUpdateUiState.UpdateAvailable -> currentState.updateType
            is InAppUpdateUiState.ImmediateRequiredRetry -> AppUpdateType.IMMEDIATE
            else -> return
        }

        val started = gateway.startUpdateFlowForResult(
            snapshot = snapshot,
            updateType = updateType,
            launcher = launcher
        )
        if (started) {
            isFlowInFlight = true
            if (updateType == AppUpdateType.FLEXIBLE) {
                _uiState.value = InAppUpdateUiState.Downloading(
                    bytesDownloaded = 0L,
                    totalBytesToDownload = 0L,
                    progressPercent = 0
                )
            }
        } else {
            isFlowInFlight = false
            _uiState.value = if (updateType == AppUpdateType.IMMEDIATE) {
                InAppUpdateUiState.ImmediateRequiredRetry(
                    availableVersionCode = snapshot.availableVersionCode,
                    message = "Unable to launch the update flow. Please try again."
                )
            } else {
                InAppUpdateUiState.Failed("Unable to launch the Google Play update flow.")
            }
        }
    }

    fun postponeUpdate() {
        val state = _uiState.value
        if (state is InAppUpdateUiState.UpdateAvailable && !state.isImmediate) {
            prefs.edit()
                .putInt(KEY_POSTPONED_VERSION, state.availableVersionCode)
                .putLong(KEY_POSTPONED_TIMESTAMP_MS, clockMs())
                .apply()
            _uiState.value = InAppUpdateUiState.Idle
        } else if (state is InAppUpdateUiState.Failed || state is InAppUpdateUiState.Unavailable) {
            _uiState.value = InAppUpdateUiState.Idle
        }
    }

    fun onActivityResult(resultCode: Int, resultOkCode: Int, resultCanceledCode: Int) {
        isFlowInFlight = false
        val snapshot = latestSnapshot
        val isImmediateFlow = snapshot != null &&
            (selectUpdateType(snapshot) == AppUpdateType.IMMEDIATE ||
                snapshot.updateAvailability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS)

        when (resultCode) {
            resultOkCode -> {
                Log.i(LOG_TAG, "event=UPDATE_FLOW_ACCEPTED immediate=$isImmediateFlow")
            }

            resultCanceledCode -> {
                Log.i(LOG_TAG, "event=UPDATE_FLOW_CANCELED immediate=$isImmediateFlow")
                if (isImmediateFlow && snapshot != null) {
                    _uiState.value = InAppUpdateUiState.ImmediateRequiredRetry(
                        availableVersionCode = snapshot.availableVersionCode,
                        message = "This update is recommended to continue using Amar Hishab safely."
                    )
                } else {
                    if (snapshot != null) {
                        prefs.edit()
                            .putInt(KEY_POSTPONED_VERSION, snapshot.availableVersionCode)
                            .putLong(KEY_POSTPONED_TIMESTAMP_MS, clockMs())
                            .apply()
                    }
                    _uiState.value = InAppUpdateUiState.Idle
                }
            }

            else -> {
                Log.w(LOG_TAG, "event=UPDATE_FLOW_FAILED resultCode=$resultCode immediate=$isImmediateFlow")
                _uiState.value = if (isImmediateFlow && snapshot != null) {
                    InAppUpdateUiState.ImmediateRequiredRetry(
                        availableVersionCode = snapshot.availableVersionCode,
                        message = "The update could not be completed. Please try again."
                    )
                } else {
                    InAppUpdateUiState.Failed("Update failed. Please try again later.")
                }
            }
        }
    }

    fun completeFlexibleUpdate() {
        gateway.completeUpdate(
            onSuccess = {
                Log.i(LOG_TAG, "event=COMPLETE_UPDATE_TRIGGERED")
            },
            onFailure = { error ->
                Log.e(LOG_TAG, "event=COMPLETE_UPDATE_FAILED message=${error.message ?: error.javaClass.simpleName}")
                _uiState.value = InAppUpdateUiState.Failed("Could not finish installing the update.")
            }
        )
    }

    fun dismissNotice() {
        if (_uiState.value !is InAppUpdateUiState.ImmediateRequiredRetry) {
            _uiState.value = InAppUpdateUiState.Idle
        }
    }

    private fun evaluateUpdateSnapshot(snapshot: PlayUpdateSnapshot) {
        if (snapshot.installStatus == InstallStatus.DOWNLOADED) {
            _uiState.value = InAppUpdateUiState.Downloaded(snapshot.availableVersionCode)
            return
        }
        if (snapshot.updateAvailability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
            _uiState.value = InAppUpdateUiState.UpdateAvailable(
                availableVersionCode = snapshot.availableVersionCode,
                updateType = AppUpdateType.IMMEDIATE,
                isImmediate = true,
                priority = snapshot.updatePriority,
                stalenessDays = snapshot.clientVersionStalenessDays
            )
            return
        }
        if (snapshot.updateAvailability != UpdateAvailability.UPDATE_AVAILABLE) {
            _uiState.value = InAppUpdateUiState.Unavailable
            return
        }

        val selectedType = selectUpdateType(snapshot)
        if (selectedType == null) {
            _uiState.value = InAppUpdateUiState.Unavailable
            return
        }

        val isImmediate = selectedType == AppUpdateType.IMMEDIATE
        if (!isImmediate && isVersionPostponed(snapshot.availableVersionCode)) {
            Log.i(LOG_TAG, "event=UPDATE_POSTPONED versionCode=${snapshot.availableVersionCode}")
            _uiState.value = InAppUpdateUiState.Idle
            return
        }

        Log.i(
            LOG_TAG,
            "event=UPDATE_AVAILABLE versionCode=${snapshot.availableVersionCode} type=${if (isImmediate) "IMMEDIATE" else "FLEXIBLE"} priority=${snapshot.updatePriority} stalenessDays=${snapshot.clientVersionStalenessDays}"
        )
        _uiState.value = InAppUpdateUiState.UpdateAvailable(
            availableVersionCode = snapshot.availableVersionCode,
            updateType = selectedType,
            isImmediate = isImmediate,
            priority = snapshot.updatePriority,
            stalenessDays = snapshot.clientVersionStalenessDays
        )
    }

    private fun handleInstallStateChanged(status: Int, bytesDownloaded: Long, totalBytes: Long) {
        when (status) {
            InstallStatus.DOWNLOADING -> {
                val pct = if (totalBytes > 0L) {
                    ((bytesDownloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                } else {
                    0
                }
                _uiState.value = InAppUpdateUiState.Downloading(
                    bytesDownloaded = bytesDownloaded,
                    totalBytesToDownload = totalBytes,
                    progressPercent = pct
                )
            }

            InstallStatus.DOWNLOADED -> {
                isFlowInFlight = false
                val versionCode = latestSnapshot?.availableVersionCode ?: 0
                Log.i(LOG_TAG, "event=UPDATE_DOWNLOADED versionCode=$versionCode")
                _uiState.value = InAppUpdateUiState.Downloaded(versionCode)
            }

            InstallStatus.FAILED -> {
                isFlowInFlight = false
                _uiState.value = InAppUpdateUiState.Failed("Update download failed. Please try again later.")
            }

            InstallStatus.CANCELED -> {
                isFlowInFlight = false
                _uiState.value = InAppUpdateUiState.Idle
            }

            InstallStatus.INSTALLED -> {
                isFlowInFlight = false
                _uiState.value = InAppUpdateUiState.Idle
            }
        }
    }

    private fun isVersionPostponed(versionCode: Int): Boolean {
        val postponedVersion = prefs.getInt(KEY_POSTPONED_VERSION, -1)
        val postponedAt = prefs.getLong(KEY_POSTPONED_TIMESTAMP_MS, 0L)
        if (postponedVersion != versionCode) return false
        return (clockMs() - postponedAt) < POSTPONE_COOLDOWN_MS
    }

    @VisibleForTesting
    internal fun resetSessionForTesting() {
        hasCheckedThisSession = false
        isCheckInFlight = false
        isFlowInFlight = false
        latestSnapshot = null
        _uiState.value = InAppUpdateUiState.Idle
        prefs.edit().clear().apply()
    }

    companion object {
        const val LOG_TAG = "AmarHishab-Updates"
        private const val PREFS_NAME = "amar_hishab_in_app_update_prefs"
        private const val KEY_POSTPONED_VERSION = "postponed_version_code"
        private const val KEY_POSTPONED_TIMESTAMP_MS = "postponed_timestamp_ms"

        const val IMMEDIATE_PRIORITY_THRESHOLD = 4
        const val IMMEDIATE_STALENESS_DAYS_THRESHOLD = 30
        const val POSTPONE_COOLDOWN_MS = 24L * 60L * 60L * 1000L // 24 hours

        /**
         * Selects `IMMEDIATE` for high-priority (`>= 4`) or stale (`>= 30 days`) updates,
         * and `FLEXIBLE` for normal updates, falling back cleanly if only one type is allowed.
         */
        fun selectUpdateType(snapshot: PlayUpdateSnapshot): Int? {
            val prefersImmediate = snapshot.updatePriority >= IMMEDIATE_PRIORITY_THRESHOLD ||
                (snapshot.clientVersionStalenessDays ?: 0) >= IMMEDIATE_STALENESS_DAYS_THRESHOLD

            return when {
                prefersImmediate && snapshot.isImmediateAllowed -> AppUpdateType.IMMEDIATE
                !prefersImmediate && snapshot.isFlexibleAllowed -> AppUpdateType.FLEXIBLE
                snapshot.isFlexibleAllowed -> AppUpdateType.FLEXIBLE
                snapshot.isImmediateAllowed -> AppUpdateType.IMMEDIATE
                else -> null
            }
        }
    }
}
