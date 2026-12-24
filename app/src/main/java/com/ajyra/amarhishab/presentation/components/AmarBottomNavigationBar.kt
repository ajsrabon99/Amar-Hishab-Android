package com.ajyra.amarhishab.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ajyra.amarhishab.presentation.navigation.Screen
import com.ajyra.amarhishab.ui.theme.AmarBorderWidth
import com.ajyra.amarhishab.ui.theme.AmarRadius
import com.ajyra.amarhishab.ui.theme.AmarTheme

@Composable
fun AmarBottomNavigationBar(
    items: List<Screen>,
    currentRoute: String?,
    isBengali: Boolean,
    onItemSelected: (Screen) -> Unit,
    onAddClick: (() -> Unit)? = null,
    isAddMenuOpen: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AmarTheme.colors

    val containerColor = colors.surfaceCard
    val topDividerColor = colors.borderSubtle
    val activeAccent = colors.primary
    val activeIndicatorColor = colors.primarySubtle
    val unselectedColor = colors.textTertiary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bottom_navigation_bar"),
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            HorizontalDivider(
                thickness = AmarBorderWidth.hairline,
                color = topDividerColor
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { screen ->
                    if (screen == Screen.Add) {
                        val addInteraction = remember { MutableInteractionSource() }
                        val isPressed by addInteraction.collectIsPressedAsState()
                        val buttonScale by animateFloatAsState(
                            targetValue = when {
                                isPressed -> 0.92f
                                isAddMenuOpen -> 1.06f
                                else -> 1f
                            },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "center_add_scale"
                        )
                        val addBgColor = activeAccent
                        val addIconTint = Color.White
                        val addLabel = if (isBengali) screen.titleBn else screen.titleEn

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                                .clip(RoundedCornerShape(AmarRadius.lg))
                                .clickable(
                                    interactionSource = addInteraction,
                                    indication = ripple(bounded = true, color = activeAccent),
                                    role = Role.Button,
                                    onClick = { onAddClick?.invoke() ?: onItemSelected(screen) }
                                )
                                .padding(vertical = 2.dp)
                                .testTag("nav_item_${screen.route}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .scale(buttonScale),
                                    shape = CircleShape,
                                    color = addBgColor,
                                    shadowElevation = 0.dp,
                                    border = BorderStroke(
                                        width = 1.5.dp,
                                        color = activeAccent.copy(alpha = 0.25f)
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = addLabel,
                                            tint = addIconTint,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = addLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = activeAccent,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        val selected = currentRoute == screen.route
                        val label = if (isBengali) screen.titleBn else screen.titleEn
                        val iconVector = if (selected) {
                            screen.icon
                        } else {
                            screen.unselectedIcon ?: screen.icon
                        }

                        val pillColor by animateColorAsState(
                            targetValue = if (selected) activeIndicatorColor else Color.Transparent,
                            animationSpec = tween(durationMillis = 180),
                            label = "nav_pill_${screen.route}"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (selected) activeAccent else unselectedColor,
                            animationSpec = tween(durationMillis = 180),
                            label = "nav_content_${screen.route}"
                        )

                        val interactionSource = remember { MutableInteractionSource() }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
                                .clip(RoundedCornerShape(AmarRadius.md))
                                .selectable(
                                    selected = selected,
                                    onClick = { onItemSelected(screen) },
                                    role = Role.Tab,
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true, color = activeAccent)
                                )
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("nav_item_${screen.route}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(AmarRadius.pill))
                                    .background(pillColor),
                                contentAlignment = Alignment.Center
                            ) {
                                if (iconVector != null) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = label,
                                        tint = contentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(3.dp))

                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.sp,
                                    letterSpacing = 0.sp
                                ),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
