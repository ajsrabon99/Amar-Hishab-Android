package com.ajyra.amarhishab.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.ajyra.amarhishab.presentation.viewmodel.PeriodDialogState
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme
import com.ajyra.amarhishab.ui.theme.tabular
import com.ajyra.amarhishab.utils.CurrencyFormatter

@Composable
fun PeriodTransitionDialogs(
    dialogState: PeriodDialogState,
    isProcessing: Boolean,
    errorMessage: String?,
    isBengali: Boolean,
    onStartNewMonth: () -> Unit,
    onContinuePreviousPeriod: () -> Unit,
    onAcceptCarryForward: () -> Unit,
    onDeclineCarryForward: () -> Unit,
    onDismissError: () -> Unit
) {
    val colors = AmarTheme.colors
    when (dialogState) {
        PeriodDialogState.None -> {
            if (!errorMessage.isNullOrBlank()) {
                AlertDialog(
                    onDismissRequest = onDismissError,
                    containerColor = colors.surfaceCard,
                    shape = RoundedCornerShape(AmarRadius.xl),
                    modifier = Modifier.testTag("period_transition_error_dialog"),
                    title = {
                        Text(
                            text = if (isBengali) "হিসাবকাল সতর্কতা" else "Accounting Period Notice",
                            fontWeight = FontWeight.Bold,
                            color = colors.negative
                        )
                    },
                    text = {
                        Text(text = errorMessage, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    },
                    confirmButton = {
                        Button(
                            onClick = onDismissError,
                            shape = RoundedCornerShape(AmarRadius.md),
                            modifier = Modifier.testTag("btn_dismiss_period_error")
                        ) {
                            Text(if (isBengali) "ঠিক আছে" else "OK")
                        }
                    }
                )
            }
        }

        is PeriodDialogState.MonthTransitionChoice -> {
            val activeLabel = PeriodUiFormatter.formatPeriodRangeLabel(dialogState.activePeriod)
            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                ),
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                modifier = Modifier.testTag("month_transition_dialog"),
                title = {
                    Text(
                        text = if (isBengali) "নতুন মাস শুরু হয়েছে" else "New Month Started",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBengali) {
                                "নতুন ক্যালেন্ডার মাস (${dialogState.currentCalendarMonth}) শুরু হয়েছে। আপনি কি নতুন হিসাবকাল শুরু করতে চান, নাকি পূর্ববর্তী ($activeLabel) হিসাবকাল চালিয়ে যেতে চান?"
                            } else {
                                "Calendar month ${dialogState.currentCalendarMonth} has begun. Choose whether to close $activeLabel and start a new accounting month, or keep continuing the previous period."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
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
                                    text = if (isBengali) {
                                        "• নতুন মাস শুরু: পূর্ববর্তী মাস আর্কাইভ হবে এবং অবশিষ্ট ব্যালেন্স থাকলে জের হিসেবে আনার সুযোগ পাবেন।"
                                    } else {
                                        "• Start New Month: Archives the previous month and offers carry-forward if balance > 0."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = if (isBengali) {
                                        "• আগের হিসাব চালিয়ে যান: চলমান হিসাবকালটি নতুন মাসেও বর্ধিত থাকবে।"
                                    } else {
                                        "• Continue Previous: Extends your open accounting period into ${dialogState.currentCalendarMonth}."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        if (!errorMessage.isNullOrBlank()) {
                            InlineDialogErrorBanner(
                                message = errorMessage,
                                isBengali = isBengali,
                                onDismiss = onDismissError
                            )
                        }
                        if (isProcessing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primary
                                )
                                Text(
                                    text = if (isBengali) "প্রক্রিয়াকরণ হচ্ছে..." else "Processing...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onStartNewMonth,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_start_new_month")
                        ) {
                            Text(if (isBengali) "নতুন মাস শুরু করুন" else "Start New Month")
                        }
                        OutlinedButton(
                            onClick = onContinuePreviousPeriod,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(AmarRadius.md),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_continue_previous_month")
                        ) {
                            Text(if (isBengali) "আগের হিসাব চালিয়ে যান" else "Continue Previous Accounting")
                        }
                    }
                }
            )
        }

        is PeriodDialogState.CarryForwardDecision -> {
            val formattedAmount = CurrencyFormatter.format(dialogState.availableBalance, isBengali)
            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                ),
                containerColor = colors.surfaceCard,
                shape = RoundedCornerShape(AmarRadius.xl),
                modifier = Modifier.testTag("carry_forward_dialog"),
                title = {
                    Text(
                        text = if (isBengali) "নতুন মাস শুরু হয়েছে!" else "New Month Started!",
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBengali) {
                                "আপনার আগের মাসের (${dialogState.previousPeriod.periodKey}) অবশিষ্ট ব্যালেন্স ছিল $formattedAmount। আপনি কি এই পরিমাণ টাকা নতুন মাসের (${dialogState.activePeriod.periodKey}) প্রারম্ভিক জের হিসেবে যোগ করতে চান?"
                            } else {
                                "Your previous month's (${dialogState.previousPeriod.periodKey}) available balance was $formattedAmount. Would you like to add this amount to your new month's balance?"
                            },
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = colors.textSecondary
                        )
                        Surface(
                            shape = RoundedCornerShape(AmarRadius.md),
                            color = colors.primarySubtle,
                            border = BorderStroke(AmarBorderWidth.hairline, colors.primary.copy(alpha = 0.25f))
                        ) {
                            Text(
                                text = if (isBengali) {
                                    "এটি শুধুমাত্র প্রারম্ভিক জের (Opening Balance) হিসেবে যুক্ত হবে এবং নতুন অর্জিত আয়ে গণনা হবে না।"
                                } else {
                                    "Adding this creates an Opening Balance entry only and will not be counted as newly earned income."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        if (!errorMessage.isNullOrBlank()) {
                            InlineDialogErrorBanner(
                                message = errorMessage,
                                isBengali = isBengali,
                                onDismiss = onDismissError
                            )
                        }
                        if (isProcessing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primary
                                )
                                Text(
                                    text = if (isBengali) "প্রক্রিয়াকরণ হচ্ছে..." else "Applying carry-forward...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onAcceptCarryForward,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(AmarRadius.md),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_accept_carry_forward")
                        ) {
                            Text(if (isBengali) "হ্যাঁ, যোগ করুন" else "Yes, Add Balance")
                        }
                        OutlinedButton(
                            onClick = onDeclineCarryForward,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(AmarRadius.md),
                            border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_decline_carry_forward")
                        ) {
                            Text(if (isBengali) "না, নতুন করে শুরু করুন" else "No, Start Fresh")
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun InlineDialogErrorBanner(
    message: String,
    isBengali: Boolean,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            TextButton(onClick = onDismiss) {
                Text(if (isBengali) "বাতিল" else "Dismiss")
            }
        }
    }
}
