package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BriefingActionTarget
import com.example.data.model.DateRangePreset
import com.example.data.model.InsightSeverity
import com.example.data.model.LedgerTxType
import com.example.data.model.ObligationStatus
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.FinancialIntelligenceEngine
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaAnimatedCurrency
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MetricCard
import com.example.ui.components.SkeletonDashboardLoader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ArthaSectionKicker
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyDisplayHero
import com.example.ui.theme.MoneyTitleMedium
import com.example.ui.viewmodel.FinanceUiState

enum class QuickActionType(val label: String, val icon: ImageVector) {
    ADD_EXPENSE("Expense", Icons.AutoMirrored.Rounded.ReceiptLong),
    ADD_INCOME("Income", Icons.AutoMirrored.Rounded.TrendingUp),
    ADD_LENDING("Lend", Icons.AutoMirrored.Rounded.CallMade),
    RECORD_REPAYMENT("Got Paid", Icons.AutoMirrored.Rounded.CallReceived),
    RECORD_EMI("Pay EMI", Icons.Rounded.Paid),
    ADD_LOAN("Add Loan", Icons.Rounded.CreditScore),
    ADD_BILL("Add Bill", Icons.Rounded.EventNote),
    ALLOCATE_CAPITAL("Money Use", Icons.Rounded.AccountTree),
    SCAN_DOC("Scan Bill", Icons.Rounded.Description),
    ADD_ACCOUNT("Account", Icons.Rounded.AccountBalance)
}

private data class UpcomingPreviewItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val amountPaise: Long,
    val isInflow: Boolean,
    val dateMillis: Long,
    val isOverdue: Boolean,
    val target: BriefingActionTarget
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    uiState: FinanceUiState,
    onSelectDatePreset: (DateRangePreset) -> Unit,
    onSelectCustomDateRange: (Long, Long) -> Unit,
    onQuickAction: (QuickActionType) -> Unit,
    onNavigateToLending: () -> Unit,
    onNavigateToLoans: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    onNavigateToPlanning: () -> Unit,
    onNavigateToCapitalFlow: () -> Unit = {},
    onNavigateTarget: (BriefingActionTarget) -> Unit = {},
    onOpenAiAssistant: () -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    var showCustomRangePicker by remember { mutableStateOf(false) }
    var showHealthFormulaDialog by remember { mutableStateOf(false) }
    var showWhereMoneyUsed by remember { mutableStateOf(false) }

    if (uiState.loading) {
        SkeletonDashboardLoader()
        return
    }

    val m = uiState.metrics
    val cap = uiState.capitalFlowSummary

    val upcomingItems = remember(
        uiState.loanValuations,
        uiState.obligations,
        uiState.borrowerSummaries
    ) {
        val now = System.currentTimeMillis()
        val horizonEnd = FinanceDateUtils.addDays(now, 30)
        buildList {
            uiState.loanValuations
                .filter { it.principalOutstandingPaise > 0L && it.nextEmiDateMillis != null }
                .forEach { lv ->
                    val due = lv.nextEmiDateMillis ?: return@forEach
                    if (due <= horizonEnd) {
                        add(
                            UpcomingPreviewItem(
                                id = "loan_${lv.loan.id}",
                                title = "${lv.loan.loanName} EMI",
                                subtitle = "Loan · Due ${FinanceDateUtils.formatDayMonth(due)}",
                                amountPaise = lv.currentEmiPaise,
                                isInflow = false,
                                dateMillis = due,
                                isOverdue = lv.overdueCount > 0 || due < now - 86_400_000L,
                                target = BriefingActionTarget.PLANNING
                            )
                        )
                    }
                }
            uiState.obligations.forEach { ob ->
                val effStatus = FinancialIntelligenceEngine.effectiveObligationStatus(ob, now)
                if (effStatus == ObligationStatus.UPCOMING || effStatus == ObligationStatus.DUE_TODAY || effStatus == ObligationStatus.OVERDUE) {
                    if (ob.dueDateMillis <= horizonEnd) {
                        add(
                            UpcomingPreviewItem(
                                id = "ob_${ob.id}",
                                title = ob.name,
                                subtitle = if (effStatus == ObligationStatus.OVERDUE) "Overdue · ${FinanceDateUtils.formatDayMonth(ob.dueDateMillis)}"
                                else "Bill · Due ${FinanceDateUtils.formatDayMonth(ob.dueDateMillis)}",
                                amountPaise = ob.amountPaise,
                                isInflow = false,
                                dateMillis = ob.dueDateMillis,
                                isOverdue = effStatus == ObligationStatus.OVERDUE,
                                target = BriefingActionTarget.OBLIGATIONS
                            )
                        )
                    }
                }
            }
            uiState.borrowerSummaries
                .filter { it.totalOutstandingPaise > 0L && it.nextExpectedDateMillis != null }
                .forEach { b ->
                    val expDate = b.nextExpectedDateMillis ?: return@forEach
                    if (expDate <= horizonEnd) {
                        add(
                            UpcomingPreviewItem(
                                id = "bor_${b.borrower.id}",
                                title = "${b.borrower.name} repayment",
                                subtitle = if (b.overdueAmountPaise > 0L) "Overdue · Expected ${FinanceDateUtils.formatDayMonth(expDate)}"
                                else "Expected back ${FinanceDateUtils.formatDayMonth(expDate)}",
                                amountPaise = b.totalOutstandingPaise,
                                isInflow = true,
                                dateMillis = expDate,
                                isOverdue = b.overdueAmountPaise > 0L,
                                target = BriefingActionTarget.LENDING
                            )
                        )
                    }
                }
        }.sortedBy { it.dateMillis }.take(5)
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("overview_screen_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Clean Date Period Pill Selector
            item {
                HorizontalChipPicker(
                    items = DateRangePreset.entries,
                    selected = uiState.dateRange.preset,
                    labelOf = { preset ->
                        if (preset == DateRangePreset.CUSTOM && uiState.dateRange.preset == DateRangePreset.CUSTOM) {
                            "${FinanceDateUtils.formatDayMonth(uiState.dateRange.startMillis)}–${FinanceDateUtils.formatDayMonth(uiState.dateRange.endMillis)}"
                        } else preset.label
                    },
                    onSelect = { preset ->
                        if (preset == DateRangePreset.CUSTOM) {
                            showCustomRangePicker = true
                        } else {
                            onSelectDatePreset(preset)
                        }
                    }
                )
            }

            // 2. Question 1: MY MONEY (Hero Card + Expandable "Where Your Money Is Being Used")
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = financeColors.heroStart,
                    border = BorderStroke(0.5.dp, financeColors.heroOnSurface.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("net_worth_hero_card")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "MY MONEY",
                                    style = ArthaSectionKicker,
                                    color = financeColors.goldAccent
                                )
                                Text(
                                    text = "What you own minus what you owe",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = financeColors.heroMuted
                                )
                            }
                            StatusPill(
                                label = "${"%.1f".format(m.emergencyFundMonths)} mo buffer",
                                textColor = financeColors.heroOnSurface,
                                containerColor = financeColors.heroOnSurface.copy(alpha = 0.12f)
                            )
                        }

                        ArthaAnimatedCurrency(
                            amountPaise = m.netWorthPaise,
                            style = MoneyDisplayHero,
                            color = financeColors.heroOnSurface
                        )

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = financeColors.heroOnSurface.copy(alpha = 0.14f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HeroMiniStat(
                                label = "Available",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalLiquidityPaise),
                                valueColor = financeColors.heroOnSurface
                            )
                            HeroMiniStat(
                                label = "People owe you",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalReceivablePaise),
                                valueColor = financeColors.goldAccent
                            )
                            HeroMiniStat(
                                label = "You owe",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalLiabilitiesPaise),
                                valueColor = financeColors.heroNegative
                            )
                        }

                        // Collapsible plain-English breakdown of where money is currently placed
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { showWhereMoneyUsed = !showWhereMoneyUsed }
                                .defaultMinSize(minHeight = 40.dp)
                                .background(financeColors.heroOnSurface.copy(alpha = 0.08f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("overview_where_money_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Where your money is being used",
                                style = MaterialTheme.typography.labelMedium,
                                color = financeColors.heroOnSurface
                            )
                            Icon(
                                imageVector = if (showWhereMoneyUsed) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showWhereMoneyUsed) "Hide money breakdown" else "Show money breakdown",
                                tint = financeColors.heroOnSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = showWhereMoneyUsed) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                HeroDetailRow("Cash & Bank Accounts", IndianCurrencyFormatter.formatPaise(m.totalLiquidityPaise), financeColors.heroOnSurface)
                                HeroDetailRow("Investments & Assets", IndianCurrencyFormatter.formatPaise(m.totalManualAssetsPaise), financeColors.heroOnSurface)
                                HeroDetailRow("Money Lent to Others", IndianCurrencyFormatter.formatPaise(m.totalReceivablePaise), financeColors.goldAccent)
                                if (cap.unallocatedLoanCapitalPaise > 0L) {
                                    HeroDetailRow("Unassigned Loan Money", IndianCurrencyFormatter.formatPaise(cap.unallocatedLoanCapitalPaise), financeColors.heroNegative)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button, onClick = onNavigateToCapitalFlow)
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "See full money flow & returns",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = financeColors.goldAccent
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = financeColors.goldAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Everyday Quick Actions
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionType.entries.forEach { action ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .width(64.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.Button) { onQuickAction(action) }
                                .padding(vertical = 4.dp)
                                .testTag("quick_action_${action.name.lowercase()}")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, financeColors.hairline),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = action.icon,
                                        contentDescription = action.label,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // 4. Question 2: NEEDS ATTENTION (SMS Review + Daily Summary + Alerts)
            val awaitingSmsCount = uiState.smsReviewMetrics.awaitingReviewCount
            val briefing = uiState.dailyBriefing
            if (awaitingSmsCount > 0 || briefing != null || uiState.proactiveAlerts.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(
                            title = "Needs Attention",
                            actionLabel = "Ask Assistant",
                            onAction = onOpenAiAssistant
                        )
                        ArthaGroupedSurface(
                            modifier = Modifier.testTag("daily_briefing_card")
                        ) {
                            if (awaitingSmsCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) { onNavigateTarget(BriefingActionTarget.SMS_REVIEW) }
                                        .defaultMinSize(minHeight = 56.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("overview_sms_review_banner"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(financeColors.warningContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Sms, contentDescription = null, tint = financeColors.warning, modifier = Modifier.size(18.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "$awaitingSmsCount bank SMS transaction${if (awaitingSmsCount == 1) "" else "s"} ready to confirm",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "Tap to review & save automatically",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "Review SMS transactions",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                ArthaHairlineDivider(insetStart = 16.dp)
                            }

                            if (briefing != null) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = briefing.greeting,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            onClick = onOpenAiAssistant,
                                            shape = RoundedCornerShape(999.dp),
                                            color = financeColors.surfaceSubtle,
                                            border = BorderStroke(0.5.dp, financeColors.hairline),
                                            modifier = Modifier.testTag("overview_ask_ai_chip")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Forum,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "Ask",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = briefing.headline,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (briefing.items.isNotEmpty()) {
                                    ArthaHairlineDivider(insetStart = 16.dp)
                                    briefing.items.take(3).forEachIndexed { idx, bItem ->
                                        val dotColor = when (bItem.severity) {
                                            InsightSeverity.ALERT -> financeColors.negative
                                            InsightSeverity.WARNING -> financeColors.warning
                                            InsightSeverity.POSITIVE -> financeColors.positive
                                            InsightSeverity.INFO -> MaterialTheme.colorScheme.primary
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(role = Role.Button) { onNavigateTarget(bItem.target) }
                                                .defaultMinSize(minHeight = 56.dp)
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = bItem.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = bItem.detail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                contentDescription = bItem.actionLabel,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        if (idx < briefing.items.take(3).lastIndex) {
                                            ArthaHairlineDivider(insetStart = 36.dp)
                                        }
                                    }
                                }

                                ArthaHairlineDivider(insetStart = 0.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Buffer ${"%.1f".format(m.emergencyFundMonths)} mo · Saving ${m.savingsRatePercent.toInt()}% of income",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { showHealthFormulaDialog = true },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("health_formulas_button")
                                    ) {
                                        Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("How it's calculated", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Question 3: UPCOMING (Next 30 Days — EMIs, Bills, Expected Repayments)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(
                        title = "Upcoming (Next 30 Days)",
                        actionLabel = "All Bills",
                        onAction = { onNavigateTarget(BriefingActionTarget.OBLIGATIONS) }
                    )
                    if (upcomingItems.isEmpty()) {
                        ArthaGroupedSurface {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Nothing urgent in the next 30 days", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Upcoming loan EMIs, recurring bills, and repayments appear here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        ArthaGroupedSurface(modifier = Modifier.testTag("overview_upcoming_card")) {
                            upcomingItems.forEachIndexed { idx, item ->
                                val itemTint = when {
                                    item.isOverdue -> financeColors.negative
                                    item.isInflow -> financeColors.positive
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) { onNavigateTarget(item.target) }
                                        .defaultMinSize(minHeight = 56.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (item.isOverdue) financeColors.negative else if (item.isInflow) financeColors.positive else financeColors.warning)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (item.isOverdue) financeColors.negative else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = IndianCurrencyFormatter.formatPaise(
                                            paise = if (item.isInflow) item.amountPaise else -item.amountPaise,
                                            showPlusSign = item.isInflow
                                        ),
                                        style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = itemTint
                                    )
                                }
                                if (idx < upcomingItems.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 36.dp)
                                }
                            }
                        }
                    }
                }
            }

            // 6. Question 4: FINANCIAL INSIGHTS (Income vs Spending + Loans & Lending Snapshot)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ArthaSectionLabel(
                        title = "Money Snapshot",
                        actionLabel = "Accounts",
                        onAction = onNavigateToAccounts
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard(
                            label = "Money In",
                            value = IndianCurrencyFormatter.formatCompactPaise(m.periodIncomePaise),
                            subtitle = "Saved ${IndianCurrencyFormatter.formatCompactPaise(m.monthlySavingsPaise)}",
                            icon = Icons.AutoMirrored.Rounded.TrendingUp,
                            accentColor = financeColors.positive,
                            onClick = onNavigateToTransactions,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Money Spent",
                            value = IndianCurrencyFormatter.formatCompactPaise(m.periodExpensesPaise),
                            subtitle = "Year ${IndianCurrencyFormatter.formatCompactPaise(m.yearlyExpensesPaise)}",
                            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            accentColor = financeColors.negative,
                            onClick = onNavigateToTransactions,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard(
                            label = "Money Lent",
                            value = IndianCurrencyFormatter.formatCompactPaise(m.totalReceivablePaise),
                            subtitle = "${m.activeBorrowersCount} active · Overdue ${IndianCurrencyFormatter.formatCompactPaise(m.overdueReceivablesPaise)}",
                            icon = Icons.Rounded.People,
                            accentColor = financeColors.goldAccent,
                            onClick = onNavigateToLending,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Your Loans",
                            value = IndianCurrencyFormatter.formatCompactPaise(m.totalOutstandingLoansPaise),
                            subtitle = "${m.activeLoansCount} active · EMI ${IndianCurrencyFormatter.formatCompactPaise(m.totalMonthlyEmiPaise)}/mo",
                            icon = Icons.Rounded.CreditScore,
                            accentColor = financeColors.negative,
                            onClick = onNavigateToLoans,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Simple Future Estimate & Smart Observations
            item {
                val monthlySurplus = m.expectedMonthlyInflowPaise - m.expectedMonthlyOutflowPaise
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(
                        title = "Monthly Balance Trend",
                        actionLabel = "Future Estimate",
                        onAction = onNavigateToPlanning
                    )
                    ArthaGroupedSurface(
                        modifier = Modifier
                            .clickable(role = Role.Button, onClick = onNavigateToPlanning)
                            .testTag("overview_capital_flow_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyValueRow("Expected Money In / Month", IndianCurrencyFormatter.formatPaise(m.expectedMonthlyInflowPaise), valueColor = financeColors.positive)
                            KeyValueRow("Expected Bills & EMIs / Month", IndianCurrencyFormatter.formatPaise(m.expectedMonthlyOutflowPaise), valueColor = financeColors.negative)
                            KeyValueRow(
                                label = if (monthlySurplus >= 0L) "Estimated Leftover / Month" else "Estimated Shortfall / Month",
                                value = IndianCurrencyFormatter.formatPaise(monthlySurplus, showPlusSign = true),
                                valueColor = if (monthlySurplus >= 0L) financeColors.positive else financeColors.negative,
                                boldValue = true
                            )
                            val threeMonthEnd = uiState.cashFlowForecast.getOrNull(2)?.projectedClosingBalancePaise
                            if (threeMonthEnd != null) {
                                KeyValueRow(
                                    label = "Estimated Balance in 3 Months",
                                    value = IndianCurrencyFormatter.formatPaise(threeMonthEnd),
                                    valueColor = if (threeMonthEnd >= 0L) financeColors.positive else financeColors.negative
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.insights.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(title = "Financial Insights")
                        ArthaGroupedSurface {
                            uiState.insights.take(3).forEachIndexed { idx, insight ->
                                val (tint, bg, icon) = when (insight.severity) {
                                    InsightSeverity.ALERT -> Triple(financeColors.negative, financeColors.negativeContainer, Icons.Rounded.Warning)
                                    InsightSeverity.WARNING -> Triple(financeColors.warning, financeColors.warningContainer, Icons.Rounded.Warning)
                                    InsightSeverity.POSITIVE -> Triple(financeColors.positive, financeColors.positiveContainer, Icons.Rounded.Lightbulb)
                                    InsightSeverity.INFO -> Triple(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, Icons.Rounded.Info)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(bg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(insight.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                        Text(insight.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (idx < uiState.insights.take(3).lastIndex) {
                                    ArthaHairlineDivider(insetStart = 60.dp)
                                }
                            }
                        }
                    }
                }
            }

            // 7. Question 5: RECENT ACTIVITY
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(
                        title = "Recent Activity",
                        actionLabel = "See All",
                        onAction = onNavigateToTransactions
                    )
                    if (uiState.ledger.isEmpty()) {
                        EmptyFinanceState(
                            icon = Icons.Rounded.Add,
                            title = "No transactions yet",
                            description = "Add a bank or cash balance, log an expense, or record money lent to start.",
                            actionLabel = "Add Account",
                            onAction = { onQuickAction(QuickActionType.ADD_ACCOUNT) }
                        )
                    } else {
                        val recent = uiState.ledger.take(5)
                        ArthaGroupedSurface {
                            recent.forEachIndexed { idx, tx ->
                                val type = LedgerTxType.fromRaw(tx.txType)
                                val color = when {
                                    type == LedgerTxType.ACCOUNT_TRANSFER -> MaterialTheme.colorScheme.tertiary
                                    type.isInflow -> financeColors.positive
                                    else -> financeColors.negative
                                }
                                val icon = when {
                                    type == LedgerTxType.ACCOUNT_TRANSFER -> Icons.AutoMirrored.Rounded.CompareArrows
                                    type.isInflow -> Icons.AutoMirrored.Rounded.CallReceived
                                    else -> Icons.AutoMirrored.Rounded.CallMade
                                }
                                val accountName = tx.accountId?.let { id ->
                                    uiState.accounts.firstOrNull { it.id == id }?.name
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button, onClick = onNavigateToTransactions)
                                        .defaultMinSize(minHeight = 58.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(color.copy(alpha = 0.11f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = tx.relatedEntityName?.takeIf { it.isNotBlank() }?.let { "${tx.category} · $it" } ?: tx.category,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(FinanceDateUtils.formatDate(tx.dateMillis))
                                                if (!accountName.isNullOrBlank()) append(" · $accountName")
                                                else append(" · ${tx.paymentMethod}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = IndianCurrencyFormatter.formatPaise(
                                            paise = if (type.isInflow || type == LedgerTxType.ACCOUNT_TRANSFER) tx.amountPaise else -tx.amountPaise,
                                            showPlusSign = type.isInflow
                                        ),
                                        style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = color
                                    )
                                }
                                if (idx < recent.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 62.dp)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showCustomRangePicker) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = uiState.dateRange.startMillis,
            initialSelectedEndDateMillis = uiState.dateRange.endMillis
        )
        DatePickerDialog(
            onDismissRequest = { showCustomRangePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val s = state.selectedStartDateMillis
                    val e = state.selectedEndDateMillis
                    if (s != null && e != null) {
                        onSelectCustomDateRange(s, e)
                    }
                    showCustomRangePicker = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRangePicker = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(state = state, modifier = Modifier.height(420.dp))
        }
    }

    if (showHealthFormulaDialog) {
        AlertDialog(
            onDismissRequest = { showHealthFormulaDialog = false },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("How These Numbers Are Calculated", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    uiState.healthExplanations.forEachIndexed { idx, exp ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(exp.title, style = MaterialTheme.typography.titleSmall)
                                Text(exp.valueDisplay, style = MoneyBodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("Formula: ${exp.formula}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(exp.interpretation, style = MaterialTheme.typography.bodySmall)
                        }
                        if (idx < uiState.healthExplanations.lastIndex) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHealthFormulaDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun HeroMiniStat(
    label: String,
    value: String,
    valueColor: Color
) {
    val financeColors = LocalFinanceColors.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = financeColors.heroMuted
        )
        Text(
            text = value,
            style = MoneyTitleMedium,
            color = valueColor
        )
    }
}

@Composable
private fun HeroDetailRow(
    label: String,
    value: String,
    valueColor: Color
) {
    val financeColors = LocalFinanceColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = financeColors.heroMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}
