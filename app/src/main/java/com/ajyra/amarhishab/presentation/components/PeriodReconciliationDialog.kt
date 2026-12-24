package com.ajyra.amarhishab.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.ajyra.amarhishab.data.repository.ArchivedTransactionMutation
import com.ajyra.amarhishab.data.repository.ReconciliationMode
import com.ajyra.amarhishab.model.Transaction
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.presentation.viewmodel.ArchivedReconciliationUiState
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter
import com.ajyra.amarhishab.utils.MoneyMath

@Composable
fun ArchivedReconciliationDialog(
    state: ArchivedReconciliationUiState,
    isBengali: Boolean,
    onConfirm: (ReconciliationMode) -> Unit,
    onCancel: () -> Unit
) {
    val colors = AmarTheme.colors
    when (state) {
        ArchivedReconciliationUiState.Idle,
        is ArchivedReconciliationUiState.Completed -> return

        ArchivedReconciliationUiState.Committing -> {
            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                modifier = Modifier.testTag("archived_reconciliation_committing"),
                title = {
                    Text(
                        text = if (isBengali) "সমন্বয় সংরক্ষণ হচ্ছে..." else "Applying Reconciliation...",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                        Text(
                            text = if (isBengali)
                                "হিসাবকাল এবং পরবর্তী মাসের জের আপডেট করা হচ্ছে।"
                            else
                                "Updating archived period and cascading balances atomically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                },
                confirmButton = {}
            )
            return
        }

        is ArchivedReconciliationUiState.Error -> {
            AlertDialog(
                onDismissRequest = onCancel,
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                modifier = Modifier.testTag("archived_reconciliation_error"),
                title = {
                    Text(
                        text = if (isBengali) "সমন্বয় ব্যর্থ হয়েছে" else "Reconciliation Error",
                        fontWeight = FontWeight.Bold,
                        color = colors.negative
                    )
                },
                text = {
                    Text(
                        text = if (isBengali) state.messageBn else state.messageEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onCancel,
                        shape = RoundedCornerShape(AmarRadius.md),
                        modifier = Modifier.testTag("btn_reconcile_error_dismiss")
                    ) {
                        Text(if (isBengali) "ঠিক আছে" else "OK")
                    }
                }
            )
            return
        }

        is ArchivedReconciliationUiState.Confirming -> Unit
    }

    val preview = state.preview
    val mutation = state.mutation
    val originalTx = state.originalTransaction
    val hasVarianceImpact = preview.impactedPeriods.any {
        MoneyMath.toPoisha(it.proposedVarianceIfUnsynced) != 0L
    }

    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
        containerColor = colors.surfaceCard,
        shape = RoundedCornerShape(AmarRadius.xl),
        modifier = Modifier.testTag("archived_reconciliation_dialog"),
        title = {
            Text(
                text = if (isBengali) "আর্কাইভ করা মাস সমন্বয় করুন" else "Reconcile Archived Month",
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(AmarRadius.md),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isBengali)
                                "লক্ষ্য হিসাবকাল: ${preview.targetPeriodKey}"
                            else
                                "Target Period: ${preview.targetPeriodKey}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${CurrencyFormatter.format(preview.oldTargetBalance, isBengali)} -> ${CurrencyFormatter.format(preview.newTargetBalance, isBengali)}",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = if (preview.deltaAmount >= 0.0) colors.positive else colors.negative
                        )
                    }
                }

                TransactionMutationSummaryCard(
                    mutation = mutation,
                    originalTransaction = originalTx,
                    isBengali = isBengali
                )

                if (preview.impactedPeriods.isNotEmpty()) {
                    Text(
                        text = if (isBengali) "প্রভাবিত পরবর্তী হিসাবকালসমূহ:" else "Affected Following Months:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    preview.impactedPeriods.forEach { child ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reconcile_impacted_${child.periodKey}"),
                            shape = RoundedCornerShape(AmarRadius.md),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle),
                            color = colors.surfaceElevated
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = child.periodKey,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isBengali) {
                                        "প্রারম্ভিক জের: ${CurrencyFormatter.format(child.currentOpeningBalance, true)} -> ${CurrencyFormatter.format(child.proposedOpeningBalance, true)}"
                                    } else {
                                        "Opening: ${CurrencyFormatter.format(child.currentOpeningBalance, false)} -> ${CurrencyFormatter.format(child.proposedOpeningBalance, false)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isBengali) {
                                        "চূড়ান্ত ব্যালেন্স: ${CurrencyFormatter.format(child.currentFinalBalance, true)} -> ${CurrencyFormatter.format(child.proposedFinalBalance, true)}"
                                    } else {
                                        "Final Balance: ${CurrencyFormatter.format(child.currentFinalBalance, false)} -> ${CurrencyFormatter.format(child.proposedFinalBalance, false)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = colors.textSecondary
                                )
                                if (MoneyMath.toPoisha(child.proposedVarianceIfUnsynced) != 0L) {
                                    Text(
                                        text = if (isBengali) {
                                            "সমন্বয় না করলে পার্থক্য: ${CurrencyFormatter.format(child.proposedVarianceIfUnsynced, true)}"
                                        } else {
                                            "Unsynced variance if skipped: ${CurrencyFormatter.format(child.proposedVarianceIfUnsynced, false)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = colors.warning,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    if (hasVarianceImpact) {
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.md),
                            color = colors.warningSubtle,
                            border = BorderStroke(AmarBorderWidth.hairline, colors.warning.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = if (isBengali) {
                                    "\"শুধু এই মাসে সংরক্ষণ করুন\" বেছে নিলে পরবর্তী মাসগুলোর প্রারম্ভিক জের অপরিবর্তিত থাকবে এবং ব্যালেন্সে পার্থক্য (Variance) দেখা যাবে।"
                                } else {
                                    "Choosing \"Save Only This Month\" keeps downstream opening balances unchanged and records a carry-forward variance."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (isBengali) {
                            "কোনো পরবর্তী মাসের ক্যারি-ফরোয়ার্ড এতে প্রভাবিত হচ্ছে না। সংরক্ষণ নিশ্চিত করুন।"
                        } else {
                            "No downstream carry-forward periods are affected. Confirm how you want to apply this change."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (preview.impactedPeriods.isNotEmpty()) {
                    Button(
                        onClick = { onConfirm(ReconciliationMode.SYNC_FOLLOWING_MONTHS) },
                        shape = RoundedCornerShape(AmarRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_reconcile_sync"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            if (isBengali) "সংরক্ষণ ও পরবর্তী মাস সমন্বয় করুন" else "Save & Sync Following Months"
                        )
                    }
                }
                OutlinedButton(
                    onClick = { onConfirm(ReconciliationMode.SAVE_ONLY_THIS_MONTH) },
                    shape = RoundedCornerShape(AmarRadius.md),
                    border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_reconcile_only_this")
                ) {
                    Text(
                        if (isBengali) "শুধু এই মাসে সংরক্ষণ করুন" else "Save Only This Month"
                    )
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_reconcile_cancel")
                ) {
                    Text(if (isBengali) "বাতিল" else "Cancel", color = colors.textSecondary)
                }
            }
        }
    )
}

@Composable
private fun TransactionMutationSummaryCard(
    mutation: ArchivedTransactionMutation,
    originalTransaction: Transaction?,
    isBengali: Boolean
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reconcile_mutation_details"),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (originalTransaction != null) {
                val origType = typeLabel(originalTransaction.type, isBengali)
                Text(
                    text = if (isBengali) {
                        "মূল লেনদেন: $origType · ${CurrencyFormatter.format(originalTransaction.amount, true)} (${originalTransaction.date})"
                    } else {
                        "Original: $origType · ${CurrencyFormatter.format(originalTransaction.amount, false)} (${originalTransaction.date})"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val proposedLine = when (mutation) {
                is ArchivedTransactionMutation.AddTransaction -> {
                    val t = mutation.transaction
                    val tLabel = typeLabel(t.type, isBengali)
                    if (isBengali) {
                        "নতুন লেনদেন: $tLabel · ${CurrencyFormatter.format(t.amount, true)} (${t.date})"
                    } else {
                        "Proposed Add: $tLabel · ${CurrencyFormatter.format(t.amount, false)} (${t.date})"
                    }
                }
                is ArchivedTransactionMutation.UpdateTransaction -> {
                    val t = mutation.updatedTransaction
                    val tLabel = typeLabel(t.type, isBengali)
                    if (isBengali) {
                        "পরিবর্তিত লেনদেন: $tLabel · ${CurrencyFormatter.format(t.amount, true)} (${t.date})"
                    } else {
                        "Proposed Edit: $tLabel · ${CurrencyFormatter.format(t.amount, false)} (${t.date})"
                    }
                }
                is ArchivedTransactionMutation.DeleteTransaction -> {
                    if (isBengali) "পদক্ষেপ: লেনদেন মুছে ফেলা হবে" else "Proposed Action: Delete Transaction"
                }
            }
            Text(
                text = proposedLine,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun typeLabel(type: TransactionType, isBengali: Boolean): String {
    return when (type) {
        TransactionType.INCOME -> if (isBengali) "আয়" else "Income"
        TransactionType.EXPENSE -> if (isBengali) "ব্যয়" else "Expense"
        TransactionType.TRANSFER -> if (isBengali) "ট্রান্সফার" else "Transfer"
        TransactionType.OPENING_BALANCE -> if (isBengali) "প্রারম্ভিক জের" else "Opening Balance"
        TransactionType.UNKNOWN -> if (isBengali) "অন্যান্য" else "Other"
    }
}
