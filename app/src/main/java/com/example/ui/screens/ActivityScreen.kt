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
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityEventCategory
import com.example.data.model.UnifiedActivityEvent
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSearchBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyTitleMedium
import com.example.ui.viewmodel.FinanceUiState

private enum class ActivityFilterGroup(val label: String) {
    ALL("All"),
    INCOME("Income"),
    EXPENSE("Expenses"),
    LENDING("Lending"),
    LOANS("Loans & EMIs"),
    BILLS("Bills & Alerts"),
    TRANSFERS("Transfers")
}

@Composable
fun ActivityScreen(
    uiState: FinanceUiState,
    onOpenBorrower: (String) -> Unit,
    onOpenLoan: (String) -> Unit,
    onOpenObligations: () -> Unit,
    onOpenFullLedger: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var search by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf(ActivityFilterGroup.ALL) }

    val filteredEvents = remember(uiState.unifiedActivity, search, selectedGroup) {
        val q = search.trim()
        uiState.unifiedActivity.filter { event ->
            val groupMatch = when (selectedGroup) {
                ActivityFilterGroup.ALL -> true
                ActivityFilterGroup.INCOME -> event.eventType == ActivityEventCategory.INCOME ||
                    event.eventType == ActivityEventCategory.INTEREST_EARNED
                ActivityFilterGroup.EXPENSE -> event.eventType == ActivityEventCategory.EXPENSE ||
                    event.eventType == ActivityEventCategory.SUBSCRIPTION_PAYMENT ||
                    event.eventType == ActivityEventCategory.INVESTMENT ||
                    event.eventType == ActivityEventCategory.GOAL_CONTRIBUTION
                ActivityFilterGroup.LENDING -> event.eventType == ActivityEventCategory.MONEY_LENT ||
                    event.eventType == ActivityEventCategory.REPAYMENT_RECEIVED ||
                    event.eventType == ActivityEventCategory.INTEREST_EARNED
                ActivityFilterGroup.LOANS -> event.eventType == ActivityEventCategory.LOAN_TAKEN ||
                    event.eventType == ActivityEventCategory.EMI_PAID ||
                    event.eventType == ActivityEventCategory.LOAN_PREPAYMENT
                ActivityFilterGroup.BILLS -> event.eventType == ActivityEventCategory.BILL_DUE ||
                    event.eventType == ActivityEventCategory.BILL_PAID ||
                    event.eventType == ActivityEventCategory.SYSTEM_ALERT ||
                    event.eventType == ActivityEventCategory.SUBSCRIPTION_PAYMENT
                ActivityFilterGroup.TRANSFERS -> event.eventType == ActivityEventCategory.ACCOUNT_TRANSFER ||
                    event.eventType == ActivityEventCategory.BALANCE_ADJUSTMENT
            }
            val queryMatch = q.isEmpty() ||
                event.title.contains(q, ignoreCase = true) ||
                event.subtitle.contains(q, ignoreCase = true) ||
                event.category.contains(q, ignoreCase = true) ||
                (event.counterpartyName?.contains(q, ignoreCase = true) == true) ||
                (event.accountName?.contains(q, ignoreCase = true) == true) ||
                (event.notes?.contains(q, ignoreCase = true) == true)
            groupMatch && queryMatch
        }
    }

    val groupedByDate = remember(filteredEvents) {
        filteredEvents.groupBy { FinanceDateUtils.formatDate(it.timestampMillis) }
            .entries
            .toList()
    }

    val completedInflows = remember(filteredEvents) {
        filteredEvents.filter {
            it.statusLabel == "Completed" &&
                it.eventType.isInflow &&
                it.eventType != ActivityEventCategory.ACCOUNT_TRANSFER &&
                it.eventType != ActivityEventCategory.BALANCE_ADJUSTMENT
        }.sumOf { it.amountPaise }
    }
    val completedOutflows = remember(filteredEvents) {
        filteredEvents.filter {
            it.statusLabel == "Completed" &&
                !it.eventType.isInflow &&
                it.eventType != ActivityEventCategory.ACCOUNT_TRANSFER
        }.sumOf { it.amountPaise }
    }
    val upcomingCount = remember(filteredEvents) {
        filteredEvents.count { it.statusLabel != "Completed" }
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("activity_timeline_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary Card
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
                                text = "Money In",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = IndianCurrencyFormatter.formatPaise(completedInflows),
                                style = MoneyTitleMedium,
                                color = financeColors.positive
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Money Out",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = IndianCurrencyFormatter.formatPaise(completedOutflows),
                                style = MoneyTitleMedium,
                                color = financeColors.negative
                            )
                        }
                    }
                    ArthaHairlineDivider(insetStart = 16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${filteredEvents.size} items · $upcomingCount upcoming",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onOpenFullLedger,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("activity_open_full_ledger")
                        ) {
                            Text("All Transactions", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            item {
                ArthaSearchBar(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search person, bill, loan, category…",
                    modifier = Modifier.testTag("activity_search_input")
                )
            }

            item {
                HorizontalChipPicker(
                    items = ActivityFilterGroup.entries,
                    selected = selectedGroup,
                    labelOf = { it.label },
                    onSelect = { selectedGroup = it }
                )
            }

            if (filteredEvents.isEmpty()) {
                item {
                    EmptyFinanceState(
                        icon = Icons.Rounded.Timeline,
                        title = "No financial activity",
                        description = "Income, expenses, lending contracts, repayments, EMIs, and upcoming bills appear here chronologically."
                    )
                }
            } else {
                groupedByDate.forEach { (dateLabel, eventsForDay) ->
                    item(key = "header_$dateLabel") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArthaSectionLabel(title = dateLabel)
                            ArthaGroupedSurface {
                                eventsForDay.forEachIndexed { idx, event ->
                                    UnifiedActivityRow(
                                        event = event,
                                        onClick = {
                                            when (event.relatedEntityType) {
                                                "BORROWER" -> event.relatedEntityId?.let { id ->
                                                    val borrowerId = uiState.borrowerSummaries.firstOrNull {
                                                        it.borrower.id == id || it.lendings.any { l -> l.record.id == id }
                                                    }?.borrower?.id
                                                    if (borrowerId != null) onOpenBorrower(borrowerId) else onOpenFullLedger()
                                                } ?: onOpenFullLedger()
                                                "LOAN" -> event.relatedEntityId?.let { id ->
                                                    if (uiState.loanValuations.any { it.loan.id == id }) onOpenLoan(id) else onOpenFullLedger()
                                                } ?: onOpenFullLedger()
                                                "OBLIGATION" -> onOpenObligations()
                                                else -> onOpenFullLedger()
                                            }
                                        }
                                    )
                                    if (idx < eventsForDay.lastIndex) {
                                        ArthaHairlineDivider(insetStart = 64.dp)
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
}

@Composable
private fun UnifiedActivityRow(
    event: UnifiedActivityEvent,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val isTransfer = event.eventType == ActivityEventCategory.ACCOUNT_TRANSFER ||
        event.eventType == ActivityEventCategory.BALANCE_ADJUSTMENT
    val isOverdue = event.statusLabel.equals("Overdue", ignoreCase = true)
    val isUpcoming = event.statusLabel != "Completed"

    val iconTint = when {
        isOverdue -> financeColors.negative
        isUpcoming -> financeColors.warning
        isTransfer -> MaterialTheme.colorScheme.tertiary
        event.eventType.isInflow -> financeColors.positive
        else -> financeColors.negative
    }
    val iconBg = when {
        isOverdue -> financeColors.negativeContainer
        isUpcoming -> financeColors.warningContainer
        isTransfer -> MaterialTheme.colorScheme.tertiaryContainer
        event.eventType.isInflow -> financeColors.positiveContainer
        else -> financeColors.negativeContainer
    }
    val icon: ImageVector = when (event.eventType) {
        ActivityEventCategory.INCOME -> Icons.AutoMirrored.Rounded.TrendingUp
        ActivityEventCategory.MONEY_LENT -> Icons.AutoMirrored.Rounded.CallMade
        ActivityEventCategory.REPAYMENT_RECEIVED, ActivityEventCategory.INTEREST_EARNED -> Icons.AutoMirrored.Rounded.CallReceived
        ActivityEventCategory.LOAN_TAKEN, ActivityEventCategory.EMI_PAID, ActivityEventCategory.LOAN_PREPAYMENT -> Icons.Rounded.CreditScore
        ActivityEventCategory.BILL_DUE, ActivityEventCategory.BILL_PAID, ActivityEventCategory.SUBSCRIPTION_PAYMENT -> Icons.Rounded.EventNote
        ActivityEventCategory.ACCOUNT_TRANSFER, ActivityEventCategory.BALANCE_ADJUSTMENT -> Icons.AutoMirrored.Rounded.CompareArrows
        ActivityEventCategory.INVESTMENT, ActivityEventCategory.GOAL_CONTRIBUTION -> Icons.Rounded.Savings
        ActivityEventCategory.SYSTEM_ALERT -> Icons.Rounded.NotificationsActive
        ActivityEventCategory.EXPENSE -> Icons.AutoMirrored.Rounded.ReceiptLong
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("activity_event_${event.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isUpcoming) {
                    StatusPill(
                        label = event.statusLabel,
                        textColor = if (isOverdue) financeColors.negative else financeColors.warning,
                        containerColor = if (isOverdue) financeColors.negativeContainer else financeColors.warningContainer
                    )
                }
            }
            Text(
                text = event.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(4.dp))
        Text(
            text = when {
                isTransfer -> IndianCurrencyFormatter.formatPaise(event.amountPaise)
                event.eventType.isInflow -> "+${IndianCurrencyFormatter.formatPaise(event.amountPaise)}"
                else -> "-${IndianCurrencyFormatter.formatPaise(event.amountPaise)}"
            },
            style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = iconTint
        )
    }
}
