package com.ajyra.amarhishab.presentation.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(
    val route: String,
    val titleEn: String,
    val titleBn: String,
    val icon: ImageVector? = null,
    val unselectedIcon: ImageVector? = icon
) {
    object Home : Screen("home", "Home", "হোম", Icons.Filled.Home, Icons.Outlined.Home)
    object Transactions : Screen("transactions", "Transactions", "লেনদেন", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong)
    object Add : Screen("add_menu", "Add", "যোগ", Icons.Filled.Add, Icons.Filled.Add)
    object Reports : Screen("reports", "Reports", "রিপোর্ট", Icons.Filled.Assessment, Icons.Outlined.Assessment)
    object Account : Screen("account", "Account", "অ্যাকাউন্ট", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet)
    object Profile : Screen("profile", "Profile", "প্রোফাইল", Icons.Filled.Person, Icons.Outlined.Person)

    object AddTransaction : Screen("add_transaction/{isExpense}", "Add", "যুক্ত করুন", null) {
        fun createRoute(isExpense: Boolean): String = "add_transaction/$isExpense"
    }

    object EditTransaction : Screen("edit_transaction/{transactionId}", "Edit", "সম্পাদনা", null) {
        fun createRoute(transactionId: String): String = "edit_transaction/$transactionId"
    }

    object Transfer : Screen("transfer", "Transfer", "ট্রান্সফার", null)
    object Settings : Screen("settings", "Settings", "সেটিংস", null)
    object Notifications : Screen("notifications", "Notifications", "বিজ্ঞপ্তি", null)
    object NotificationCenter : Screen("notification_center", "Notification & Automation Center", "বিজ্ঞপ্তি ও অটোমেশন সেন্টার", null)
    object Statement : Screen("statement", "Download Statement", "স্টেটমেন্ট ডাউনলোড", null)
    object ImportData : Screen("import_data", "Import Data", "ডেটা ইমপোর্ট", null)
    object CustomCategories : Screen("custom_categories", "Custom Categories", "কাস্টম ক্যাটাগরি", null)
    object SavingsGoals : Screen("savings_goals", "Savings Goals", "সঞ্চয় লক্ষ্য", null)
    object SmartSpending : Screen("smart_spending", "Smart Spending", "স্মার্ট খরচ পরিকল্পনা", null)

    object AccountDetail : Screen("account_detail/{accountId}", "Account Details", "অ্যাকাউন্ট বিবরণ", null) {
        fun createRoute(accountId: String): String = "account_detail/${Uri.encode(accountId)}"
    }

    object AddEditAccount : Screen("add_edit_account?accountId={accountId}", "Account", "অ্যাকাউন্ট", null) {
        fun createRoute(accountId: String? = null): String =
            if (accountId.isNullOrBlank()) "add_edit_account"
            else "add_edit_account?accountId=${Uri.encode(accountId)}"
    }

    object DebtDashboard : Screen("debts", "Debt & Lending", "ধার ও পাওনা", null)

    object AddEditDebt : Screen("add_edit_debt?debtId={debtId}&direction={direction}", "Debt Record", "ধার রেকর্ড", null) {
        fun createRoute(debtId: String? = null, direction: String? = null): String {
            val params = mutableListOf<String>()
            if (!debtId.isNullOrBlank()) params += "debtId=${Uri.encode(debtId)}"
            if (!direction.isNullOrBlank()) params += "direction=${Uri.encode(direction)}"
            return if (params.isEmpty()) "add_edit_debt" else "add_edit_debt?${params.joinToString("&")}"
        }
    }

    object DebtDetail : Screen("debt_detail/{debtId}", "Debt Details", "ধার বিবরণ", null) {
        fun createRoute(debtId: String): String = "debt_detail/${Uri.encode(debtId)}"
    }
}
