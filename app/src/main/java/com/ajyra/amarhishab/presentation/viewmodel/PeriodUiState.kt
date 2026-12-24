package com.ajyra.amarhishab.presentation.viewmodel

import com.ajyra.amarhishab.data.local.AccountingPeriodEntity
import com.ajyra.amarhishab.data.repository.ArchivedTransactionMutation
import com.ajyra.amarhishab.data.repository.ReconciliationPreview
import com.ajyra.amarhishab.data.repository.ReconciliationResult
import com.ajyra.amarhishab.model.Transaction
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

sealed class ArchivedReconciliationUiState {
    object Idle : ArchivedReconciliationUiState()
    data class Confirming(
        val mutation: ArchivedTransactionMutation,
        val preview: ReconciliationPreview,
        val originalTransaction: Transaction? = null
    ) : ArchivedReconciliationUiState()
    object Committing : ArchivedReconciliationUiState()
    data class Completed(val result: ReconciliationResult) : ArchivedReconciliationUiState()
    data class Error(val messageEn: String, val messageBn: String) : ArchivedReconciliationUiState()
}

sealed class PeriodDialogState {
    object None : PeriodDialogState()
    data class MonthTransitionChoice(
        val workspace: String,
        val activePeriod: AccountingPeriodEntity,
        val currentCalendarMonth: String
    ) : PeriodDialogState()
    data class CarryForwardDecision(
        val workspace: String,
        val activePeriod: AccountingPeriodEntity,
        val previousPeriod: AccountingPeriodEntity,
        val availableBalance: Double
    ) : PeriodDialogState()
}

internal object InputValidation {
    private val AMOUNT_REGEX = Regex("^\\d+(\\.\\d{1,2})?$")
    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val MAX_POISHA_BD = BigDecimal.valueOf(Long.MAX_VALUE)

    /**
     * Parses a BDT amount string ensuring finite value > 0 and at most 2 decimal places.
     * Returns exact poisha (Long) or null if invalid.
     */
    fun parsePositivePoishaOrNull(raw: String): Long? {
        val trimmed = raw.trim()
        if (!AMOUNT_REGEX.matches(trimmed)) return null
        return try {
            val bd = BigDecimal(trimmed)
            val scaled = bd.movePointRight(2)
            if (scaled <= BigDecimal.ZERO || scaled > MAX_POISHA_BD) return null
            scaled.longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns true when the non-blank input has more than 2 fractional digits.
     */
    fun hasExcessiveDecimals(raw: String): Boolean {
        val trimmed = raw.trim()
        val dotIndex = trimmed.indexOf('.')
        if (dotIndex < 0) return false
        val decimals = trimmed.substring(dotIndex + 1)
        return decimals.length > 2
    }

    /**
     * Validates a strict calendar date in yyyy-MM-dd format.
     */
    fun validateIsoDateOrNull(raw: String): String? {
        val trimmed = raw.trim()
        if (!ISO_DATE_REGEX.matches(trimmed)) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
            }
            sdf.parse(trimmed) ?: return null
            trimmed
        } catch (_: Exception) {
            null
        }
    }
}
