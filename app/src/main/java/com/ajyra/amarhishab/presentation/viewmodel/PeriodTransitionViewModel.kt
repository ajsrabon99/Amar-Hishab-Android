package com.ajyra.amarhishab.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ajyra.amarhishab.data.local.EncryptedSessionManager
import com.ajyra.amarhishab.data.repository.AccountingPeriodRepository
import com.ajyra.amarhishab.data.repository.MonthEvaluationResult
import com.ajyra.amarhishab.model.Workspace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PeriodTransitionViewModel(
    private val periodRepository: AccountingPeriodRepository,
    private val sessionManager: EncryptedSessionManager? = null
) : ViewModel() {

    private val _dialogState = MutableStateFlow<PeriodDialogState>(PeriodDialogState.None)
    val dialogState: StateFlow<PeriodDialogState> = _dialogState.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val evaluationMutex = Mutex()
    private val defaultWorkspace = MutableStateFlow(Workspace.PERSONAL)

    val activeWorkspace: StateFlow<Workspace> =
        sessionManager?.currentWorkspace ?: defaultWorkspace.asStateFlow()

    private fun currentWorkspaceId(): String = activeWorkspace.value.id

    fun evaluateTransition(workspaceOverride: String? = null) {
        val requestedWs = periodRepository.normalizeWorkspace(workspaceOverride ?: currentWorkspaceId())
        viewModelScope.launch {
            evaluateTransitionSuspending(requestedWs)
        }
    }

    suspend fun evaluateTransitionSuspending(workspaceOverride: String? = null) {
        val requestedWs = periodRepository.normalizeWorkspace(workspaceOverride ?: currentWorkspaceId())
        evaluationMutex.withLock {
            // If workspace switched before lock acquisition and caller followed activeWorkspace, align with active
            val liveWs = currentWorkspaceId()
            val targetWs = if (workspaceOverride == null) liveWs else requestedWs
            if (targetWs != liveWs && workspaceOverride == null) return@withLock

            // Clear stale dialog if it belongs to another workspace
            val currentDialog = _dialogState.value
            val dialogWorkspace = when (currentDialog) {
                is PeriodDialogState.MonthTransitionChoice -> currentDialog.workspace
                is PeriodDialogState.CarryForwardDecision -> currentDialog.workspace
                PeriodDialogState.None -> null
            }
            if (dialogWorkspace != null && dialogWorkspace != targetWs) {
                _dialogState.value = PeriodDialogState.None
            }

            try {
                when (val result = periodRepository.evaluateMonthTransition(targetWs)) {
                    is MonthEvaluationResult.NoAction -> {
                        if (workspaceOverride != null || currentWorkspaceId() == targetWs) {
                            _dialogState.value = PeriodDialogState.None
                        }
                    }

                    is MonthEvaluationResult.NeedsMonthTransitionChoice -> {
                        if (workspaceOverride == null && currentWorkspaceId() != targetWs) return@withLock
                        val existing = _dialogState.value
                        val alreadyShowingSame = existing is PeriodDialogState.MonthTransitionChoice &&
                            existing.workspace == targetWs &&
                            existing.activePeriod.id == result.activePeriod.id &&
                            existing.currentCalendarMonth == result.currentCalendarMonth
                        if (!alreadyShowingSame) {
                            _dialogState.value = PeriodDialogState.MonthTransitionChoice(
                                workspace = targetWs,
                                activePeriod = result.activePeriod,
                                currentCalendarMonth = result.currentCalendarMonth
                            )
                        }
                    }

                    is MonthEvaluationResult.NeedsCarryForwardDecision -> {
                        if (workspaceOverride == null && currentWorkspaceId() != targetWs) return@withLock
                        val existing = _dialogState.value
                        val alreadyShowingSame = existing is PeriodDialogState.CarryForwardDecision &&
                            existing.workspace == targetWs &&
                            existing.activePeriod.id == result.activePeriod.id &&
                            existing.previousPeriod.id == result.previousPeriod.id
                        if (!alreadyShowingSame) {
                            _dialogState.value = PeriodDialogState.CarryForwardDecision(
                                workspace = targetWs,
                                activePeriod = result.activePeriod,
                                previousPeriod = result.previousPeriod,
                                availableBalance = result.availableBalance
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to evaluate accounting period"
            }
        }
    }

    fun onWorkspaceSwitched(workspace: Workspace) {
        defaultWorkspace.value = workspace
        _dialogState.value = PeriodDialogState.None
        evaluateTransition(workspace.id)
    }

    fun continuePreviousPeriod() {
        val current = _dialogState.value as? PeriodDialogState.MonthTransitionChoice ?: return
        viewModelScope.launch {
            continuePreviousPeriodSuspending(current.workspace)
        }
    }

    suspend fun continuePreviousPeriodSuspending(workspace: String? = null) {
        val targetWs = periodRepository.normalizeWorkspace(
            workspace ?: (_dialogState.value as? PeriodDialogState.MonthTransitionChoice)?.workspace ?: currentWorkspaceId()
        )
        evaluationMutex.withLock {
            _isProcessing.value = true
            try {
                periodRepository.continuePreviousPeriod(targetWs)
                _dialogState.value = PeriodDialogState.None
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to continue period"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun startNewMonth() {
        val current = _dialogState.value as? PeriodDialogState.MonthTransitionChoice ?: return
        viewModelScope.launch {
            startNewMonthSuspending(current.workspace)
        }
    }

    suspend fun startNewMonthSuspending(workspace: String? = null) {
        val targetWs = periodRepository.normalizeWorkspace(
            workspace ?: (_dialogState.value as? PeriodDialogState.MonthTransitionChoice)?.workspace ?: currentWorkspaceId()
        )
        evaluationMutex.withLock {
            _isProcessing.value = true
            try {
                val res = periodRepository.startNewMonth(targetWs)
                if (res.requiresCarryForwardDecision && res.availableCarryForwardAmount > 0.0) {
                    _dialogState.value = PeriodDialogState.CarryForwardDecision(
                        workspace = targetWs,
                        activePeriod = res.newActivePeriod,
                        previousPeriod = res.archivedPeriod,
                        availableBalance = res.availableCarryForwardAmount
                    )
                } else {
                    _dialogState.value = PeriodDialogState.None
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to start new month"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun acceptCarryForward() {
        val current = _dialogState.value as? PeriodDialogState.CarryForwardDecision ?: return
        viewModelScope.launch {
            acceptCarryForwardSuspending(current.workspace)
        }
    }

    suspend fun acceptCarryForwardSuspending(workspace: String? = null) {
        val targetWs = periodRepository.normalizeWorkspace(
            workspace ?: (_dialogState.value as? PeriodDialogState.CarryForwardDecision)?.workspace ?: currentWorkspaceId()
        )
        evaluationMutex.withLock {
            _isProcessing.value = true
            try {
                periodRepository.acceptCarryForward(targetWs)
                _dialogState.value = PeriodDialogState.None
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to apply carry-forward"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun declineCarryForward() {
        val current = _dialogState.value as? PeriodDialogState.CarryForwardDecision ?: return
        viewModelScope.launch {
            declineCarryForwardSuspending(current.workspace)
        }
    }

    suspend fun declineCarryForwardSuspending(workspace: String? = null) {
        val targetWs = periodRepository.normalizeWorkspace(
            workspace ?: (_dialogState.value as? PeriodDialogState.CarryForwardDecision)?.workspace ?: currentWorkspaceId()
        )
        evaluationMutex.withLock {
            _isProcessing.value = true
            try {
                periodRepository.declineCarryForward(targetWs)
                _dialogState.value = PeriodDialogState.None
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to decline carry-forward"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }
}
