package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaProgressBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.viewmodel.FinanceUiState

private enum class IeFilter(val label: String) {
    ALL("All"),
    INCOME("Income"),
    EXPENSE("Expenses"),
    RECURRING("Recurring")
}

@Composable
fun IncomeExpenseScreen(
    uiState: FinanceUiState,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onDeleteTransaction: (LedgerTransaction) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val m = uiState.metrics
    var filter by remember { mutableStateOf(IeFilter.ALL) }
    var deleteCandidate by remember { mutableStateOf<LedgerTransaction?>(null) }

    val ieTransactions = remember(uiState.ledger, filter) {
        uiState.ledger.filter { tx ->
            val t = LedgerTxType.fromRaw(tx.txType)
            val isIe = t == LedgerTxType.INCOME_RECEIVED || t == LedgerTxType.EXPENSE_PAID || t == LedgerTxType.INTEREST_RECEIVED
            if (!isIe) return@filter false
            when (filter) {
                IeFilter.ALL -> true
                IeFilter.INCOME -> t == LedgerTxType.INCOME_RECEIVED || t == LedgerTxType.INTEREST_RECEIVED
                IeFilter.EXPENSE -> t == LedgerTxType.EXPENSE_PAID
                IeFilter.RECURRING -> tx.recurring
            }
        }
    }

    val expenseCategoryBreakdown = remember(uiState.ledger, uiState.dateRange) {
        uiState.ledger
            .filter {
                LedgerTxType.fromRaw(it.txType) == LedgerTxType.EXPENSE_PAID &&
                    it.dateMillis in uiState.dateRange.startMillis..uiState.dateRange.endMillis
            }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .entries
            .sortedByDescending { it.value }
            .take(7)
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("income_expense_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAddIncome,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ie_add_income_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Income")
                    }
                    OutlinedButton(
                        onClick = onAddExpense,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ie_add_expense_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Expense")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        label = "Period Income",
                        value = IndianCurrencyFormatter.formatCompactPaise(m.periodIncomePaise),
                        subtitle = "Yr ${IndianCurrencyFormatter.formatCompactPaise(m.yearlyIncomePaise)}",
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        accentColor = financeColors.positive,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Period Expenses",
                        value = IndianCurrencyFormatter.formatCompactPaise(m.periodExpensesPaise),
                        subtitle = "Yr ${IndianCurrencyFormatter.formatCompactPaise(m.yearlyExpensesPaise)}",
                        icon = Icons.AutoMirrored.Rounded.TrendingDown,
                        accentColor = financeColors.negative,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                val spend = uiState.spendingIntelligence
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KeyValueRow(
                            label = "Period Net Savings",
                            value = IndianCurrencyFormatter.formatPaise(m.monthlySavingsPaise),
                            valueColor = if (m.monthlySavingsPaise >= 0L) financeColors.positive else financeColors.negative,
                            boldValue = true
                        )
                        KeyValueRow(
                            label = "This Month Fixed / Variable",
                            value = "${IndianCurrencyFormatter.formatCompactPaise(spend.fixedExpensesPaise)} / ${IndianCurrencyFormatter.formatCompactPaise(spend.variableExpensesPaise)}"
                        )
                        KeyValueRow(
                            label = "Spend Pace (Today / Week)",
                            value = "${IndianCurrencyFormatter.formatCompactPaise(spend.todaySpendPaise)} / ${IndianCurrencyFormatter.formatCompactPaise(spend.thisWeekSpendPaise)}"
                        )
                        if (uiState.detectedRecurring.isNotEmpty()) {
                            Text(
                                text = "${uiState.detectedRecurring.size} recurring expense pattern(s) detected — review in Bills & Obligations.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "EMI principal repayments are tracked as liability reduction rather than operating expenses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (expenseCategoryBreakdown.isNotEmpty()) {
                item {
                    val totalCatExpense = expenseCategoryBreakdown.sumOf { it.value }.coerceAtLeast(1L)
                    val maxExpense = expenseCategoryBreakdown.maxOf { it.value }.coerceAtLeast(1L)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(title = "Expense Breakdown · ${uiState.dateRange.preset.label}")
                        ArthaGroupedSurface {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                expenseCategoryBreakdown.forEach { (category, paise) ->
                                    val fraction = (paise.toFloat() / maxExpense.toFloat()).coerceIn(0.04f, 1f)
                                    val sharePct = ((paise.toDouble() / totalCatExpense.toDouble()) * 100.0).toInt()
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(category, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                            Text(
                                                text = "$sharePct% · ${IndianCurrencyFormatter.formatPaise(paise)}",
                                                style = MoneyLabelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        ArthaProgressBar(
                                            progress = fraction,
                                            color = financeColors.negative
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                HorizontalChipPicker(
                    items = IeFilter.entries,
                    selected = filter,
                    labelOf = { it.label },
                    onSelect = { filter = it }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Entries (${ieTransactions.size})")
                    if (ieTransactions.isEmpty()) {
                        EmptyFinanceState(
                            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            title = "No income or expenses",
                            description = "Log salary, freelance income, rent, groceries, and recurring bills to power monthly savings and forecasts.",
                            actionLabel = "Add Expense",
                            onAction = onAddExpense
                        )
                    } else {
                        ArthaGroupedSurface {
                            ieTransactions.forEachIndexed { idx, tx ->
                                val txType = LedgerTxType.fromRaw(tx.txType)
                                val isIn = txType.isInflow
                                val tint = if (isIn) financeColors.positive else financeColors.negative
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 60.dp)
                                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(tint.copy(alpha = 0.11f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isIn) Icons.AutoMirrored.Rounded.CallReceived else Icons.AutoMirrored.Rounded.CallMade,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = tx.category,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (tx.recurring) {
                                                StatusPill(
                                                    label = "Monthly",
                                                    textColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${FinanceDateUtils.formatDate(tx.dateMillis)} · ${tx.paymentMethod}" +
                                                (tx.notes?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = (if (isIn) "+" else "-") + IndianCurrencyFormatter.formatPaise(tx.amountPaise),
                                        style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = tint
                                    )
                                    if (txType == LedgerTxType.INCOME_RECEIVED || txType == LedgerTxType.EXPENSE_PAID) {
                                        IconButton(
                                            onClick = { deleteCandidate = tx },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete entry",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.width(10.dp))
                                    }
                                }
                                if (idx < ieTransactions.lastIndex) {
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

    deleteCandidate?.let { tx ->
        DestructiveConfirmDialog(
            title = "Delete ${tx.category}?",
            message = "This will delete this ${IndianCurrencyFormatter.formatPaise(tx.amountPaise)} entry and reconcile the linked account balance.",
            onConfirm = {
                onDeleteTransaction(tx)
                deleteCandidate = null
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}
