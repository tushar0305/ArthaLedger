package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.Link
import com.example.data.model.FinancialAccount
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.LendingValuation
import com.example.data.model.LoanValuation
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaAnimatedCurrency
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaListRow
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSearchBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyDisplayHero
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.theme.MoneyTitleMedium
import com.example.ui.viewmodel.FinanceUiState

private enum class LedgerSortMode(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    HIGHEST_AMOUNT("Highest")
}

@Composable
fun TransactionsScreen(
    uiState: FinanceUiState,
    onDeleteTransaction: (LedgerTransaction) -> Unit,
    onLinkAsRefund: (refundTx: LedgerTransaction, originalExpense: LedgerTransaction) -> Unit = { _, _ -> }
) {
    val financeColors = LocalFinanceColors.current
    var search by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<LedgerTxType?>(null) }
    var sortMode by remember { mutableStateOf(LedgerSortMode.NEWEST) }
    var activeTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var confirmDeleteTx by remember { mutableStateOf<LedgerTransaction?>(null) }

    val accountLookup = remember(uiState.accounts) {
        uiState.accounts.associateBy { it.id }
    }

    val filtered = remember(uiState.ledger, search, selectedType, sortMode) {
        val base = uiState.ledger.filter { tx ->
            val typeOk = selectedType == null || LedgerTxType.fromRaw(tx.txType) == selectedType
            val q = search.trim()
            val queryOk = q.isEmpty() ||
                tx.category.contains(q, ignoreCase = true) ||
                (tx.relatedEntityName?.contains(q, ignoreCase = true) == true) ||
                (tx.notes?.contains(q, ignoreCase = true) == true) ||
                (tx.referenceId?.contains(q, ignoreCase = true) == true) ||
                LedgerTxType.fromRaw(tx.txType).label.contains(q, ignoreCase = true)
            typeOk && queryOk
        }
        when (sortMode) {
            LedgerSortMode.NEWEST -> base.sortedByDescending { it.dateMillis }
            LedgerSortMode.OLDEST -> base.sortedBy { it.dateMillis }
            LedgerSortMode.HIGHEST_AMOUNT -> base.sortedByDescending { it.amountPaise }
        }
    }

    val groupedByDate = remember(filtered, sortMode) {
        if (sortMode == LedgerSortMode.HIGHEST_AMOUNT) {
            emptyList()
        } else {
            filtered.groupBy { FinanceDateUtils.formatDate(it.dateMillis) }.entries.toList()
        }
    }

    val totalInflow = remember(filtered) {
        filtered.filter { LedgerTxType.fromRaw(it.txType).isInflow && LedgerTxType.fromRaw(it.txType) != LedgerTxType.ACCOUNT_TRANSFER }
            .sumOf { it.amountPaise }
    }
    val totalOutflow = remember(filtered) {
        filtered.filter { !LedgerTxType.fromRaw(it.txType).isInflow && LedgerTxType.fromRaw(it.txType) != LedgerTxType.ACCOUNT_TRANSFER }
            .sumOf { it.amountPaise }
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("transactions_screen_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary strip
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Inflows",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ArthaAnimatedCurrency(
                                    amountPaise = totalInflow,
                                    style = MoneyTitleMedium,
                                    color = financeColors.positive
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Outflows",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ArthaAnimatedCurrency(
                                    amountPaise = totalOutflow,
                                    style = MoneyTitleMedium,
                                    color = financeColors.negative
                                )
                            }
                        }
                        ArthaHairlineDivider(insetStart = 0.dp)
                        Text(
                            text = "${filtered.size} ledger entries · Internal transfers excluded from flow totals",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Search & Filter Controls
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ArthaSearchBar(
                        query = search,
                        onQueryChange = { search = it },
                        placeholder = "Search person, category, notes, UTR…",
                        modifier = Modifier.testTag("transactions_search_input")
                    )
                    HorizontalChipPicker(
                        items = listOf<LedgerTxType?>(null) + LedgerTxType.entries,
                        selected = selectedType,
                        labelOf = { it?.label ?: "All Types" },
                        onSelect = { selectedType = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "SORT BY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        HorizontalChipPicker(
                            items = LedgerSortMode.entries,
                            selected = sortMode,
                            labelOf = { it.label },
                            onSelect = { sortMode = it },
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyFinanceState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "No Ledger Entries Found",
                        description = "Every lending disbursement, repayment, loan EMI, income, expense, and transfer automatically appears here."
                    )
                }
            } else if (sortMode == LedgerSortMode.HIGHEST_AMOUNT) {
                item {
                    ArthaSectionLabel(title = "Largest Entries (${filtered.size})")
                }
                item(key = "highest_group") {
                    ArthaGroupedSurface {
                        filtered.forEachIndexed { index, tx ->
                            LedgerEntryInsetRow(
                                tx = tx,
                                accountLookup = accountLookup,
                                showDate = true,
                                onClick = { activeTx = tx }
                            )
                            if (index < filtered.lastIndex) {
                                ArthaHairlineDivider(insetStart = 64.dp)
                            }
                        }
                    }
                }
            } else {
                groupedByDate.forEach { (dateLabel, entries) ->
                    item(key = "header_$dateLabel") {
                        ArthaSectionLabel(title = dateLabel)
                    }
                    item(key = "group_$dateLabel") {
                        ArthaGroupedSurface {
                            entries.forEachIndexed { index, tx ->
                                LedgerEntryInsetRow(
                                    tx = tx,
                                    accountLookup = accountLookup,
                                    showDate = false,
                                    onClick = { activeTx = tx }
                                )
                                if (index < entries.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 64.dp)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }

    activeTx?.let { tx ->
        TransactionDetailSheet(
            tx = tx,
            accountLookup = accountLookup,
            allLedger = uiState.ledger,
            loans = uiState.loanValuations,
            lendings = uiState.lendingValuations,
            onDismiss = { activeTx = null },
            onRequestDelete = {
                activeTx = null
                confirmDeleteTx = tx
            },
            onLinkAsRefund = { originalExpense ->
                onLinkAsRefund(tx, originalExpense)
                activeTx = null
            }
        )
    }

    confirmDeleteTx?.let { tx ->
        DestructiveConfirmDialog(
            title = "Delete Ledger Transaction?",
            message = "This removes the ${LedgerTxType.fromRaw(tx.txType).label} entry (${IndianCurrencyFormatter.formatPaise(tx.amountPaise)}) and reverses its balance effect on any linked account.",
            confirmLabel = "Delete Entry",
            onConfirm = {
                onDeleteTransaction(tx)
                confirmDeleteTx = null
            },
            onDismiss = { confirmDeleteTx = null }
        )
    }
}

@Composable
private fun LedgerEntryInsetRow(
    tx: LedgerTransaction,
    accountLookup: Map<String, FinancialAccount>,
    showDate: Boolean,
    onClick: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val txType = LedgerTxType.fromRaw(tx.txType)
    val isTransfer = txType == LedgerTxType.ACCOUNT_TRANSFER
    val accentColor = when {
        isTransfer -> MaterialTheme.colorScheme.primary
        txType.isInflow -> financeColors.positive
        else -> financeColors.negative
    }
    val icon = when {
        isTransfer -> Icons.Rounded.SwapHoriz
        txType.isInflow -> Icons.AutoMirrored.Rounded.CallReceived
        else -> Icons.AutoMirrored.Rounded.CallMade
    }
    val sign = when {
        isTransfer -> "⇄ "
        txType.isInflow -> "+"
        else -> "-"
    }
    val accountLabel = tx.accountId?.let { accountLookup[it]?.name }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("ledger_tx_${tx.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.11f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = tx.relatedEntityName?.takeIf { it.isNotBlank() } ?: tx.category,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(txType.label)
                    if (showDate) {
                        append(" · ")
                        append(FinanceDateUtils.formatDate(tx.dateMillis))
                    }
                    if (!accountLabel.isNullOrBlank()) {
                        append(" · ")
                        append(accountLabel)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (tx.principalPortionPaise > 0L || tx.interestPortionPaise > 0L) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (tx.principalPortionPaise > 0L) {
                        Text(
                            text = "P: ${IndianCurrencyFormatter.formatCompactPaise(tx.principalPortionPaise)}",
                            style = MoneyLabelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (tx.interestPortionPaise > 0L) {
                        Text(
                            text = "I: ${IndianCurrencyFormatter.formatCompactPaise(tx.interestPortionPaise)}",
                            style = MoneyLabelSmall,
                            color = financeColors.goldAccent
                        )
                    }
                }
            }
        }

        Text(
            text = "$sign${IndianCurrencyFormatter.formatPaise(tx.amountPaise)}",
            style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = accentColor
        )
    }
}

@Composable
fun TransactionDetailSheet(
    tx: LedgerTransaction,
    accountLookup: Map<String, FinancialAccount>,
    allLedger: List<LedgerTransaction> = emptyList(),
    loans: List<LoanValuation> = emptyList(),
    lendings: List<LendingValuation> = emptyList(),
    onDismiss: () -> Unit,
    onRequestDelete: () -> Unit,
    onLinkAsRefund: ((LedgerTransaction) -> Unit)? = null
) {
    val financeColors = LocalFinanceColors.current
    val txType = LedgerTxType.fromRaw(tx.txType)
    val isTransfer = txType == LedgerTxType.ACCOUNT_TRANSFER
    val accentColor = when {
        isTransfer -> MaterialTheme.colorScheme.primary
        txType.isInflow -> financeColors.positive
        else -> financeColors.negative
    }
    val canDelete = txType == LedgerTxType.INCOME_RECEIVED ||
        txType == LedgerTxType.EXPENSE_PAID ||
        txType == LedgerTxType.ACCOUNT_TRANSFER ||
        txType == LedgerTxType.ADJUSTMENT ||
        txType == LedgerTxType.FEES_AND_CHARGES

    val connectedLabel = remember(tx.relatedEntityId, loans, lendings, accountLookup, allLedger) {
        val relId = tx.relatedEntityId?.takeIf { it.isNotBlank() } ?: return@remember null
        loans.firstOrNull { it.loan.id == relId }?.let { return@remember "Loan · ${it.loan.loanName}" }
        lendings.firstOrNull { it.record.id == relId }?.let { return@remember "Lending · ${it.record.borrowerName}" }
        accountLookup[relId]?.let { return@remember "Account · ${it.name}" }
        allLedger.firstOrNull { it.id == relId }?.let { orig ->
            val label = orig.relatedEntityName?.takeIf { it.isNotBlank() } ?: orig.category
            return@remember "Refund for $label (${IndianCurrencyFormatter.formatPaise(orig.amountPaise)})"
        }
        null
    }

    var showRefundPicker by remember { mutableStateOf(false) }
    val recentExpenses = remember(allLedger, tx.id, tx.relatedEntityName, tx.amountPaise) {
        allLedger
            .filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.EXPENSE_PAID && it.id != tx.id }
            .sortedWith(
                compareByDescending<LedgerTransaction> { it.amountPaise == tx.amountPaise }
                    .thenByDescending {
                        val merch = tx.relatedEntityName?.trim().orEmpty()
                        merch.isNotEmpty() && (
                            it.relatedEntityName?.contains(merch, ignoreCase = true) == true ||
                                it.notes?.contains(merch, ignoreCase = true) == true
                            )
                    }
                    .thenByDescending { it.dateMillis }
            )
            .take(12)
    }

    ArthaBottomSheet(
        title = "Transaction Details",
        subtitle = FinanceDateUtils.formatDate(tx.dateMillis),
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = IndianCurrencyFormatter.formatPaise(tx.amountPaise, showDecimals = true),
                style = MoneyDisplayHero,
                color = accentColor
            )
            StatusPill(
                label = txType.label,
                textColor = accentColor,
                containerColor = accentColor.copy(alpha = 0.12f)
            )
        }

        ArthaGroupedSurface(containerColor = financeColors.surfaceSubtle) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeyValueRow("Category", tx.category)
                tx.relatedEntityName?.takeIf { it.isNotBlank() }?.let {
                    KeyValueRow("Counterparty", it)
                }
                connectedLabel?.let {
                    KeyValueRow("Connected To", it, valueColor = MaterialTheme.colorScheme.primary, boldValue = true)
                }
                KeyValueRow("Payment Method", tx.paymentMethod)
                tx.accountId?.let { id ->
                    accountLookup[id]?.let { acc -> KeyValueRow("Source Account", acc.name) }
                }
                tx.toAccountId?.let { id ->
                    accountLookup[id]?.let { acc -> KeyValueRow("Destination Account", acc.name) }
                }
                if (tx.principalPortionPaise > 0L) {
                    KeyValueRow("Principal Portion", IndianCurrencyFormatter.formatPaise(tx.principalPortionPaise))
                }
                if (tx.interestPortionPaise > 0L) {
                    KeyValueRow("Interest Portion", IndianCurrencyFormatter.formatPaise(tx.interestPortionPaise), valueColor = financeColors.goldAccent)
                }
                tx.referenceId?.takeIf { it.isNotBlank() }?.let {
                    KeyValueRow("Reference / UTR", it)
                }
                if (tx.recurring) {
                    KeyValueRow("Recurring", "Monthly on day ${tx.recurringDay.coerceAtLeast(1L)}")
                }
            }
        }

        tx.notes?.takeIf { it.isNotBlank() }?.let { note ->
            ArthaGroupedSurface(containerColor = financeColors.surfaceSubtle) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Notes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        tx.attachmentUri?.takeIf { it.isNotBlank() }?.let { uri ->
            Text("Receipt Attachment", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AsyncImage(
                model = uri,
                contentDescription = "Transaction receipt attachment",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        }

        if (txType == LedgerTxType.INCOME_RECEIVED &&
            tx.relatedEntityId.isNullOrBlank() &&
            onLinkAsRefund != null &&
            recentExpenses.isNotEmpty()
        ) {
            OutlinedButton(
                onClick = { showRefundPicker = !showRefundPicker },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("link_refund_toggle_button")
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (showRefundPicker) "Hide Earlier Purchases" else "Link as refund for an earlier purchase?")
            }
            AnimatedVisibility(visible = showRefundPicker) {
                ArthaGroupedSurface(containerColor = financeColors.surfaceSubtle) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Select the purchase this refund belongs to:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                        ArthaHairlineDivider(insetStart = 0.dp)
                        recentExpenses.forEachIndexed { idx, expense ->
                            val title = expense.relatedEntityName?.takeIf { it.isNotBlank() } ?: expense.category
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onLinkAsRefund(expense) }
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${expense.category} · ${FinanceDateUtils.formatDate(expense.dateMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = IndianCurrencyFormatter.formatPaise(expense.amountPaise),
                                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = financeColors.negative
                                )
                            }
                            if (idx < recentExpenses.lastIndex) {
                                ArthaHairlineDivider(insetStart = 14.dp)
                            }
                        }
                    }
                }
            }
        }

        if (canDelete) {
            OutlinedButton(
                onClick = onRequestDelete,
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("delete_transaction_button")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Delete Entry & Reconcile Account")
            }
        } else {
            ArthaBanner(
                icon = Icons.Rounded.Info,
                text = "Linked lending and loan EMI ledger entries are protected to preserve amortization and accrual integrity.",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun GlobalSearchDialog(
    uiState: FinanceUiState,
    onQueryChange: (String) -> Unit,
    onSelectBorrower: (String) -> Unit,
    onSelectLoan: (String) -> Unit,
    onSelectAccounts: () -> Unit,
    onDismiss: () -> Unit,
    onSelectObligations: () -> Unit = {},
    onSelectDocuments: () -> Unit = {},
    onSelectReports: () -> Unit = {},
    semanticSearchParsing: Boolean = false,
    semanticSearchNote: String? = null,
    onRunSemanticSearch: (String) -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val results = uiState.searchResults

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = financeColors.surfaceSubtle,
                        border = BorderStroke(0.5.dp, financeColors.hairline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (uiState.searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search borrower, loan, bill, or ask…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = onQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("global_search_input")
                                )
                            }
                            if (uiState.searchQuery.trim().length >= 4) {
                                IconButton(
                                    onClick = { onRunSemanticSearch(uiState.searchQuery) },
                                    enabled = !semanticSearchParsing,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("semantic_search_ai_button")
                                ) {
                                    if (semanticSearchParsing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Psychology,
                                            contentDescription = "Understand query with AI",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onQueryChange("") },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    TextButton(
                        onClick = {
                            onQueryChange("")
                            onDismiss()
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge)
                    }
                }

                val hint = semanticSearchNote ?: results.semanticHint
                if (!hint.isNullOrBlank()) {
                    ArthaBanner(
                        icon = Icons.Rounded.Psychology,
                        text = hint,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (uiState.searchQuery.isBlank()) {
                        item {
                            EmptyFinanceState(
                                icon = Icons.Rounded.Search,
                                title = "Search Artha Ledger",
                                description = "Jump directly to any borrower, loan, account, bill, document, report, or ledger entry."
                            )
                        }
                    } else if (results.isEmpty) {
                        item {
                            EmptyFinanceState(
                                icon = Icons.Rounded.SwapVert,
                                title = "No Matches Found",
                                description = "Try searching by borrower name, lender, category, note keyword, or UTR reference."
                            )
                        }
                    } else {
                        if (results.borrowers.isNotEmpty()) {
                            item { ArthaSectionLabel("Borrowers (${results.borrowers.size})") }
                            item {
                                ArthaGroupedSurface {
                                    results.borrowers.forEachIndexed { idx, b ->
                                        ArthaListRow(
                                            title = b.borrower.name,
                                            subtitle = b.overallStatus.label,
                                            leadingIcon = Icons.Rounded.People,
                                            leadingTint = financeColors.positive,
                                            showChevron = true,
                                            trailingContent = {
                                                Text(
                                                    IndianCurrencyFormatter.formatPaise(b.totalOutstandingPaise),
                                                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = financeColors.positive
                                                )
                                            },
                                            onClick = {
                                                onSelectBorrower(b.borrower.id)
                                                onDismiss()
                                            }
                                        )
                                        if (idx < results.borrowers.lastIndex) ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }

                        if (results.loans.isNotEmpty()) {
                            item { ArthaSectionLabel("Loans (${results.loans.size})") }
                            item {
                                ArthaGroupedSurface {
                                    results.loans.forEachIndexed { idx, l ->
                                        ArthaListRow(
                                            title = l.loan.loanName,
                                            subtitle = l.loan.lenderName,
                                            leadingIcon = Icons.Rounded.CreditScore,
                                            leadingTint = financeColors.negative,
                                            showChevron = true,
                                            trailingContent = {
                                                Text(
                                                    IndianCurrencyFormatter.formatPaise(l.principalOutstandingPaise),
                                                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = financeColors.negative
                                                )
                                            },
                                            onClick = {
                                                onSelectLoan(l.loan.id)
                                                onDismiss()
                                            }
                                        )
                                        if (idx < results.loans.lastIndex) ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }

                        if (results.accounts.isNotEmpty()) {
                            item { ArthaSectionLabel("Accounts & Assets (${results.accounts.size})") }
                            item {
                                ArthaGroupedSurface {
                                    results.accounts.forEachIndexed { idx, acc ->
                                        ArthaListRow(
                                            title = acc.name,
                                            subtitle = acc.maskedAccountNumber ?: acc.accountType,
                                            leadingIcon = Icons.Rounded.AccountBalance,
                                            leadingTint = MaterialTheme.colorScheme.primary,
                                            showChevron = true,
                                            trailingContent = {
                                                Text(
                                                    IndianCurrencyFormatter.formatPaise(acc.currentBalancePaise),
                                                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                )
                                            },
                                            onClick = {
                                                onSelectAccounts()
                                                onDismiss()
                                            }
                                        )
                                        if (idx < results.accounts.lastIndex) ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }

                        if (results.obligations.isNotEmpty()) {
                            item { ArthaSectionLabel("Bills & Obligations (${results.obligations.size})") }
                            item {
                                ArthaGroupedSurface {
                                    results.obligations.forEachIndexed { idx, ob ->
                                        ArthaListRow(
                                            title = ob.name,
                                            subtitle = "Due ${FinanceDateUtils.formatDate(ob.dueDateMillis)}",
                                            leadingIcon = Icons.Rounded.EventNote,
                                            leadingTint = financeColors.warning,
                                            showChevron = true,
                                            trailingContent = {
                                                Text(
                                                    IndianCurrencyFormatter.formatPaise(ob.amountPaise),
                                                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                                )
                                            },
                                            onClick = {
                                                onSelectObligations()
                                                onDismiss()
                                            }
                                        )
                                        if (idx < results.obligations.lastIndex) ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }

                        if (results.documents.isNotEmpty()) {
                            item { ArthaSectionLabel("Documents (${results.documents.size})") }
                            item {
                                ArthaGroupedSurface {
                                    results.documents.forEachIndexed { idx, doc ->
                                        ArthaListRow(
                                            title = doc.title,
                                            subtitle = doc.extractedCounterparty ?: doc.docType,
                                            leadingIcon = Icons.Rounded.Description,
                                            leadingTint = MaterialTheme.colorScheme.primary,
                                            showChevron = true,
                                            trailingContent = if (doc.extractedAmountPaise > 0L) {
                                                {
                                                    Text(
                                                        IndianCurrencyFormatter.formatPaise(doc.extractedAmountPaise),
                                                        style = MoneyBodyMedium
                                                    )
                                                }
                                            } else null,
                                            onClick = {
                                                onSelectDocuments()
                                                onDismiss()
                                            }
                                        )
                                        if (idx < results.documents.lastIndex) ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }

                        if (results.matchingReports.isNotEmpty()) {
                            item { ArthaSectionLabel("Reports (${results.matchingReports.size})") }
                            item {
                                ArthaGroupedSurface {
                                    results.matchingReports.forEachIndexed { idx, rep ->
                                        ArthaListRow(
                                            title = rep.title,
                                            subtitle = rep.subtitle,
                                            leadingIcon = Icons.Rounded.Assessment,
                                            leadingTint = MaterialTheme.colorScheme.primary,
                                            showChevron = true,
                                            onClick = {
                                                onSelectReports()
                                                onDismiss()
                                            }
                                        )
                                        if (idx < results.matchingReports.lastIndex) ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }

                        if (results.transactions.isNotEmpty()) {
                            item { ArthaSectionLabel("Transactions (${results.transactions.size})") }
                            item {
                                ArthaGroupedSurface {
                                    results.transactions.forEachIndexed { idx, tx ->
                                        val t = LedgerTxType.fromRaw(tx.txType)
                                        val tint = if (t.isInflow) financeColors.positive else financeColors.negative
                                        ArthaListRow(
                                            title = tx.relatedEntityName?.takeIf { it.isNotBlank() } ?: tx.category,
                                            subtitle = "${t.label} · ${FinanceDateUtils.formatDate(tx.dateMillis)}",
                                            leadingIcon = if (t.isInflow) Icons.AutoMirrored.Rounded.CallReceived else Icons.AutoMirrored.Rounded.CallMade,
                                            leadingTint = tint,
                                            trailingContent = {
                                                Text(
                                                    IndianCurrencyFormatter.formatPaise(tx.amountPaise),
                                                    style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = tint
                                                )
                                            }
                                        )
                                        if (idx < results.transactions.lastIndex) ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
