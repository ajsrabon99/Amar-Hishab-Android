package com.ajyra.amarhishab.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import com.ajyra.amarhishab.ads.RewardedPlacement
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarSpacing
import com.ajyra.amarhishab.ui.theme.AmarTheme

/**
 * Voluntary, explicitly opt-in dialog for approved non-monetary Rewarded Ads.
 *
 * Clearly explains the exact non-monetary in-app reward BEFORE loading/showing an ad,
 * and always provides a prominent Skip option that leaves app functionality unaffected.
 */
@Composable
fun RewardedOptInDialog(
    placement: RewardedPlacement,
    isBengali: Boolean,
    isLoading: Boolean = false,
    onWatchAd: () -> Unit,
    onSkip: () -> Unit
) {
    val colors = AmarTheme.colors

    val isSaver = placement == RewardedPlacement.SAVINGS_GOAL_SAVE_MONEY
    val titleText = when {
        isSaver && isBengali -> "সেভার মাইলস্টোন ব্যাজ পান"
        isSaver -> "Claim Saver Milestone Badge"
        isBengali -> "ডেটা গার্ডিয়ান ব্যাজ পান"
        else -> "Claim Data Guardian Badge"
    }

    val descriptionText = when {
        isSaver && isBengali ->
            "আপনার টাকা ইতোমধ্যেই সফলভাবে জমা হয়েছে! ঐচ্ছিকভাবে একটি ছোট ভিডিও বিজ্ঞাপন দেখে +১ নন-মনিটারি সেভার মাইলস্টোন পয়েন্ট ও ব্যাজ আনলক করতে পারেন। এটি কোনো টাকা বা ব্যালেন্স পরিবর্তন করবে না।"
        isSaver ->
            "Your money is already saved! Optionally watch a short video ad to earn +1 non-monetary Saver Milestone Point & Supporter Badge inside Amar Hishab. Skipping will not affect your saved money or balance."
        isBengali ->
            "আপনার ব্যাকআপ ইতোমধ্যেই সফলভাবে পুনরুদ্ধার হয়েছে! ঐচ্ছিকভাবে একটি ছোট ভিডিও বিজ্ঞাপন দেখে +১ নন-মনিটারি ডেটা গার্ডিয়ান পয়েন্ট ও ব্যাজ আনলক করতে পারেন। এটি আপনার কোনো ডেটা বা ব্যালেন্স পরিবর্তন করবে না।"
        else ->
            "Your backup has already been restored! Optionally watch a short video ad to earn +1 non-monetary Data Guardian Point & Supporter Badge inside Amar Hishab. Skipping will not affect your restored data or balance."
    }

    val badgeChipText = if (isBengali) {
        "ঐচ্ছিক • নন-মনিটারি পুরস্কার"
    } else {
        "Optional • Non-Monetary Reward"
    }

    Dialog(
        onDismissRequest = { if (!isLoading) onSkip() },
        properties = DialogProperties(
            dismissOnBackPress = !isLoading,
            dismissOnClickOutside = !isLoading
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag(placement.testTag),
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
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.accentTealSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSaver) Icons.Default.EmojiEvents else Icons.Default.VerifiedUser,
                        contentDescription = titleText,
                        tint = colors.accentTeal,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(AmarSpacing.md))

                Surface(
                    shape = RoundedCornerShape(AmarRadius.pill),
                    color = colors.primarySubtle
                ) {
                    Text(
                        text = badgeChipText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primary,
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
                    text = descriptionText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(AmarSpacing.xl))

                Button(
                    onClick = onWatchAd,
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("rewarded_watch_ad_btn"),
                    shape = RoundedCornerShape(AmarRadius.md),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = Color.White
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = if (isBengali) "বিজ্ঞাপন দেখে ব্যাজ নিন" else "Watch Ad & Claim Badge",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AmarSpacing.xs))

                TextButton(
                    onClick = onSkip,
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("rewarded_skip_ad_btn"),
                    shape = RoundedCornerShape(AmarRadius.md)
                ) {
                    Text(
                        text = if (isBengali) "এড়িয়ে যান" else "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
