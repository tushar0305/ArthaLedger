package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BorrowerProfile
import com.example.data.model.CategoryGroupType
import com.example.data.model.FinanceCategory
import com.example.data.model.FinancialAccount
import com.example.data.model.LedgerTransaction
import com.example.data.model.LendingStatus
import com.example.data.model.LendingValuation
import com.example.data.model.LoanStatus
import com.example.data.model.LoanValuation
import com.example.data.model.SmsDetectedKind
import com.example.data.model.SmsTransactionCandidate
import com.example.data.model.SmsTxLifecycleStatus
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.DatePickerField
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.theme.LocalFinanceColors
import java.util.Locale

@Composable
fun SmsPermissionDisclosureDialog(
    onDismiss: () -> Unit,
    onProceedToPermission: () -> Unit,
    onUsePasteFallback: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Private On-Device SMS Tracking",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Artha Ledger reads bank, UPI, card, ATM, salary, and EMI alerts to reduce manual transaction entry.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "• Processed on-device first.\n" +
                        "• OTPs, UPI PINs, passwords, CVVs, promotional spam, and personal chats are ignored immediately in memory.\n" +
                        "• You control Recording Mode (Review, Automatic, or Manual) and can disable SMS access anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onProceedToPermission,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.testTag("sms_disclosure_allow_button")
            ) {
                Text("Allow SMS Access")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onUsePasteFallback,
                    modifier = Modifier.testTag("sms_disclosure_paste_button")
                ) {
                    Text("Paste SMS Instead")
                }
                TextButton(onClick = onDismiss) {
                    Text("Not Now")
                }
            }
        }
    )
}

@Composable
fun PasteSmsSheet(
    onDismiss: () -> Unit,
    onAnalyze: (sender: String, body: String) -> Unit
) {
    var sender by remember { mutableStateOf("VM-HDFCBK") }
    var body by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Analyze Financial SMS",
        subtitle = "Zero-permission fallback — paste any bank, UPI, card, or EMI alert to parse privately",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = sender,
            onValueChange = { sender = it },
            label = { Text("Sender ID (Optional, e.g. VM-HDFCBK, AD-ICICIB)") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("paste_sms_sender_input")
        )
        OutlinedTextField(
            value = body,
            onValueChange = {
                body = it
                errorMsg = null
            },
            label = { Text("Financial SMS Message *") },
            placeholder = {
                Text("e.g. Your A/C XX1234 is debited by INR 2,450 towards AMAZON on 29-11-2026.")
            },
            minLines = 4,
            maxLines = 7,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("paste_sms_body_input")
        )
        ArthaBanner(
            icon = Icons.Rounded.Shield,
            text = "OTPs, PINs, CVVs, and promotional messages are discarded automatically and never saved.",
            tint = MaterialTheme.colorScheme.primary
        )
        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                if (body.trim().length < 15) {
                    errorMsg = "Please paste a complete transaction SMS alert."
                    return@Button
                }
                onAnalyze(sender.trim(), body.trim())
                onDismiss()
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("paste_sms_submit_button")
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Extract & Add to Review Center")
        }
    }
}

@Composable
fun EditSmsCandidateSheet(
    candidate: SmsTransactionCandidate,
    accounts: List<FinancialAccount>,
    categories: List<FinanceCategory>,
    loans: List<LoanValuation> = emptyList(),
    lendingValuations: List<LendingValuation> = emptyList(),
    borrowers: List<BorrowerProfile> = emptyList(),
    recentExpenses: List<LedgerTransaction> = emptyList(),
    onDismiss: () -> Unit,
    onApprove: (
        finalAmountPaise: Long,
        finalKind: SmsDetectedKind,
        finalCategory: String,
        finalSubcategory: String?,
        finalMerchant: String,
        finalDescription: String,
        finalDateMillis: Long,
        finalAccount: FinancialAccount?,
        destinationAccount: FinancialAccount?,
        saveRuleForMerchant: Boolean,
        linkedLoanId: String?,
        linkedInvestmentAssetId: String?,
        linkedRepaymentLendingId: String?,
        linkedBorrowerIdForLending: String?,
        linkedRefundTxId: String?
    ) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val initialKind = SmsDetectedKind.fromRaw(candidate.detectedKind)
    val lifecycle = SmsTxLifecycleStatus.fromRaw(candidate.lifecycleStatus)
    val eligibleAccounts = remember(accounts) { accounts.filter { !it.archived && !it.manualAsset } }
    val investmentAssets = remember(accounts) { accounts.filter { !it.archived && it.manualAsset } }
    val activeLoans = remember(loans) {
        loans.filter { it.loan.status == LoanStatus.ACTIVE.name || it.principalOutstandingPaise > 0L }
    }
    val activeLendings = remember(lendingValuations) {
        lendingValuations.filter {
            it.computedStatus != LendingStatus.FULLY_REPAID &&
                it.computedStatus != LendingStatus.WRITTEN_OFF &&
                it.totalOutstandingPaise > 0L
        }
    }

    var amountText by remember {
        mutableStateOf(String.format(Locale.ENGLISH, "%.2f", candidate.amountPaise / 100.0))
    }
    var selectedKind by remember { mutableStateOf(initialKind) }
    var merchant by remember { mutableStateOf(candidate.merchantName) }
    var description by remember { mutableStateOf(candidate.description) }
    var dateMillis by remember { mutableLongStateOf(candidate.transactionDateMillis.takeIf { it > 0L } ?: System.currentTimeMillis()) }

    val activeCatsForKind = remember(categories, selectedKind) {
        val targetGroup = when (selectedKind) {
            SmsDetectedKind.INCOME, SmsDetectedKind.REFUND -> CategoryGroupType.INCOME.name
            SmsDetectedKind.EXPENSE -> CategoryGroupType.EXPENSE.name
            else -> CategoryGroupType.FINANCIAL_ACTIVITY.name
        }
        categories.filter { !it.archived && it.groupType == targetGroup }
            .ifEmpty { categories.filter { !it.archived } }
    }
    var selectedCategoryName by remember { mutableStateOf(candidate.suggestedCategory) }
    val selectedCategoryObj = activeCatsForKind.firstOrNull { it.name.equals(selectedCategoryName, ignoreCase = true) }
    var selectedSubcategory by remember { mutableStateOf(candidate.suggestedSubcategory) }

    var selectedAccount by remember {
        mutableStateOf(eligibleAccounts.firstOrNull { it.id == candidate.matchedAccountId })
    }
    var destinationAccount by remember { mutableStateOf<FinancialAccount?>(null) }
    var linkedLoan by remember { mutableStateOf<LoanValuation?>(null) }
    var linkedAsset by remember { mutableStateOf<FinancialAccount?>(null) }
    var linkedRepaymentLending by remember { mutableStateOf<LendingValuation?>(null) }
    var linkedBorrowerForLending by remember { mutableStateOf<BorrowerProfile?>(null) }
    var linkedRefundTx by remember { mutableStateOf<LedgerTransaction?>(null) }

    val categoryChanged = !selectedCategoryName.equals(candidate.suggestedCategory, ignoreCase = true)
    var rememberRule by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val supportsDestination = selectedKind in setOf(
        SmsDetectedKind.ACCOUNT_TRANSFER,
        SmsDetectedKind.CREDIT_CARD_PAYMENT,
        SmsDetectedKind.CASH_WITHDRAWAL
    )

    ArthaBottomSheet(
        title = "Review & Confirm Transaction",
        subtitle = buildString {
            append("Detected via ${candidate.paymentMethod}")
            if (!candidate.bankName.isNullOrBlank()) append(" · ${candidate.bankName}")
            if (!candidate.maskedAccountDigits.isNullOrBlank()) append(" XX${candidate.maskedAccountDigits}")
            append(" · ${candidate.confidenceScore}% confidence")
        },
        onDismiss = onDismiss
    ) {
        if (lifecycle == SmsTxLifecycleStatus.FAILED || lifecycle == SmsTxLifecycleStatus.REVERSED) {
            ArthaBanner(
                icon = Icons.Rounded.Warning,
                text = "This SMS indicates a ${lifecycle.label.lowercase()} transaction. Approving marks it reviewed without changing any account balance.",
                tint = financeColors.warning
            )
        } else if (selectedAccount == null) {
            ArthaBanner(
                icon = Icons.Rounded.Warning,
                text = if (!candidate.maskedAccountDigits.isNullOrBlank()) {
                    "Account XX${candidate.maskedAccountDigits} isn't linked yet. Select an account below or keep unlinked."
                } else {
                    "Account wasn't identified in this SMS. Select the account below to keep balances accurate."
                },
                tint = financeColors.warning
            )
        }

        if (candidate.categoryReason.isNotBlank()) {
            ArthaBanner(
                icon = Icons.Rounded.AutoAwesome,
                text = "Why ${candidate.suggestedCategory}: ${candidate.categoryReason}",
                tint = MaterialTheme.colorScheme.primary
            )
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it; errorMsg = null },
            label = { Text("Amount (₹) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_sms_amount_input")
        )

        Text("Transaction Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = SmsDetectedKind.entries,
            selected = selectedKind,
            labelOf = { it.label },
            onSelect = { newKind ->
                selectedKind = newKind
                linkedLoan = null
                linkedAsset = null
                linkedRepaymentLending = null
                linkedBorrowerForLending = null
                linkedRefundTx = null
                val group = when (newKind) {
                    SmsDetectedKind.INCOME, SmsDetectedKind.REFUND -> CategoryGroupType.INCOME.name
                    SmsDetectedKind.EXPENSE -> CategoryGroupType.EXPENSE.name
                    else -> CategoryGroupType.FINANCIAL_ACTIVITY.name
                }
                val matching = categories.filter { !it.archived && it.groupType == group }
                if (matching.none { it.name.equals(selectedCategoryName, ignoreCase = true) } && matching.isNotEmpty()) {
                    selectedCategoryName = matching.first().name
                    selectedSubcategory = null
                }
            }
        )

        OutlinedTextField(
            value = merchant,
            onValueChange = { merchant = it },
            label = { Text("Merchant / Payee / Counterparty") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_sms_merchant_input")
        )

        Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = activeCatsForKind.map { it.name }.let { names ->
                if (selectedCategoryName in names) names else listOf(selectedCategoryName) + names
            },
            selected = selectedCategoryName,
            labelOf = { it },
            onSelect = { chosen ->
                selectedCategoryName = chosen
                selectedSubcategory = null
                if (!chosen.equals(candidate.suggestedCategory, ignoreCase = true)) {
                    rememberRule = true
                }
            }
        )

        val subs = selectedCategoryObj?.subcategories.orEmpty()
        if (subs.isNotEmpty()) {
            Text("Subcategory (Optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf<String?>(null) + subs,
                selected = selectedSubcategory,
                labelOf = { it ?: "None" },
                onSelect = { selectedSubcategory = it }
            )
        }

        if (merchant.trim().length >= 2) {
            ArthaHairlineDivider(insetStart = 0.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Always categorize \"${merchant.trim().take(24)}\" as \"$selectedCategoryName\"",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (rememberRule) "Creates a rule for all future matching transactions"
                        else if (categoryChanged) "Applies to this transaction only"
                        else "Turn on to auto-categorize future alerts from this merchant",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = rememberRule,
                    onCheckedChange = { rememberRule = it },
                    modifier = Modifier.testTag("edit_sms_remember_rule_switch")
                )
            }
            ArthaHairlineDivider(insetStart = 0.dp)
        }

        if (eligibleAccounts.isNotEmpty()) {
            Text(
                text = if (selectedKind.isDebit) "Account (Debited)" else "Account (Credited)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalChipPicker(
                items = listOf<FinancialAccount?>(null) + eligibleAccounts,
                selected = selectedAccount,
                labelOf = { acc ->
                    if (acc == null) "Unlinked (Don't update balance)"
                    else if (!acc.maskedAccountNumber.isNullOrBlank()) "${acc.name} (${acc.maskedAccountNumber})"
                    else acc.name
                },
                onSelect = { selectedAccount = it }
            )

            if (supportsDestination) {
                Text(
                    text = "Transferred to Account (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalChipPicker(
                    items = listOf<FinancialAccount?>(null) + eligibleAccounts.filter { it.id != selectedAccount?.id },
                    selected = destinationAccount,
                    labelOf = { it?.name ?: "None" },
                    onSelect = { destinationAccount = it }
                )
            }
        }

        // Contextual plain-language relationship linking
        if ((selectedKind == SmsDetectedKind.LOAN_EMI || selectedKind == SmsDetectedKind.LOAN_DISBURSEMENT) && activeLoans.isNotEmpty()) {
            Text(
                text = if (selectedKind == SmsDetectedKind.LOAN_EMI) "Count this toward a Loan EMI? (Optional)" else "Link to a Loan? (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalChipPicker(
                items = listOf<LoanValuation?>(null) + activeLoans,
                selected = linkedLoan,
                labelOf = { lv ->
                    if (lv == null) "Not linked"
                    else "${lv.loan.loanName} (${IndianCurrencyFormatter.formatPaise(lv.principalOutstandingPaise)} left)"
                },
                onSelect = { linkedLoan = it }
            )
        }

        if (selectedKind == SmsDetectedKind.INVESTMENT && investmentAssets.isNotEmpty()) {
            Text(
                text = "Add to an Investment or Asset? (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalChipPicker(
                items = listOf<FinancialAccount?>(null) + investmentAssets,
                selected = linkedAsset,
                labelOf = { it?.name ?: "Not linked" },
                onSelect = { linkedAsset = it }
            )
        }

        if (selectedKind == SmsDetectedKind.INCOME && activeLendings.isNotEmpty()) {
            Text(
                text = "Is this money someone paid you back? (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalChipPicker(
                items = listOf<LendingValuation?>(null) + activeLendings,
                selected = linkedRepaymentLending,
                labelOf = { lv ->
                    if (lv == null) "Regular income (Not a repayment)"
                    else "${lv.record.borrowerName} (${IndianCurrencyFormatter.formatPaise(lv.totalOutstandingPaise)} owed)"
                },
                onSelect = { linkedRepaymentLending = it }
            )
        }

        if ((selectedKind == SmsDetectedKind.EXPENSE || selectedKind == SmsDetectedKind.ACCOUNT_TRANSFER) && borrowers.isNotEmpty()) {
            Text(
                text = "Is this money you lent to someone? (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalChipPicker(
                items = listOf<BorrowerProfile?>(null) + borrowers,
                selected = linkedBorrowerForLending,
                labelOf = { it?.name ?: "Not lending" },
                onSelect = { picked ->
                    linkedBorrowerForLending = picked
                    if (picked != null && merchant.isBlank()) {
                        merchant = picked.name
                    }
                }
            )
        }

        if (selectedKind == SmsDetectedKind.REFUND && recentExpenses.isNotEmpty()) {
            Text(
                text = "Which purchase was refunded? (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalChipPicker(
                items = listOf<LedgerTransaction?>(null) + recentExpenses,
                selected = linkedRefundTx,
                labelOf = { tx ->
                    if (tx == null) "General refund"
                    else "${tx.relatedEntityName?.takeIf { it.isNotBlank() } ?: tx.category} · ${IndianCurrencyFormatter.formatPaise(tx.amountPaise)} (${FinanceDateUtils.formatDate(tx.dateMillis)})"
                },
                onSelect = { linkedRefundTx = it }
            )
        }

        DatePickerField("Transaction Date", dateMillis, { dateMillis = it })

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description / Notes") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        if (!candidate.redactedEvidence.isNullOrBlank()) {
            Text(
                text = "Redacted SMS preview: ${candidate.redactedEvidence}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = {
                    val paise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                    if (paise == null || paise <= 0L) {
                        errorMsg = "Enter a valid positive amount."
                        return@Button
                    }
                    onApprove(
                        paise,
                        selectedKind,
                        selectedCategoryName,
                        selectedSubcategory,
                        merchant.trim().ifBlank { "Transaction" },
                        description.trim(),
                        dateMillis,
                        selectedAccount,
                        destinationAccount,
                        rememberRule,
                        linkedLoan?.loan?.id,
                        linkedAsset?.id,
                        linkedRepaymentLending?.record?.id,
                        linkedBorrowerForLending?.id,
                        linkedRefundTx?.id
                    )
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("edit_sms_confirm_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Transaction")
            }
        }
    }
}
