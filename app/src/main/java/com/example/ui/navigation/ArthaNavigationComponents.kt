package com.example.ui.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.InsightSeverity
import com.example.data.model.LendingStatus
import com.example.data.model.ObligationStatus
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.AppSection
import com.example.ui.NavGroup
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.viewmodel.FinanceUiState

enum class NavBadgeTone {
    NEUTRAL,
    WARNING,
    CRITICAL
}

@Immutable
data class NavBadge(
    val count: Int,
    val tone: NavBadgeTone,
    val description: String
)

@Immutable
data class NavigationChromeState(
    val netWorthPaise: Long,
    val appLockEnabled: Boolean,
    val badges: Map<AppSection, NavBadge>
)

@Composable
fun rememberNavigationChromeState(uiState: FinanceUiState): NavigationChromeState {
    return remember(
        uiState.metrics.netWorthPaise,
        uiState.userProfile?.appLockEnabled,
        uiState.borrowerSummaries,
        uiState.obligations,
        uiState.loanValuations,
        uiState.proactiveAlerts,
        uiState.smsReviewMetrics.awaitingReviewCount
    ) {
        val badgeMap = buildMap<AppSection, NavBadge> {
            val overdueBorrowers = uiState.borrowerSummaries.count {
                it.overallStatus == LendingStatus.OVERDUE
            }
            if (overdueBorrowers > 0) {
                put(
                    AppSection.LENDING,
                    NavBadge(
                        count = overdueBorrowers,
                        tone = NavBadgeTone.CRITICAL,
                        description = "$overdueBorrowers overdue borrower receivables"
                    )
                )
            }

            val nowMillis = System.currentTimeMillis()
            val sevenDaysMillis = 7L * 24L * 60L * 60L * 1000L
            val overdueBills = uiState.obligations.count { ob ->
                val st = ObligationStatus.fromRaw(ob.status)
                st == ObligationStatus.OVERDUE ||
                    (st == ObligationStatus.UPCOMING && ob.dueDateMillis > 0L && ob.dueDateMillis < nowMillis - 86_400_000L)
            }
            val dueSoonBills = uiState.obligations.count { ob ->
                val st = ObligationStatus.fromRaw(ob.status)
                st == ObligationStatus.DUE_TODAY ||
                    (st == ObligationStatus.UPCOMING && ob.dueDateMillis in (nowMillis - 86_400_000L)..(nowMillis + sevenDaysMillis))
            }
            if (overdueBills > 0) {
                put(
                    AppSection.OBLIGATIONS,
                    NavBadge(
                        count = overdueBills,
                        tone = NavBadgeTone.CRITICAL,
                        description = "$overdueBills overdue bills"
                    )
                )
            } else if (dueSoonBills > 0) {
                put(
                    AppSection.OBLIGATIONS,
                    NavBadge(
                        count = dueSoonBills,
                        tone = NavBadgeTone.WARNING,
                        description = "$dueSoonBills bills due soon"
                    )
                )
            }

            val highAlerts = uiState.proactiveAlerts.count {
                it.severity == InsightSeverity.ALERT || it.severity == InsightSeverity.WARNING
            }
            if (highAlerts > 0) {
                val hasCritical = uiState.proactiveAlerts.any { it.severity == InsightSeverity.ALERT }
                put(
                    AppSection.INTELLIGENCE,
                    NavBadge(
                        count = highAlerts,
                        tone = if (hasCritical) NavBadgeTone.CRITICAL else NavBadgeTone.WARNING,
                        description = "$highAlerts financial alerts"
                    )
                )
            }

            val awaitingSms = uiState.smsReviewMetrics.awaitingReviewCount
            if (awaitingSms > 0) {
                put(
                    AppSection.SMS_REVIEW,
                    NavBadge(
                        count = awaitingSms,
                        tone = NavBadgeTone.WARNING,
                        description = "$awaitingSms SMS transactions awaiting review"
                    )
                )
            }

            val activeLoans = uiState.loanValuations.count { it.principalOutstandingPaise > 0L }
            if (activeLoans > 0) {
                put(
                    AppSection.LOANS,
                    NavBadge(
                        count = activeLoans,
                        tone = NavBadgeTone.NEUTRAL,
                        description = "$activeLoans active loans"
                    )
                )
            }
        }

        NavigationChromeState(
            netWorthPaise = uiState.metrics.netWorthPaise,
            appLockEnabled = uiState.userProfile?.appLockEnabled == true,
            badges = badgeMap
        )
    }
}

/**
 * Minimal geometric Artha Ledger monogram — crisp ledger bars inside a refined emerald mark.
 */
@Composable
fun ArthaBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 30.dp
) {
    val containerColor = MaterialTheme.colorScheme.primary
    val glyphColor = MaterialTheme.colorScheme.onPrimary
    val accentColor = LocalFinanceColors.current.goldAccent

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.56f)) {
            val w = this.size.width
            val h = this.size.height
            val strokeH = h * 0.16f
            val r = CornerRadius(strokeH / 2f, strokeH / 2f)

            // Top ledger bar (full)
            drawRoundRect(
                color = glyphColor,
                topLeft = Offset(0f, h * 0.10f),
                size = Size(w, strokeH),
                cornerRadius = r
            )
            // Middle ledger bar (72% width)
            drawRoundRect(
                color = glyphColor.copy(alpha = 0.88f),
                topLeft = Offset(0f, h * 0.42f),
                size = Size(w * 0.72f, strokeH),
                cornerRadius = r
            )
            // Bottom ledger bar (46% width) + subtle burnished gold dot
            drawRoundRect(
                color = glyphColor.copy(alpha = 0.76f),
                topLeft = Offset(0f, h * 0.74f),
                size = Size(w * 0.46f, strokeH),
                cornerRadius = r
            )
            drawCircle(
                color = accentColor,
                radius = strokeH * 0.62f,
                center = Offset(w - strokeH * 0.62f, h * 0.82f)
            )
        }
    }
}

/**
 * Unified Sidebar Navigation Panel used both inside mobile ModalDrawerSheet
 * and as a docked permanent sidebar on Expanded (>= 840dp) screens.
 */
@Composable
fun ArthaSidebarContent(
    currentSection: AppSection,
    chromeState: NavigationChromeState,
    userName: String?,
    userEmail: String?,
    onSelectSection: (AppSection) -> Unit,
    onCloseDrawer: (() -> Unit)? = null,
    onLockNow: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val hairlineColor = colorScheme.outline.copy(alpha = if (isDark) 0.28f else 0.34f)
    val scrollState = rememberScrollState()
    val haptics = LocalHapticFeedback.current

    val primaryGroups = remember {
        listOf(NavGroup.WORKSPACE, NavGroup.MONEY_CREDIT, NavGroup.PLANNING_RECORDS)
    }

    val displayName = remember(userName, userEmail) {
        when {
            !userName.isNullOrBlank() -> userName.trim()
            !userEmail.isNullOrBlank() -> userEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
            else -> "Personal Ledger"
        }
    }
    val initials = remember(displayName) {
        displayName
            .split(" ", ".", "_", "-")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "AL" }
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colorScheme.surface)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
    ) {
        // 1. Editorial Brand + Account Header (status-bar safe)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArthaBrandMark(size = 30.dp)
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Artha Ledger",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            letterSpacing = (-0.2).sp
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Personal Money Manager",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 11.sp,
                            letterSpacing = 0.1.sp
                        ),
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onCloseDrawer != null) {
                    IconButton(
                        onClick = onCloseDrawer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_drawer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close navigation menu",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Account identity + quiet Net Worth readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                        color = colorScheme.primary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Restrained single-line balance summary strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.45f else 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Own Minus Owe",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = colorScheme.onSurfaceVariant
                )
                Text(
                    text = IndianCurrencyFormatter.formatPaise(chromeState.netWorthPaise),
                    style = MoneyLabelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    ),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = hairlineColor)

        // 2. Grouped Scrollable Destinations
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .selectableGroup()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            primaryGroups.forEachIndexed { groupIdx, group ->
                val items = remember(group) {
                    AppSection.entries.filter { it.group == group }
                }
                if (groupIdx > 0) {
                    Spacer(Modifier.height(14.dp))
                }
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        letterSpacing = 1.1.sp
                    ),
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.70f),
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 6.dp)
                )

                items.forEach { section ->
                    ArthaSidebarNavItem(
                        section = section,
                        selected = currentSection == section,
                        badge = chromeState.badges[section],
                        isDark = isDark,
                        onClick = {
                            if (currentSection != section) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectSection(section)
                        }
                    )
                    Spacer(Modifier.height(2.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // 3. Pinned System Footer (Settings + Optional Quick Lock, nav-bar safe)
        HorizontalDivider(thickness = 0.5.dp, color = hairlineColor)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArthaSidebarNavItem(
                section = AppSection.SETTINGS,
                selected = currentSection == AppSection.SETTINGS,
                badge = null,
                isDark = isDark,
                onClick = {
                    if (currentSection != AppSection.SETTINGS) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectSection(AppSection.SETTINGS)
                },
                modifier = Modifier.weight(1f)
            )
            if (chromeState.appLockEnabled && onLockNow != null) {
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = onLockNow,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.5f else 0.65f))
                        .testTag("drawer_lock_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Lock Artha Ledger",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ArthaSidebarNavItem(
    section: AppSection,
    selected: Boolean,
    badge: NavBadge?,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }

    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.09f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 170),
        label = "sidebar_container"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.onSurface.copy(alpha = 0.86f),
        animationSpec = tween(durationMillis = 170),
        label = "sidebar_content"
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 170),
        label = "sidebar_icon"
    )
    val indicatorHeight by animateDpAsState(
        targetValue = if (selected) 18.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "sidebar_indicator"
    )

    val badgeSummary = badge?.description
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary)
            )
            .semantics {
                if (badgeSummary != null) {
                    contentDescription = "${section.title}, $badgeSummary"
                }
            }
            .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("drawer_${section.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Refined vertical active indicator bar
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(indicatorHeight)
                .clip(RoundedCornerShape(2.dp))
                .background(colorScheme.primary)
        )
        Spacer(Modifier.width(9.dp))

        Crossfade(
            targetState = selected,
            animationSpec = tween(durationMillis = 150),
            label = "sidebar_icon_crossfade"
        ) { isActive ->
            Icon(
                imageVector = if (isActive) section.selectedIcon else section.unselectedIcon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = section.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = BodyFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.sp,
                letterSpacing = (-0.05).sp
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (badge != null && badge.count > 0) {
            Spacer(Modifier.width(8.dp))
            SidebarBadgePill(badge = badge)
        }
    }
}

@Composable
private fun SidebarBadgePill(badge: NavBadge) {
    val financeColors = LocalFinanceColors.current
    val colorScheme = MaterialTheme.colorScheme
    val (bg, fg) = when (badge.tone) {
        NavBadgeTone.CRITICAL -> financeColors.negativeContainer to financeColors.negative
        NavBadgeTone.WARNING -> financeColors.warningContainer to financeColors.warning
        NavBadgeTone.NEUTRAL -> colorScheme.surfaceVariant to colorScheme.onSurfaceVariant
    }
    val text = if (badge.count > 99) "99+" else badge.count.toString()

    Box(
        modifier = Modifier
            .heightIn(min = 20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MoneyLabelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 14.sp
            ),
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Refined native Android bottom navigation bar for Compact (< 600dp) screens.
 * Full-width edge-to-edge surface with razor-thin top hairline, balanced 5-slot rhythm,
 * animated pill indicator, outlined-to-filled icon morph, and quiet semantic dot badges.
 */
@Composable
fun ArthaBottomNavigationBar(
    currentSection: AppSection,
    chromeState: NavigationChromeState,
    onSelectSection: (AppSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val hairlineColor = colorScheme.outline.copy(alpha = if (isDark) 0.28f else 0.34f)
    val haptics = LocalHapticFeedback.current

    val bottomSections = remember {
        AppSection.entries.filter { it.inBottomBar }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = hairlineColor)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.navigationBars.union(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                        )
                    )
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                bottomSections.forEach { section ->
                    val selected = currentSection == section
                    val badge = chromeState.badges[section]
                    ArthaBottomNavItem(
                        section = section,
                        selected = selected,
                        badge = badge,
                        isDark = isDark,
                        onClick = {
                            if (!selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectSection(section)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ArthaBottomNavItem(
    section: AppSection,
    selected: Boolean,
    badge: NavBadge?,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val financeColors = LocalFinanceColors.current
    val interactionSource = remember { MutableInteractionSource() }

    val pillWidth by animateDpAsState(
        targetValue = if (selected) 52.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 440f
        ),
        label = "bottom_pill_width"
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (selected) (if (isDark) 0.18f else 0.11f) else 0f,
        animationSpec = tween(durationMillis = 170),
        label = "bottom_pill_alpha"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 500f
        ),
        label = "bottom_icon_scale"
    )
    val tintColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 170),
        label = "bottom_tint"
    )

    val showDot = badge != null && badge.count > 0 && badge.tone != NavBadgeTone.NEUTRAL
    val dotColor = when (badge?.tone) {
        NavBadgeTone.CRITICAL -> financeColors.negative
        NavBadgeTone.WARNING -> financeColors.warning
        else -> Color.Transparent
    }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = ripple(
                    bounded = false,
                    radius = 34.dp,
                    color = colorScheme.primary
                )
            )
            .semantics {
                val extra = if (showDot) ", ${badge?.description}" else ""
                contentDescription = "${section.title}$extra"
            }
            .padding(vertical = 2.dp)
            .testTag("nav_${section.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(width = 54.dp, height = 30.dp),
            contentAlignment = Alignment.Center
        ) {
            if (pillWidth > 1.dp) {
                Box(
                    modifier = Modifier
                        .size(width = pillWidth, height = 30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(colorScheme.primary.copy(alpha = pillAlpha))
                )
            }

            Crossfade(
                targetState = selected,
                animationSpec = tween(durationMillis = 150),
                label = "bottom_icon_crossfade"
            ) { isActive ->
                Icon(
                    imageVector = if (isActive) section.selectedIcon else section.unselectedIcon,
                    contentDescription = null,
                    tint = tintColor,
                    modifier = Modifier
                        .size(22.dp)
                        .scale(iconScale)
                )
            }

            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-12).dp, y = 2.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surface)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }

        Spacer(Modifier.height(3.dp))

        Text(
            text = section.shortLabel,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = BodyFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.1.sp
            ),
            color = tintColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Refined Navigation Rail for Medium screens (600dp .. 839dp).
 * Shares identical visual language (hairline border, pill indicators, outlined/filled icons,
 * status dots, and expandable drawer trigger) with the mobile bottom bar & full sidebar.
 */
@Composable
fun ArthaNavigationRail(
    currentSection: AppSection,
    chromeState: NavigationChromeState,
    onSelectSection: (AppSection) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    val hairlineColor = colorScheme.outline.copy(alpha = if (isDark) 0.28f else 0.34f)
    val haptics = LocalHapticFeedback.current

    val primaryItems = remember { AppSection.entries.filter { it.inBottomBar } }
    val secondaryItems = remember {
        listOf(AppSection.LOANS, AppSection.ACCOUNTS, AppSection.PLANNING, AppSection.DOCUMENTS)
    }

    Row(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(78.dp)
                .fillMaxHeight()
                .background(colorScheme.surface)
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.navigationBars)
                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                )
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("rail_open_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open full navigation menu",
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                primaryItems.forEach { section ->
                    ArthaBottomNavItem(
                        section = section,
                        selected = currentSection == section,
                        badge = chromeState.badges[section],
                        isDark = isDark,
                        onClick = {
                            if (currentSection != section) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectSection(section)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(
                    modifier = Modifier
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    thickness = 0.5.dp,
                    color = hairlineColor
                )

                secondaryItems.forEach { section ->
                    ArthaBottomNavItem(
                        section = section,
                        selected = currentSection == section,
                        badge = chromeState.badges[section],
                        isDark = isDark,
                        onClick = {
                            if (currentSection != section) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectSection(section)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                thickness = 0.5.dp,
                color = hairlineColor
            )

            ArthaBottomNavItem(
                section = AppSection.SETTINGS,
                selected = currentSection == AppSection.SETTINGS,
                badge = null,
                isDark = isDark,
                onClick = {
                    if (currentSection != AppSection.SETTINGS) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectSection(AppSection.SETTINGS)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Crisp trailing hairline border
        Box(
            modifier = Modifier
                .width(0.5.dp)
                .fillMaxHeight()
                .background(hairlineColor)
        )
    }
}
