package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CapitalAllocation
import com.example.data.model.CapitalAllocationSummary
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CapitalLineageRootGroup
import com.example.data.model.CapitalReturnEventType
import com.example.data.model.CapitalReturnMethod
import com.example.data.model.CapitalSourceType
import com.example.data.model.FinancialAccount
import com.example.data.model.LoanRecord
import com.example.data.model.LoanUtilizationAnalysis
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaAnimatedCurrency
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaProgressBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.ArthaSectionKicker
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyDisplayLarge
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun CapitalFlowScreen(
    uiState: FinanceUiState,
    onOpenLoan: (String) -> Unit,
    onAddAllocation: (
        sourceType: CapitalSourceType,
        sourceId: String,
        sourceName: String,
        parentAllocation: CapitalAllocation?,
        destinationType: CapitalDestinationType,
        destinationEntityId: String?,
        destinationName: String,
        amountPaise: Long,
        returnMethod: CapitalReturnMethod,
        expectedReturnRateBps: Long,
        fixedExpectedReturnPaise: Long,
        allocationDateMillis: Long,
        purpose: String,
        notes: String?,
        moveCashFrom: FinancialAccount?,
        moveCashTo: FinancialAccount?
    ) -> Unit,
    onRecordCapitalEvent: (
        allocation: CapitalAllocation,
        eventType: CapitalReturnEventType,
        amountPaise: Long,
        principalPortionPaise: Long,
        returnPortionPaise: Long,
        newValuationPaise: Long?,
        eventDateMillis: Long,
        targetAccount: FinancialAccount?,
        targetLoan: LoanRecord?,
        reinvestDestType: CapitalDestinationType?,
        reinvestDestName: String?,
        reinvestExpectedRateBps: Long,
        notes: String?
    ) -> Unit,
    onDeleteAllocation: (String) -> Unit
) {
    val summary = uiState.capitalFlowSummary
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAllocateSheet by remember { mutableStateOf(false) }
    var preselectedLoanId by remember { mutableStateOf<String?>(null) }
    var preselectedParent by remember { mutableStateOf<CapitalAllocation?>(null) }
    var managingAllocation by remember { mutableStateOf<CapitalAllocation?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<CapitalAllocation?>(null) }

    var sourceFilterId by remember { mutableStateOf<String?>(null) }
    var purposeFilter by remember { mutableStateOf<CapitalDestinationType?>(null) }

    ArthaPageContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("capital_flow_screen")
        ) {
            ArthaSegmentedControl(
                items = listOf("Overview", "Lineage", "Loan ROI"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                testTagPrefix = "capital_flow_tab"
            )

            when (selectedTab) {
                0 -> CapitalOverviewTab(
                    uiState = uiState,
                    sourceFilterId = sourceFilterId,
                    purposeFilter = purposeFilter,
                    onSelectSourceFilter = { sourceFilterId = it },
                    onSelectPurposeFilter = { purposeFilter = it },
                    onAllocateClick = {
                        preselectedLoanId = null
                        preselectedParent = null
                        showAllocateSheet = true
                    },
                    onManageAllocation = { managingAllocation = it }
                )
                1 -> CapitalLineageTab(
                    groups = summary.lineageGroups,
                    onAllocateClick = {
                        preselectedLoanId = null
                        preselectedParent = null
                        showAllocateSheet = true
                    },
                    onChainFrom = { alloc ->
                        preselectedLoanId = null
                        preselectedParent = alloc
                        showAllocateSheet = true
                    },
                    onManageAllocation = { managingAllocation = it }
                )
                2 -> LoanRoiArbitrageTab(
                    loanAnalyses = summary.loanAnalyses,
                    onOpenLoan = onOpenLoan,
                    onAllocateFromLoan = { loanId ->
                        preselectedParent = null
                        preselectedLoanId = loanId
                        showAllocateSheet = true
                    }
                )
            }
        }
    }

    if (showAllocateSheet) {
        AllocateCapitalSheet(
            loanAnalyses = summary.loanAnalyses,
            accounts = uiState.accounts,
            lendings = uiState.lendingValuations,
            existingAllocations = uiState.capitalAllocations,
            preselectedLoanId = preselectedLoanId,
            preselectedParentAllocation = preselectedParent,
            onDismiss = { showAllocateSheet = false },
            onSubmit = { sType, sId, sName, parent, dType, dEntId, dName, amt, rMethod, rateBps, fixedPaise, dateMs, purpose, notes, fromAcc, toAcc ->
                onAddAllocation(sType, sId, sName, parent, dType, dEntId, dName, amt, rMethod, rateBps, fixedPaise, dateMs, purpose, notes, fromAcc, toAcc)
                showAllocateSheet = false
            }
        )
    }

    managingAllocation?.let { alloc ->
        RecordCapitalEventSheet(
            allocation = alloc,
            accounts = uiState.accounts,
            loans = uiState.loans,
            onDismiss = { managingAllocation = null },
            onDeleteAllocation = {
                deleteConfirmTarget = alloc
                managingAllocation = null
            },
            onSubmit = { evType, amt, prin, ret, newVal, dateMs, tAcc, tLoan, rDestType, rDestName, rRate, notes ->
                onRecordCapitalEvent(alloc, evType, amt, prin, ret, newVal, dateMs, tAcc, tLoan, rDestType, rDestName, rRate, notes)
                managingAllocation = null
            }
        )
    }

    deleteConfirmTarget?.let { target ->
        DestructiveConfirmDialog(
            title = "Delete Allocation \"${target.destinationName}\"?",
            message = "This removes the capital lineage entry. Linked bank account balances and loans are not altered.",
            onConfirm = {
                onDeleteAllocation(target.id)
                deleteConfirmTarget = null
            },
            onDismiss = { deleteConfirmTarget = null }
        )
    }
}

@Composable
private fun CapitalOverviewTab(
    uiState: FinanceUiState,
    sourceFilterId: String?,
    purposeFilter: CapitalDestinationType?,
    onSelectSourceFilter: (String?) -> Unit,
    onSelectPurposeFilter: (CapitalDestinationType?) -> Unit,
    onAllocateClick: () -> Unit,
    onManageAllocation: (CapitalAllocation) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val summary = uiState.capitalFlowSummary

    val filteredAllocations = remember(summary.allocationSummaries, sourceFilterId, purposeFilter) {
        summary.allocationSummaries.filter { s ->
            val srcMatch = sourceFilterId == null || s.allocation.rootSourceId == sourceFilterId
            val purpMatch = purposeFilter == null || CapitalDestinationType.fromRaw(s.allocation.destinationType) == purposeFilter
            srcMatch && purpMatch
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Capital Structure Hero Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = financeColors.heroStart,
                border = BorderStroke(0.5.dp, financeColors.heroOnSurface.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CAPITAL STRUCTURE",
                            style = ArthaSectionKicker,
                            color = financeColors.goldAccent
                        )
                        StatusPill(
                            label = if (summary.unallocatedLoanCapitalPaise > 0L) {
                                "Unalloc ${IndianCurrencyFormatter.formatCompactPaise(summary.unallocatedLoanCapitalPaise)}"
                            } else "Fully Mapped",
                            textColor = financeColors.heroOnSurface,
                            containerColor = financeColors.heroOnSurface.copy(alpha = 0.14f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text("Own Capital (Equity)", style = MaterialTheme.typography.labelSmall, color = financeColors.heroMuted)
                            ArthaAnimatedCurrency(
                                amountPaise = summary.ownCapitalPaise,
                                style = MoneyDisplayLarge,
                                color = financeColors.heroOnSurface
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Borrowed Capital", style = MaterialTheme.typography.labelSmall, color = financeColors.heroMuted)
                            Text(
                                text = IndianCurrencyFormatter.formatCompactPaise(summary.borrowedCapitalOutstandingPaise),
                                style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = financeColors.heroNegative
                            )
                        }
                    }

                    val totalGross = (summary.ownCapitalPaise + summary.borrowedCapitalOutstandingPaise).coerceAtLeast(1L)
                    val ownRatio = (summary.ownCapitalPaise.toFloat() / totalGross.toFloat()).coerceIn(0f, 1f)
                    ArthaProgressBar(
                        progress = ownRatio,
                        color = financeColors.goldAccent,
                        trackColor = financeColors.heroOnSurface.copy(alpha = 0.18f)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Own ${(ownRatio * 100).toInt()}%", style = MoneyLabelSmall, color = financeColors.heroMuted)
                        Text("Borrowed ${100 - (ownRatio * 100).toInt()}%", style = MoneyLabelSmall, color = financeColors.heroMuted)
                    }
                }
            }
        }

        // 2. Key Capital Deployment KPI Grid
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    label = "Invested Capital",
                    value = IndianCurrencyFormatter.formatCompactPaise(summary.investedCapitalPaise),
                    subtitle = "Assets & Business",
                    icon = Icons.Rounded.TrendingUp,
                    accentColor = financeColors.positive,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    label = "Lent Capital",
                    value = IndianCurrencyFormatter.formatCompactPaise(summary.lentCapitalPaise),
                    subtitle = "Active principal out",
                    icon = Icons.Rounded.Payments,
                    accentColor = financeColors.goldAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Allocate Capital CTA
        item {
            Button(
                onClick = onAllocateClick,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("capital_flow_allocate_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Allocate / Trace Capital")
            }
        }

        // 4. Capital Performance (Realized vs Accrued vs Unrealized vs Borrowing Cost)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArthaSectionLabel(title = "Capital Performance & Returns")
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KeyValueRow(
                            "Borrowing Cost (To Date)",
                            IndianCurrencyFormatter.formatPaise(summary.totalBorrowingCostToDatePaise),
                            valueColor = financeColors.negative
                        )
                        KeyValueRow(
                            "Realized Returns (Cash)",
                            IndianCurrencyFormatter.formatPaise(summary.totalRealizedReturnPaise, showPlusSign = true),
                            valueColor = if (summary.totalRealizedReturnPaise >= 0L) financeColors.positive else financeColors.negative,
                            boldValue = true
                        )
                        KeyValueRow(
                            "Accrued Returns (Pending Interest)",
                            IndianCurrencyFormatter.formatPaise(summary.totalAccruedReturnPaise, showPlusSign = true),
                            valueColor = financeColors.goldAccent
                        )
                        KeyValueRow(
                            "Unrealized / Paper Valuation Gain",
                            IndianCurrencyFormatter.formatPaise(summary.totalUnrealizedReturnPaise, showPlusSign = true),
                            valueColor = if (summary.totalUnrealizedReturnPaise >= 0L) MaterialTheme.colorScheme.tertiary else financeColors.negative
                        )
                        ArthaHairlineDivider(insetStart = 0.dp)
                        KeyValueRow(
                            "Net Benefit (Realized Only)",
                            IndianCurrencyFormatter.formatPaise(summary.netRealizedBenefitPaise, showPlusSign = true),
                            valueColor = if (summary.netRealizedBenefitPaise >= 0L) financeColors.positive else financeColors.negative
                        )
                        KeyValueRow(
                            "Net Benefit (All Returns)",
                            IndianCurrencyFormatter.formatPaise(summary.netTotalBenefitPaise, showPlusSign = true),
                            valueColor = if (summary.netTotalBenefitPaise >= 0L) financeColors.positive else financeColors.negative,
                            boldValue = true
                        )
                        Text(
                            text = "Unrealized market gains are strictly separated and never added to available cash liquidity.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 5. Capital Utilization Breakdown by Purpose
        if (summary.utilizationByPurpose.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Utilization by Purpose")
                    ArthaGroupedSurface {
                        summary.utilizationByPurpose.forEachIndexed { idx, b ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${b.destinationType.label} (${b.allocationCount})",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${IndianCurrencyFormatter.formatCompactPaise(b.allocatedPrincipalPaise)} · ${b.sharePercent.toInt()}%",
                                        style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                                ArthaProgressBar(
                                    progress = b.sharePercent / 100f,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val combined = b.realizedReturnPaise + b.accruedReturnPaise + b.unrealizedReturnPaise
                                if (combined != 0L) {
                                    Text(
                                        text = "Realized ${IndianCurrencyFormatter.formatCompactPaise(b.realizedReturnPaise)} · Accrued ${IndianCurrencyFormatter.formatCompactPaise(b.accruedReturnPaise)} · Paper ${IndianCurrencyFormatter.formatCompactPaise(b.unrealizedReturnPaise)}",
                                        style = MoneyLabelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (idx < summary.utilizationByPurpose.lastIndex) {
                                ArthaHairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }

        // 6. Filters & Allocations List
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArthaSectionLabel(title = "Capital Allocations (${filteredAllocations.size})")
                if (summary.lineageGroups.isNotEmpty()) {
                    HorizontalChipPicker(
                        items = listOf<String?>(null) + summary.lineageGroups.map { it.rootSourceId },
                        selected = sourceFilterId,
                        labelOf = { id ->
                            summary.lineageGroups.firstOrNull { it.rootSourceId == id }?.rootSourceName ?: "All Sources"
                        },
                        onSelect = onSelectSourceFilter
                    )
                }
                HorizontalChipPicker(
                    items = listOf<CapitalDestinationType?>(null) + CapitalDestinationType.entries,
                    selected = purposeFilter,
                    labelOf = { it?.shortLabel ?: "All Purposes" },
                    onSelect = onSelectPurposeFilter
                )
            }
        }

        if (filteredAllocations.isEmpty()) {
            item {
                EmptyFinanceState(
                    icon = Icons.Rounded.AccountTree,
                    title = "No capital allocations yet",
                    description = "Track how loans, savings, or redemptions are deployed across business, investments, lending, or reserves.",
                    actionLabel = "Allocate Capital",
                    onAction = onAllocateClick
                )
            }
        } else {
            item {
                ArthaGroupedSurface {
                    filteredAllocations.forEachIndexed { idx, s ->
                        AllocationRow(summary = s, onClick = { onManageAllocation(s.allocation) })
                        if (idx < filteredAllocations.lastIndex) {
                            ArthaHairlineDivider(insetStart = 16.dp)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun AllocationRow(
    summary: CapitalAllocationSummary,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val dest = CapitalDestinationType.fromRaw(summary.allocation.destinationType)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp)
            .testTag("capital_alloc_row_${summary.allocation.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = summary.allocation.destinationName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summary.lineagePath.joinToString(" → "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = IndianCurrencyFormatter.formatPaise(summary.netRetainedPrincipalPaise),
                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                if (summary.childAllocatedPaise > 0L) {
                    Text(
                        text = "${IndianCurrencyFormatter.formatCompactPaise(summary.childAllocatedPaise)} chained",
                        style = MoneyLabelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "Manage allocation",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(
                    label = dest.shortLabel,
                    textColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
                if (summary.attributedBorrowingCostPaise > 0L) {
                    StatusPill(
                        label = "Cost ${IndianCurrencyFormatter.formatCompactPaise(summary.attributedBorrowingCostPaise)}",
                        textColor = financeColors.negative,
                        containerColor = financeColors.negativeContainer
                    )
                }
            }
            val retText = if (summary.totalReturnPaise != 0L) {
                "Ret ${IndianCurrencyFormatter.formatCompactPaise(summary.totalReturnPaise)}"
            } else summary.linkedStatusLabel
            Text(
                text = retText,
                style = MoneyLabelSmall,
                color = if (summary.totalReturnPaise > 0L) financeColors.positive
                else if (summary.totalReturnPaise < 0L) financeColors.negative
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CapitalLineageTab(
    groups: List<CapitalLineageRootGroup>,
    onAllocateClick: () -> Unit,
    onChainFrom: (CapitalAllocation) -> Unit,
    onManageAllocation: (CapitalAllocation) -> Unit
) {
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ArthaBanner(
                icon = Icons.Rounded.AccountTree,
                text = "Multi-Hop Fund Lineage traces money from origin (Loan or Account) through every transfer to final utilization without double-counting.",
                tint = MaterialTheme.colorScheme.primary
            )
        }

        if (groups.isEmpty()) {
            item {
                EmptyFinanceState(
                    icon = Icons.AutoMirrored.Rounded.CallSplit,
                    title = "No fund lineage trees yet",
                    description = "Allocate proceeds from a loan or account to build a visual rupee-by-rupee capital flow map.",
                    actionLabel = "Create First Allocation",
                    onAction = onAllocateClick
                )
            }
        } else {
            groups.forEach { group ->
                item(key = "${group.rootSourceType}_${group.rootSourceId}") {
                    ArthaGroupedSurface {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.rootSourceName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${group.rootSourceType.label} · Mapped ${IndianCurrencyFormatter.formatCompactPaise(group.totalAllocatedPaise)} of ${IndianCurrencyFormatter.formatCompactPaise(group.totalSourceAmountPaise)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = if (group.unallocatedPaise > 0L) "Unalloc ${IndianCurrencyFormatter.formatCompactPaise(group.unallocatedPaise)}" else "100% Traced",
                                    textColor = if (group.unallocatedPaise > 0L) financeColors.warning else financeColors.positive,
                                    containerColor = if (group.unallocatedPaise > 0L) financeColors.warningContainer else financeColors.positiveContainer
                                )
                            }

                            ArthaHairlineDivider(insetStart = 0.dp)

                            group.rootNodes.forEach { node ->
                                LineageNodeTree(
                                    node = node,
                                    indentLevel = 0,
                                    onChainFrom = onChainFrom,
                                    onManageAllocation = onManageAllocation
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun LineageNodeTree(
    node: CapitalAllocationSummary,
    indentLevel: Int,
    onChainFrom: (CapitalAllocation) -> Unit,
    onManageAllocation: (CapitalAllocation) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val startPad = (indentLevel * 18).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startPad),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = financeColors.surfaceSubtle,
            border = BorderStroke(0.5.dp, financeColors.hairline),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { onManageAllocation(node.allocation) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SubdirectoryArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = node.allocation.destinationName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Retained ${IndianCurrencyFormatter.formatCompactPaise(node.netRetainedPrincipalPaise)}")
                            if (node.childAllocatedPaise > 0L) {
                                append(" · Forwarded ${IndianCurrencyFormatter.formatCompactPaise(node.childAllocatedPaise)}")
                            }
                            if (node.totalReturnPaise != 0L) {
                                append(" · Ret ${IndianCurrencyFormatter.formatCompactPaise(node.totalReturnPaise)}")
                            }
                        },
                        style = MoneyLabelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (node.netRetainedPrincipalPaise > 0L) {
                    OutlinedButton(
                        onClick = { onChainFrom(node.allocation) },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Text("Chain", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        node.childSummaries.forEach { child ->
            LineageNodeTree(
                node = child,
                indentLevel = indentLevel + 1,
                onChainFrom = onChainFrom,
                onManageAllocation = onManageAllocation
            )
        }
    }
}

@Composable
private fun LoanRoiArbitrageTab(
    loanAnalyses: List<LoanUtilizationAnalysis>,
    onOpenLoan: (String) -> Unit,
    onAllocateFromLoan: (String) -> Unit
) {
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (loanAnalyses.isEmpty()) {
            item {
                EmptyFinanceState(
                    icon = Icons.Rounded.Info,
                    title = "No loans to analyze",
                    description = "Add a personal, business, or home loan to track where borrowed funds were deployed and compare borrowing cost against returns."
                )
            }
        } else {
            loanAnalyses.forEach { la ->
                item(key = la.loanValuation.loan.id) {
                    ArthaGroupedSurface {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(la.loanValuation.loan.loanName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${la.loanValuation.loan.lenderName} · Cost ${"%.1f".format(la.borrowingRatePercent)}% p.a.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = "Spread ${"%+.1f".format(la.arbitrageSpreadPercent)}%",
                                    textColor = if (la.arbitrageSpreadPercent >= 0f && la.allocatedPaise > 0L) financeColors.positive else financeColors.negative,
                                    containerColor = if (la.arbitrageSpreadPercent >= 0f && la.allocatedPaise > 0L) financeColors.positiveContainer else financeColors.negativeContainer
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Allocated ${la.utilizationPercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Unallocated ${IndianCurrencyFormatter.formatCompactPaise(la.unallocatedPaise)}", style = MoneyLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                ArthaProgressBar(
                                    progress = la.utilizationPercent / 100f,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            ArthaHairlineDivider(insetStart = 0.dp)
                            KeyValueRow("Borrowing Cost (To Date)", IndianCurrencyFormatter.formatPaise(la.totalBorrowingCostToDatePaise), valueColor = financeColors.negative)
                            KeyValueRow("Projected Full-Tenure Cost", IndianCurrencyFormatter.formatPaise(la.totalProjectedBorrowingCostPaise))
                            KeyValueRow("Realized Cash Returns", IndianCurrencyFormatter.formatPaise(la.totalRealizedReturnPaise, showPlusSign = true), valueColor = financeColors.positive)
                            KeyValueRow("Accrued + Unrealized Returns", IndianCurrencyFormatter.formatPaise(la.totalAccruedReturnPaise + la.totalUnrealizedReturnPaise, showPlusSign = true), valueColor = financeColors.goldAccent)
                            KeyValueRow(
                                "Net Arbitrage Benefit",
                                IndianCurrencyFormatter.formatPaise(la.netArbitrageTotalPaise, showPlusSign = true),
                                valueColor = if (la.netArbitrageTotalPaise >= 0L) financeColors.positive else financeColors.negative,
                                boldValue = true
                            )
                            Text(la.verdictLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onAllocateFromLoan(la.loanValuation.loan.id) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Allocate Proceeds")
                                }
                                OutlinedButton(
                                    onClick = { onOpenLoan(la.loanValuation.loan.id) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Loan Detail")
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
