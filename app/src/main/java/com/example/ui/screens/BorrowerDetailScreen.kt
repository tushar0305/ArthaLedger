package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BorrowerSummary
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CompoundingFrequency
import com.example.data.model.FinancialAccount
import com.example.data.model.InterestType
import com.example.data.model.LendingRecord
import com.example.data.model.LendingStatus
import com.example.data.model.LendingValuation
import com.example.data.model.LoanUtilizationAnalysis
import com.example.data.model.RatePeriod
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaAnimatedCurrency
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaProgressBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.DatePickerField
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyDisplayLarge
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.theme.MoneyTitleMedium

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorrowerDetailScreen(
    summary: BorrowerSummary,
    accounts: List<FinancialAccount> = emptyList(),
    loanUtilizations: List<LoanUtilizationAnalysis> = emptyList(),
    onBack: () -> Unit,
    onAddLendingForBorrower: () -> Unit,
    onRecordRepaymentForLending: (LendingValuation) -> Unit,
    onUpdateTerms: (
        lending: LendingRecord,
        effectiveFromMillis: Long,
        interestApplicable: Boolean,
        rateBps: Long,
        ratePeriod: String,
        interestType: String,
        fixedInterestPaise: Long,
        compFreq: String,
        reason: String
    ) -> Unit,
    onOverrideStatus: (lending: LendingRecord, status: String?, reason: String) -> Unit
) {
    BackHandler(onBack = onBack)
    val financeColors = LocalFinanceColors.current
    val (pillText, pillBg) = lendingStatusColors(summary.overallStatus)

    val allocationByLendingId = remember(loanUtilizations) {
        loanUtilizations
            .flatMap { it.allLinkedAllocations }
            .filter {
                CapitalDestinationType.fromRaw(it.allocation.destinationType) == CapitalDestinationType.LENDING &&
                    !it.allocation.destinationEntityId.isNullOrBlank()
            }
            .associateBy { it.allocation.destinationEntityId!! }
    }
    val accountById = remember(accounts) { accounts.associateBy { it.id } }

    var termsSheetLending by remember { mutableStateOf<LendingRecord?>(null) }
    var statusSheetLending by remember { mutableStateOf<LendingRecord?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Column {
                            Text(
                                text = summary.borrower.name,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            summary.borrower.phone?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        StatusPill(summary.overallStatus.label, pillText, pillBg, modifier = Modifier.padding(end = 16.dp))
                    }
                )
                ArthaHairlineDivider(insetStart = 0.dp)
            }
        }
    ) { innerPadding ->
        ArthaPageContainer(modifier = Modifier.padding(innerPadding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Person-Wise Financial Profile Summary
                item {
                    ArthaGroupedSurface {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Total Outstanding",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ArthaAnimatedCurrency(
                                amountPaise = summary.totalOutstandingPaise,
                                style = MoneyDisplayLarge,
                                color = if (summary.overallStatus == LendingStatus.OVERDUE) financeColors.negative else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        ArthaHairlineDivider(insetStart = 16.dp)
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyValueRow("Total Lent", IndianCurrencyFormatter.formatPaise(summary.totalLentPaise))
                            KeyValueRow("Total Returned", IndianCurrencyFormatter.formatPaise(summary.totalReturnedPaise), valueColor = financeColors.positive)
                            KeyValueRow("Remaining Principal", IndianCurrencyFormatter.formatPaise(summary.remainingPrincipalPaise), boldValue = true)
                            KeyValueRow("Accrued Interest", IndianCurrencyFormatter.formatPaise(summary.accruedInterestPaise))
                            KeyValueRow("Interest Received", IndianCurrencyFormatter.formatPaise(summary.interestReceivedPaise), valueColor = financeColors.positive)
                            KeyValueRow("Outstanding Interest", IndianCurrencyFormatter.formatPaise(summary.outstandingInterestPaise), valueColor = financeColors.goldAccent, boldValue = true)
                            KeyValueRow("Last Payment", summary.lastPaymentDateMillis?.let { FinanceDateUtils.formatDate(it) } ?: "No payments yet")
                            KeyValueRow("Next Expected", summary.nextExpectedDateMillis?.let { FinanceDateUtils.formatDate(it) } ?: "—")
                        }
                        ArthaHairlineDivider(insetStart = 16.dp)
                        Column(modifier = Modifier.padding(14.dp)) {
                            Button(
                                onClick = onAddLendingForBorrower,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lend Additional Amount")
                            }
                        }
                    }
                }

                item {
                    ArthaSectionLabel(title = "Lending Contracts (${summary.lendings.size})")
                }

                items(summary.lendings, key = { it.record.id }) { lv ->
                    val (sText, sBg) = lendingStatusColors(lv.computedStatus)
                    val repaidFraction = if (lv.originalPrincipalPaise > 0L) {
                        ((lv.originalPrincipalPaise - lv.remainingPrincipalPaise).toFloat() / lv.originalPrincipalPaise.toFloat()).coerceIn(0f, 1f)
                    } else 1f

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
                                        text = "Lent ${IndianCurrencyFormatter.formatPaise(lv.originalPrincipalPaise)}",
                                        style = MoneyTitleMedium
                                    )
                                    Text(
                                        text = "${FinanceDateUtils.formatDate(lv.record.lendingDateMillis)} · ${lv.record.paymentMethod}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = if (lv.isManualOverride) "${lv.computedStatus.label} (Manual)" else lv.computedStatus.label,
                                    textColor = sText,
                                    containerColor = sBg
                                )
                            }

                            ArthaProgressBar(
                                progress = repaidFraction,
                                color = if (lv.computedStatus == LendingStatus.OVERDUE) financeColors.negative else financeColors.positive
                            )

                            KeyValueRow("Remaining Principal", IndianCurrencyFormatter.formatPaise(lv.remainingPrincipalPaise), boldValue = true)
                            KeyValueRow("Outstanding Interest", IndianCurrencyFormatter.formatPaise(lv.outstandingInterestPaise), valueColor = financeColors.goldAccent)
                            KeyValueRow("Est. Monthly Interest", IndianCurrencyFormatter.formatPaise(lv.estimatedMonthlyInterestPaise))

                            val linkedAlloc = allocationByLendingId[lv.record.id]
                            val sourceAccountName = lv.record.sourceAccountId?.let { accountById[it]?.name }
                            if (linkedAlloc != null) {
                                KeyValueRow("Money Source", "Loan · ${linkedAlloc.allocation.rootSourceName}")
                                KeyValueRow(
                                    label = "Loan Interest Cost",
                                    value = IndianCurrencyFormatter.formatPaise(linkedAlloc.attributedBorrowingCostPaise),
                                    valueColor = financeColors.negative
                                )
                                KeyValueRow(
                                    label = "Net Profit After Loan Cost",
                                    value = IndianCurrencyFormatter.formatPaise(linkedAlloc.netTotalBenefitPaise, showPlusSign = true),
                                    valueColor = if (linkedAlloc.netTotalBenefitPaise >= 0L) financeColors.positive else financeColors.negative,
                                    boldValue = true
                                )
                            } else if (!sourceAccountName.isNullOrBlank()) {
                                KeyValueRow("Paid From", sourceAccountName)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onRecordRepaymentForLending(lv) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Repay")
                                }
                                OutlinedButton(
                                    onClick = { termsSheetLending = lv.record },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Terms")
                                }
                                OutlinedButton(
                                    onClick = { statusSheetLending = lv.record },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Status")
                                }
                            }
                        }

                        if (lv.statementRows.isNotEmpty()) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(
                                    text = "STATEMENT & ACCRUAL HISTORY",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            lv.statementRows.forEachIndexed { idx, row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${FinanceDateUtils.formatDate(row.dateMillis)} · ${row.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = row.details,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (row.amountPaise > 0L) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = IndianCurrencyFormatter.formatPaise(row.amountPaise, showPlusSign = row.isCredit),
                                            style = MoneyLabelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (row.isCredit) financeColors.positive else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                if (idx < lv.statementRows.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 16.dp)
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    termsSheetLending?.let { lending ->
        EditLendingTermsSheet(
            lending = lending,
            onDismiss = { termsSheetLending = null },
            onSave = { effDate, app, rateBps, period, type, fixedPaise, freq, reason ->
                onUpdateTerms(lending, effDate, app, rateBps, period, type, fixedPaise, freq, reason)
                termsSheetLending = null
            }
        )
    }

    statusSheetLending?.let { lending ->
        OverrideLendingStatusSheet(
            lending = lending,
            onDismiss = { statusSheetLending = null },
            onSave = { status, reason ->
                onOverrideStatus(lending, status, reason)
                statusSheetLending = null
            }
        )
    }
}

@Composable
private fun EditLendingTermsSheet(
    lending: LendingRecord,
    onDismiss: () -> Unit,
    onSave: (Long, Boolean, Long, String, String, Long, String, String) -> Unit
) {
    var effectiveFrom by remember { mutableStateOf(System.currentTimeMillis()) }
    var interestApplicable by remember { mutableStateOf(lending.interestApplicable) }
    var interestType by remember { mutableStateOf(InterestType.fromRaw(lending.interestType)) }
    var rateText by remember { mutableStateOf(IndianCurrencyFormatter.bpsToPlainPercent(lending.interestRateBps)) }
    var ratePeriod by remember { mutableStateOf(RatePeriod.fromRaw(lending.ratePeriod)) }
    var fixedText by remember { mutableStateOf(if (lending.fixedInterestPaise > 0L) IndianCurrencyFormatter.paiseToPlainRupees(lending.fixedInterestPaise) else "") }
    var compFreq by remember { mutableStateOf(CompoundingFrequency.fromRaw(lending.compoundingFrequency)) }
    var reason by remember { mutableStateOf("") }

    ArthaBottomSheet(
        title = "Update Interest Terms",
        subtitle = "Historical accrual before the effective date is preserved and never altered.",
        onDismiss = onDismiss
    ) {
        DatePickerField("Effective From Date", effectiveFrom, { effectiveFrom = it })

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Interest Applicable", style = MaterialTheme.typography.titleSmall)
            Switch(checked = interestApplicable, onCheckedChange = { interestApplicable = it })
        }

        if (interestApplicable) {
            HorizontalChipPicker(
                items = InterestType.entries.filter { it != InterestType.NONE },
                selected = if (interestType == InterestType.NONE) InterestType.SIMPLE else interestType,
                labelOf = { it.label },
                onSelect = { interestType = it }
            )
            OutlinedTextField(
                value = rateText,
                onValueChange = { rateText = it },
                label = { Text("New Interest Rate (%)") },
                shape = MaterialTheme.shapes.small,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            HorizontalChipPicker(
                items = RatePeriod.entries,
                selected = ratePeriod,
                labelOf = { it.label },
                onSelect = { ratePeriod = it }
            )
            if (interestType == InterestType.FIXED_MONTHLY || interestType == InterestType.FIXED_TOTAL) {
                OutlinedTextField(
                    value = fixedText,
                    onValueChange = { fixedText = it },
                    label = { Text("Fixed Interest Amount (₹)") },
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (interestType == InterestType.COMPOUND) {
                HorizontalChipPicker(
                    items = CompoundingFrequency.entries,
                    selected = compFreq,
                    labelOf = { it.label },
                    onSelect = { compFreq = it }
                )
            }
        }

        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Reason for Change (Audit Trail)") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val rateBps = if (interestApplicable) (IndianCurrencyFormatter.parsePercentToBps(rateText) ?: 0L) else 0L
                val fixedPaise = if (interestApplicable) (IndianCurrencyFormatter.parseRupeesToPaise(fixedText) ?: 0L) else 0L
                onSave(
                    effectiveFrom,
                    interestApplicable,
                    rateBps,
                    ratePeriod.name,
                    if (interestApplicable) interestType.name else InterestType.NONE.name,
                    fixedPaise,
                    compFreq.name,
                    reason.ifBlank { "Interest terms revised" }
                )
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Save Revised Terms")
        }
    }
}

@Composable
private fun OverrideLendingStatusSheet(
    lending: LendingRecord,
    onDismiss: () -> Unit,
    onSave: (String?, String) -> Unit
) {
    var selected by remember { mutableStateOf<LendingStatus?>(lending.manualStatusOverride?.let { LendingStatus.fromRaw(it) }) }
    var reason by remember { mutableStateOf(lending.statusOverrideReason ?: "") }

    ArthaBottomSheet(
        title = "Status Override",
        subtitle = "Choose Automatic for dynamic computation, or set a manual status.",
        onDismiss = onDismiss
    ) {
        HorizontalChipPicker(
            items = listOf<LendingStatus?>(null) + LendingStatus.entries,
            selected = selected,
            labelOf = { it?.label ?: "Automatic" },
            onSelect = { selected = it }
        )

        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Reason / Audit Note") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = { onSave(selected?.name, reason.ifBlank { "Manual status update" }) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Save Status")
        }
    }
}
