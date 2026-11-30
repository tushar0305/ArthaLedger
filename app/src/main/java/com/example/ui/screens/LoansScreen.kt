package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LoanCategory
import com.example.data.model.LoanStatus
import com.example.data.model.LoanValuation
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaAnimatedCurrency
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaProgressBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyDisplayLarge
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun LoansScreen(
    uiState: FinanceUiState,
    onOpenLoan: (String) -> Unit,
    onAddLoan: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val m = uiState.metrics
    val loans = uiState.loanValuations

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("loans_screen_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Loan Summary Container
            item {
                ArthaGroupedSurface {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Monthly EMI Burden",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ArthaAnimatedCurrency(
                                amountPaise = m.totalMonthlyEmiPaise,
                                style = MoneyDisplayLarge,
                                color = financeColors.negative
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = onAddLoan,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("loans_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Loan")
                        }
                    }
                    ArthaHairlineDivider(insetStart = 16.dp)
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KeyValueRow("Annual EMI Obligation", IndianCurrencyFormatter.formatPaise(m.totalMonthlyEmiPaise * 12L))
                        KeyValueRow("Principal Remaining", IndianCurrencyFormatter.formatPaise(m.totalOutstandingLoansPaise), boldValue = true)
                        KeyValueRow("Interest Paid", IndianCurrencyFormatter.formatPaise(m.totalInterestPaidPaise))
                        KeyValueRow("Est. Remaining Interest", IndianCurrencyFormatter.formatPaise(m.totalRemainingLoanInterestPaise), valueColor = financeColors.warning)
                        if (m.debtToIncomePercent > 0f) {
                            KeyValueRow(
                                label = "Debt-to-Income Ratio",
                                value = "${m.debtToIncomePercent.toInt()}%",
                                valueColor = if (m.debtToIncomePercent > 40f) financeColors.negative else financeColors.positive,
                                boldValue = true
                            )
                        }
                        val highestRate = loans.filter { it.principalOutstandingPaise > 0L }.maxByOrNull { it.loan.interestRateBps }
                        if (highestRate != null) {
                            KeyValueRow(
                                label = "Highest Rate",
                                value = "${highestRate.loan.loanName} (${IndianCurrencyFormatter.formatBpsAsPercent(highestRate.loan.interestRateBps)})"
                            )
                        }
                        val nearingCompletion = loans.filter { it.principalOutstandingPaise > 0L && it.remainingTenureMonths <= 6 }
                        if (nearingCompletion.isNotEmpty()) {
                            KeyValueRow("Ending Soon (≤6m)", "${nearingCompletion.size} loan${if (nearingCompletion.size == 1) "" else "s"}", valueColor = financeColors.positive)
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Your Loans (${loans.size})")
                    if (loans.isEmpty()) {
                        EmptyFinanceState(
                            icon = Icons.Rounded.CreditScore,
                            title = "No loans tracked",
                            description = "Add personal, home, auto, or EMI loans to generate amortization schedules and estimate prepayment savings.",
                            actionLabel = "Add First Loan",
                            onAction = onAddLoan
                        )
                    } else {
                        ArthaGroupedSurface {
                            loans.forEachIndexed { idx, lv ->
                                LoanOverviewRow(lv = lv, onClick = { onOpenLoan(lv.loan.id) })
                                if (idx < loans.lastIndex) {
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
}

@Composable
private fun LoanOverviewRow(
    lv: LoanValuation,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val status = LoanStatus.fromRaw(lv.loan.status)
    val (pText, pBg) = when {
        status != LoanStatus.ACTIVE || lv.principalOutstandingPaise == 0L -> financeColors.positive to financeColors.positiveContainer
        lv.overdueCount > 0 -> financeColors.negative to financeColors.negativeContainer
        else -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp)
            .testTag("loan_card_${lv.loan.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = lv.loan.loanName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${lv.loan.lenderName} · ${LoanCategory.fromRaw(lv.loan.category).label} · ${IndianCurrencyFormatter.formatBpsAsPercent(lv.loan.interestRateBps)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                label = if (lv.overdueCount > 0 && status == LoanStatus.ACTIVE) "${lv.overdueCount} Overdue" else status.label,
                textColor = pText,
                containerColor = pBg
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Paid ${lv.completionPercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${lv.paidEmisCount}/${lv.schedule.size} EMIs · ${lv.remainingTenureMonths}m left", style = MoneyLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ArthaProgressBar(
                progress = lv.completionPercent / 100f,
                color = if (lv.overdueCount > 0) financeColors.negative else MaterialTheme.colorScheme.primary
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(IndianCurrencyFormatter.formatPaise(lv.principalOutstandingPaise), style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Monthly EMI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(IndianCurrencyFormatter.formatPaise(lv.currentEmiPaise), style = MoneyBodyMedium, color = financeColors.negative)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Next EMI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = lv.nextEmiDateMillis?.let { FinanceDateUtils.formatDayMonth(it) } ?: "Closed",
                    style = MoneyBodyMedium
                )
            }
        }
    }
}
