package com.ajyra.amarhishab.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ajyra.amarhishab.model.DebtDirection
import com.ajyra.amarhishab.model.DebtRecord
import com.ajyra.amarhishab.model.DebtRepayment

@Entity(
    tableName = "debt_records",
    indices = [
        Index(value = ["workspace", "isArchived"]),
        Index(value = ["workspace", "direction"]),
        Index(value = ["accountId"])
    ]
)
data class DebtRecordEntity(
    @PrimaryKey
    val id: String,
    val workspace: String = "PERSONAL",
    val direction: String,
    val personName: String,
    val personPhone: String? = null,
    val originalAmount: Double,
    val accountId: String,
    val date: String,
    val dueDate: String? = null,
    val note: String? = null,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): DebtRecord = DebtRecord(
        id = id,
        workspace = workspace,
        direction = DebtDirection.fromCode(direction),
        personName = personName,
        personPhone = personPhone,
        originalAmount = originalAmount,
        accountId = accountId,
        date = date,
        dueDate = dueDate,
        note = note,
        isArchived = isArchived,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(domain: DebtRecord): DebtRecordEntity = DebtRecordEntity(
            id = domain.id,
            workspace = domain.workspace,
            direction = domain.direction.code,
            personName = domain.personName,
            personPhone = domain.personPhone,
            originalAmount = domain.originalAmount,
            accountId = domain.accountId,
            date = domain.date,
            dueDate = domain.dueDate,
            note = domain.note,
            isArchived = domain.isArchived,
            createdAt = domain.createdAt,
            updatedAt = domain.updatedAt
        )
    }
}

@Entity(
    tableName = "debt_repayments",
    indices = [
        Index(value = ["debtId"]),
        Index(value = ["workspace"]),
        Index(value = ["accountId"])
    ]
)
data class DebtRepaymentEntity(
    @PrimaryKey
    val id: String,
    val debtId: String,
    val workspace: String = "PERSONAL",
    val amount: Double,
    val accountId: String,
    val date: String,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): DebtRepayment = DebtRepayment(
        id = id,
        debtId = debtId,
        workspace = workspace,
        amount = amount,
        accountId = accountId,
        date = date,
        note = note,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(domain: DebtRepayment): DebtRepaymentEntity = DebtRepaymentEntity(
            id = domain.id,
            debtId = domain.debtId,
            workspace = domain.workspace,
            amount = domain.amount,
            accountId = domain.accountId,
            date = domain.date,
            note = domain.note,
            createdAt = domain.createdAt
        )
    }
}
