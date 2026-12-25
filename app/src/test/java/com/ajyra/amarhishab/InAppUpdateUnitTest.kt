package com.ajyra.amarhishab

import android.app.Activity
import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.core.app.ActivityOptionsCompat
import com.ajyra.amarhishab.updates.InAppUpdateGateway
import com.ajyra.amarhishab.updates.InAppUpdateManager
import com.ajyra.amarhishab.updates.InAppUpdateUiState
import com.ajyra.amarhishab.updates.PlayUpdateSnapshot
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InAppUpdateUnitTest {

    private lateinit var context: Context
    private var fakeClockMs = 1_700_000_000_000L

    private class NoOpLauncher : ActivityResultLauncher<IntentSenderRequest>() {
        override fun launch(input: IntentSenderRequest, options: ActivityOptionsCompat?) = Unit
        override fun unregister() = Unit
        override val contract = androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
    }

    private class FakeUpdateGateway : InAppUpdateGateway {
        var registerCalls = 0
        var unregisterCalls = 0
        var queryCalls = 0
        var startFlowCalls = 0
        var lastStartedType: Int? = null
        var completeUpdateCalls = 0
        var nextSnapshot: PlayUpdateSnapshot? = null
        var nextFailure: Throwable? = null
        var startFlowResult = true

        private var installCallback: ((Int, Long, Long) -> Unit)? = null

        override fun registerInstallListener(onStateChanged: (Int, Long, Long) -> Unit) {
            registerCalls++
            installCallback = onStateChanged
        }

        override fun unregisterInstallListener() {
            unregisterCalls++
            installCallback = null
        }

        override fun queryAppUpdateInfo(
            onSuccess: (PlayUpdateSnapshot) -> Unit,
            onFailure: (Throwable) -> Unit
        ) {
            queryCalls++
            val err = nextFailure
            if (err != null) {
                onFailure(err)
            } else {
                nextSnapshot?.let(onSuccess)
            }
        }

        override fun startUpdateFlowForResult(
            snapshot: PlayUpdateSnapshot,
            updateType: Int,
            launcher: ActivityResultLauncher<IntentSenderRequest>
        ): Boolean {
            startFlowCalls++
            lastStartedType = updateType
            return startFlowResult
        }

        override fun completeUpdate(onSuccess: () -> Unit, onFailure: (Throwable) -> Unit) {
            completeUpdateCalls++
            onSuccess()
        }

        fun emitInstallState(status: Int, downloaded: Long = 0L, total: Long = 0L) {
            installCallback?.invoke(status, downloaded, total)
        }
    }

    private lateinit var gateway: FakeUpdateGateway
    private lateinit var manager: InAppUpdateManager
    private lateinit var launcher: ActivityResultLauncher<IntentSenderRequest>

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        fakeClockMs = 1_700_000_000_000L
        gateway = FakeUpdateGateway()
        manager = InAppUpdateManager(context, gateway = gateway, clockMs = { fakeClockMs })
        manager.resetSessionForTesting()
        launcher = NoOpLauncher()
        manager.attach()
    }

    @Test
    fun `selectUpdateType prefers IMMEDIATE for high priority or stale updates and FLEXIBLE otherwise`() {
        val normal = PlayUpdateSnapshot(
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            availableVersionCode = 30,
            updatePriority = 2,
            clientVersionStalenessDays = 5,
            isFlexibleAllowed = true,
            isImmediateAllowed = true,
            installStatus = InstallStatus.UNKNOWN
        )
        assertEquals(AppUpdateType.FLEXIBLE, InAppUpdateManager.selectUpdateType(normal))

        val highPriority = normal.copy(updatePriority = 4)
        assertEquals(AppUpdateType.IMMEDIATE, InAppUpdateManager.selectUpdateType(highPriority))

        val stale = normal.copy(clientVersionStalenessDays = 35)
        assertEquals(AppUpdateType.IMMEDIATE, InAppUpdateManager.selectUpdateType(stale))

        val fallbackFlexible = highPriority.copy(isImmediateAllowed = false, isFlexibleAllowed = true)
        assertEquals(AppUpdateType.FLEXIBLE, InAppUpdateManager.selectUpdateType(fallbackFlexible))

        val noneAllowed = normal.copy(isFlexibleAllowed = false, isImmediateAllowed = false)
        assertEquals(null, InAppUpdateManager.selectUpdateType(noneAllowed))
    }

    @Test
    fun `checkForUpdate prevents duplicate session checks and handles unavailable state`() {
        gateway.nextSnapshot = PlayUpdateSnapshot(
            updateAvailability = UpdateAvailability.UPDATE_NOT_AVAILABLE,
            availableVersionCode = 29,
            updatePriority = 0,
            clientVersionStalenessDays = null,
            isFlexibleAllowed = false,
            isImmediateAllowed = false,
            installStatus = InstallStatus.UNKNOWN
        )

        manager.checkForUpdate()
        manager.checkForUpdate()
        assertEquals(1, gateway.queryCalls)
        assertEquals(InAppUpdateUiState.Unavailable, manager.uiState.value)
    }

    @Test
    fun `flexible update flow tracks progress, ready-to-install, and completeUpdate`() {
        gateway.nextSnapshot = PlayUpdateSnapshot(
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            availableVersionCode = 31,
            updatePriority = 2,
            clientVersionStalenessDays = 3,
            isFlexibleAllowed = true,
            isImmediateAllowed = true,
            installStatus = InstallStatus.UNKNOWN
        )

        manager.checkForUpdate()
        val available = manager.uiState.value as InAppUpdateUiState.UpdateAvailable
        assertFalse(available.isImmediate)
        assertEquals(AppUpdateType.FLEXIBLE, available.updateType)

        manager.startSelectedUpdate(launcher)
        assertEquals(1, gateway.startFlowCalls)
        assertEquals(AppUpdateType.FLEXIBLE, gateway.lastStartedType)

        gateway.emitInstallState(InstallStatus.DOWNLOADING, downloaded = 50L, total = 100L)
        val downloading = manager.uiState.value as InAppUpdateUiState.Downloading
        assertEquals(50, downloading.progressPercent)

        gateway.emitInstallState(InstallStatus.DOWNLOADED)
        assertTrue(manager.uiState.value is InAppUpdateUiState.Downloaded)

        manager.completeFlexibleUpdate()
        assertEquals(1, gateway.completeUpdateCalls)
    }

    @Test
    fun `maybe later postpones flexible update for 24h but does not block newer version`() {
        val v30 = PlayUpdateSnapshot(
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            availableVersionCode = 30,
            updatePriority = 1,
            clientVersionStalenessDays = 2,
            isFlexibleAllowed = true,
            isImmediateAllowed = true,
            installStatus = InstallStatus.UNKNOWN
        )
        gateway.nextSnapshot = v30
        manager.checkForUpdate()
        assertTrue(manager.uiState.value is InAppUpdateUiState.UpdateAvailable)

        manager.postponeUpdate()
        assertEquals(InAppUpdateUiState.Idle, manager.uiState.value)

        // Same version within cooldown stays suppressed
        manager.checkForUpdate(forceCheck = true)
        assertEquals(InAppUpdateUiState.Idle, manager.uiState.value)

        // Newer version 31 appears immediately
        gateway.nextSnapshot = v30.copy(availableVersionCode = 31)
        manager.checkForUpdate(forceCheck = true)
        assertTrue(manager.uiState.value is InAppUpdateUiState.UpdateAvailable)

        // After 24h cooldown, version 30 shows again
        fakeClockMs += InAppUpdateManager.POSTPONE_COOLDOWN_MS + 1_000L
        gateway.nextSnapshot = v30
        manager.checkForUpdate(forceCheck = true)
        assertTrue(manager.uiState.value is InAppUpdateUiState.UpdateAvailable)
    }

    @Test
    fun `immediate update cancel prompts retry and onResume resumes stalled update`() {
        val immediate = PlayUpdateSnapshot(
            updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
            availableVersionCode = 35,
            updatePriority = 5,
            clientVersionStalenessDays = 10,
            isFlexibleAllowed = true,
            isImmediateAllowed = true,
            installStatus = InstallStatus.UNKNOWN
        )
        gateway.nextSnapshot = immediate
        manager.checkForUpdate()
        val state = manager.uiState.value as InAppUpdateUiState.UpdateAvailable
        assertTrue(state.isImmediate)

        manager.startSelectedUpdate(launcher)
        assertEquals(AppUpdateType.IMMEDIATE, gateway.lastStartedType)

        manager.onActivityResult(
            resultCode = Activity.RESULT_CANCELED,
            resultOkCode = Activity.RESULT_OK,
            resultCanceledCode = Activity.RESULT_CANCELED
        )
        assertTrue(manager.uiState.value is InAppUpdateUiState.ImmediateRequiredRetry)

        // Simulate app returning with stalled immediate update
        gateway.nextSnapshot = immediate.copy(
            updateAvailability = UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
        )
        manager.onResumeCheck(launcher)
        assertEquals(2, gateway.startFlowCalls)
        assertEquals(AppUpdateType.IMMEDIATE, gateway.lastStartedType)
    }

    @Test
    fun `release unregisters install listener`() {
        assertEquals(1, gateway.registerCalls)
        manager.release()
        assertEquals(1, gateway.unregisterCalls)
    }
}
