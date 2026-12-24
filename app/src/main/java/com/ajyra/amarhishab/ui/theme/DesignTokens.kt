package com.ajyra.amarhishab.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

object AmarSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    val screenHorizontal = 16.dp
    val sectionGap = 16.dp
    val cardPadding = 16.dp
    val compactCardPadding = 12.dp
}

object AmarRadius {
    val xs = 6.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val sheet = 24.dp
    val pill = 999.dp
}

object AmarElevation {
    val none = 0.dp
    val subtle = 1.dp
    val nav = 2.dp
    val sheet = 6.dp
}

object AmarBorderWidth {
    val hairline = 1.dp
    val focused = 1.5.dp
}

object AmarIconSize {
    val xs = 14.dp
    val sm = 16.dp
    val md = 18.dp
    val lg = 20.dp
    val xl = 24.dp
}

object AmarTouchTarget {
    val minimum = 48.dp
    val compactButton = 40.dp
    val primaryButton = 50.dp
}

val AmarShapes = Shapes(
    extraSmall = RoundedCornerShape(AmarRadius.xs),
    small = RoundedCornerShape(AmarRadius.sm),
    medium = RoundedCornerShape(AmarRadius.md),
    large = RoundedCornerShape(AmarRadius.lg),
    extraLarge = RoundedCornerShape(AmarRadius.sheet)
)

@Immutable
data class AmarColors(
    val isDark: Boolean,
    val primary: Color,
    val primarySubtle: Color,
    val accentTeal: Color,
    val accentTealSubtle: Color,
    val surfaceCanvas: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val positive: Color,
    val positiveSubtle: Color,
    val negative: Color,
    val negativeSubtle: Color,
    val warning: Color,
    val warningSubtle: Color,
    val info: Color,
    val infoSubtle: Color,
    val workspacePersonal: Color,
    val workspaceBusiness: Color
)

val LightAmarColors = AmarColors(
    isDark = false,
    primary = Color(0xFF3B5AFB),
    primarySubtle = Color(0xFF3B5AFB).copy(alpha = 0.10f),
    accentTeal = Color(0xFF0D9488),
    accentTealSubtle = Color(0xFF0D9488).copy(alpha = 0.10f),
    surfaceCanvas = Color(0xFFF6F8FB),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF8FAFC),
    surfaceSubtle = Color(0xFFEEF2F7),
    borderSubtle = Color(0xFFE2E8F0),
    borderStrong = Color(0xFFCBD5E1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textTertiary = Color(0xFF64748B),
    positive = Color(0xFF059669),
    positiveSubtle = Color(0xFF059669).copy(alpha = 0.10f),
    negative = Color(0xFFE11D48),
    negativeSubtle = Color(0xFFE11D48).copy(alpha = 0.10f),
    warning = Color(0xFFD97706),
    warningSubtle = Color(0xFFD97706).copy(alpha = 0.11f),
    info = Color(0xFF2563EB),
    infoSubtle = Color(0xFF2563EB).copy(alpha = 0.10f),
    workspacePersonal = Color(0xFF3B5AFB),
    workspaceBusiness = Color(0xFF0D9488)
)

val DarkAmarColors = AmarColors(
    isDark = true,
    primary = Color(0xFF5B76FF),
    primarySubtle = Color(0xFF5B76FF).copy(alpha = 0.15f),
    accentTeal = Color(0xFF2DD4BF),
    accentTealSubtle = Color(0xFF2DD4BF).copy(alpha = 0.14f),
    surfaceCanvas = Color(0xFF0B0F17),
    surfaceCard = Color(0xFF121826),
    surfaceElevated = Color(0xFF1A2234),
    surfaceSubtle = Color(0xFF1E293B),
    borderSubtle = Color(0xFF1F2A3E),
    borderStrong = Color(0xFF2E3C56),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textTertiary = Color(0xFF64748B),
    positive = Color(0xFF10B981),
    positiveSubtle = Color(0xFF10B981).copy(alpha = 0.14f),
    negative = Color(0xFFFB7185),
    negativeSubtle = Color(0xFFFB7185).copy(alpha = 0.14f),
    warning = Color(0xFFFBBF24),
    warningSubtle = Color(0xFFFBBF24).copy(alpha = 0.14f),
    info = Color(0xFF60A5FA),
    infoSubtle = Color(0xFF60A5FA).copy(alpha = 0.14f),
    workspacePersonal = Color(0xFF6B85FF),
    workspaceBusiness = Color(0xFF2DD4BF)
)

val LocalAmarColors = staticCompositionLocalOf { LightAmarColors }

object AmarTheme {
    val colors: AmarColors
        @Composable
        @ReadOnlyComposable
        get() {
            val provided = LocalAmarColors.current
            // Fallback seamlessly if a test renders a composable inside a bare MaterialTheme
            val materialDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            return if (provided.isDark == materialDark) {
                provided
            } else if (materialDark) {
                DarkAmarColors
            } else {
                LightAmarColors
            }
        }
}
