package com.ajyra.amarhishab.updates

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme

/**
 * Renders Google Play In-App Update UI matching Amar Hishab's Midnight/Night & Light theme.
 * - Shows a polished Compose dialog when an update is available.
 * - Shows a compact non-blocking progress banner during Flexible downloads.
 * - Shows a non-blocking "Restart & Install" banner when a Flexible update finishes downloading.
 */
@Composable
fun InAppUpdateOverlay(
    state: InAppUpdateUiState,
    isBengali: Boolean,
    onUpdateNow: () -> Unit,
    onMaybeLater: () -> Unit,
    onRestartAndInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state) {
        is InAppUpdateUiState.UpdateAvailable -> {
            InAppUpdateDialog(
                isBengali = isBengali,
                isImmediate = state.isImmediate,
                onUpdateNow = onUpdateNow,
                onMaybeLater = onMaybeLater
            )
        }

        is InAppUpdateUiState.ImmediateRequiredRetry -> {
            InAppUpdateDialog(
                isBengali = isBengali,
                isImmediate = true,
                customDescription = state.message,
                onUpdateNow = onUpdateNow,
                onMaybeLater = onMaybeLater
            )
        }

        is InAppUpdateUiState.Downloading -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AmarSpacing.screenHorizontal, vertical = AmarSpacing.md),
                contentAlignment = Alignment.BottomCenter
            ) {
                FlexibleDownloadBanner(
                    progressPercent = state.progressPercent,
                    isBengali = isBengali
                )
            }
        }

        is InAppUpdateUiState.Downloaded -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AmarSpacing.screenHorizontal, vertical = AmarSpacing.md),
                contentAlignment = Alignment.BottomCenter
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = slideInVertically { it / 2 } + fadeIn(),
                    exit = slideOutVertically { it / 2 } + fadeOut()
                ) {
                    FlexibleInstallReadyBanner(
                        isBengali = isBengali,
                        onRestartAndInstall = onRestartAndInstall
                    )
                }
            }
        }

        else -> Unit
    }
}

@Composable
fun InAppUpdateDialog(
    isBengali: Boolean,
    isImmediate: Boolean,
    onUpdateNow: () -> Unit,
    onMaybeLater: () -> Unit,
    customDescription: String? = null
) {
    val colors = AmarTheme.colors

    val titleText = if (isBengali) {
        "নতুন আপডেট পাওয়া গেছে!"
    } else {
        "A New Update Is Available!"
    }

    val bodyText = customDescription ?: if (isBengali) {
        "আমার হিসাবের একটি নতুন সংস্করণ পাওয়া গেছে। সর্বশেষ উন্নতি, নতুন ফিচার ও বাগ ফিক্স পেতে এখনই আপডেট করুন।"
    } else {
        "A newer version of Amar Hishab is available. Update now to enjoy the latest improvements, features, and bug fixes."
    }

    val badgeText = when {
        isImmediate && isBengali -> "গুরুত্বপূর্ণ আপডেট"
        isImmediate -> "Important Update"
        isBengali -> "Google Play আপডেট"
        else -> "Google Play Update"
    }

    Dialog(
        onDismissRequest = {
            if (!isImmediate) onMaybeLater()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isImmediate,
            dismissOnClickOutside = !isImmediate
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("in_app_update_dialog"),
            shape = RoundedCornerShape(AmarRadius.sheet),
            color = colors.surfaceCard,
            border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AmarSpacing.xxl, vertical = AmarSpacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(colors.primarySubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = titleText,
                        tint = colors.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(AmarSpacing.md))

                Surface(
                    shape = RoundedCornerShape(AmarRadius.pill),
                    color = if (isImmediate) colors.warningSubtle else colors.accentTealSubtle
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isImmediate) colors.warning else colors.accentTeal,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(AmarSpacing.md))

                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(AmarSpacing.sm))

                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(AmarSpacing.xl))

                Button(
                    onClick = onUpdateNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("update_dialog_confirm_button"),
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (isBengali) "এখনই আপডেট করুন" else "Update Now",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!isImmediate) {
                    Spacer(modifier = Modifier.height(AmarSpacing.xs))
                    TextButton(
                        onClick = onMaybeLater,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("update_dialog_later_button"),
                        shape = RoundedCornerShape(AmarRadius.md)
                    ) {
                        Text(
                            text = if (isBengali) "পরে করব" else "Maybe Later",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlexibleDownloadBanner(
    progressPercent: Int,
    isBengali: Boolean
) {
    val colors = AmarTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .testTag("in_app_update_download_banner"),
        shape = RoundedCornerShape(AmarRadius.lg),
        color = colors.surfaceElevated,
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderStrong)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AmarSpacing.lg, vertical = AmarSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isBengali) "আপডেট ডাউনলোড হচ্ছে…" else "Downloading update…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$progressPercent%",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(AmarSpacing.sm))
            if (progressPercent > 0) {
                LinearProgressIndicator(
                    progress = { progressPercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(AmarRadius.pill)),
                    color = colors.primary,
                    trackColor = colors.surfaceSubtle
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(AmarRadius.pill)),
                    color = colors.primary,
                    trackColor = colors.surfaceSubtle
                )
            }
        }
    }
}

@Composable
private fun FlexibleInstallReadyBanner(
    isBengali: Boolean,
    onRestartAndInstall: () -> Unit
) {
    val colors = AmarTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .testTag("in_app_update_install_banner"),
        shape = RoundedCornerShape(AmarRadius.lg),
        color = colors.surfaceElevated,
        border = BorderStroke(AmarBorderWidth.hairline, colors.positive)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AmarSpacing.lg, end = AmarSpacing.sm, top = AmarSpacing.sm, bottom = AmarSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.positiveSubtle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DownloadDone,
                    contentDescription = if (isBengali) "আপডেট প্রস্তুত" else "Update Ready",
                    tint = colors.positive,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(AmarSpacing.md))
            Text(
                text = if (isBengali) "আপডেট ইনস্টল করতে প্রস্তুত" else "Update ready to install",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onRestartAndInstall,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("in_app_update_install_button")
            ) {
                Text(
                    text = if (isBengali) "রিস্টার্ট করুন" else "Restart",
                    color = colors.positive,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
