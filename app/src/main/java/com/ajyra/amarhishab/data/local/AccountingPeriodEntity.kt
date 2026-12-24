package com.ajyra.amarhishab.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "accounting_periods",
    indices = [
        Index(value = ["workspace", "status"]),
        Index(value = ["workspace", "periodKey"]),
        Index(value = ["previousPeriodId"])
    ]
)
data class AccountingPeriodEntity(
    @PrimaryKey
    val id: String,
    val workspace: String,
    val periodKey: String,
    val startDate: String,
    val endDate: String? = null,
    val status: String = STATUS_ACTIVE,
    val lastEvaluatedCalendarMonth: String,
    val continuedMonthsCount: Int = 0,
    val previousPeriodId: String? = null,
    val carryForwardStatus: String = CF_NONE,
    val carryForwardAmount: Double = 0.0,
    val carryForwardVariance: Double = 0.0,
    val archivedOpeningBalance: Double = 0.0,
    val archivedIncome: Double = 0.0,
    val archivedExpense: Double = 0.0,
    val archivedBalance: Double = 0.0,
    val archivedWalletSnapshotJson: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null
) {
    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_ARCHIVED = "ARCHIVED"

        const val CF_NONE = "NONE"
        const val CF_PENDING = "PENDING"
        const val CF_ACCEPTED = "ACCEPTED"
        const val CF_DECLINED = "DECLINED"
        const val CF_NOT_APPLICABLE = "NOT_APPLICABLE"
    }
}
