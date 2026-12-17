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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.DetectedRecurringPayment
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialObligation
import com.example.data.model.ObligationCategory
import com.example.data.model.ObligationFrequency
import com.example.data.model.ObligationStatus
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.FinancialIntelligenceEngine
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.DatePickerField
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.viewmodel.FinanceUiState

private enum class ObligationFilter(val label: String) {
    UPCOMING("Upcoming & Due"),
    OVERDUE("Overdue"),
    PAID("Paid / Closed"),
    ALL("All")
}

@Composable
fun ObligationsScreen(
    uiState: FinanceUiState,
    onAddObligation: (
        name: String,
        category: ObligationCategory,
        amountPaise: Long,
        estimatedAmount: Boolean,
        dueDateMillis: Long,
        frequency: ObligationFrequency,
        paymentAccountId: String?,
        leadDays: Long,
        notes: String?
    ) -> Unit,
    onConfirmObligationPaid: (
        obligation: FinancialObligation,
        paidAmountPaise: Long,
        paidDateMillis: Long,
        accountId: String?,
        notes: String?
    ) -> Unit,
    onUpdateObligationStatus: (String, ObligationStatus) -> Unit,
    onDeleteObligation: (String) -> Unit,
    onConfirmRecurring: (DetectedRecurringPayment, String?) -> Unit,
    onDismissRecurring: (String) -> Unit,
    onOpenLoan: (String) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val now = System.currentTimeMillis()
    var filter by remember { mutableStateOf(ObligationFilter.UPCOMING) }
    var showAddSheet by remember { mutableStateOf(false) }
    var confirmPayTarget by remember { mutableStateOf<FinancialObligation?>(null) }
    var deleteTarget by remember { mutableStateOf<FinancialObligation?>(null) }

    val statusedObligations = remember(uiState.obligations) {
        uiState.obligations.map { it to FinancialIntelligenceEngine.effectiveObligationStatus(it, now) }
            .sortedBy { it.first.dueDateMillis }
    }
    val overdueCount = remember(statusedObligations) {
        statusedObligations.count { it.second == ObligationStatus.OVERDUE }
    }
    val filteredObligations = remember(statusedObligations, filter) {
        statusedObligations.filter { (_, st) ->
            when (filter) {
                ObligationFilter.UPCOMING -> st == ObligationStatus.UPCOMING || st == ObligationStatus.DUE_TODAY || st == ObligationStatus.OVERDUE
                ObligationFilter.OVERDUE -> st == ObligationStatus.OVERDUE
                ObligationFilter.PAID -> st == ObligationStatus.PAID || st == ObligationStatus.SKIPPED || st == ObligationStatus.CANCELLED
                ObligationFilter.ALL -> true
            }
        }
    }
    val activeLoans = remember(uiState.loanValuations) {
        uiState.loanValuations.filter { it.principalOutstandingPaise > 0L }
    }
    val defaultLiquidAccountId = remember(uiState.accounts) {
        uiState.accounts.firstOrNull { !it.manualAsset && !it.archived }?.id
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("obligations_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        label = "Bills Due (30d)",
                        value = IndianCurrencyFormatter.formatCompactPaise(uiState.metrics.upcomingObligations30dPaise),
                        subtitle = if (overdueCount > 0) "$overdueCount overdue" else "All on schedule",
                        icon = Icons.Rounded.EventNote,
                        accentColor = if (overdueCount > 0) financeColors.negative else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Monthly EMIs",
                        value = IndianCurrencyFormatter.formatCompactPaise(uiState.metrics.totalMonthlyEmiPaise),
                        subtitle = "${activeLoans.size} active loan${if (activeLoans.size == 1) "" else "s"}",
                        icon = Icons.Rounded.CreditScore,
                        accentColor = financeColors.goldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Button(
                    onClick = { showAddSheet = true },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("add_obligation_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add Bill, Card or Subscription")
                }
            }

            // Detected Recurring Expenses (calm grouped review)
            if (uiState.detectedRecurring.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(title = "Detected Recurring Expenses")
                        ArthaGroupedSurface {
                            uiState.detectedRecurring.forEachIndexed { idx, rec ->
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                            Column {
                                                Text(rec.title, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = "${rec.frequencyLabel} · ${rec.occurrenceCount} payments · Next ~${FinanceDateUtils.formatDayMonth(rec.nextExpectedDateMillis)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = IndianCurrencyFormatter.formatPaise(rec.estimatedAmountPaise),
                                            style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onConfirmRecurring(rec, defaultLiquidAccountId) },
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("confirm_recurring_${rec.id}")
                                        ) {
                                            Text("Track as Bill")
                                        }
                                        OutlinedButton(
                                            onClick = { onDismissRecurring(rec.id) },
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("dismiss_recurring_${rec.id}")
                                        ) {
                                            Text("Dismiss")
                                        }
                                    }
                                }
                                if (idx < uiState.detectedRecurring.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 16.dp)
                                }
                            }
                        }
                    }
                }
            }

            item {
                HorizontalChipPicker(
                    items = ObligationFilter.entries,
                    selected = filter,
                    labelOf = { it.label },
                    onSelect = { filter = it }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Scheduled Bills & Subscriptions")
                    if (filteredObligations.isEmpty()) {
                        EmptyFinanceState(
                            icon = Icons.Rounded.EventNote,
                            title = "No bills in this view",
                            description = "Add rent, utilities, credit cards, insurance premiums, or subscriptions so you never miss a due date.",
                            actionLabel = "Add Bill",
                            onAction = { showAddSheet = true }
                        )
                    } else {
                        ArthaGroupedSurface {
                            filteredObligations.forEachIndexed { idx, (ob, status) ->
                                ObligationRow(
                                    obligation = ob,
                                    effectiveStatus = status,
                                    accounts = uiState.accounts,
                                    onConfirmPaid = { confirmPayTarget = ob },
                                    onMarkSkipped = { onUpdateObligationStatus(ob.id, ObligationStatus.SKIPPED) },
                                    onDelete = { deleteTarget = ob }
                                )
                                if (idx < filteredObligations.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 16.dp)
                                }
                            }
                        }
                    }
                }
            }

            if (activeLoans.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArthaSectionLabel(title = "Active Loan EMIs")
                        ArthaGroupedSurface {
                            activeLoans.forEachIndexed { idx, lv ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) { onOpenLoan(lv.loan.id) }
                                        .defaultMinSize(minHeight = 60.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(lv.loan.loanName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${lv.loan.lenderName} · Next ${lv.nextEmiDateMillis?.let { FinanceDateUtils.formatDate(it) } ?: "N/A"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = IndianCurrencyFormatter.formatPaise(lv.currentEmiPaise),
                                            style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = financeColors.negative
                                        )
                                        if (lv.overdueCount > 0) {
                                            Text("${lv.overdueCount} overdue", style = MaterialTheme.typography.labelSmall, color = financeColors.negative)
                                        }
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (idx < activeLoans.lastIndex) {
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

    if (showAddSheet) {
        AddObligationSheet(
            accounts = uiState.accounts,
            onDismiss = { showAddSheet = false },
            onSubmit = { name, cat, amt, est, due, freq, accId, lead, notes ->
                onAddObligation(name, cat, amt, est, due, freq, accId, lead, notes)
                showAddSheet = false
            }
        )
    }

    confirmPayTarget?.let { ob ->
        ConfirmObligationPaidSheet(
            obligation = ob,
            accounts = uiState.accounts,
            onDismiss = { confirmPayTarget = null },
            onConfirm = { paidAmt, paidDate, accId, notes ->
                onConfirmObligationPaid(ob, paidAmt, paidDate, accId, notes)
                confirmPayTarget = null
            }
        )
    }

    deleteTarget?.let { ob ->
        DestructiveConfirmDialog(
            title = "Remove \"${ob.name}\"?",
            message = "This removes the scheduled obligation. Past confirmed payments in your ledger remain intact.",
            onConfirm = {
                onDeleteObligation(ob.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun ObligationRow(
    obligation: FinancialObligation,
    effectiveStatus: ObligationStatus,
    accounts: List<FinancialAccount>,
    onConfirmPaid: () -> Unit,
    onMarkSkipped: () -> Unit,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val (pillText, pillBg) = when (effectiveStatus) {
        ObligationStatus.OVERDUE -> financeColors.negative to financeColors.negativeContainer
        ObligationStatus.DUE_TODAY -> financeColors.warning to financeColors.warningContainer
        ObligationStatus.PAID -> financeColors.positive to financeColors.positiveContainer
        ObligationStatus.UPCOMING -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
        ObligationStatus.SKIPPED, ObligationStatus.CANCELLED ->
            MaterialTheme.colorScheme.onSurfaceVariant to financeColors.surfaceSubtle
    }
    val accName = obligation.paymentAccountId?.let { id -> accounts.firstOrNull { it.id == id }?.name }
    val freq = ObligationFrequency.fromRaw(obligation.frequency)
    val isActionable = effectiveStatus == ObligationStatus.UPCOMING ||
        effectiveStatus == ObligationStatus.DUE_TODAY ||
        effectiveStatus == ObligationStatus.OVERDUE

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("obligation_card_${obligation.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = obligation.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPill(label = effectiveStatus.label, textColor = pillText, containerColor = pillBg)
                }
                Text(
                    text = buildString {
                        append(ObligationCategory.fromRaw(obligation.category).label)
                        append(" · ")
                        append(freq.label)
                        if (accName != null) append(" · $accName")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Due ${FinanceDateUtils.formatDate(obligation.dueDateMillis)}" +
                        if (obligation.estimatedAmount) " · Est." else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (effectiveStatus == ObligationStatus.OVERDUE) financeColors.negative else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = IndianCurrencyFormatter.formatPaise(obligation.amountPaise),
                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (effectiveStatus == ObligationStatus.OVERDUE) financeColors.negative else MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete obligation",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (isActionable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onConfirmPaid,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("confirm_paid_${obligation.id}")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Confirm Paid")
                }
                TextButton(
                    onClick = onMarkSkipped,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Skip")
                }
            }
        }
    }
}

@Composable
private fun AddObligationSheet(
    accounts: List<FinancialAccount>,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        category: ObligationCategory,
        amountPaise: Long,
        estimatedAmount: Boolean,
        dueDateMillis: Long,
        frequency: ObligationFrequency,
        paymentAccountId: String?,
        leadDays: Long,
        notes: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ObligationCategory.CREDIT_CARD) }
    var amountText by remember { mutableStateOf("") }
    var estimatedAmount by remember { mutableStateOf(false) }
    var dueDate by remember { mutableStateOf(FinanceDateUtils.addDays(System.currentTimeMillis(), 7)) }
    var frequency by remember { mutableStateOf(ObligationFrequency.MONTHLY) }
    val liquidAccounts = accounts.filter { !it.manualAsset && !it.archived }
    var selectedAccount by remember { mutableStateOf<FinancialAccount?>(liquidAccounts.firstOrNull()) }
    var leadDays by remember { mutableStateOf(3L) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Add Bill or Subscription",
        subtitle = "Get reminders before rent, cards, insurance, or subscriptions are due.",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Bill / Subscription Name *") },
            shape = MaterialTheme.shapes.small,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("obligation_name_input")
        )
        HorizontalChipPicker(
            items = ObligationCategory.entries,
            selected = category,
            labelOf = { it.label },
            onSelect = { category = it }
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Amount (₹) *") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("obligation_amount_input")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Amount varies / estimated each cycle", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = estimatedAmount, onCheckedChange = { estimatedAmount = it })
        }
        DatePickerField("Next Due Date", dueDate, { dueDate = it })
        HorizontalChipPicker(
            items = ObligationFrequency.entries,
            selected = frequency,
            labelOf = { it.label },
            onSelect = { frequency = it }
        )
        if (liquidAccounts.isNotEmpty()) {
            Text("Payment Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf<FinancialAccount?>(null) + liquidAccounts,
                selected = selectedAccount,
                labelOf = { it?.name ?: "Unlinked" },
                onSelect = { selectedAccount = it }
            )
        }
        Text("Reminder Lead Time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = listOf(7L, 3L, 1L, 0L),
            selected = leadDays,
            labelOf = { if (it == 0L) "Due Day" else "${it}d before" },
            onSelect = { leadDays = it }
        )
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
                val paise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                if (name.isBlank() || paise == null || paise <= 0L) {
                    errorMsg = "Enter a name and positive amount."
                    return@Button
                }
                onSubmit(
                    name.trim(),
                    category,
                    paise,
                    estimatedAmount,
                    dueDate,
                    frequency,
                    selectedAccount?.id,
                    leadDays,
                    notes.trim().takeIf { it.isNotEmpty() }
                )
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_obligation_button")
        ) {
            Text("Save Bill")
        }
    }
}

@Composable
private fun ConfirmObligationPaidSheet(
    obligation: FinancialObligation,
    accounts: List<FinancialAccount>,
    onDismiss: () -> Unit,
    onConfirm: (paidAmountPaise: Long, paidDateMillis: Long, accountId: String?, notes: String?) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val liquidAccounts = accounts.filter { !it.manualAsset && !it.archived }
    var amountText by remember { mutableStateOf((obligation.amountPaise / 100.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else "%.2f".format(it) }) }
    var paidDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var selectedAccount by remember {
        mutableStateOf(
            liquidAccounts.firstOrNull { it.id == obligation.paymentAccountId } ?: liquidAccounts.firstOrNull()
        )
    }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Confirm Payment",
        subtitle = obligation.name,
        onDismiss = onDismiss
    ) {
        ArthaBanner(
            icon = Icons.Rounded.Info,
            text = "Logs an expense, debits the selected account, and advances recurring due dates.",
            tint = financeColors.warning,
            containerColor = financeColors.warningContainer
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Actual Amount Paid (₹) *") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_pay_amount_input")
        )
        DatePickerField("Payment Date", paidDate, { paidDate = it })
        if (liquidAccounts.isNotEmpty()) {
            Text("Debit From Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf<FinancialAccount?>(null) + liquidAccounts,
                selected = selectedAccount,
                labelOf = { it?.name ?: "Do not adjust account" },
                onSelect = { selectedAccount = it }
            )
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Reference / Notes (Optional)") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                val paise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                if (paise == null || paise <= 0L) {
                    errorMsg = "Enter a valid positive amount."
                    return@Button
                }
                onConfirm(paise, paidDate, selectedAccount?.id, notes.trim().takeIf { it.isNotEmpty() })
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_confirm_paid_button")
        ) {
            Text("Confirm & Log Payment")
        }
    }
}
