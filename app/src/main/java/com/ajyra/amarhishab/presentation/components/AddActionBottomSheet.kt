package com.ajyra.amarhishab.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddActionBottomSheet(
    isBengali: Boolean,
    onDismiss: () -> Unit,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onTransferMoney: () -> Unit,
    onAddDebtRecord: () -> Unit
) {
    val colors = AmarTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceCard,
        shape = RoundedCornerShape(topStart = AmarRadius.sheet, topEnd = AmarRadius.sheet),
        modifier = Modifier.testTag("add_action_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isBengali) "নতুন হিসাব যোগ করুন" else "Quick Record Action",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = if (isBengali) "আপনি কোন ধরনের হিসাব যুক্ত করতে চান তা নির্বাচন করুন"
                else "Choose a workflow to record money movement accurately",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))

            AddMenuOptionRow(
                icon = Icons.Default.ArrowDownward,
                accentColor = colors.positive,
                title = if (isBengali) "আয় যোগ করুন" else "Add Income",
                subtitle = if (isBengali) "বেতন, ব্যবসা বা নতুন উপার্জন" else "Record salary, sales, or earned income",
                testTag = "add_sheet_income",
                onClick = onAddIncome
            )
            AddMenuOptionRow(
                icon = Icons.Default.ArrowUpward,
                accentColor = colors.negative,
                title = if (isBengali) "ব্যয় যোগ করুন" else "Add Expense",
                subtitle = if (isBengali) "দৈনন্দিন খরচ বা বিল পরিশোধ" else "Track daily spending, bills, or purchases",
                testTag = "add_sheet_expense",
                onClick = onAddExpense
            )
            AddMenuOptionRow(
                icon = Icons.Default.SyncAlt,
                accentColor = colors.info,
                title = if (isBengali) "টাকা ট্রান্সফার" else "Transfer Money",
                subtitle = if (isBengali) "ব্যাংক, বিকাশ, নগদ বা ক্যাশের মধ্যে স্থানান্তর" else "Move funds between your wallets or bank accounts",
                testTag = "add_sheet_transfer",
                onClick = onTransferMoney
            )
            AddMenuOptionRow(
                icon = Icons.Default.Handshake,
                accentColor = colors.primary,
                title = if (isBengali) "ধার / পাওনা রেকর্ড যোগ করুন" else "Add Debt / Lending Record",
                subtitle = if (isBengali) "টাকা ধার দেওয়া বা নেওয়ার হিসাব রাখুন" else "Record money lent or borrowed without affecting income",
                testTag = "add_sheet_debt",
                onClick = onAddDebtRecord
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun AddMenuOptionRow(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = AmarTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(AmarRadius.lg))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(AmarRadius.lg),
        color = colors.surfaceElevated,
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(AmarRadius.md))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
