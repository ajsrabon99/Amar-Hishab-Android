package com.ajyra.amarhishab.model

import com.ajyra.amarhishab.utils.MoneyMath

enum class AccountCategoryType(
    val code: String,
    val titleEn: String,
    val titleBn: String,
    val defaultColorHex: Long
) {
    CASH("CASH", "Cash", "নগদ / ক্যাশ", 0xFF00897BL),
    MOBILE_BANKING("MOBILE_BANKING", "Mobile Banking", "মোবাইল ব্যাংকিং", 0xFFD81B60L),
    BANK("BANK", "Bank", "ব্যাংক অ্যাকাউন্ট", 0xFF1E88E5L),
    OTHER("OTHER", "Other", "অন্যান্য", 0xFF6366F1L);

    fun suggestedProviders(): List<String> = when (this) {
        CASH -> listOf("Cash", "Petty Cash", "Office Vault")
        MOBILE_BANKING -> listOf("bKash", "Nagad", "Rocket", "Upay", "Other")
        BANK -> listOf(
            "BRAC Bank",
            "City Bank",
            "Dutch-Bangla Bank",
            "Eastern Bank",
            "Islami Bank Bangladesh",
            "Sonali Bank",
            "Other"
        )
        OTHER -> listOf("Card / Prepaid", "MFS Wallet", "Savings Box", "Other")
    }

    companion object {
        fun fromCodeOrNull(code: String?): AccountCategoryType? {
            if (code.isNullOrBlank()) return null
            val trimmed = code.trim()
            return entries.firstOrNull {
                it.code.equals(trimmed, ignoreCase = true) || it.name.equals(trimmed, ignoreCase = true)
            }
        }

        fun fromCode(code: String?): AccountCategoryType = fromCodeOrNull(code) ?: OTHER
    }
}

data class FinancialAccount(
    val id: String,
    val workspace: String = Workspace.PERSONAL.id,
    val name: String,
    val categoryType: AccountCategoryType,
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
    val displayTitle: String
        get() = nickname?.takeIf { it.isNotBlank() }?.let { "$name ($it)" } ?: name

    val subtitleLabel: String
        get() = buildString {
            append(providerName.ifBlank { categoryType.titleEn })
            if (!lastDigits.isNullOrBlank()) {
                append(" •••• ")
                append(lastDigits.trim())
            }
        }

    val effectiveColorHex: Long
        get() = colorHex ?: when {
            providerName.contains("bkash", ignoreCase = true) || legacyCode == "bkash" -> 0xFFD81B60L
            providerName.contains("nagad", ignoreCase = true) || legacyCode == "nagad" -> 0xFFED1C24L
            providerName.contains("rocket", ignoreCase = true) -> 0xFF8E24AAL
            providerName.contains("upay", ignoreCase = true) -> 0xFFF59E0BL
            else -> categoryType.defaultColorHex
        }
}

data class AccountBalanceSummary(
    val account: FinancialAccount,
    val balance: Double,
    val balancePoisha: Long,
    val transactionCount: Int = 0
)

data class AccountDependencySummary(
    val accountId: String,
    val transactionCount: Int = 0,
    val transferOutCount: Int = 0,
    val transferInCount: Int = 0,
    val debtCount: Int = 0,
    val repaymentCount: Int = 0,
    val hasOpeningBalance: Boolean = false
) {
    val totalReferences: Int
        get() = transactionCount + transferOutCount + transferInCount + debtCount + repaymentCount + if (hasOpeningBalance) 1 else 0

    val hasDependencies: Boolean
        get() = totalReferences > 0
}

sealed class AccountHistoryEntry(
    open val id: String,
    open val date: String,
    open val createdAt: Long,
    open val amount: Double,
    open val isPositiveForAccount: Boolean
) {
    data class TransactionEntry(
        val transaction: Transaction,
        override val isPositiveForAccount: Boolean
    ) : AccountHistoryEntry(
        id = transaction.id,
        date = transaction.date,
        createdAt = transaction.createdAt,
        amount = transaction.amount,
        isPositiveForAccount = isPositiveForAccount
    )

    data class DebtPrincipalEntry(
        val debt: DebtRecord,
        override val isPositiveForAccount: Boolean
    ) : AccountHistoryEntry(
        id = "debt_${debt.id}",
        date = debt.date,
        createdAt = debt.createdAt,
        amount = debt.originalAmount,
        isPositiveForAccount = isPositiveForAccount
    )

    data class DebtRepaymentEntry(
        val repayment: DebtRepayment,
        val personName: String,
        val direction: DebtDirection,
        override val isPositiveForAccount: Boolean
    ) : AccountHistoryEntry(
        id = "rep_${repayment.id}",
        date = repayment.date,
        createdAt = repayment.createdAt,
        amount = repayment.amount,
        isPositiveForAccount = isPositiveForAccount
    )
}

enum class DebtDirection(
    val code: String,
    val titleEn: String,
    val titleBn: String,
    val actionLabelEn: String,
    val actionLabelBn: String
) {
    LENT(
        code = "LENT",
        titleEn = "Money Lent",
        titleBn = "ধার দেওয়া",
        actionLabelEn = "I Lent Money",
        actionLabelBn = "আমি টাকা ধার দিয়েছি"
    ),
    BORROWED(
        code = "BORROWED",
        titleEn = "Money Borrowed",
        titleBn = "ধার নেওয়া",
        actionLabelEn = "I Borrowed Money",
        actionLabelBn = "আমি টাকা ধার নিয়েছি"
    );

    companion object {
        fun fromCodeOrNull(code: String?): DebtDirection? {
            if (code.isNullOrBlank()) return null
            val trimmed = code.trim()
            return entries.firstOrNull {
                it.code.equals(trimmed, ignoreCase = true) || it.name.equals(trimmed, ignoreCase = true)
            }
        }

        fun fromCode(code: String?): DebtDirection = fromCodeOrNull(code) ?: LENT
    }
}

enum class DebtStatus(val code: String, val labelEn: String, val labelBn: String) {
    ACTIVE("ACTIVE", "Active", "চলমান"),
    PARTIALLY_SETTLED("PARTIALLY_SETTLED", "Partially Settled", "আংশিক পরিশোধিত"),
    FULLY_SETTLED("FULLY_SETTLED", "Fully Settled", "সম্পূর্ণ পরিশোধিত"),
    OVERDUE("OVERDUE", "Overdue", "মেয়াদোত্তীর্ণ")
}

enum class DebtFilterType(val labelEn: String, val labelBn: String) {
    ALL("All", "সব"),
    LENT("Money Lent", "ধার দেওয়া"),
    BORROWED("Money Borrowed", "ধার নেওয়া"),
    ACTIVE("Active", "চলমান"),
    SETTLED("Settled", "পরিশোধিত"),
    OVERDUE("Overdue", "মেয়াদোত্তীর্ণ")
}

data class DebtRecord(
    val id: String,
    val workspace: String = Workspace.PERSONAL.id,
    val direction: DebtDirection,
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
)

data class DebtRepayment(
    val id: String,
    val debtId: String,
    val workspace: String = Workspace.PERSONAL.id,
    val amount: Double,
    val accountId: String,
    val date: String,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class DebtRecordWithSummary(
    val debt: DebtRecord,
    val repayments: List<DebtRepayment>,
    val accountDisplayName: String,
    val repaidAmount: Double,
    val repaidPoisha: Long,
    val remainingAmount: Double,
    val remainingPoisha: Long,
    val status: DebtStatus
) {
    val originalPoisha: Long get() = MoneyMath.toPoisha(debt.originalAmount)
    val progressFraction: Float
        get() = if (originalPoisha <= 0L) 0f else (repaidPoisha.toFloat() / originalPoisha.toFloat()).coerceIn(0f, 1f)
}

data class DebtOverviewSummary(
    val totalLent: Double = 0.0,
    val totalBorrowed: Double = 0.0,
    val receivableRemaining: Double = 0.0,
    val payableRemaining: Double = 0.0,
    val overdueReceivableAmount: Double = 0.0,
    val overdueReceivableCount: Int = 0,
    val overduePayableAmount: Double = 0.0,
    val overduePayableCount: Int = 0,
    val activeCount: Int = 0,
    val settledCount: Int = 0,
    val overdueCount: Int = 0
) {
    val netPosition: Double
        get() = MoneyMath.subtractBdt(receivableRemaining, payableRemaining)
}
