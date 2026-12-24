package com.ajyra.amarhishab.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajyra.amarhishab.model.Workspace
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme

/**
 * Directly accessible enterprise segmented control for Personal / Business workspace switching.
 * Ensures immediate visual clarity of the active isolated ledger across Home, Accounts, and Debt screens.
 */
@Composable
fun WorkspaceSwitcher(
    activeWorkspace: Workspace,
    isBengali: Boolean,
    onSelectWorkspace: (Workspace) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    personalTestTag: String = "workspace_switch_personal",
    businessTestTag: String = "workspace_switch_business"
) {
    val colors = AmarTheme.colors

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("workspace_segmented_switcher"),
        shape = RoundedCornerShape(AmarRadius.md),
        color = colors.surfaceSubtle,
        border = BorderStroke(AmarBorderWidth.hairline, colors.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WorkspaceSegment(
                label = if (isBengali) "ব্যক্তিগত" else "Personal",
                icon = Icons.Default.Person,
                isSelected = activeWorkspace == Workspace.PERSONAL,
                accentColor = colors.workspacePersonal,
                compact = compact,
                testTag = personalTestTag,
                onClick = { onSelectWorkspace(Workspace.PERSONAL) },
                modifier = Modifier.weight(1f)
            )
            WorkspaceSegment(
                label = if (isBengali) "ব্যবসায়িক" else "Business",
                icon = Icons.Default.BusinessCenter,
                isSelected = activeWorkspace == Workspace.BUSINESS,
                accentColor = colors.workspaceBusiness,
                compact = compact,
                testTag = businessTestTag,
                onClick = { onSelectWorkspace(Workspace.BUSINESS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun WorkspaceSegment(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    accentColor: Color,
    compact: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AmarTheme.colors
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) colors.surfaceCard else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "ws_container_$testTag"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) accentColor else colors.textSecondary,
        animationSpec = tween(durationMillis = 180),
        label = "ws_content_$testTag"
    )
    val borderColor = if (isSelected) colors.borderStrong else Color.Transparent
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 40.dp else 44.dp)
            .clip(RoundedCornerShape(AmarRadius.sm + 2.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accentColor),
                role = Role.Tab,
                onClick = onClick
            )
            .semantics { selected = isSelected }
            .testTag(testTag),
        shape = RoundedCornerShape(AmarRadius.sm + 2.dp),
        color = containerColor,
        border = if (isSelected) BorderStroke(AmarBorderWidth.hairline, borderColor) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) accentColor.copy(alpha = 0.14f) else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
