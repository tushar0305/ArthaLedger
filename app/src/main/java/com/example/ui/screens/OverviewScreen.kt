package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Savings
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
import com.example.domain.engine.FinanceDateUtils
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
    ADD_LENDING("Lend", Icons.AutoMirrored.Rounded.CallMade),
    RECORD_REPAYMENT("Repay", Icons.AutoMirrored.Rounded.CallReceived),
    ADD_LOAN("Loan", Icons.Rounded.CreditScore),
    RECORD_EMI("Pay EMI", Icons.Rounded.Paid),
    ALLOCATE_CAPITAL("Allocate", Icons.Rounded.AccountTree),
    ADD_INCOME("Income", Icons.AutoMirrored.Rounded.TrendingUp),
    ADD_EXPENSE("Expense", Icons.AutoMirrored.Rounded.ReceiptLong),
    ADD_BILL("Bill", Icons.Rounded.EventNote),
    SCAN_DOC("Scan", Icons.Rounded.Description),
    ADD_ACCOUNT("Account", Icons.Rounded.AccountBalance)
}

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

    if (uiState.loading) {
        SkeletonDashboardLoader()
        return
    }

    val m = uiState.metrics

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

            // 2. Calm Executive Net Worth Hero Card (solid deep emerald-obsidian, zero decorative noise)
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
                            Text(
                                text = "NET WORTH",
                                style = ArthaSectionKicker,
                                color = financeColors.goldAccent
                            )
                            StatusPill(
                                label = "Liquid ${IndianCurrencyFormatter.formatCompactPaise(m.totalLiquidityPaise)}",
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
                                label = "Assets",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalAssetsPaise),
                                valueColor = financeColors.heroOnSurface
                            )
                            HeroMiniStat(
                                label = "Receivables",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalReceivablePaise),
                                valueColor = financeColors.goldAccent
                            )
                            HeroMiniStat(
                                label = "Liabilities",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalLiabilitiesPaise),
                                valueColor = financeColors.heroNegative
                            )
                        }
                    }
                }
            }

            // 3. Revolut / Apple Wallet Circular Quick Actions Strip
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    QuickActionType.entries.forEach { action ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .width(60.dp)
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

            // 4. Calm Daily Financial Briefing
            uiState.dailyBriefing?.let { briefing ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(
                            title = briefing.greeting,
                            actionLabel = "Ask Artha",
                            onAction = onOpenAiAssistant
                        )
                        ArthaGroupedSurface(
                            modifier = Modifier.testTag("daily_briefing_card")
                        ) {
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
                                        text = "Financial Briefing",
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
                                    text = "Runway ${"%.1f".format(m.emergencyFundMonths)} mo · Savings ${m.savingsRatePercent.toInt()}%",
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
                                    Text("Formulas", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            // 5. Financial Position KPI Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(
                        title = "Financial Position",
                        actionLabel = "Accounts",
                        onAction = onNavigateToAccounts
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricCard(
                                label = "Available",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalLiquidityPaise),
                                subtitle = "Cash & bank",
                                icon = Icons.Rounded.AccountBalanceWallet,
                                accentColor = financeColors.positive,
                                onClick = onNavigateToAccounts,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                label = "Receivable",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalReceivablePaise),
                                subtitle = "Principal ${IndianCurrencyFormatter.formatCompactPaise(m.totalMoneyLentPrincipalPaise)}",
                                icon = Icons.Rounded.People,
                                accentColor = financeColors.goldAccent,
                                onClick = onNavigateToLending,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricCard(
                                label = "Loans",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalOutstandingLoansPaise),
                                subtitle = "EMI ${IndianCurrencyFormatter.formatCompactPaise(m.totalMonthlyEmiPaise)}/mo",
                                icon = Icons.Rounded.CreditScore,
                                accentColor = financeColors.negative,
                                onClick = onNavigateToLoans,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                label = "Interest Earned",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.totalInterestEarnedPaise),
                                subtitle = "Paid ${IndianCurrencyFormatter.formatCompactPaise(m.totalInterestPaidPaise)}",
                                icon = Icons.Rounded.Savings,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                onClick = onNavigateToLending,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricCard(
                                label = "Period Income",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.periodIncomePaise),
                                subtitle = "Yr ${IndianCurrencyFormatter.formatCompactPaise(m.yearlyIncomePaise)}",
                                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                                accentColor = financeColors.positive,
                                onClick = onNavigateToTransactions,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCard(
                                label = "Period Expenses",
                                value = IndianCurrencyFormatter.formatCompactPaise(m.periodExpensesPaise),
                                subtitle = "Net ${IndianCurrencyFormatter.formatCompactPaise(m.monthlySavingsPaise)}",
                                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                accentColor = financeColors.negative,
                                onClick = onNavigateToTransactions,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 5b. Capital Structure & Borrowed-vs-Returns Arbitrage
            item {
                val cap = uiState.capitalFlowSummary
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(
                        title = "Capital Flow & Arbitrage",
                        actionLabel = "Trace",
                        onAction = onNavigateToCapitalFlow
                    )
                    ArthaGroupedSurface(
                        modifier = Modifier
                            .clickable(role = Role.Button, onClick = onNavigateToCapitalFlow)
                            .testTag("overview_capital_flow_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyValueRow(
                                label = "Own Net Capital",
                                value = IndianCurrencyFormatter.formatPaise(cap.ownCapitalPaise),
                                valueColor = if (cap.ownCapitalPaise >= 0L) financeColors.positive else financeColors.negative,
                                boldValue = true
                            )
                            KeyValueRow(
                                label = "Borrowed Capital Outstanding",
                                value = IndianCurrencyFormatter.formatPaise(cap.borrowedCapitalOutstandingPaise),
                                valueColor = if (cap.borrowedCapitalOutstandingPaise > 0L) financeColors.negative else MaterialTheme.colorScheme.onSurface
                            )
                            KeyValueRow(
                                label = "Invested & Deployed Capital",
                                value = IndianCurrencyFormatter.formatPaise(cap.investedCapitalPaise),
                                valueColor = financeColors.goldAccent
                            )
                            val totalReturns = cap.totalRealizedReturnPaise + cap.totalAccruedReturnPaise + cap.totalUnrealizedReturnPaise
                            if (cap.allocatedLoanCapitalPaise > 0L || cap.totalBorrowingCostToDatePaise > 0L) {
                                ArthaHairlineDivider(insetStart = 0.dp)
                                KeyValueRow(
                                    label = "Total Returns vs. Borrow Cost",
                                    value = "${IndianCurrencyFormatter.formatCompactPaise(totalReturns)} / ${IndianCurrencyFormatter.formatCompactPaise(cap.totalBorrowingCostToDatePaise)}"
                                )
                                KeyValueRow(
                                    label = "Net Arbitrage Profit / Loss",
                                    value = IndianCurrencyFormatter.formatPaise(cap.netTotalBenefitPaise, showPlusSign = true),
                                    valueColor = if (cap.netTotalBenefitPaise >= 0L) financeColors.positive else financeColors.negative,
                                    boldValue = true
                                )
                            } else {
                                Text(
                                    text = "Track where loan proceeds, savings, and repayments are deployed across investments, business, or lending.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 6. Lending Summary Grouped Surface
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(
                        title = "Lending Book",
                        actionLabel = "Ledger",
                        onAction = onNavigateToLending
                    )
                    ArthaGroupedSurface(
                        modifier = Modifier.clickable(role = Role.Button, onClick = onNavigateToLending)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyValueRow("Active Borrowers", "${m.activeBorrowersCount}", boldValue = true)
                            KeyValueRow("Principal Lent", IndianCurrencyFormatter.formatPaise(m.totalMoneyLentPrincipalPaise))
                            KeyValueRow("Accrued Interest", IndianCurrencyFormatter.formatPaise(m.totalOutstandingInterestReceivablePaise), valueColor = financeColors.goldAccent)
                            KeyValueRow("Upcoming (30d)", IndianCurrencyFormatter.formatPaise(m.upcomingReceivables30dPaise), valueColor = financeColors.positive)
                            KeyValueRow(
                                label = "Overdue Receivables",
                                value = IndianCurrencyFormatter.formatPaise(m.overdueReceivablesPaise),
                                valueColor = if (m.overdueReceivablesPaise > 0L) financeColors.negative else financeColors.positive,
                                boldValue = m.overdueReceivablesPaise > 0L
                            )
                        }
                    }
                }
            }

            // 7. Loan & Monthly Cash Flow Grouped Surface
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(
                        title = "Loans & Monthly Cash Flow",
                        actionLabel = "Forecast",
                        onAction = onNavigateToPlanning
                    )
                    ArthaGroupedSurface {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyValueRow("Active Loans", "${m.activeLoansCount}", boldValue = true)
                            KeyValueRow("Monthly EMIs", IndianCurrencyFormatter.formatPaise(m.totalMonthlyEmiPaise), valueColor = financeColors.negative)
                            KeyValueRow("Est. Remaining Interest", IndianCurrencyFormatter.formatPaise(m.totalRemainingLoanInterestPaise))
                            val nextEmi = uiState.loanValuations.mapNotNull { it.nextEmiDateMillis }.minOrNull()
                            KeyValueRow("Next EMI Date", if (nextEmi != null) FinanceDateUtils.formatDate(nextEmi) else "None scheduled")
                        }
                        ArthaHairlineDivider(insetStart = 16.dp)
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyValueRow("Expected Monthly Inflow", IndianCurrencyFormatter.formatPaise(m.expectedMonthlyInflowPaise), valueColor = financeColors.positive)
                            KeyValueRow("Expected Monthly Outflow", IndianCurrencyFormatter.formatPaise(m.expectedMonthlyOutflowPaise), valueColor = financeColors.negative)
                            val monthlySurplus = m.expectedMonthlyInflowPaise - m.expectedMonthlyOutflowPaise
                            KeyValueRow(
                                label = if (monthlySurplus >= 0L) "Projected Monthly Surplus" else "Projected Monthly Deficit",
                                value = IndianCurrencyFormatter.formatPaise(monthlySurplus, showPlusSign = true),
                                valueColor = if (monthlySurplus >= 0L) financeColors.positive else financeColors.negative,
                                boldValue = true
                            )
                        }
                    }
                }
            }

            // 8. Grouped Smart Signals (single calm container instead of separate colored boxes)
            if (uiState.insights.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(title = "Signals & Observations")
                        ArthaGroupedSurface {
                            uiState.insights.forEachIndexed { idx, insight ->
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
                                        Text(
                                            text = "Basis: ${insight.assumption}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                                if (idx < uiState.insights.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 60.dp)
                                }
                            }
                        }
                    }
                }
            }

            // 9. Grouped Recent Activity (Apple Wallet style inset ledger)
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
                            title = "Your ledger is ready",
                            description = "Add a bank or cash balance, record a lending agreement, or add an active loan to get started.",
                            actionLabel = "Add Bank / Cash",
                            onAction = { onQuickAction(QuickActionType.ADD_ACCOUNT) }
                        )
                    } else {
                        val recent = uiState.ledger.take(6)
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
                                            text = tx.relatedEntityName?.takeIf { it.isNotBlank() }?.let { "${type.label} · $it" } ?: tx.category,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${FinanceDateUtils.formatDate(tx.dateMillis)} · ${tx.paymentMethod}",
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
            title = { Text("Financial Health Formulas", style = MaterialTheme.typography.titleLarge) },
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
