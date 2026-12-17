package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.BorrowerProfile
import com.example.data.model.CategoryGroupType
import com.example.data.model.CompoundingFrequency
import com.example.data.model.FinanceCategories
import com.example.data.model.FinanceCategory
import com.example.data.model.FinancialAccount
import com.example.data.model.InterestType
import com.example.data.model.LendingPaymentMethod
import com.example.data.model.LendingValuation
import com.example.data.model.LoanCalcMethod
import com.example.data.model.LoanCategory
import com.example.data.model.LoanRateType
import com.example.data.model.LoanUtilizationAnalysis
import com.example.data.model.PaymentMethod
import com.example.data.model.RatePeriod
import com.example.data.model.RepaymentAllocationType
import com.example.data.model.RepaymentFrequency
import com.example.data.model.RepaymentType
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.domain.engine.LendingInterestEngine
import com.example.domain.engine.LoanEmiEngine
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.DatePickerField
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.ReceiptAttachmentPicker
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium

@Composable
fun AddLendingSheet(
    borrowers: List<BorrowerProfile>,
    accounts: List<FinancialAccount>,
    loanAnalyses: List<LoanUtilizationAnalysis> = emptyList(),
    preselectedBorrower: BorrowerProfile? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        existingBorrowerId: String?,
        name: String,
        phone: String?,
        principalPaise: Long,
        lendingDateMillis: Long,
        paymentMethod: String,
        sourceAccountId: String?,
        fundedFromLoanId: String?,
        fundedFromLoanName: String?,
        interestApplicable: Boolean,
        rateBps: Long,
        ratePeriod: String,
        interestType: String,
        fixedInterestPaise: Long,
        compoundingFrequency: String,
        repaymentType: String,
        expectedDateMillis: Long,
        repaymentFrequency: String,
        notes: String?,
        attachmentUri: String?
    ) -> Unit
) {
    var selectedBorrower by remember { mutableStateOf(preselectedBorrower) }
    var name by remember { mutableStateOf(preselectedBorrower?.name ?: "") }
    var phone by remember { mutableStateOf(preselectedBorrower?.phone ?: "") }
    var amountText by remember { mutableStateOf("") }
    var lendingDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var expectedDate by remember { mutableStateOf(FinanceDateUtils.addMonths(System.currentTimeMillis(), 3)) }
    var method by remember { mutableStateOf(LendingPaymentMethod.UPI) }
    var fundFromLoan by remember { mutableStateOf(false) }
    var selectedLoanAnalysis by remember { mutableStateOf(loanAnalyses.firstOrNull()) }
    var selectedAccount by remember { mutableStateOf<FinancialAccount?>(accounts.firstOrNull { !it.manualAsset && !it.archived }) }
    var interestApplicable by remember { mutableStateOf(true) }
    var interestType by remember { mutableStateOf(InterestType.SIMPLE) }
    var rateText by remember { mutableStateOf("2") }
    var ratePeriod by remember { mutableStateOf(RatePeriod.MONTHLY) }
    var fixedInterestText by remember { mutableStateOf("") }
    var compFreq by remember { mutableStateOf(CompoundingFrequency.MONTHLY) }
    var repType by remember { mutableStateOf(RepaymentType.PARTIAL) }
    var repFreq by remember { mutableStateOf(RepaymentFrequency.MONTHLY) }
    var notes by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Record Money Lent",
        subtitle = "Save who you gave money to and when you expect it back",
        onDismiss = onDismiss
    ) {
        if (borrowers.isNotEmpty()) {
            Text("Select Person", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf<BorrowerProfile?>(null) + borrowers,
                selected = selectedBorrower,
                labelOf = { it?.name ?: "+ New Person" },
                onSelect = { b ->
                    selectedBorrower = b
                    if (b != null) {
                        name = b.name
                        phone = b.phone ?: ""
                    } else {
                        name = ""
                        phone = ""
                    }
                }
            )
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it; selectedBorrower = null },
            label = { Text("Person's Name *") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lending_person_name")
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Amount Lent (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lending_amount_input")
        )

        DatePickerField("Expected Return Date", expectedDate, { expectedDate = it })

        val liquidAccounts = accounts.filter { !it.manualAsset && !it.archived }
        if (loanAnalyses.isNotEmpty()) {
            Text("Where did this money come from?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ArthaSegmentedControl(
                items = listOf("Bank / Cash", "From a Loan"),
                selectedIndex = if (fundFromLoan) 1 else 0,
                onSelect = { idx -> fundFromLoan = idx == 1 },
                testTagPrefix = "lending_source_mode"
            )
            if (fundFromLoan) {
                HorizontalChipPicker(
                    items = loanAnalyses,
                    selected = selectedLoanAnalysis ?: loanAnalyses.first(),
                    labelOf = { la ->
                        "${la.loanValuation.loan.loanName} (${IndianCurrencyFormatter.formatCompactPaise(la.unallocatedPaise)} free)"
                    },
                    onSelect = { selectedLoanAnalysis = it }
                )
            }
        }
        if (liquidAccounts.isNotEmpty()) {
            Text(
                text = if (fundFromLoan) "Disbursed via Bank Account (Optional)" else "Paid From Account",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalChipPicker(
                items = listOf<FinancialAccount?>(null) + liquidAccounts,
                selected = selectedAccount,
                labelOf = { it?.name ?: "Don't link account" },
                onSelect = { selectedAccount = it }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Charge Interest", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Track interest automatically until repaid",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = interestApplicable,
                onCheckedChange = {
                    interestApplicable = it
                    if (!it) interestType = InterestType.NONE else if (interestType == InterestType.NONE) interestType = InterestType.SIMPLE
                }
            )
        }

        if (interestApplicable && interestType != InterestType.FIXED_TOTAL) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("Rate (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                )
                HorizontalChipPicker(
                    items = RatePeriod.entries,
                    selected = ratePeriod,
                    labelOf = { it.label },
                    onSelect = { ratePeriod = it },
                    modifier = Modifier.weight(1.4f)
                )
            }
        }

        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = "More options (phone, interest type, schedule & notes)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Mobile Number (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerField("Date Given", lendingDate, { lendingDate = it })
                Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalChipPicker(
                    items = LendingPaymentMethod.entries,
                    selected = method,
                    labelOf = { it.label },
                    onSelect = { method = it }
                )
                if (interestApplicable) {
                    Text("Interest Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalChipPicker(
                        items = InterestType.entries.filter { it != InterestType.NONE },
                        selected = if (interestType == InterestType.NONE) InterestType.SIMPLE else interestType,
                        labelOf = { it.label },
                        onSelect = { interestType = it }
                    )
                    if (interestType == InterestType.FIXED_TOTAL || interestType == InterestType.FIXED_MONTHLY) {
                        OutlinedTextField(
                            value = fixedInterestText,
                            onValueChange = { fixedInterestText = it },
                            label = {
                                Text(if (interestType == InterestType.FIXED_TOTAL) "Fixed Total Interest (₹)" else "Fixed Monthly Interest ₹")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (interestType == InterestType.COMPOUND) {
                        Text("Compounding Frequency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalChipPicker(
                            items = CompoundingFrequency.entries,
                            selected = compFreq,
                            labelOf = { it.label },
                            onSelect = { compFreq = it }
                        )
                    }
                }
                Text("How They Will Repay", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalChipPicker(
                    items = RepaymentType.entries,
                    selected = repType,
                    labelOf = { it.label },
                    onSelect = { repType = it }
                )
                HorizontalChipPicker(
                    items = RepaymentFrequency.entries,
                    selected = repFreq,
                    labelOf = { it.label },
                    onSelect = { repFreq = it }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    maxLines = 3,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                ReceiptAttachmentPicker(attachmentUri = attachmentUri, onAttachmentSelected = { attachmentUri = it })
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val principalPaise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                if (name.isBlank()) {
                    errorMsg = "Please enter the person's name."
                    return@Button
                }
                if (principalPaise == null || principalPaise <= 0L) {
                    errorMsg = "Please enter a valid positive amount."
                    return@Button
                }
                val rateBps = if (interestApplicable) (IndianCurrencyFormatter.parsePercentToBps(rateText) ?: 0L) else 0L
                val fixedPaise = if (interestApplicable) (IndianCurrencyFormatter.parseRupeesToPaise(fixedInterestText) ?: 0L) else 0L
                onSubmit(
                    selectedBorrower?.id,
                    name.trim(),
                    phone.trim().takeIf { it.isNotEmpty() },
                    principalPaise,
                    lendingDate,
                    method.name,
                    selectedAccount?.id,
                    if (fundFromLoan) selectedLoanAnalysis?.loanValuation?.loan?.id else null,
                    if (fundFromLoan) selectedLoanAnalysis?.loanValuation?.loan?.loanName else null,
                    interestApplicable,
                    rateBps,
                    ratePeriod.name,
                    if (interestApplicable) interestType.name else InterestType.NONE.name,
                    fixedPaise,
                    compFreq.name,
                    repType.name,
                    expectedDate,
                    repFreq.name,
                    notes.trim().takeIf { it.isNotEmpty() },
                    attachmentUri
                )
                onDismiss()
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_lending_button")
        ) {
            Text("Save Money Lent")
        }
    }
}

@Composable
fun RecordRepaymentSheet(
    activeLendings: List<LendingValuation>,
    accounts: List<FinancialAccount>,
    preselectedLending: LendingValuation? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        lending: LendingValuation,
        amountPaise: Long,
        principalAllocPaise: Long,
        interestAllocPaise: Long,
        allocationType: String,
        dateMillis: Long,
        paymentMethod: String,
        targetAccountId: String?,
        referenceId: String?,
        notes: String?,
        attachmentUri: String?
    ) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var selectedLending by remember { mutableStateOf(preselectedLending ?: activeLendings.firstOrNull()) }
    var amountText by remember { mutableStateOf("") }
    var allocationType by remember { mutableStateOf(RepaymentAllocationType.PRINCIPAL_AND_INTEREST) }
    var customPrincipalText by remember { mutableStateOf("") }
    var customInterestText by remember { mutableStateOf("") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var method by remember { mutableStateOf(LendingPaymentMethod.UPI) }
    var targetAccount by remember { mutableStateOf<FinancialAccount?>(accounts.firstOrNull { !it.manualAsset && !it.archived }) }
    var referenceId by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedAmount = IndianCurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
    val computedSplit = selectedLending?.let { lv ->
        LendingInterestEngine.computeRepaymentAllocation(
            amountPaise = parsedAmount,
            allocationType = allocationType,
            currentOutstandingPrincipalPaise = lv.remainingPrincipalPaise,
            currentOutstandingInterestPaise = lv.outstandingInterestPaise,
            customPrincipalPaise = IndianCurrencyFormatter.parseRupeesToPaise(customPrincipalText) ?: 0L,
            customInterestPaise = IndianCurrencyFormatter.parseRupeesToPaise(customInterestText) ?: 0L
        )
    } ?: (0L to 0L)

    ArthaBottomSheet(
        title = "Record Money Returned",
        subtitle = "Log a payment from someone you lent money to",
        onDismiss = onDismiss
    ) {
        if (activeLendings.isEmpty()) {
            Text(
                "No active lent money found. Record a lending entry first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@ArthaBottomSheet
        }

        Text("Who Paid You Back?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = activeLendings,
            selected = selectedLending ?: activeLendings.first(),
            labelOf = { "${it.record.borrowerName} (${IndianCurrencyFormatter.formatCompactPaise(it.totalOutstandingPaise)})" },
            onSelect = { selectedLending = it }
        )

        selectedLending?.let { lv ->
            ArthaGroupedSurface(containerColor = financeColors.surfaceSubtle) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KeyValueRow("Amount Lent Left", IndianCurrencyFormatter.formatPaise(lv.remainingPrincipalPaise))
                    KeyValueRow("Interest Owed", IndianCurrencyFormatter.formatPaise(lv.outstandingInterestPaise), valueColor = financeColors.goldAccent)
                }
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Amount Received (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("repayment_amount_input")
        )

        if (parsedAmount > 0L) {
            ArthaBanner(
                icon = Icons.Rounded.CheckCircle,
                text = "Goes toward: Principal ${IndianCurrencyFormatter.formatPaise(computedSplit.first)} · Interest ${IndianCurrencyFormatter.formatPaise(computedSplit.second)}",
                tint = financeColors.positive
            )
        }

        val liquidAccounts = accounts.filter { !it.manualAsset && !it.archived }
        if (liquidAccounts.isNotEmpty()) {
            Text("Put Money Into Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf<FinancialAccount?>(null) + liquidAccounts,
                selected = targetAccount,
                labelOf = { it?.name ?: "Don't link account" },
                onSelect = { targetAccount = it }
            )
        }

        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = "More options (split rule, date, UTR & receipt)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("How to Split Payment", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalChipPicker(
                    items = RepaymentAllocationType.entries,
                    selected = allocationType,
                    labelOf = { it.label },
                    onSelect = { allocationType = it }
                )

                if (allocationType == RepaymentAllocationType.CUSTOM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = customPrincipalText,
                            onValueChange = { customPrincipalText = it },
                            label = { Text("Principal (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customInterestText,
                            onValueChange = { customInterestText = it },
                            label = { Text("Interest (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                DatePickerField("Payment Date", dateMillis, { dateMillis = it })

                HorizontalChipPicker(
                    items = LendingPaymentMethod.entries,
                    selected = method,
                    labelOf = { it.label },
                    onSelect = { method = it }
                )

                OutlinedTextField(
                    value = referenceId,
                    onValueChange = { referenceId = it },
                    label = { Text("Reference / UTR (Optional)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                ReceiptAttachmentPicker(attachmentUri = attachmentUri, onAttachmentSelected = { attachmentUri = it })
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val lv = selectedLending
                if (lv == null || parsedAmount <= 0L) {
                    errorMsg = "Please select a person and enter a valid positive amount."
                    return@Button
                }
                onSubmit(
                    lv,
                    parsedAmount,
                    computedSplit.first,
                    computedSplit.second,
                    allocationType.name,
                    dateMillis,
                    method.name,
                    targetAccount?.id,
                    referenceId.trim().takeIf { it.isNotEmpty() },
                    notes.trim().takeIf { it.isNotEmpty() },
                    attachmentUri
                )
                onDismiss()
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_repayment_button")
        ) {
            Text("Save Payment")
        }
    }
}

@Composable
fun AddLoanSheet(
    accounts: List<FinancialAccount>,
    onDismiss: () -> Unit,
    onSubmit: (
        loanName: String,
        lenderName: String,
        category: String,
        principalPaise: Long,
        disbursementMillis: Long,
        rateBps: Long,
        rateType: String,
        calcMethod: String,
        tenureMonths: Long,
        emiPaise: Long,
        emiStartMillis: Long,
        emiDueDay: Long,
        processingFeePaise: Long,
        otherChargesPaise: Long,
        paymentAccountId: String?,
        creditDisbursement: Boolean,
        notes: String?,
        attachmentUri: String?
    ) -> Unit
) {
    val financeColors = LocalFinanceColors.current

    var loanName by remember { mutableStateOf("") }
    var lenderName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(LoanCategory.PERSONAL) }
    var principalText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("12") }
    var tenureText by remember { mutableStateOf("36") }
    var emiOverrideText by remember { mutableStateOf("") }
    var rateType by remember { mutableStateOf(LoanRateType.FIXED) }
    var calcMethod by remember { mutableStateOf(LoanCalcMethod.REDUCING_BALANCE) }
    var disbursementDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var emiStartDate by remember { mutableStateOf(FinanceDateUtils.addMonths(System.currentTimeMillis(), 1)) }
    var emiDueDayText by remember { mutableStateOf("5") }
    var processingFeeText by remember { mutableStateOf("0") }
    var otherChargesText by remember { mutableStateOf("0") }
    var paymentAccount by remember { mutableStateOf<FinancialAccount?>(accounts.firstOrNull { !it.manualAsset && !it.archived }) }
    var creditDisbursement by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedPrincipal = IndianCurrencyFormatter.parseRupeesToPaise(principalText) ?: 0L
    val parsedRateBps = IndianCurrencyFormatter.parsePercentToBps(rateText) ?: 0L
    val parsedTenure = tenureText.toIntOrNull()?.coerceIn(1, 480) ?: 0
    val autoEmi = if (parsedPrincipal > 0L && parsedTenure > 0) {
        LoanEmiEngine.calculateEmiPaise(parsedPrincipal, parsedRateBps, parsedTenure, calcMethod)
    } else 0L
    val effectiveEmi = IndianCurrencyFormatter.parseRupeesToPaise(emiOverrideText)?.takeIf { it > 0L } ?: autoEmi

    ArthaBottomSheet(
        title = "Add Loan",
        subtitle = "We calculate your monthly EMI schedule automatically",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = loanName,
            onValueChange = { loanName = it },
            label = { Text("Loan Name (e.g. HDFC Personal Loan) *") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("loan_name_input")
        )
        OutlinedTextField(
            value = lenderName,
            onValueChange = { lenderName = it },
            label = { Text("Bank / Lender Name *") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("loan_lender_input")
        )

        Text("Loan Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = LoanCategory.entries,
            selected = category,
            labelOf = { it.label },
            onSelect = { category = it }
        )

        OutlinedTextField(
            value = principalText,
            onValueChange = { principalText = it },
            label = { Text("Loan Amount (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("loan_principal_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = rateText,
                onValueChange = { rateText = it },
                label = { Text("Rate % / year") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = tenureText,
                onValueChange = { tenureText = it },
                label = { Text("Months") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            )
        }

        if (autoEmi > 0L) {
            ArthaBanner(
                icon = Icons.Rounded.Calculate,
                text = "Estimated Monthly EMI: ${IndianCurrencyFormatter.formatPaise(autoEmi, showDecimals = true)}",
                tint = financeColors.positive
            )
        }

        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = "More options (dates, fees, custom EMI & bank link)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalChipPicker(
                    items = LoanRateType.entries,
                    selected = rateType,
                    labelOf = { it.label },
                    onSelect = { rateType = it }
                )
                HorizontalChipPicker(
                    items = LoanCalcMethod.entries,
                    selected = calcMethod,
                    labelOf = { it.label },
                    onSelect = { calcMethod = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = emiOverrideText,
                        onValueChange = { emiOverrideText = it },
                        label = { Text("Custom EMI ₹ (Optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = emiDueDayText,
                        onValueChange = { emiDueDayText = it },
                        label = { Text("Due Day (1–31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DatePickerField("Loan Start Date", disbursementDate, { disbursementDate = it }, Modifier.weight(1f))
                    DatePickerField("First EMI Date", emiStartDate, { emiStartDate = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = processingFeeText,
                        onValueChange = { processingFeeText = it },
                        label = { Text("Processing Fee (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = otherChargesText,
                        onValueChange = { otherChargesText = it },
                        label = { Text("Other Charges (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    )
                }

                val liquidAccounts = accounts.filter { !it.manualAsset && !it.archived }
                if (liquidAccounts.isNotEmpty()) {
                    Text("Bank Account for EMIs", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalChipPicker(
                        items = listOf<FinancialAccount?>(null) + liquidAccounts,
                        selected = paymentAccount,
                        labelOf = { it?.name ?: "None" },
                        onSelect = { paymentAccount = it }
                    )
                    if (paymentAccount != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Add loan money received into this account balance",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = creditDisbursement, onCheckedChange = { creditDisbursement = it })
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                ReceiptAttachmentPicker(attachmentUri = attachmentUri, onAttachmentSelected = { attachmentUri = it })
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                if (loanName.isBlank() || lenderName.isBlank()) {
                    errorMsg = "Please enter both loan name and bank/lender."
                    return@Button
                }
                if (parsedPrincipal <= 0L || parsedTenure <= 0 || effectiveEmi <= 0L) {
                    errorMsg = "Enter a valid loan amount, months, and EMI."
                    return@Button
                }
                onSubmit(
                    loanName.trim(),
                    lenderName.trim(),
                    category.name,
                    parsedPrincipal,
                    disbursementDate,
                    parsedRateBps,
                    rateType.name,
                    calcMethod.name,
                    parsedTenure.toLong(),
                    effectiveEmi,
                    emiStartDate,
                    (emiDueDayText.toLongOrNull() ?: 5L).coerceIn(1L, 31L),
                    IndianCurrencyFormatter.parseRupeesToPaise(processingFeeText) ?: 0L,
                    IndianCurrencyFormatter.parseRupeesToPaise(otherChargesText) ?: 0L,
                    paymentAccount?.id,
                    creditDisbursement,
                    notes.trim().takeIf { it.isNotEmpty() },
                    attachmentUri
                )
                onDismiss()
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_loan_button")
        ) {
            Text("Save Loan & EMI Plan")
        }
    }
}

@Composable
fun AddIncomeExpenseSheet(
    initialIsIncome: Boolean,
    accounts: List<FinancialAccount>,
    onDismiss: () -> Unit,
    onSubmit: (
        isIncome: Boolean,
        amountPaise: Long,
        category: String,
        dateMillis: Long,
        paymentMethod: String,
        accountId: String?,
        recurring: Boolean,
        recurringDay: Long,
        notes: String?,
        attachmentUri: String?
    ) -> Unit,
    onSuggestCategory: (String, Boolean) -> String? = { _, _ -> null },
    onSaveCategoryRule: (keyword: String, category: String, isIncome: Boolean) -> Unit = { _, _, _ -> },
    effectiveCategories: List<FinanceCategory> = emptyList()
) {
    var isIncome by remember { mutableStateOf(initialIsIncome) }
    val categories = remember(isIncome, effectiveCategories) {
        val targetGroup = if (isIncome) CategoryGroupType.INCOME.name else CategoryGroupType.EXPENSE.name
        val dynamic = effectiveCategories
            .filter { !it.archived && it.groupType == targetGroup }
            .map { it.name }
        dynamic.ifEmpty {
            if (isIncome) FinanceCategories.incomeCategories else FinanceCategories.expenseCategories
        }
    }
    var selectedCategory by remember(isIncome, categories) { mutableStateOf(categories.first()) }
    var amountText by remember { mutableStateOf("") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var method by remember { mutableStateOf(PaymentMethod.UPI) }
    var account by remember { mutableStateOf<FinancialAccount?>(accounts.firstOrNull { !it.manualAsset && !it.archived }) }
    var recurring by remember { mutableStateOf(false) }
    var recurringDayText by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val suggestedCategory = remember(notes, isIncome) {
        if (notes.trim().length >= 3) onSuggestCategory(notes, isIncome) else null
    }

    ArthaBottomSheet(
        title = if (isIncome) "Add Money Received" else "Add Spending",
        subtitle = "Updates your balance and monthly tracking",
        onDismiss = onDismiss
    ) {
        ArthaSegmentedControl(
            items = listOf("Money In (+)", "Spending (-)"),
            selectedIndex = if (isIncome) 0 else 1,
            onSelect = { isIncome = it == 0 }
        )

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Amount (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ie_amount_input")
        )

        Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = categories,
            selected = selectedCategory,
            labelOf = { it },
            onSelect = { selectedCategory = it }
        )

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Shop / Person / Note (Optional)") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        if (suggestedCategory != null && suggestedCategory != selectedCategory && suggestedCategory in categories) {
            AssistChip(
                onClick = { selectedCategory = suggestedCategory },
                label = { Text("Suggested: $suggestedCategory (Tap to use)") }
            )
        }
        if (notes.trim().length >= 3) {
            AssistChip(
                onClick = {
                    val kw = notes.trim().split(Regex("\\s+")).firstOrNull { it.length >= 3 } ?: notes.trim()
                    onSaveCategoryRule(kw, selectedCategory, isIncome)
                },
                label = { Text("Always set \"${notes.trim().split(Regex("\\s+")).firstOrNull()?.take(18) ?: ""}\" → $selectedCategory") }
            )
        }

        val liquidAccounts = accounts.filter { !it.manualAsset && !it.archived }
        if (liquidAccounts.isNotEmpty()) {
            Text(if (isIncome) "Put Into Account" else "Paid From Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf<FinancialAccount?>(null) + liquidAccounts,
                selected = account,
                labelOf = { it?.name ?: "Don't link account" },
                onSelect = { account = it }
            )
        }

        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = "More options (date, payment method, monthly repeat & receipt)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DatePickerField("Date", dateMillis, { dateMillis = it })
                Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalChipPicker(
                    items = PaymentMethod.entries,
                    selected = method,
                    labelOf = { it.label },
                    onSelect = { method = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Repeats Every Month", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Included in your future monthly estimate",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = recurring, onCheckedChange = { recurring = it })
                }
                if (recurring) {
                    OutlinedTextField(
                        value = recurringDayText,
                        onValueChange = { recurringDayText = it },
                        label = { Text("Day of Month (1–31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ReceiptAttachmentPicker(attachmentUri = attachmentUri, onAttachmentSelected = { attachmentUri = it })
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val paise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                if (paise == null || paise <= 0L) {
                    errorMsg = "Please enter a valid positive amount."
                    return@Button
                }
                onSubmit(
                    isIncome,
                    paise,
                    selectedCategory,
                    dateMillis,
                    method.name,
                    account?.id,
                    recurring,
                    if (recurring) (recurringDayText.toLongOrNull() ?: 1L).coerceIn(1L, 31L) else 0L,
                    notes.trim().takeIf { it.isNotEmpty() },
                    attachmentUri
                )
                onDismiss()
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_ie_button")
        ) {
            Text(if (isIncome) "Save Income" else "Save Spending")
        }
    }
}

@Composable
fun AddAccountSheet(
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        type: AccountType,
        balancePaise: Long,
        rawNumber: String?,
        notes: String?,
        investedCapitalPaise: Long,
        fundingSourceLabel: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var accountType by remember { mutableStateOf(AccountType.SAVINGS) }
    var balanceText by remember { mutableStateOf("") }
    var investedCapitalText by remember { mutableStateOf("") }
    var fundingSource by remember { mutableStateOf("") }
    var accountNumber by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Add Bank Account or Asset",
        subtitle = "Keep track of bank balances, cash, gold, FDs, or investments",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Account / Investment Name *") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("account_name_input")
        )

        Text("Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = AccountType.entries,
            selected = accountType,
            labelOf = { it.label },
            onSelect = { accountType = it }
        )

        OutlinedTextField(
            value = balanceText,
            onValueChange = { balanceText = it },
            label = { Text(if (accountType.defaultManualAsset) "Current Value (₹) *" else "Current Balance (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("account_balance_input")
        )

        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = if (accountType.defaultManualAsset) "More options (amount invested, money source & notes)" else "More options (last 4 digits & notes)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (accountType.defaultManualAsset) {
                    OutlinedTextField(
                        value = investedCapitalText,
                        onValueChange = { investedCapitalText = it },
                        label = { Text("Original Amount Invested ₹ (Optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_invested_input")
                    )
                    OutlinedTextField(
                        value = fundingSource,
                        onValueChange = { fundingSource = it },
                        label = { Text("Where Money Came From (e.g., Savings, Loan)") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = accountNumber,
                        onValueChange = { accountNumber = it },
                        label = { Text("Last 4 Digits (Saved Masked as XXXX-1234)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val paise = IndianCurrencyFormatter.parseRupeesToPaise(balanceText)
                if (name.isBlank() || paise == null) {
                    errorMsg = "Enter a valid account name and opening balance."
                    return@Button
                }
                val investedPaise = if (accountType.defaultManualAsset) {
                    (IndianCurrencyFormatter.parseRupeesToPaise(investedCapitalText) ?: paise).coerceAtLeast(0L)
                } else 0L
                onSubmit(
                    name.trim(),
                    accountType,
                    paise,
                    accountNumber.trim().takeIf { it.isNotEmpty() },
                    notes.trim().takeIf { it.isNotEmpty() },
                    investedPaise,
                    fundingSource.trim().takeIf { it.isNotEmpty() }
                )
                onDismiss()
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_account_button")
        ) {
            Text("Save Holding")
        }
    }
}

@Composable
fun AccountTransferSheet(
    accounts: List<FinancialAccount>,
    onDismiss: () -> Unit,
    onSubmit: (from: FinancialAccount, to: FinancialAccount, amountPaise: Long, dateMillis: Long, notes: String?) -> Unit
) {
    val liquid = accounts.filter { !it.archived }
    var fromAcc by remember { mutableStateOf(liquid.firstOrNull()) }
    var toAcc by remember { mutableStateOf(liquid.getOrNull(1)) }
    var amountText by remember { mutableStateOf("") }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Move Money Between Accounts",
        subtitle = "Moves money between your accounts without counting as spending or income",
        onDismiss = onDismiss
    ) {
        if (liquid.size < 2) {
            Text(
                "Add at least two accounts to move money between them.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@ArthaBottomSheet
        }

        Text("From Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = liquid,
            selected = fromAcc ?: liquid.first(),
            labelOf = { "${it.name} (${IndianCurrencyFormatter.formatCompactPaise(it.currentBalancePaise)})" },
            onSelect = { fromAcc = it }
        )
        Text("To Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = liquid,
            selected = toAcc ?: liquid.last(),
            labelOf = { "${it.name} (${IndianCurrencyFormatter.formatCompactPaise(it.currentBalancePaise)})" },
            onSelect = { toAcc = it }
        )

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Amount to Move (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = "More options (date & notes)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )
        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DatePickerField("Transfer Date", dateMillis, { dateMillis = it })
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val f = fromAcc
                val t = toAcc
                val paise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                if (f == null || t == null || f.id == t.id) {
                    errorMsg = "Choose two different accounts."
                    return@Button
                }
                if (paise == null || paise <= 0L) {
                    errorMsg = "Enter a valid positive amount."
                    return@Button
                }
                onSubmit(f, t, paise, dateMillis, notes.trim().takeIf { it.isNotEmpty() })
                onDismiss()
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Save Transfer")
        }
    }
}

@Composable
internal fun SheetMoreOptionsToggle(
    expanded: Boolean,
    label: String,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "Hide more options" else "Show more options",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
    }
}
