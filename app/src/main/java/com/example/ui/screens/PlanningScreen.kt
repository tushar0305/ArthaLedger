package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CapitalReturnMethod
import com.example.data.model.CashFlowMonthProjection
import com.example.data.model.FinancialGoal
import com.example.data.model.ForecastScenarioType
import com.example.data.model.GoalCategory
import com.example.data.model.GoalFeasibilityAssessment
import com.example.data.model.WhatIfScenarioInput
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaProgressBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.DatePickerField
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.components.rememberReduceMotion
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.viewmodel.FinanceUiState
import kotlin.math.abs

@Composable
fun PlanningScreen(
    uiState: FinanceUiState,
    onSetForecastMonths: (Int) -> Unit,
    onUpdateWhatIf: ((WhatIfScenarioInput) -> WhatIfScenarioInput) -> Unit,
    onResetWhatIf: () -> Unit,
    onAddGoal: (title: String, category: String, targetPaise: Long, currentPaise: Long, targetDateMillis: Long, notes: String?) -> Unit,
    onUpdateGoalProgress: (goalId: String, newCurrentPaise: Long) -> Unit,
    onDeleteGoal: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddGoalSheet by remember { mutableStateOf(false) }
    var progressGoal by remember { mutableStateOf<FinancialGoal?>(null) }
    var deleteGoalTarget by remember { mutableStateOf<FinancialGoal?>(null) }

    ArthaPageContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("planning_screen")
        ) {
            ArthaSegmentedControl(
                items = listOf("Forecast", "What-If", "Goals"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                testTagPrefix = "planning_tab"
            )

            when (selectedTab) {
                0 -> ForecastTab(uiState = uiState, onSetForecastMonths = onSetForecastMonths)
                1 -> WhatIfTab(uiState = uiState, onUpdateWhatIf = onUpdateWhatIf, onResetWhatIf = onResetWhatIf)
                2 -> GoalsTab(
                    goals = uiState.goals,
                    feasibilityList = uiState.goalFeasibility,
                    onAddGoalClick = { showAddGoalSheet = true },
                    onUpdateClick = { progressGoal = it },
                    onDeleteClick = { deleteGoalTarget = it }
                )
            }
        }
    }

    if (showAddGoalSheet) {
        AddGoalSheet(
            onDismiss = { showAddGoalSheet = false },
            onSubmit = { title, cat, target, current, date, notes ->
                onAddGoal(title, cat, target, current, date, notes)
                showAddGoalSheet = false
            }
        )
    }

    progressGoal?.let { g ->
        UpdateGoalProgressSheet(
            goal = g,
            onDismiss = { progressGoal = null },
            onSubmit = { newCurrent ->
                onUpdateGoalProgress(g.id, newCurrent)
                progressGoal = null
            }
        )
    }

    deleteGoalTarget?.let { g ->
        DestructiveConfirmDialog(
            title = "Delete Goal \"${g.title}\"?",
            message = "This removes the financial goal from your planning dashboard.",
            onConfirm = {
                onDeleteGoal(g.id)
                deleteGoalTarget = null
            },
            onDismiss = { deleteGoalTarget = null }
        )
    }
}

@Composable
private fun ForecastTab(
    uiState: FinanceUiState,
    onSetForecastMonths: (Int) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val projections = uiState.cashFlowForecast
    var customMonthsText by remember { mutableStateOf("") }
    var selectedScenario by remember { mutableStateOf(ForecastScenarioType.EXPECTED) }

    val totalUpcomingReceipts = remember(projections) { projections.sumOf { it.expectedReceiptsPaise } }
    val totalUpcomingEmis = remember(projections) { projections.sumOf { it.emiOutflowPaise } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ArthaSectionLabel(title = "Cash Flow Horizon")
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalChipPicker(
                    items = listOf(3, 6, 12, 24),
                    selected = uiState.forecastMonths,
                    labelOf = { "${it} Months" },
                    onSelect = onSetForecastMonths
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customMonthsText,
                        onValueChange = { customMonthsText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Custom Months (1–60)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { customMonthsText.toIntOrNull()?.let { onSetForecastMonths(it) } },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.height(52.dp)
                    ) { Text("Apply") }
                }
            }
        }

        item {
            ArthaGroupedSurface {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Projected Closing Liquidity", style = MaterialTheme.typography.titleMedium)
                    ForecastBarChart(projections = projections)
                    ArthaHairlineDivider(insetStart = 0.dp)
                    KeyValueRow(
                        "Future Receivables (${uiState.forecastMonths}M)",
                        IndianCurrencyFormatter.formatPaise(totalUpcomingReceipts),
                        valueColor = financeColors.positive
                    )
                    KeyValueRow(
                        "Future Loan EMIs (${uiState.forecastMonths}M)",
                        IndianCurrencyFormatter.formatPaise(totalUpcomingEmis),
                        valueColor = financeColors.negative
                    )
                    val endBal = projections.lastOrNull()?.projectedClosingBalancePaise ?: uiState.metrics.totalLiquidityPaise
                    KeyValueRow(
                        "Projected Balance (Month ${uiState.forecastMonths})",
                        IndianCurrencyFormatter.formatPaise(endBal),
                        valueColor = if (endBal >= 0L) financeColors.positive else financeColors.negative,
                        boldValue = true
                    )
                }
            }
        }

        if (uiState.scenarioForecasts.isNotEmpty()) {
            item { ArthaSectionLabel(title = "Scenario Stress Test") }
            item {
                ArthaGroupedSurface {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Separates confirmed obligations and EMIs from estimated variable flows.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalChipPicker(
                            items = ForecastScenarioType.entries,
                            selected = selectedScenario,
                            labelOf = { it.label },
                            onSelect = { selectedScenario = it }
                        )
                        ArthaHairlineDivider(insetStart = 0.dp)
                        uiState.scenarioForecasts.forEachIndexed { idx, hz ->
                            val bal = when (selectedScenario) {
                                ForecastScenarioType.OPTIMISTIC -> hz.optimisticBalancePaise
                                ForecastScenarioType.EXPECTED -> hz.expectedBalancePaise
                                ForecastScenarioType.CONSERVATIVE -> hz.conservativeBalancePaise
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                KeyValueRow(
                                    label = "${hz.horizonLabel} (${selectedScenario.label})",
                                    value = IndianCurrencyFormatter.formatPaise(bal),
                                    valueColor = if (bal >= 0L) financeColors.positive else financeColors.negative,
                                    boldValue = true
                                )
                                Text(
                                    text = "Confirmed out ${IndianCurrencyFormatter.formatCompactPaise(hz.confirmedOutflowsPaise)} · Est. out ${IndianCurrencyFormatter.formatCompactPaise(hz.estimatedOutflowsPaise)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx < uiState.scenarioForecasts.lastIndex) {
                                ArthaHairlineDivider(insetStart = 0.dp)
                            }
                        }
                    }
                }
            }
        }

        if (projections.isNotEmpty()) {
            item { ArthaSectionLabel(title = "Month-by-Month Projection (${projections.size})") }
            item {
                ArthaGroupedSurface {
                    projections.forEachIndexed { index, row ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(row.yearMonthLabel, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Closing ${IndianCurrencyFormatter.formatCompactPaise(row.projectedClosingBalancePaise)}",
                                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (row.projectedClosingBalancePaise >= 0L) financeColors.positive else financeColors.negative
                                )
                            }
                            KeyValueRow("Income + Receipts", IndianCurrencyFormatter.formatPaise(row.expectedIncomePaise + row.expectedReceiptsPaise), financeColors.positive)
                            KeyValueRow("Expenses + EMIs", IndianCurrencyFormatter.formatPaise(row.expectedExpensesPaise + row.emiOutflowPaise), financeColors.negative)
                            KeyValueRow(
                                "Monthly Net Flow",
                                (if (row.netMonthlyFlowPaise >= 0L) "+" else "") + IndianCurrencyFormatter.formatPaise(row.netMonthlyFlowPaise),
                                if (row.netMonthlyFlowPaise >= 0L) financeColors.positive else financeColors.negative
                            )
                        }
                        if (index < projections.lastIndex) {
                            ArthaHairlineDivider(insetStart = 16.dp)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun ForecastBarChart(projections: List<CashFlowMonthProjection>) {
    val financeColors = LocalFinanceColors.current
    val reduceMotion = rememberReduceMotion()
    val posColor = financeColors.positive
    val negColor = financeColors.negative
    val axisColor = financeColors.hairline
    val items = projections.take(12)
    if (items.isEmpty()) return

    val maxAbs = items.maxOf { abs(it.projectedClosingBalancePaise) }.coerceAtLeast(100_00L)
    val maxVal = items.maxOf { it.projectedClosingBalancePaise }
    val minVal = items.minOf { it.projectedClosingBalancePaise }

    val progress = remember(items.size) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(items, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(520, easing = FastOutSlowInEasing))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Peak ${IndianCurrencyFormatter.formatCompactPaise(maxVal)}",
                style = MoneyLabelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Low ${IndianCurrencyFormatter.formatCompactPaise(minVal)}",
                style = MoneyLabelSmall,
                color = if (minVal < 0L) financeColors.negative else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(vertical = 4.dp)
        ) {
            val barSpacing = 6.dp.toPx()
            val barWidth = ((size.width - barSpacing * (items.size - 1)) / items.size).coerceAtLeast(6f)
            val hasNegative = items.any { it.projectedClosingBalancePaise < 0L }
            val baselineY = if (hasNegative) size.height * 0.65f else size.height - 4f

            drawLine(color = axisColor, start = Offset(0f, baselineY), end = Offset(size.width, baselineY), strokeWidth = 1.dp.toPx())

            items.forEachIndexed { idx, row ->
                val x = idx * (barWidth + barSpacing)
                val ratio = (abs(row.projectedClosingBalancePaise).toFloat() / maxAbs.toFloat()).coerceIn(0.06f, 1f) * progress.value
                if (row.projectedClosingBalancePaise >= 0L) {
                    val h = (ratio * (baselineY - 6f)).coerceAtLeast(2f)
                    drawRoundRect(
                        color = posColor,
                        topLeft = Offset(x, baselineY - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                } else {
                    val h = (ratio * (size.height - baselineY - 4f)).coerceAtLeast(2f)
                    drawRoundRect(
                        color = negColor,
                        topLeft = Offset(x, baselineY),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.forEach { row ->
                val label = row.yearMonthLabel.take(3)
                Text(
                    text = if (items.size > 8) label.take(1) else label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun WhatIfTab(
    uiState: FinanceUiState,
    onUpdateWhatIf: ((WhatIfScenarioInput) -> WhatIfScenarioInput) -> Unit,
    onResetWhatIf: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val input = uiState.whatIfInput
    val result = uiState.whatIfResult
    val activeLoans = uiState.loanValuations.filter { it.principalOutstandingPaise > 0L }
    val activeBorrowers = uiState.borrowerSummaries.filter { it.totalOutstandingPaise > 0L }

    var prepayText by remember(input.prepayExtraPaise) {
        mutableStateOf(if (input.prepayExtraPaise > 0L) (input.prepayExtraPaise / 100L).toString() else "")
    }
    var lendMoreText by remember(input.newLendingOutflowPaise) {
        mutableStateOf(if (input.newLendingOutflowPaise > 0L) (input.newLendingOutflowPaise / 100L).toString() else "")
    }
    var receiveText by remember(input.expectedBorrowerReceiptPaise) {
        mutableStateOf(if (input.expectedBorrowerReceiptPaise > 0L) (input.expectedBorrowerReceiptPaise / 100L).toString() else "")
    }
    var newLoanAmtText by remember(input.newLoanAmountPaise) {
        mutableStateOf(if (input.newLoanAmountPaise > 0L) (input.newLoanAmountPaise / 100L).toString() else "")
    }
    var oneTimePurchaseText by remember(input.oneTimePurchasePaise) {
        mutableStateOf(if (input.oneTimePurchasePaise > 0L) (input.oneTimePurchasePaise / 100L).toString() else "")
    }
    var monthlySavingsIncText by remember(input.monthlySavingsIncreasePaise) {
        mutableStateOf(if (input.monthlySavingsIncreasePaise > 0L) (input.monthlySavingsIncreasePaise / 100L).toString() else "")
    }
    var monthlySipText by remember(input.monthlyInvestmentSipPaise) {
        mutableStateOf(if (input.monthlyInvestmentSipPaise > 0L) (input.monthlyInvestmentSipPaise / 100L).toString() else "")
    }
    var deployCapText by remember(input.deployAmountPaise) {
        mutableStateOf(if (input.deployAmountPaise > 0L) (input.deployAmountPaise / 100L).toString() else "")
    }
    var reallocAmtText by remember(input.reallocateAmountPaise) {
        mutableStateOf(if (input.reallocateAmountPaise > 0L) (input.reallocateAmountPaise / 100L).toString() else "")
    }

    var expandAdvanced by remember { mutableStateOf(false) }
    var expandArbitrage by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("what_if_simulator"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ArthaBanner(
                icon = Icons.Rounded.Science,
                text = "Projection Sandbox — What-If simulations never modify your real balances, loans, or lending records.",
                tint = financeColors.warning
            )
        }

        if (result != null) {
            item {
                ArthaGroupedSurface(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Simulation Impact", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = onResetWhatIf,
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                        ArthaHairlineDivider(insetStart = 0.dp)
                        KeyValueRow("Baseline 12M Balance", IndianCurrencyFormatter.formatPaise(result.baselineEndBalancePaise))
                        KeyValueRow(
                            "Simulated 6M Balance",
                            IndianCurrencyFormatter.formatPaise(result.simulated6MonthBalancePaise),
                            if (result.simulated6MonthBalancePaise >= 0L) financeColors.positive else financeColors.negative
                        )
                        KeyValueRow(
                            "Simulated 12M Balance",
                            IndianCurrencyFormatter.formatPaise(result.simulated12MonthBalancePaise),
                            if (result.simulated12MonthBalancePaise >= 0L) financeColors.positive else financeColors.negative,
                            boldValue = true
                        )
                        KeyValueRow(
                            "Net Balance Impact (Delta)",
                            (if (result.balanceDeltaPaise >= 0L) "+" else "") + IndianCurrencyFormatter.formatPaise(result.balanceDeltaPaise),
                            if (result.balanceDeltaPaise >= 0L) financeColors.positive else financeColors.negative,
                            boldValue = true
                        )
                        if (result.interestSavedByPrepaymentPaise > 0L) {
                            KeyValueRow(
                                "Interest Saved (Prepayment)",
                                IndianCurrencyFormatter.formatPaise(result.interestSavedByPrepaymentPaise),
                                financeColors.positive,
                                boldValue = true
                            )
                        }
                        if (result.newLoanEstimatedEmiPaise > 0L) {
                            KeyValueRow(
                                "New Loan Est. EMI",
                                IndianCurrencyFormatter.formatPaise(result.newLoanEstimatedEmiPaise),
                                financeColors.negative
                            )
                        }
                        if (result.projectedInvestmentCorpusPaise > 0L) {
                            KeyValueRow(
                                "Projected SIP Corpus (10% p.a.)",
                                IndianCurrencyFormatter.formatPaise(result.projectedInvestmentCorpusPaise),
                                financeColors.positive
                            )
                        }
                        if (result.simulatedExpectedReturnPaise > 0L || result.simulatedBorrowingCostPaise > 0L) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                            KeyValueRow(
                                "Capital Est. Return (${input.horizonMonths}m)",
                                IndianCurrencyFormatter.formatPaise(result.simulatedExpectedReturnPaise),
                                financeColors.positive
                            )
                            if (result.simulatedBorrowingCostPaise > 0L) {
                                KeyValueRow(
                                    "Borrowing Cost (${input.horizonMonths}m)",
                                    IndianCurrencyFormatter.formatPaise(result.simulatedBorrowingCostPaise),
                                    financeColors.negative
                                )
                            }
                            KeyValueRow(
                                "Net Capital Arbitrage",
                                IndianCurrencyFormatter.formatPaise(result.simulatedArbitrageNetPaise, showPlusSign = true),
                                if (result.simulatedArbitrageNetPaise >= 0L) financeColors.positive else financeColors.negative,
                                boldValue = true
                            )
                        }
                        if (result.simulatedReallocationDeltaPaise != 0L) {
                            KeyValueRow(
                                "Reallocation Return Delta (${input.horizonMonths}m)",
                                IndianCurrencyFormatter.formatPaise(result.simulatedReallocationDeltaPaise, showPlusSign = true),
                                if (result.simulatedReallocationDeltaPaise >= 0L) financeColors.positive else financeColors.negative,
                                boldValue = true
                            )
                        }
                        if (result.simulatedNetWorthDeltaPaise != 0L) {
                            KeyValueRow(
                                "Projected Net Worth Delta",
                                (if (result.simulatedNetWorthDeltaPaise >= 0L) "+" else "") + IndianCurrencyFormatter.formatPaise(result.simulatedNetWorthDeltaPaise),
                                if (result.simulatedNetWorthDeltaPaise >= 0L) financeColors.positive else financeColors.negative,
                                boldValue = true
                            )
                        }
                        KeyValueRow("Projected Debt-Free Date", result.allLoansFreeDateLabel, MaterialTheme.colorScheme.primary)
                        if (result.goalImpactSummary.isNotBlank()) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                            Text(result.goalImpactSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item { ArthaSectionLabel(title = "Primary Levers") }
        item {
            ArthaGroupedSurface {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activeLoans.isNotEmpty()) {
                        Text("Prepay an Active Loan", style = MaterialTheme.typography.titleSmall)
                        HorizontalChipPicker(
                            items = listOf<String?>(null) + activeLoans.map { it.loan.id },
                            selected = input.prepayLoanId,
                            labelOf = { id -> activeLoans.firstOrNull { it.loan.id == id }?.loan?.loanName ?: "None" },
                            onSelect = { id -> onUpdateWhatIf { it.copy(prepayLoanId = id) } }
                        )
                        OutlinedTextField(
                            value = prepayText,
                            onValueChange = { v ->
                                prepayText = v
                                onUpdateWhatIf { it.copy(prepayExtraPaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                            },
                            label = { Text("Extra Prepayment Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ArthaHairlineDivider(insetStart = 0.dp)
                    }

                    Text("Salary / Income Change: ${input.salaryChangePercent.toInt()}%", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = input.salaryChangePercent,
                        onValueChange = { pct -> onUpdateWhatIf { it.copy(salaryChangePercent = pct) } },
                        valueRange = -50f..100f
                    )

                    ArthaHairlineDivider(insetStart = 0.dp)

                    Text("Lending & Receipts", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = lendMoreText,
                            onValueChange = { v ->
                                lendMoreText = v
                                onUpdateWhatIf { it.copy(newLendingOutflowPaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                            },
                            label = { Text("Lend Extra (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = receiveText,
                            onValueChange = { v ->
                                receiveText = v
                                onUpdateWhatIf { it.copy(expectedBorrowerReceiptPaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                            },
                            label = { Text("Receive Now (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            ArthaGroupedSurface {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { expandAdvanced = !expandAdvanced }
                            .defaultMinSize(minHeight = 56.dp)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Advanced Scenarios", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "New loan, delayed repayment, major purchase & SIP",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (expandAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expandAdvanced) "Collapse advanced scenarios" else "Expand advanced scenarios",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = expandAdvanced) {
                        Column(
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                            Text("Simulate Taking a New Loan", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = newLoanAmtText,
                                onValueChange = { v ->
                                    newLoanAmtText = v
                                    onUpdateWhatIf { it.copy(newLoanAmountPaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                                },
                                label = { Text("New Loan Principal (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "Rate ${"%.1f".format(input.newLoanRatePercent)}% p.a. · Tenure ${input.newLoanTenureMonths} months",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = input.newLoanRatePercent,
                                onValueChange = { r -> onUpdateWhatIf { it.copy(newLoanRatePercent = r) } },
                                valueRange = 6f..24f
                            )
                            HorizontalChipPicker(
                                items = listOf(12, 24, 36, 48, 60),
                                selected = input.newLoanTenureMonths,
                                labelOf = { "${it}m" },
                                onSelect = { m -> onUpdateWhatIf { it.copy(newLoanTenureMonths = m) } }
                            )

                            if (activeBorrowers.isNotEmpty()) {
                                ArthaHairlineDivider(insetStart = 0.dp)
                                Text("Delay a Borrower Repayment", style = MaterialTheme.typography.titleSmall)
                                HorizontalChipPicker(
                                    items = listOf<String?>(null) + activeBorrowers.map { it.borrower.id },
                                    selected = input.delayBorrowerId,
                                    labelOf = { id -> activeBorrowers.firstOrNull { it.borrower.id == id }?.borrower?.name ?: "No Delay" },
                                    onSelect = { id -> onUpdateWhatIf { it.copy(delayBorrowerId = id) } }
                                )
                                if (input.delayBorrowerId != null) {
                                    HorizontalChipPicker(
                                        items = listOf(1, 2, 3, 6),
                                        selected = input.delayMonths,
                                        labelOf = { "Delay ${it}m" },
                                        onSelect = { dm -> onUpdateWhatIf { it.copy(delayMonths = dm) } }
                                    )
                                }
                            }

                            ArthaHairlineDivider(insetStart = 0.dp)
                            Text("Major Purchase, Savings Boost & SIP", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = oneTimePurchaseText,
                                onValueChange = { v ->
                                    oneTimePurchaseText = v
                                    onUpdateWhatIf { it.copy(oneTimePurchasePaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                                },
                                label = { Text("Planned One-Time Purchase (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = monthlySavingsIncText,
                                    onValueChange = { v ->
                                        monthlySavingsIncText = v
                                        onUpdateWhatIf { it.copy(monthlySavingsIncreasePaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                                    },
                                    label = { Text("+Monthly Savings (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = monthlySipText,
                                    onValueChange = { v ->
                                        monthlySipText = v
                                        onUpdateWhatIf { it.copy(monthlyInvestmentSipPaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                                    },
                                    label = { Text("Monthly SIP (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            ArthaGroupedSurface {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { expandArbitrage = !expandArbitrage }
                            .defaultMinSize(minHeight = 56.dp)
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                            .testTag("what_if_arbitrage_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Capital Arbitrage & Reallocation", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Test deploying borrowed funds or shifting investment yield",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (expandArbitrage) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expandArbitrage) "Collapse capital arbitrage" else "Expand capital arbitrage",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = expandArbitrage) {
                        Column(
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                            Text("Deploy Capital & Compare vs. Borrowing Cost", style = MaterialTheme.typography.titleSmall)
                            if (activeLoans.isNotEmpty()) {
                                Text("Funding Source", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                HorizontalChipPicker(
                                    items = listOf<String?>(null) + activeLoans.map { it.loan.id },
                                    selected = input.deployFromLoanId,
                                    labelOf = { id ->
                                        activeLoans.firstOrNull { it.loan.id == id }?.let {
                                            "${it.loan.loanName} (${IndianCurrencyFormatter.formatBpsAsPercent(it.loan.interestRateBps)})"
                                        } ?: "Own Liquid Cash"
                                    },
                                    onSelect = { id -> onUpdateWhatIf { it.copy(deployFromLoanId = id) } }
                                )
                            }
                            OutlinedTextField(
                                value = deployCapText,
                                onValueChange = { v ->
                                    deployCapText = v
                                    onUpdateWhatIf { it.copy(deployAmountPaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                                },
                                label = { Text("Capital Amount to Deploy (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "Expected Return ${"%.1f".format(input.deployExpectedAnnualReturnPercent)}% p.a. · Horizon ${input.horizonMonths}m",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = input.deployExpectedAnnualReturnPercent,
                                onValueChange = { r -> onUpdateWhatIf { it.copy(deployExpectedAnnualReturnPercent = r) } },
                                valueRange = 0f..36f
                            )
                            HorizontalChipPicker(
                                items = listOf(6, 12, 24, 36),
                                selected = input.horizonMonths,
                                labelOf = { "${it}m horizon" },
                                onSelect = { m -> onUpdateWhatIf { it.copy(horizonMonths = m) } }
                            )
                            val selectedMethod = CapitalReturnMethod.fromRaw(input.deployReturnMethod)
                            HorizontalChipPicker(
                                items = listOf(CapitalReturnMethod.SIMPLE_INTEREST, CapitalReturnMethod.COMPOUND_INTEREST),
                                selected = selectedMethod,
                                labelOf = { it.label },
                                onSelect = { method -> onUpdateWhatIf { it.copy(deployReturnMethod = method.name) } }
                            )

                            ArthaHairlineDivider(insetStart = 0.dp)
                            Text("Reallocate Capital Between Investments", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = reallocAmtText,
                                onValueChange = { v ->
                                    reallocAmtText = v
                                    onUpdateWhatIf { it.copy(reallocateAmountPaise = IndianCurrencyFormatter.parseRupeesToPaise(v) ?: 0L) }
                                },
                                label = { Text("Amount to Shift (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "From ${"%.1f".format(input.reallocateCurrentReturnPercent)}% p.a. -> To ${"%.1f".format(input.reallocateTargetReturnPercent)}% p.a.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = input.reallocateCurrentReturnPercent,
                                onValueChange = { r -> onUpdateWhatIf { it.copy(reallocateCurrentReturnPercent = r) } },
                                valueRange = 0f..24f
                            )
                            Slider(
                                value = input.reallocateTargetReturnPercent,
                                onValueChange = { r -> onUpdateWhatIf { it.copy(reallocateTargetReturnPercent = r) } },
                                valueRange = 0f..36f
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun GoalsTab(
    goals: List<FinancialGoal>,
    feasibilityList: List<GoalFeasibilityAssessment>,
    onAddGoalClick: () -> Unit,
    onUpdateClick: (FinancialGoal) -> Unit,
    onDeleteClick: (FinancialGoal) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val feasibilityById = remember(feasibilityList) { feasibilityList.associateBy { it.goal.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Button(
                onClick = onAddGoalClick,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("add_goal_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create Financial Goal")
            }
        }

        if (goals.isEmpty()) {
            item {
                EmptyFinanceState(
                    icon = Icons.Rounded.Flag,
                    title = "No Financial Goals Yet",
                    description = "Set targets for your emergency fund, loan freedom, vehicle, or investment corpus and track required monthly savings.",
                    actionLabel = "Add Goal",
                    onAction = onAddGoalClick
                )
            }
        } else {
            item { ArthaSectionLabel(title = "Active Targets (${goals.size})") }
            item {
                ArthaGroupedSurface {
                    goals.forEachIndexed { idx, goal ->
                        val progress = if (goal.targetAmountPaise > 0L) {
                            (goal.currentAmountPaise.toFloat() / goal.targetAmountPaise.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val remainingPaise = (goal.targetAmountPaise - goal.currentAmountPaise).coerceAtLeast(0L)
                        val monthsLeft = ((goal.targetDateMillis - System.currentTimeMillis()) / (30L * 86_400_000L)).coerceAtLeast(1L)
                        val reqMonthly = remainingPaise / monthsLeft
                        val feasibility = feasibilityById[goal.id]

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(goal.title, style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(
                                            label = GoalCategory.fromRaw(goal.category).label,
                                            textColor = MaterialTheme.colorScheme.primary,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer
                                        )
                                        feasibility?.let { f ->
                                            StatusPill(
                                                label = f.statusLabel,
                                                textColor = if (f.feasibleAtCurrentRate) financeColors.positive else financeColors.warning,
                                                containerColor = if (f.feasibleAtCurrentRate) financeColors.positiveContainer else financeColors.warningContainer
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onUpdateClick(goal) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Update goal progress",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteClick(goal) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete goal",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            ArthaProgressBar(
                                progress = progress,
                                color = financeColors.positive,
                                height = 8.dp
                            )

                            KeyValueRow(
                                "Saved / Target",
                                "${IndianCurrencyFormatter.formatCompactPaise(goal.currentAmountPaise)} / ${IndianCurrencyFormatter.formatCompactPaise(goal.targetAmountPaise)}",
                                boldValue = true
                            )
                            KeyValueRow("Target Date", FinanceDateUtils.formatDate(goal.targetDateMillis))
                            if (remainingPaise > 0L) {
                                KeyValueRow("Required Monthly Savings", IndianCurrencyFormatter.formatPaise(reqMonthly), financeColors.goldAccent)
                            } else {
                                KeyValueRow("Status", "Goal Achieved", financeColors.positive, boldValue = true)
                            }
                            feasibility?.alternativeScenario?.takeIf { it.isNotBlank() }?.let { alt ->
                                Text(alt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (idx < goals.lastIndex) {
                            ArthaHairlineDivider(insetStart = 16.dp)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun AddGoalSheet(
    onDismiss: () -> Unit,
    onSubmit: (title: String, category: String, targetPaise: Long, currentPaise: Long, targetDateMillis: Long, notes: String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(GoalCategory.EMERGENCY_FUND) }
    var targetText by remember { mutableStateOf("") }
    var currentText by remember { mutableStateOf("0") }
    var targetDate by remember { mutableStateOf(FinanceDateUtils.addMonths(System.currentTimeMillis(), 12)) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Create Financial Goal",
        subtitle = "Track target milestones and required monthly savings",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Goal Name (e.g. 6-Month Emergency Fund) *") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("goal_title_input")
        )
        HorizontalChipPicker(
            items = GoalCategory.entries,
            selected = category,
            labelOf = { it.label },
            onSelect = { category = it }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = targetText,
                onValueChange = { targetText = it },
                label = { Text("Target Amount (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = currentText,
                onValueChange = { currentText = it },
                label = { Text("Saved So Far (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
        }
        DatePickerField("Target Date", targetDate, { targetDate = it })
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes (Optional)") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                val target = IndianCurrencyFormatter.parseRupeesToPaise(targetText)
                val current = IndianCurrencyFormatter.parseRupeesToPaise(currentText) ?: 0L
                if (title.isBlank() || target == null || target <= 0L) {
                    errorMsg = "Enter a goal name and positive target amount."
                    return@Button
                }
                onSubmit(title.trim(), category.name, target, current.coerceAtLeast(0L), targetDate, notes.trim().takeIf { it.isNotEmpty() })
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_goal_button")
        ) {
            Text("Save Financial Goal")
        }
    }
}

@Composable
private fun UpdateGoalProgressSheet(
    goal: FinancialGoal,
    onDismiss: () -> Unit,
    onSubmit: (newCurrentPaise: Long) -> Unit
) {
    var savedText by remember { mutableStateOf((goal.currentAmountPaise / 100L).toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Update Goal Progress",
        subtitle = "${goal.title} · Target ${IndianCurrencyFormatter.formatPaise(goal.targetAmountPaise)}",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = savedText,
            onValueChange = { savedText = it },
            label = { Text("Current Saved Amount (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                val paise = IndianCurrencyFormatter.parseRupeesToPaise(savedText)
                if (paise == null || paise < 0L) {
                    errorMsg = "Enter a valid non-negative rupee amount."
                    return@Button
                }
                onSubmit(paise)
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Save Progress")
        }
    }
}
