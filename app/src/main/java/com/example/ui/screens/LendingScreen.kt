package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BorrowerSummary
import com.example.data.model.LendingStatus
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaAnimatedCurrency
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaProgressBar
import com.example.ui.components.ArthaSearchBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.theme.MoneyTitleMedium
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun LendingScreen(
    uiState: FinanceUiState,
    onOpenBorrower: (String) -> Unit,
    onAddLending: () -> Unit,
    onRecordRepayment: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<LendingStatus?>(null) }
    var sortByOutstanding by remember { mutableStateOf(true) }

    val filteredBorrowers = remember(uiState.borrowerSummaries, search, statusFilter, sortByOutstanding) {
        uiState.borrowerSummaries
            .filter { b ->
                val matchesSearch = search.isBlank() ||
                    b.borrower.name.contains(search, ignoreCase = true) ||
                    (b.borrower.phone?.contains(search, ignoreCase = true) == true)
                val matchesStatus = statusFilter == null || b.overallStatus == statusFilter ||
                    b.lendings.any { it.computedStatus == statusFilter }
                matchesSearch && matchesStatus
            }
            .let { list ->
                if (sortByOutstanding) list.sortedByDescending { it.totalOutstandingPaise }
                else list.sortedBy { it.borrower.name.lowercase() }
            }
    }

    ArthaPageContainer {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                ArthaSegmentedControl(
                    items = listOf("Borrowers (${uiState.borrowerSummaries.size})", "Analytics"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    testTagPrefix = "lending_tab"
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("lending_borrowers_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Summary & Primary Actions
                    item {
                        ArthaGroupedSurface {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Total Receivable",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    ArthaAnimatedCurrency(
                                        amountPaise = uiState.metrics.totalReceivablePaise,
                                        style = MoneyTitleMedium,
                                        color = financeColors.goldAccent
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Interest Earned",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    ArthaAnimatedCurrency(
                                        amountPaise = uiState.metrics.totalInterestEarnedPaise,
                                        style = MoneyTitleMedium,
                                        color = financeColors.positive
                                    )
                                }
                            }
                            ArthaHairlineDivider(insetStart = 16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onAddLending,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("lending_add_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.CallMade, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Lend Money")
                                }
                                OutlinedButton(
                                    onClick = onRecordRepayment,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("lending_repay_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.CallReceived, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Repayment")
                                }
                            }
                        }
                    }

                    // Search & Status Filter
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ArthaSearchBar(
                                query = search,
                                onQueryChange = { search = it },
                                placeholder = "Search borrower or mobile number…"
                            )
                            HorizontalChipPicker(
                                items = listOf<LendingStatus?>(null) + LendingStatus.entries,
                                selected = statusFilter,
                                labelOf = { it?.label ?: "All" },
                                onSelect = { statusFilter = it }
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${filteredBorrowers.size} borrower${if (filteredBorrowers.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { sortByOutstanding = !sortByOutstanding },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (sortByOutstanding) "Highest Due" else "Name A–Z")
                                }
                            }
                        }
                    }

                    if (filteredBorrowers.isEmpty()) {
                        item {
                            EmptyFinanceState(
                                icon = Icons.Rounded.People,
                                title = "No lending records",
                                description = "Track money lent with simple, compound, fixed, or zero interest and automatic repayment allocation.",
                                actionLabel = "Add Lending Record",
                                onAction = onAddLending
                            )
                        }
                    } else {
                        item {
                            ArthaGroupedSurface {
                                filteredBorrowers.forEachIndexed { idx, summary ->
                                    BorrowerSummaryRow(
                                        summary = summary,
                                        onClick = { onOpenBorrower(summary.borrower.id) }
                                    )
                                    if (idx < filteredBorrowers.lastIndex) {
                                        ArthaHairlineDivider(insetStart = 68.dp)
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            } else {
                LendingAnalyticsTab(uiState = uiState, onOpenBorrower = onOpenBorrower)
            }
        }
    }
}

@Composable
private fun BorrowerSummaryRow(
    summary: BorrowerSummary,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val (pillText, pillBg) = lendingStatusColors(summary.overallStatus)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("borrower_card_${summary.borrower.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = summary.borrower.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = summary.borrower.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${summary.lendings.size} contract${if (summary.lendings.size == 1) "" else "s"}" +
                        (summary.nextExpectedDateMillis?.let { " · Next ${FinanceDateUtils.formatDayMonth(it)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(label = summary.overallStatus.label, textColor = pillText, containerColor = pillBg)
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Principal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(IndianCurrencyFormatter.formatPaise(summary.remainingPrincipalPaise), style = MoneyLabelSmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Interest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(IndianCurrencyFormatter.formatPaise(summary.outstandingInterestPaise), style = MoneyLabelSmall, color = financeColors.goldAccent)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total Due", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = IndianCurrencyFormatter.formatPaise(summary.totalOutstandingPaise),
                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (summary.overallStatus == LendingStatus.OVERDUE) financeColors.negative else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun LendingAnalyticsTab(
    uiState: FinanceUiState,
    onOpenBorrower: (String) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val allLendings = uiState.lendingValuations
    val totalEverLent = allLendings.sumOf { it.originalPrincipalPaise }
    val totalRecovered = allLendings.sumOf { it.totalReturnedPaise }
    val totalAccrued = allLendings.sumOf { it.accruedInterestPaise }
    val totalInterestRec = allLendings.sumOf { it.interestReceivedPaise }
    val avgDurationDays = if (allLendings.isNotEmpty()) allLendings.map { it.daysElapsed }.average().toLong() else 0L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArthaSectionLabel(title = "Portfolio Recovery & Yield")
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KeyValueRow("Lifetime Lent", IndianCurrencyFormatter.formatPaise(totalEverLent), boldValue = true)
                        KeyValueRow("Total Recovered", IndianCurrencyFormatter.formatPaise(totalRecovered), valueColor = financeColors.positive)
                        KeyValueRow("Principal Recovery Rate", "${uiState.metrics.lendingRecoveryPercent.toInt()}%", boldValue = true)
                        ArthaProgressBar(
                            progress = uiState.metrics.lendingRecoveryPercent / 100f,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    ArthaHairlineDivider(insetStart = 16.dp)
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KeyValueRow("Interest Accrued", IndianCurrencyFormatter.formatPaise(totalAccrued), valueColor = financeColors.goldAccent)
                        KeyValueRow("Interest Received", IndianCurrencyFormatter.formatPaise(totalInterestRec), valueColor = financeColors.positive)
                        KeyValueRow("Overdue Receivables", IndianCurrencyFormatter.formatPaise(uiState.metrics.overdueReceivablesPaise), valueColor = financeColors.negative)
                        KeyValueRow("Effective Annualized Yield", "${"%.1f".format(uiState.lendingIntelligence.effectiveAnnualizedYieldPercent)}% p.a.", valueColor = financeColors.positive, boldValue = true)
                        KeyValueRow("Average Duration", "$avgDurationDays days")
                    }
                }
            }
        }

        val lendingIntel = uiState.lendingIntelligence
        if (lendingIntel.concentrationNote.isNotBlank() || lendingIntel.borrowerBehaviors.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Concentration & Timeliness")
                    ArthaGroupedSurface {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (lendingIntel.concentrationNote.isNotBlank()) {
                                Text(
                                    text = lendingIntel.concentrationNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (lendingIntel.topBorrowerSharePercent >= 50f) financeColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            KeyValueRow(
                                label = "Expected Receipts (30d)",
                                value = IndianCurrencyFormatter.formatPaise(lendingIntel.expectedNext30DaysPaise),
                                valueColor = financeColors.positive,
                                boldValue = true
                            )
                        }
                        if (lendingIntel.borrowerBehaviors.isNotEmpty()) {
                            ArthaHairlineDivider(insetStart = 16.dp)
                            lendingIntel.borrowerBehaviors.take(6).forEachIndexed { idx, beh ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) { onOpenBorrower(beh.borrowerId) }
                                        .defaultMinSize(minHeight = 52.dp)
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(beh.borrowerName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        label = beh.observationLabel,
                                        textColor = if (!beh.hasSufficientHistory) MaterialTheme.colorScheme.onSurfaceVariant
                                        else if (beh.delayedCount == 0) financeColors.positive else financeColors.warning,
                                        containerColor = if (!beh.hasSufficientHistory) financeColors.surfaceSubtle
                                        else if (beh.delayedCount == 0) financeColors.positiveContainer else financeColors.warningContainer
                                    )
                                }
                                if (idx < lendingIntel.borrowerBehaviors.take(6).lastIndex) {
                                    ArthaHairlineDivider(insetStart = 16.dp)
                                }
                            }
                        }
                    }
                }
            }
        }

        val topBorrowers = uiState.borrowerSummaries.filter { it.totalOutstandingPaise > 0L }.take(8)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArthaSectionLabel(title = "Largest Outstanding Balances")
                if (topBorrowers.isEmpty()) {
                    Text(
                        text = "No active borrower balances to rank.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                } else {
                    val maxOutstanding = topBorrowers.maxOf { it.totalOutstandingPaise }.coerceAtLeast(1L)
                    ArthaGroupedSurface {
                        topBorrowers.forEachIndexed { idx, b ->
                            val share = (b.totalOutstandingPaise.toFloat() / maxOutstanding.toFloat()).coerceIn(0.05f, 1f)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onOpenBorrower(b.borrower.id) }
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(b.borrower.name, style = MaterialTheme.typography.titleSmall)
                                    Text(IndianCurrencyFormatter.formatPaise(b.totalOutstandingPaise), style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                }
                                ArthaProgressBar(
                                    progress = share,
                                    color = if (b.overdueAmountPaise > 0L) financeColors.negative else financeColors.goldAccent
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Principal ${IndianCurrencyFormatter.formatCompactPaise(b.remainingPrincipalPaise)}", style = MoneyLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Interest ${IndianCurrencyFormatter.formatCompactPaise(b.interestReceivedPaise)}", style = MoneyLabelSmall, color = financeColors.positive)
                                }
                            }
                            if (idx < topBorrowers.lastIndex) {
                                ArthaHairlineDivider(insetStart = 16.dp)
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
fun lendingStatusColors(status: LendingStatus): Pair<Color, Color> {
    val fc = LocalFinanceColors.current
    return when (status) {
        LendingStatus.ACTIVE -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
        LendingStatus.PARTIALLY_REPAID -> fc.goldAccent to fc.warningContainer
        LendingStatus.FULLY_REPAID -> fc.positive to fc.positiveContainer
        LendingStatus.UPCOMING -> MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.tertiaryContainer
        LendingStatus.OVERDUE -> fc.negative to fc.negativeContainer
        LendingStatus.ON_HOLD -> fc.warning to fc.warningContainer
        LendingStatus.WRITTEN_OFF -> MaterialTheme.colorScheme.onSurfaceVariant to fc.surfaceSubtle
    }
}
