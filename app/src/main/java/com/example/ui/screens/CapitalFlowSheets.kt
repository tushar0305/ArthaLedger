package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CapitalAllocation
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CapitalReturnEventType
import com.example.data.model.CapitalReturnMethod
import com.example.data.model.CapitalSourceType
import com.example.data.model.FinancialAccount
import com.example.data.model.LendingValuation
import com.example.data.model.LoanRecord
import com.example.data.model.LoanUtilizationAnalysis
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.DatePickerField
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.theme.LocalFinanceColors

@Composable
fun AllocateCapitalSheet(
    loanAnalyses: List<LoanUtilizationAnalysis>,
    accounts: List<FinancialAccount>,
    lendings: List<LendingValuation>,
    existingAllocations: List<CapitalAllocation>,
    preselectedLoanId: String? = null,
    preselectedParentAllocation: CapitalAllocation? = null,
    onDismiss: () -> Unit,
    onSubmit: (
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
    ) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val activeAccounts = remember(accounts) { accounts.filter { !it.archived } }
    val liquidAccounts = remember(activeAccounts) { activeAccounts.filter { !it.manualAsset } }
    val assetAccounts = remember(activeAccounts) { activeAccounts.filter { it.manualAsset } }
    val activeLendings = remember(lendings) { lendings.filter { it.totalOutstandingPaise > 0L } }

    val initialSourceType = when {
        preselectedParentAllocation != null -> CapitalSourceType.ALLOCATION_RECYCLE
        preselectedLoanId != null -> CapitalSourceType.LOAN
        loanAnalyses.isNotEmpty() -> CapitalSourceType.LOAN
        else -> CapitalSourceType.ACCOUNT
    }

    var sourceType by remember { mutableStateOf(initialSourceType) }
    var selectedLoanId by remember {
        mutableStateOf(preselectedLoanId ?: loanAnalyses.firstOrNull()?.loanValuation?.loan?.id)
    }
    var selectedSourceAccountId by remember { mutableStateOf(liquidAccounts.firstOrNull()?.id) }
    var selectedParentId by remember { mutableStateOf(preselectedParentAllocation?.id ?: existingAllocations.firstOrNull()?.id) }
    var customSourceName by remember { mutableStateOf("Own Savings") }

    var destinationType by remember { mutableStateOf(CapitalDestinationType.BUSINESS) }
    var selectedDestEntityId by remember { mutableStateOf<String?>(null) }
    var destinationName by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var returnMethod by remember { mutableStateOf(CapitalReturnMethod.ACTUAL_REALIZED) }
    var expectedRateText by remember { mutableStateOf("") }
    var fixedReturnText by remember { mutableStateOf("") }
    var allocationDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var purpose by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var alsoMoveCash by remember { mutableStateOf(false) }
    var cashFromId by remember { mutableStateOf(liquidAccounts.firstOrNull()?.id) }
    var cashToId by remember { mutableStateOf(assetAccounts.firstOrNull()?.id ?: liquidAccounts.lastOrNull()?.id) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedLoanAnalysis = loanAnalyses.firstOrNull { it.loanValuation.loan.id == selectedLoanId }
    val selectedParentAlloc = existingAllocations.firstOrNull { it.id == selectedParentId }

    val availableCeilingPaise: Long? = when (sourceType) {
        CapitalSourceType.LOAN -> selectedLoanAnalysis?.unallocatedPaise
        CapitalSourceType.ALLOCATION_RECYCLE -> selectedParentAlloc?.let { (it.amountPaise - it.returnedPrincipalPaise).coerceAtLeast(0L) }
        CapitalSourceType.ACCOUNT -> activeAccounts.firstOrNull { it.id == selectedSourceAccountId }?.currentBalancePaise
        else -> null
    }

    ArthaBottomSheet(
        title = if (preselectedParentAllocation != null) "Use This Money Elsewhere" else "Track Where Money Was Used",
        subtitle = "Connect where money came from to where it went — balances won't be counted twice.",
        onDismiss = onDismiss
    ) {
        Text("1. Where did the money come from?", style = MaterialTheme.typography.titleSmall)
        HorizontalChipPicker(
            items = listOf(
                CapitalSourceType.LOAN,
                CapitalSourceType.ACCOUNT,
                CapitalSourceType.SAVINGS,
                CapitalSourceType.INVESTMENT_REDEMPTION,
                CapitalSourceType.ALLOCATION_RECYCLE
            ),
            selected = sourceType,
            labelOf = { it.label },
            onSelect = { sourceType = it }
        )

        when (sourceType) {
            CapitalSourceType.LOAN -> {
                if (loanAnalyses.isEmpty()) {
                    ArthaBanner(
                        icon = Icons.Rounded.Info,
                        text = "No loans found. Add a loan first or pick Own Savings / Account.",
                        tint = financeColors.warning
                    )
                } else {
                    HorizontalChipPicker(
                        items = loanAnalyses,
                        selected = selectedLoanAnalysis ?: loanAnalyses.first(),
                        labelOf = { "${it.loanValuation.loan.loanName} (Unalloc: ${IndianCurrencyFormatter.formatCompactPaise(it.unallocatedPaise)})" },
                        onSelect = { selectedLoanId = it.loanValuation.loan.id }
                    )
                }
            }
            CapitalSourceType.ACCOUNT -> {
                if (activeAccounts.isNotEmpty()) {
                    HorizontalChipPicker(
                        items = activeAccounts,
                        selected = activeAccounts.firstOrNull { it.id == selectedSourceAccountId } ?: activeAccounts.first(),
                        labelOf = { "${it.name} (${IndianCurrencyFormatter.formatCompactPaise(it.currentBalancePaise)})" },
                        onSelect = { selectedSourceAccountId = it.id }
                    )
                }
            }
            CapitalSourceType.ALLOCATION_RECYCLE -> {
                if (existingAllocations.isEmpty()) {
                    ArthaBanner(
                        icon = Icons.Rounded.AccountTree,
                        text = "Create an initial allocation first to chain a multi-hop transfer.",
                        tint = financeColors.warning
                    )
                } else {
                    HorizontalChipPicker(
                        items = existingAllocations,
                        selected = selectedParentAlloc ?: existingAllocations.first(),
                        labelOf = { "${it.destinationName} ← ${it.rootSourceName}" },
                        onSelect = { selectedParentId = it.id }
                    )
                }
            }
            else -> {
                OutlinedTextField(
                    value = customSourceName,
                    onValueChange = { customSourceName = it },
                    label = { Text("Source Label (e.g., Savings, FD Maturity)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (availableCeilingPaise != null) {
            Text(
                text = "Available to allocate: ${IndianCurrencyFormatter.formatPaise(availableCeilingPaise)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Text("2. Where was it used?", style = MaterialTheme.typography.titleSmall)
        HorizontalChipPicker(
            items = CapitalDestinationType.entries,
            selected = destinationType,
            labelOf = { it.shortLabel },
            onSelect = {
                destinationType = it
                selectedDestEntityId = null
                returnMethod = when (it) {
                    CapitalDestinationType.LENDING -> CapitalReturnMethod.SIMPLE_INTEREST
                    CapitalDestinationType.INVESTMENT -> CapitalReturnMethod.VARIABLE_MARKET
                    CapitalDestinationType.BUSINESS -> CapitalReturnMethod.ACTUAL_REALIZED
                    CapitalDestinationType.PERSONAL_EXPENSE,
                    CapitalDestinationType.LOAN_REPAYMENT,
                    CapitalDestinationType.BANK_SAVINGS -> CapitalReturnMethod.NONE
                    else -> CapitalReturnMethod.ACTUAL_REALIZED
                }
            }
        )

        // Optional entity linking for live auto-sync of returns/valuations
        if (destinationType == CapitalDestinationType.LENDING && activeLendings.isNotEmpty()) {
            Text("Link to Active Lending (Auto-syncs interest)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf<String?>(null) + activeLendings.map { it.record.id },
                selected = selectedDestEntityId,
                labelOf = { id ->
                    val lv = activeLendings.firstOrNull { it.record.id == id }
                    if (lv == null) "Standalone Entry"
                    else "${lv.record.borrowerName} (${IndianCurrencyFormatter.formatCompactPaise(lv.originalPrincipalPaise)})"
                },
                onSelect = { id ->
                    selectedDestEntityId = id
                    val lv = activeLendings.firstOrNull { it.record.id == id }
                    if (lv != null) {
                        destinationName = "Lending to ${lv.record.borrowerName}"
                        if (amountText.isBlank()) amountText = (lv.originalPrincipalPaise / 100L).toString()
                    }
                }
            )
        } else if ((destinationType == CapitalDestinationType.INVESTMENT || destinationType == CapitalDestinationType.BUSINESS || destinationType == CapitalDestinationType.BANK_SAVINGS) && activeAccounts.isNotEmpty()) {
            val candidates = if (destinationType == CapitalDestinationType.BANK_SAVINGS) liquidAccounts else activeAccounts
            if (candidates.isNotEmpty()) {
                Text("Link to Account / Asset (Optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalChipPicker(
                    items = listOf<String?>(null) + candidates.map { it.id },
                    selected = selectedDestEntityId,
                    labelOf = { id -> candidates.firstOrNull { it.id == id }?.name ?: "Custom Destination" },
                    onSelect = { id ->
                        selectedDestEntityId = id
                        candidates.firstOrNull { it.id == id }?.let { acc ->
                            destinationName = acc.name
                        }
                    }
                )
            }
        }

        OutlinedTextField(
            value = destinationName,
            onValueChange = { destinationName = it },
            label = { Text("Destination Name * (e.g., Inventory, Nifty 50, Rahul)") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("alloc_dest_name_input")
        )

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Allocated Amount (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("alloc_amount_input")
        )

        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = "More options (expected return rate, date, cash move & notes)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("How to Track Returns", style = MaterialTheme.typography.titleSmall)
                HorizontalChipPicker(
                    items = CapitalReturnMethod.entries,
                    selected = returnMethod,
                    labelOf = { it.label },
                    onSelect = { returnMethod = it }
                )

                if (returnMethod == CapitalReturnMethod.SIMPLE_INTEREST || returnMethod == CapitalReturnMethod.COMPOUND_INTEREST) {
                    OutlinedTextField(
                        value = expectedRateText,
                        onValueChange = { expectedRateText = it },
                        label = { Text("Expected Yearly Return (% p.a., e.g. 15)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (returnMethod == CapitalReturnMethod.FIXED_RETURN) {
                    OutlinedTextField(
                        value = fixedReturnText,
                        onValueChange = { fixedReturnText = it },
                        label = { Text("Fixed Expected Profit Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                DatePickerField("Date", allocationDateMillis, { allocationDateMillis = it })

                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("Tag / Purpose (Optional)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )

                if (liquidAccounts.isNotEmpty() && activeAccounts.size >= 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Also move balance between accounts", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Updates balances without counting as spending",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = alsoMoveCash, onCheckedChange = { alsoMoveCash = it })
                    }
                    if (alsoMoveCash) {
                        Text("Take Money From", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalChipPicker(
                            items = liquidAccounts,
                            selected = liquidAccounts.firstOrNull { it.id == cashFromId } ?: liquidAccounts.first(),
                            labelOf = { "${it.name} (${IndianCurrencyFormatter.formatCompactPaise(it.currentBalancePaise)})" },
                            onSelect = { cashFromId = it.id }
                        )
                        Text("Put Money Into", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalChipPicker(
                            items = activeAccounts,
                            selected = activeAccounts.firstOrNull { it.id == cashToId } ?: activeAccounts.first(),
                            labelOf = { it.name },
                            onSelect = { cashToId = it.id }
                        )
                    }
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
                val amtPaise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                if (amtPaise == null || amtPaise <= 0L) {
                    errorMsg = "Enter a valid positive amount in ₹."
                    return@Button
                }
                if (destinationName.trim().isEmpty()) {
                    errorMsg = "Enter a destination name."
                    return@Button
                }
                if (sourceType == CapitalSourceType.LOAN && selectedLoanAnalysis != null && amtPaise > selectedLoanAnalysis.unallocatedPaise && selectedLoanAnalysis.unallocatedPaise > 0L) {
                    errorMsg = "Amount exceeds unallocated loan proceeds (${IndianCurrencyFormatter.formatPaise(selectedLoanAnalysis.unallocatedPaise)})."
                    return@Button
                }
                if (sourceType == CapitalSourceType.ALLOCATION_RECYCLE && selectedParentAlloc == null) {
                    errorMsg = "Select a parent allocation to chain from."
                    return@Button
                }
                val (sId, sName, parentObj) = when (sourceType) {
                    CapitalSourceType.LOAN -> {
                        val lv = selectedLoanAnalysis?.loanValuation?.loan
                        if (lv == null) {
                            errorMsg = "Select a loan first."
                            return@Button
                        }
                        Triple(lv.id, lv.loanName, null)
                    }
                    CapitalSourceType.ACCOUNT -> {
                        val acc = activeAccounts.firstOrNull { it.id == selectedSourceAccountId }
                        Triple(acc?.id ?: "OWN_ACCOUNT", acc?.name ?: "Bank Account", null)
                    }
                    CapitalSourceType.ALLOCATION_RECYCLE -> {
                        val p = selectedParentAlloc!!
                        Triple(p.id, p.destinationName, p)
                    }
                    else -> Triple("OWN_CAPITAL", customSourceName.trim().ifEmpty { sourceType.label }, null)
                }

                val rateBps = ((expectedRateText.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceIn(0L, 100000L)
                val fixedPaise = IndianCurrencyFormatter.parseRupeesToPaise(fixedReturnText) ?: 0L
                val fromAcc = if (alsoMoveCash) liquidAccounts.firstOrNull { it.id == cashFromId } else null
                val toAcc = if (alsoMoveCash) activeAccounts.firstOrNull { it.id == cashToId } else null
                if (alsoMoveCash && fromAcc != null && toAcc != null && fromAcc.id == toAcc.id) {
                    errorMsg = "Debit and credit accounts must be different."
                    return@Button
                }

                onSubmit(
                    sourceType,
                    sId,
                    sName,
                    parentObj,
                    destinationType,
                    selectedDestEntityId,
                    destinationName.trim(),
                    amtPaise,
                    returnMethod,
                    rateBps,
                    fixedPaise,
                    allocationDateMillis,
                    purpose.trim(),
                    notes.trim().takeIf { it.isNotEmpty() },
                    fromAcc,
                    toAcc
                )
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_capital_allocation_button")
        ) {
            Text("Save Money Use")
        }
    }
}

@Composable
fun RecordCapitalEventSheet(
    allocation: CapitalAllocation,
    accounts: List<FinancialAccount>,
    loans: List<LoanRecord>,
    onDismiss: () -> Unit,
    onDeleteAllocation: () -> Unit,
    onSubmit: (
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
    ) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val activeAccounts = remember(accounts) { accounts.filter { !it.archived } }
    val liquidAccounts = remember(activeAccounts) { activeAccounts.filter { !it.manualAsset } }
    val activePrincipal = (allocation.amountPaise - allocation.returnedPrincipalPaise).coerceAtLeast(0L)

    var eventType by remember { mutableStateOf(CapitalReturnEventType.RETURN_RECEIVED) }
    var amountText by remember { mutableStateOf("") }
    var profitOrLossText by remember { mutableStateOf("") }
    var eventDateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var targetAccountId by remember { mutableStateOf(liquidAccounts.firstOrNull()?.id) }
    var targetLoanId by remember {
        mutableStateOf(
            loans.firstOrNull { it.id == allocation.rootSourceId }?.id ?: loans.firstOrNull()?.id
        )
    }
    var reinvestDestType by remember { mutableStateOf(CapitalDestinationType.BUSINESS) }
    var reinvestDestName by remember { mutableStateOf("") }
    var reinvestRateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showMoreOptions by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Update Money Use · ${allocation.destinationName}",
        subtitle = "From: ${allocation.rootSourceName} · Remaining ${IndianCurrencyFormatter.formatPaise(activePrincipal)}",
        onDismiss = onDismiss
    ) {
        Text("What happened?", style = MaterialTheme.typography.titleSmall)
        HorizontalChipPicker(
            items = CapitalReturnEventType.entries,
            selected = eventType,
            labelOf = { it.label },
            onSelect = {
                eventType = it
                errorMsg = null
            }
        )

        val helperText = when (eventType) {
            CapitalReturnEventType.RETURN_RECEIVED -> "Logs realized cash profit/dividend/interest. Credits selected bank account and adds to Realized Returns."
            CapitalReturnEventType.PRINCIPAL_LIQUIDATION -> "Returns deployed principal back to bank as an internal transfer (not fake income)."
            CapitalReturnEventType.CAPITAL_CONTRIBUTION -> "Adds extra principal into this investment or business allocation."
            CapitalReturnEventType.VALUATION_UPDATE -> "Updates current market/estimated value only. Unrealized gains NEVER alter bank liquidity."
            CapitalReturnEventType.EMI_FUNDED_FROM_RETURN -> "Applies realized profit from this capital directly toward a loan EMI in one atomic transaction."
            CapitalReturnEventType.REINVESTMENT -> "Chains funds to a next-hop destination while preserving original lineage (${allocation.rootSourceName})."
        }
        ArthaBanner(
            icon = Icons.Rounded.Info,
            text = helperText,
            tint = MaterialTheme.colorScheme.primary
        )

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = {
                Text(
                    when (eventType) {
                        CapitalReturnEventType.VALUATION_UPDATE -> "New Current Market Valuation (₹) *"
                        CapitalReturnEventType.PRINCIPAL_LIQUIDATION -> "Principal Liquidated (₹) *"
                        CapitalReturnEventType.REINVESTMENT -> "Amount to Chain / Re-allocate (₹) *"
                        CapitalReturnEventType.EMI_FUNDED_FROM_RETURN -> "EMI Amount Paid from Return (₹) *"
                        else -> "Amount (₹) *"
                    }
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("capital_event_amount_input")
        )

        if (eventType == CapitalReturnEventType.PRINCIPAL_LIQUIDATION) {
            OutlinedTextField(
                value = profitOrLossText,
                onValueChange = { profitOrLossText = it },
                label = { Text("Realized Gain/Loss on Liquidation (₹, optional, e.g. 15000 or -5000)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (eventType == CapitalReturnEventType.RETURN_RECEIVED ||
            eventType == CapitalReturnEventType.PRINCIPAL_LIQUIDATION ||
            eventType == CapitalReturnEventType.CAPITAL_CONTRIBUTION
        ) {
            if (liquidAccounts.isNotEmpty()) {
                Text(
                    text = if (eventType == CapitalReturnEventType.CAPITAL_CONTRIBUTION) "Debit Source Bank Account (Optional)" else "Credit Destination Bank Account (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalChipPicker(
                    items = listOf<String?>(null) + liquidAccounts.map { it.id },
                    selected = targetAccountId,
                    labelOf = { id -> liquidAccounts.firstOrNull { it.id == id }?.name ?: "Don't adjust bank balance" },
                    onSelect = { targetAccountId = it }
                )
            }
        }

        if (eventType == CapitalReturnEventType.EMI_FUNDED_FROM_RETURN && loans.isNotEmpty()) {
            Text("Target Loan for EMI Payment", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = loans,
                selected = loans.firstOrNull { it.id == targetLoanId } ?: loans.first(),
                labelOf = { "${it.loanName} (EMI ${IndianCurrencyFormatter.formatCompactPaise(it.emiAmountPaise)})" },
                onSelect = { targetLoanId = it.id }
            )
        }

        if (eventType == CapitalReturnEventType.REINVESTMENT) {
            Text("Next-Hop Destination Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = CapitalDestinationType.entries,
                selected = reinvestDestType,
                labelOf = { it.shortLabel },
                onSelect = { reinvestDestType = it }
            )
            OutlinedTextField(
                value = reinvestDestName,
                onValueChange = { reinvestDestName = it },
                label = { Text("Next-Hop Name * (e.g., Inventory Purchase, Gold ETF)") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = reinvestRateText,
                onValueChange = { reinvestRateText = it },
                label = { Text("Expected Annual Return (% p.a., optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SheetMoreOptionsToggle(
            expanded = showMoreOptions,
            label = "More options (date & notes)",
            onToggle = { showMoreOptions = !showMoreOptions }
        )

        AnimatedVisibility(visible = showMoreOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DatePickerField("Date", eventDateMillis, { eventDateMillis = it })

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
                val amtPaise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                if (amtPaise == null || (eventType != CapitalReturnEventType.VALUATION_UPDATE && amtPaise <= 0L)) {
                    errorMsg = "Enter a valid amount in ₹."
                    return@Button
                }
                if (eventType == CapitalReturnEventType.REINVESTMENT && reinvestDestName.trim().isEmpty()) {
                    errorMsg = "Enter a name for the next-hop destination."
                    return@Button
                }
                if (eventType == CapitalReturnEventType.EMI_FUNDED_FROM_RETURN && loans.isEmpty()) {
                    errorMsg = "No active loan available to pay."
                    return@Button
                }

                val signedGainLossPaise = profitOrLossText.trim().let { raw ->
                    if (raw.isEmpty()) 0L
                    else {
                        val isNeg = raw.startsWith("-")
                        val absVal = IndianCurrencyFormatter.parseRupeesToPaise(raw.removePrefix("-")) ?: 0L
                        if (isNeg) -absVal else absVal
                    }
                }

                val (pPortion, rPortion, totalCash, newVal) = when (eventType) {
                    CapitalReturnEventType.RETURN_RECEIVED -> Quad(0L, amtPaise, amtPaise, null)
                    CapitalReturnEventType.PRINCIPAL_LIQUIDATION -> Quad(amtPaise, signedGainLossPaise, (amtPaise + signedGainLossPaise).coerceAtLeast(0L), null)
                    CapitalReturnEventType.CAPITAL_CONTRIBUTION -> Quad(amtPaise, 0L, amtPaise, null)
                    CapitalReturnEventType.VALUATION_UPDATE -> Quad(0L, 0L, amtPaise, amtPaise)
                    CapitalReturnEventType.EMI_FUNDED_FROM_RETURN -> Quad(0L, amtPaise, amtPaise, null)
                    CapitalReturnEventType.REINVESTMENT -> Quad(amtPaise, 0L, amtPaise, null)
                }

                val targetAcc = when (eventType) {
                    CapitalReturnEventType.VALUATION_UPDATE -> activeAccounts.firstOrNull { it.id == allocation.destinationEntityId }
                    CapitalReturnEventType.RETURN_RECEIVED,
                    CapitalReturnEventType.PRINCIPAL_LIQUIDATION,
                    CapitalReturnEventType.CAPITAL_CONTRIBUTION -> liquidAccounts.firstOrNull { it.id == targetAccountId }
                    else -> null
                }
                val targetLoan = if (eventType == CapitalReturnEventType.EMI_FUNDED_FROM_RETURN) {
                    loans.firstOrNull { it.id == targetLoanId }
                } else null
                val reinvestRateBps = ((reinvestRateText.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceIn(0L, 100000L)

                onSubmit(
                    eventType,
                    totalCash,
                    pPortion,
                    rPortion,
                    newVal,
                    eventDateMillis,
                    targetAcc,
                    targetLoan,
                    if (eventType == CapitalReturnEventType.REINVESTMENT) reinvestDestType else null,
                    if (eventType == CapitalReturnEventType.REINVESTMENT) reinvestDestName.trim() else null,
                    reinvestRateBps,
                    notes.trim().takeIf { it.isNotEmpty() }
                )
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_capital_event_button")
        ) {
            Text("Confirm & Record")
        }

        Spacer(Modifier.height(2.dp))
        OutlinedButton(
            onClick = onDeleteAllocation,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Delete Allocation Entry", color = financeColors.negative, fontWeight = FontWeight.Medium)
        }
    }
}

private data class Quad(
    val principal: Long,
    val ret: Long,
    val total: Long,
    val valuation: Long?
)
