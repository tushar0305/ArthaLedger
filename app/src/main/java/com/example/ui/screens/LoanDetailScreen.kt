package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CapitalDestinationType
import com.example.data.model.EmiPaymentType
import com.example.data.model.EmiScheduleStatus
import com.example.data.model.FinancialAccount
import com.example.data.model.LoanAmortizationRow
import com.example.data.model.LoanRecord
import com.example.data.model.LoanUtilizationAnalysis
import com.example.data.model.LoanValuation
import com.example.data.model.PaymentMethod
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.domain.engine.LoanEmiEngine
import com.example.ui.components.ArthaAnimatedCurrency
import com.example.ui.components.ArthaBanner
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanDetailScreen(
    valuation: LoanValuation,
    accounts: List<FinancialAccount>,
    loanUtilization: LoanUtilizationAnalysis? = null,
    onBack: () -> Unit,
    onRecordEmiPayment: (
        loan: LoanRecord,
        emiNumber: Long,
        paymentType: EmiPaymentType,
        paymentDateMillis: Long,
        amountPaidPaise: Long,
        principalComponentPaise: Long,
        interestComponentPaise: Long,
        lateFeePaise: Long,
        paymentMethod: String,
        accountId: String?,
        notes: String?,
        closeLoanAfter: Boolean
    ) -> Unit,
    onModifyLoan: (loan: LoanRecord, newRateBps: Long, newEmiPaise: Long, newDueDay: Long, reason: String) -> Unit,
    onAllocateFromLoan: () -> Unit = {},
    onOpenCapitalFlow: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val financeColors = LocalFinanceColors.current

    var emiRowToPay by remember { mutableStateOf<LoanAmortizationRow?>(null) }
    var showPrepaymentSheet by remember { mutableStateOf(false) }
    var showModifySheet by remember { mutableStateOf(false) }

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
                                text = valuation.loan.loanName,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${valuation.loan.lenderName} · ${IndianCurrencyFormatter.formatBpsAsPercent(valuation.loan.interestRateBps)} ${valuation.loan.interestRateType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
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
                // Loan Summary
                item {
                    ArthaGroupedSurface {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Principal Outstanding", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${valuation.completionPercent.toInt()}% repaid", style = MaterialTheme.typography.labelMedium, color = financeColors.positive, fontWeight = FontWeight.SemiBold)
                            }
                            ArthaAnimatedCurrency(
                                amountPaise = valuation.principalOutstandingPaise,
                                style = MoneyDisplayLarge,
                                color = if (valuation.principalOutstandingPaise > 0L) financeColors.negative else financeColors.positive
                            )
                            ArthaProgressBar(
                                progress = valuation.completionPercent / 100f,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        ArthaHairlineDivider(insetStart = 16.dp)
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val linkedAccount = remember(accounts, valuation.loan.paymentAccountId) {
                                valuation.loan.paymentAccountId?.let { id -> accounts.firstOrNull { it.id == id } }
                            }
                            KeyValueRow("Original Principal", IndianCurrencyFormatter.formatPaise(valuation.originalPrincipalPaise))
                            KeyValueRow("Principal Repaid", IndianCurrencyFormatter.formatPaise(valuation.principalRepaidPaise), valueColor = financeColors.positive)
                            KeyValueRow("Interest Paid", IndianCurrencyFormatter.formatPaise(valuation.interestPaidPaise))
                            KeyValueRow("Est. Remaining Interest", IndianCurrencyFormatter.formatPaise(valuation.remainingInterestEstimatePaise), valueColor = financeColors.warning)
                            KeyValueRow("Total Payable", IndianCurrencyFormatter.formatPaise(valuation.totalPayablePaise), boldValue = true)
                            KeyValueRow("Monthly EMI", IndianCurrencyFormatter.formatPaise(valuation.currentEmiPaise))
                            KeyValueRow("Remaining Tenure", "${valuation.remainingTenureMonths} month${if (valuation.remainingTenureMonths == 1) "" else "s"}")
                            KeyValueRow("Next EMI Date", valuation.nextEmiDateMillis?.let { FinanceDateUtils.formatDate(it) } ?: "Closed")
                            KeyValueRow("Projected End", FinanceDateUtils.formatDate(valuation.projectedEndDateMillis))
                            linkedAccount?.let {
                                KeyValueRow("Linked Bank Account", it.name)
                            }
                        }
                        ArthaHairlineDivider(insetStart = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val nextRow = valuation.schedule.firstOrNull {
                                it.status == EmiScheduleStatus.OVERDUE ||
                                    it.status == EmiScheduleStatus.DUE_TODAY ||
                                    it.status == EmiScheduleStatus.UPCOMING ||
                                    it.status == EmiScheduleStatus.PARTIALLY_PAID
                            }
                            if (nextRow != null && valuation.principalOutstandingPaise > 0L) {
                                Button(
                                    onClick = { emiRowToPay = nextRow },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Paid, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pay #${nextRow.emiNumber}")
                                }
                            }
                            OutlinedButton(
                                onClick = { showPrepaymentSheet = true },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Prepay")
                            }
                            OutlinedButton(
                                onClick = { showModifySheet = true },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(0.9f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                        }
                    }
                }

                // Loan-to-Capital Utilization & ROI Analysis
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(
                            title = "Where This Loan Money Went",
                            actionLabel = "See Money Trail",
                            onAction = onOpenCapitalFlow
                        )
                        ArthaGroupedSurface(
                            modifier = Modifier.testTag("loan_utilization_card")
                        ) {
                            val allocated = loanUtilization?.allocatedPaise ?: 0L
                            val unallocated = loanUtilization?.unallocatedPaise ?: valuation.originalPrincipalPaise
                            val utilPct = loanUtilization?.utilizationPercent ?: 0f
                            val returnsGenerated = loanUtilization?.totalCombinedReturnPaise ?: 0L
                            val totalBorrowCost = loanUtilization?.totalBorrowingCostToDatePaise
                                ?: (valuation.interestPaidPaise + valuation.loan.processingFeePaise + valuation.loan.otherChargesPaise)
                            val netPl = loanUtilization?.netArbitrageTotalPaise ?: (returnsGenerated - totalBorrowCost)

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
                                        text = "${utilPct.toInt()}% of loan tracked",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    if (allocated > 0L) {
                                        val profitable = loanUtilization?.isProfitableToDate ?: (netPl >= 0L)
                                        StatusPill(
                                            label = if (profitable) "Earning More Than Cost" else "Costing More Than Return",
                                            textColor = if (profitable) financeColors.positive else financeColors.negative,
                                            containerColor = if (profitable) financeColors.positiveContainer else financeColors.negativeContainer
                                        )
                                    }
                                }
                                ArthaProgressBar(
                                    progress = (utilPct / 100f).coerceIn(0f, 1f),
                                    color = if (allocated > 0L) financeColors.goldAccent else MaterialTheme.colorScheme.outline
                                )
                                KeyValueRow("Tracked / Used", IndianCurrencyFormatter.formatPaise(allocated), boldValue = true)
                                KeyValueRow("Not Tracked Yet", IndianCurrencyFormatter.formatPaise(unallocated))
                                if (allocated > 0L) {
                                    KeyValueRow("Money Earned", IndianCurrencyFormatter.formatPaise(returnsGenerated), valueColor = financeColors.positive)
                                    KeyValueRow("Interest & Fees Paid", IndianCurrencyFormatter.formatPaise(totalBorrowCost), valueColor = financeColors.negative)
                                    KeyValueRow(
                                        label = "Net Gain / Loss",
                                        value = IndianCurrencyFormatter.formatPaise(netPl, showPlusSign = true),
                                        valueColor = if (netPl >= 0L) financeColors.positive else financeColors.negative,
                                        boldValue = true
                                    )
                                } else {
                                    Text(
                                        text = "Record where you used this loan (business, lending, investments, or expenses) to see if your returns beat your loan interest.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            val allocs = loanUtilization?.rootAllocations.orEmpty()
                            if (allocs.isNotEmpty()) {
                                ArthaHairlineDivider(insetStart = 16.dp)
                                allocs.forEachIndexed { idx, summary ->
                                    val destType = CapitalDestinationType.fromRaw(summary.allocation.destinationType)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button, onClick = onOpenCapitalFlow)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                                text = "${destType.label} · Return ${IndianCurrencyFormatter.formatCompactPaise(summary.totalReturnPaise)} (${"%.1f".format(summary.annualizedRoiPercent)}% p.a.)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = IndianCurrencyFormatter.formatCompactPaise(summary.allocation.amountPaise),
                                            style = MoneyLabelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (idx < allocs.lastIndex) {
                                        ArthaHairlineDivider(insetStart = 16.dp)
                                    }
                                }
                            }

                            ArthaHairlineDivider(insetStart = 16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onAllocateFromLoan,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("loan_allocate_funds_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Track Loan Usage")
                                }
                                OutlinedButton(
                                    onClick = onOpenCapitalFlow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Money Trail")
                                }
                            }
                        }
                    }
                }

                // Amortization Schedule in a single clean grouped ledger
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(title = "EMI Schedule (${valuation.schedule.size})")
                        ArthaGroupedSurface {
                            valuation.schedule.forEachIndexed { idx, row ->
                                val (sText, sBg) = when (row.status) {
                                    EmiScheduleStatus.PAID, EmiScheduleStatus.PREPAID -> financeColors.positive to financeColors.positiveContainer
                                    EmiScheduleStatus.OVERDUE, EmiScheduleStatus.SKIPPED -> financeColors.negative to financeColors.negativeContainer
                                    EmiScheduleStatus.DUE_TODAY, EmiScheduleStatus.PARTIALLY_PAID -> financeColors.warning to financeColors.warningContainer
                                    EmiScheduleStatus.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant to financeColors.surfaceSubtle
                                }
                                val payable = row.status != EmiScheduleStatus.PAID && row.status != EmiScheduleStatus.PREPAID
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (payable) Modifier.clickable(role = Role.Button) { emiRowToPay = row }
                                            else Modifier
                                        )
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "EMI #${row.emiNumber} · ${FinanceDateUtils.formatDate(row.dueDateMillis)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        StatusPill(row.status.label, sText, sBg)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(IndianCurrencyFormatter.formatPaise(row.emiAmountPaise), style = MoneyLabelSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text("P ${IndianCurrencyFormatter.formatCompactPaise(row.principalComponentPaise)}", style = MoneyLabelSmall, color = financeColors.positive)
                                        Text("I ${IndianCurrencyFormatter.formatCompactPaise(row.interestComponentPaise)}", style = MoneyLabelSmall, color = financeColors.warning)
                                        Text("Bal ${IndianCurrencyFormatter.formatCompactPaise(row.remainingPrincipalPaise)}", style = MoneyLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (idx < valuation.schedule.lastIndex) {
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

    emiRowToPay?.let { row ->
        RecordEmiSheet(
            loan = valuation.loan,
            row = row,
            accounts = accounts,
            onDismiss = { emiRowToPay = null },
            onSubmit = { type, dateMillis, paidPaise, pComp, iComp, lateFee, method, accId, notes ->
                val closes = row.remainingPrincipalPaise <= 0L && type == EmiPaymentType.REGULAR_EMI
                onRecordEmiPayment(
                    valuation.loan, row.emiNumber.toLong(), type, dateMillis,
                    paidPaise, pComp, iComp, lateFee, method, accId, notes, closes
                )
                emiRowToPay = null
            }
        )
    }

    if (showPrepaymentSheet) {
        PrepaymentForeclosureSheet(
            valuation = valuation,
            accounts = accounts,
            onDismiss = { showPrepaymentSheet = false },
            onSubmit = { isForeclosure, dateMillis, amountPaise, interestComponent, method, accId, notes ->
                onRecordEmiPayment(
                    valuation.loan,
                    0L,
                    if (isForeclosure) EmiPaymentType.FORECLOSURE else EmiPaymentType.EXTRA_PRINCIPAL,
                    dateMillis,
                    amountPaise,
                    (amountPaise - interestComponent).coerceAtLeast(0L),
                    interestComponent,
                    0L,
                    method,
                    accId,
                    notes,
                    isForeclosure || (amountPaise - interestComponent) >= valuation.principalOutstandingPaise
                )
                showPrepaymentSheet = false
            }
        )
    }

    if (showModifySheet) {
        ModifyLoanTermsSheet(
            loan = valuation.loan,
            onDismiss = { showModifySheet = false },
            onSave = { rateBps, emiPaise, dueDay, reason ->
                onModifyLoan(valuation.loan, rateBps, emiPaise, dueDay, reason)
                showModifySheet = false
            }
        )
    }
}

@Composable
private fun RecordEmiSheet(
    loan: LoanRecord,
    row: LoanAmortizationRow,
    accounts: List<FinancialAccount>,
    onDismiss: () -> Unit,
    onSubmit: (EmiPaymentType, Long, Long, Long, Long, Long, String, String?, String?) -> Unit
) {
    var type by remember { mutableStateOf(EmiPaymentType.REGULAR_EMI) }
    var amountText by remember { mutableStateOf(IndianCurrencyFormatter.paiseToPlainRupees(row.emiAmountPaise)) }
    var lateFeeText by remember { mutableStateOf("0") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var method by remember { mutableStateOf(PaymentMethod.AUTO_DEBIT) }
    var account by remember {
        mutableStateOf(accounts.firstOrNull { it.id == loan.paymentAccountId } ?: accounts.firstOrNull { !it.manualAsset && !it.archived })
    }
    var notes by remember { mutableStateOf("") }

    ArthaBottomSheet(
        title = "Record EMI #${row.emiNumber}",
        subtitle = "Due ${FinanceDateUtils.formatDate(row.dueDateMillis)} · Scheduled ${IndianCurrencyFormatter.formatPaise(row.emiAmountPaise)}",
        onDismiss = onDismiss
    ) {
        HorizontalChipPicker(
            items = listOf(EmiPaymentType.REGULAR_EMI, EmiPaymentType.PARTIAL_EMI, EmiPaymentType.SKIPPED),
            selected = type,
            labelOf = { it.label },
            onSelect = {
                type = it
                if (it == EmiPaymentType.SKIPPED) amountText = "0"
                else if (it == EmiPaymentType.REGULAR_EMI) amountText = IndianCurrencyFormatter.paiseToPlainRupees(row.emiAmountPaise)
            }
        )

        if (type != EmiPaymentType.SKIPPED) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount Paid (₹)") },
                shape = MaterialTheme.shapes.small,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = lateFeeText,
            onValueChange = { lateFeeText = it },
            label = { Text("Late Fee / Penalty (₹)") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        DatePickerField("Payment Date", dateMillis, { dateMillis = it })
        HorizontalChipPicker(PaymentMethod.entries, method, { it.label }, { method = it })

        val liquid = accounts.filter { !it.manualAsset && !it.archived }
        if (liquid.isNotEmpty()) {
            HorizontalChipPicker(listOf<FinancialAccount?>(null) + liquid, account, { it?.name ?: "Unlinked" }, { account = it })
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val paidPaise = if (type == EmiPaymentType.SKIPPED) 0L else (IndianCurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L)
                val lateFee = IndianCurrencyFormatter.parseRupeesToPaise(lateFeeText) ?: 0L
                val iComp = if (type == EmiPaymentType.SKIPPED) 0L else paidPaise.coerceAtMost(row.interestComponentPaise)
                val pComp = (paidPaise - iComp).coerceAtLeast(0L)
                onSubmit(type, dateMillis, paidPaise, pComp, iComp, lateFee, method.name, account?.id, notes.trim().takeIf { it.isNotEmpty() })
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Confirm EMI Record")
        }
    }
}

@Composable
private fun PrepaymentForeclosureSheet(
    valuation: LoanValuation,
    accounts: List<FinancialAccount>,
    onDismiss: () -> Unit,
    onSubmit: (Boolean, Long, Long, Long, String, String?, String?) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var isForeclosure by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var chargesText by remember { mutableStateOf("0") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var method by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var account by remember { mutableStateOf(accounts.firstOrNull { !it.manualAsset && !it.archived }) }
    var notes by remember { mutableStateOf("") }

    val parsedAmount = IndianCurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
    val (estSaved, estMonths) = LoanEmiEngine.estimatePrepaymentSavings(valuation, parsedAmount)

    ArthaBottomSheet(
        title = "Prepayment & Foreclosure",
        subtitle = "Reduce principal early to cut future interest and tenure.",
        onDismiss = onDismiss
    ) {
        HorizontalChipPicker(
            items = listOf(false, true),
            selected = isForeclosure,
            labelOf = { if (it) "Full Foreclosure" else "Extra Principal" },
            onSelect = {
                isForeclosure = it
                if (it) amountText = IndianCurrencyFormatter.paiseToPlainRupees(valuation.principalOutstandingPaise)
            }
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Principal Prepayment Amount (₹)") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = chargesText,
            onValueChange = { chargesText = it },
            label = { Text("Foreclosure / Prepayment Charges (₹)") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (estSaved > 0L) {
            ArthaBanner(
                icon = Icons.Rounded.Savings,
                text = "Est. savings: ${IndianCurrencyFormatter.formatPaise(estSaved)} interest · $estMonths month(s) shorter tenure.",
                tint = financeColors.positive,
                containerColor = financeColors.positiveContainer
            )
        }
        DatePickerField("Date", dateMillis, { dateMillis = it })
        HorizontalChipPicker(PaymentMethod.entries, method, { it.label }, { method = it })
        val liquid = accounts.filter { !it.manualAsset && !it.archived }
        if (liquid.isNotEmpty()) {
            HorizontalChipPicker(listOf<FinancialAccount?>(null) + liquid, account, { it?.name ?: "Unlinked" }, { account = it })
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val charges = IndianCurrencyFormatter.parseRupeesToPaise(chargesText) ?: 0L
                if (parsedAmount > 0L) {
                    onSubmit(isForeclosure, dateMillis, parsedAmount + charges, charges, method.name, account?.id, notes.trim().takeIf { it.isNotEmpty() })
                }
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(if (isForeclosure) "Foreclose & Close Loan" else "Record Prepayment")
        }
    }
}

@Composable
private fun ModifyLoanTermsSheet(
    loan: LoanRecord,
    onDismiss: () -> Unit,
    onSave: (Long, Long, Long, String) -> Unit
) {
    var rateText by remember { mutableStateOf(IndianCurrencyFormatter.bpsToPlainPercent(loan.interestRateBps)) }
    var emiText by remember { mutableStateOf(IndianCurrencyFormatter.paiseToPlainRupees(loan.emiAmountPaise)) }
    var dueDayText by remember { mutableStateOf(loan.emiDueDay.toString()) }
    var reason by remember { mutableStateOf("") }

    ArthaBottomSheet(
        title = "Modify Loan Terms",
        subtitle = "Adjust floating rate, revised EMI, or monthly due day.",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = rateText,
            onValueChange = { rateText = it },
            label = { Text("Revised Interest Rate (% p.a.)") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = emiText,
            onValueChange = { emiText = it },
            label = { Text("Revised Monthly EMI (₹)") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = dueDayText,
            onValueChange = { dueDayText = it },
            label = { Text("EMI Due Day (1–31)") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Reason (e.g. RBI Repo Rate Change)") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val r = IndianCurrencyFormatter.parsePercentToBps(rateText) ?: loan.interestRateBps
                    val e = IndianCurrencyFormatter.parseRupeesToPaise(emiText) ?: loan.emiAmountPaise
                    val d = (dueDayText.toLongOrNull() ?: loan.emiDueDay).coerceIn(1L, 31L)
                    onSave(r, e, d, reason.ifBlank { "Loan terms modified" })
                },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) { Text("Save Changes") }
        }
    }
}
