package com.ajyra.amarhishab.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ajyra.amarhishab.model.AccountCategoryType
import com.ajyra.amarhishab.model.FinancialAccount

@Entity(
    tableName = "financial_accounts",
    indices = [
        Index(value = ["workspace", "isArchived"]),
        Index(value = ["workspace", "legacyCode"])
    ]
)
data class FinancialAccountEntity(
    @PrimaryKey
    val id: String,
    val workspace: String = "PERSONAL",
    val name: String,
    val categoryType: String,
    val providerName: String,
    val nickname: String? = null,
    val lastDigits: String? = null,
    val openingBalance: Double = 0.0,
    val openingBalanceDate: String? = null,
    val isArchived: Boolean = false,
    val isLegacyDefault: Boolean = false,
    val legacyCode: String? = null,
    val colorHex: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): FinancialAccount = FinancialAccount(
        id = id,
        workspace = workspace,
        name = name,
        categoryType = AccountCategoryType.fromCode(categoryType),
        providerName = providerName,
        nickname = nickname,
        lastDigits = lastDigits,
        openingBalance = openingBalance,
        openingBalanceDate = openingBalanceDate,
        isArchived = isArchived,
        isLegacyDefault = isLegacyDefault,
        legacyCode = legacyCode,
        colorHex = colorHex,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(domain: FinancialAccount): FinancialAccountEntity = FinancialAccountEntity(
            id = domain.id,
            workspace = domain.workspace,
            name = domain.name,
            categoryType = domain.categoryType.code,
            providerName = domain.providerName,
            nickname = domain.nickname,
            lastDigits = domain.lastDigits,
            openingBalance = domain.openingBalance,
            openingBalanceDate = domain.openingBalanceDate,
            isArchived = domain.isArchived,
            isLegacyDefault = domain.isLegacyDefault,
            legacyCode = domain.legacyCode,
            colorHex = domain.colorHex,
            createdAt = domain.createdAt,
            updatedAt = domain.updatedAt
        )

        fun defaultSeedEntities(nowMillis: Long = System.currentTimeMillis()): List<FinancialAccountEntity> {
            val workspaces = listOf("PERSONAL", "BUSINESS")
            val result = mutableListOf<FinancialAccountEntity>()
            for (ws in workspaces) {
                val prefix = ws.lowercase()
                result += FinancialAccountEntity(
                    id = "${prefix}_cash",
                    workspace = ws,
                    name = "Cash",
                    categoryType = AccountCategoryType.CASH.code,
                    providerName = "Cash",
                    nickname = null,
                    lastDigits = null,
                    openingBalance = 0.0,
                    openingBalanceDate = null,
                    isArchived = false,
                    isLegacyDefault = true,
                    legacyCode = "cash",
                    colorHex = 0xFF00897BL,
                    createdAt = nowMillis,
                    updatedAt = nowMillis
                )
                result += FinancialAccountEntity(
                    id = "${prefix}_bkash",
                    workspace = ws,
                    name = "bKash",
                    categoryType = AccountCategoryType.MOBILE_BANKING.code,
                    providerName = "bKash",
                    nickname = null,
                    lastDigits = null,
                    openingBalance = 0.0,
                    openingBalanceDate = null,
                    isArchived = false,
                    isLegacyDefault = true,
                    legacyCode = "bkash",
                    colorHex = 0xFFD81B60L,
                    createdAt = nowMillis,
                    updatedAt = nowMillis
                )
                result += FinancialAccountEntity(
                    id = "${prefix}_nagad",
                    workspace = ws,
                    name = "Nagad",
                    categoryType = AccountCategoryType.MOBILE_BANKING.code,
                    providerName = "Nagad",
                    nickname = null,
                    lastDigits = null,
                    openingBalance = 0.0,
                    openingBalanceDate = null,
                    isArchived = false,
                    isLegacyDefault = true,
                    legacyCode = "nagad",
                    colorHex = 0xFFED1C24L,
                    createdAt = nowMillis,
                    updatedAt = nowMillis
                )
                result += FinancialAccountEntity(
                    id = "${prefix}_bank",
                    workspace = ws,
                    name = "Bank Account",
                    categoryType = AccountCategoryType.BANK.code,
                    providerName = "Bank",
                    nickname = null,
                    lastDigits = null,
                    openingBalance = 0.0,
                    openingBalanceDate = null,
                    isArchived = false,
                    isLegacyDefault = true,
                    legacyCode = "bank",
                    colorHex = 0xFF1E88E5L,
                    createdAt = nowMillis,
                    updatedAt = nowMillis
                )
            }
            return result
        }
    }
}
