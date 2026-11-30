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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.AssetInvestmentSummary
import com.example.data.model.FinancialAccount
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun AccountsAssetsScreen(
    uiState: FinanceUiState,
    onAddAccount: () -> Unit,
    onTransfer: () -> Unit,
    onUpdateValuation: (accountId: String, newBalancePaise: Long, dateMillis: Long, notes: String?) -> Unit,
    onOpenCapitalFlow: () -> Unit = {}
) {
    val financeColors = LocalFinanceColors.current
    val m = uiState.metrics
    val activeAccounts = remember(uiState.accounts) { uiState.accounts.filter { !it.archived } }
    val liquidAccounts = remember(activeAccounts) { activeAccounts.filter { !it.manualAsset } }
    val manualAssets = remember(activeAccounts) { activeAccounts.filter { it.manualAsset } }
    val assetSummaryById = remember(uiState.capitalFlowSummary.assetSummaries) {
        uiState.capitalFlowSummary.assetSummaries.associateBy { it.account.id }
    }
    var editingAccount by remember { mutableStateOf<FinancialAccount?>(null) }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("accounts_assets_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        label = "Cash & Banks",
                        value = IndianCurrencyFormatter.formatCompactPaise(m.totalLiquidityPaise),
                        subtitle = "${liquidAccounts.size} active",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = financeColors.positive,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Manual Assets",
                        value = IndianCurrencyFormatter.formatCompactPaise(m.totalManualAssetsPaise),
                        subtitle = "Gold, FD, Investments",
                        icon = Icons.Rounded.Diamond,
                        accentColor = financeColors.goldAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAddAccount,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("accounts_add_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Holding")
                    }
                    OutlinedButton(
                        onClick = onTransfer,
                        enabled = activeAccounts.size >= 2,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("accounts_transfer_button")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Transfer")
                    }
                }
            }

            if (activeAccounts.isEmpty()) {
                item {
                    EmptyFinanceState(
                        icon = Icons.Rounded.AccountBalance,
                        title = "No accounts or assets",
                        description = "Add cash in hand, bank accounts, FDs, gold, or investments to track live liquidity and net worth.",
                        actionLabel = "Add First Account",
                        onAction = onAddAccount
                    )
                }
            } else {
                if (liquidAccounts.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArthaSectionLabel(title = "Cash & Bank Accounts")
                            ArthaGroupedSurface {
                                liquidAccounts.forEachIndexed { idx, acc ->
                                    AccountHoldingRow(account = acc, onEditValuation = { editingAccount = acc })
                                    if (idx < liquidAccounts.lastIndex) {
                                        ArthaHairlineDivider(insetStart = 64.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (manualAssets.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArthaSectionLabel(
                                title = "Investments & Manual Assets",
                                actionLabel = "Capital Flow",
                                onAction = onOpenCapitalFlow
                            )
                            ArthaGroupedSurface {
                                manualAssets.forEachIndexed { idx, acc ->
                                    AccountHoldingRow(
                                        account = acc,
                                        investmentSummary = assetSummaryById[acc.id],
                                        onEditValuation = { editingAccount = acc }
                                    )
                                    if (idx < manualAssets.lastIndex) {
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

    editingAccount?.let { acc ->
        UpdateValuationSheet(
            account = acc,
            onDismiss = { editingAccount = null },
            onSubmit = { newPaise, dateMillis, notes ->
                onUpdateValuation(acc.id, newPaise, dateMillis, notes)
                editingAccount = null
            }
        )
    }
}

@Composable
private fun AccountHoldingRow(
    account: FinancialAccount,
    investmentSummary: AssetInvestmentSummary? = null,
    onEditValuation: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val type = AccountType.fromRaw(account.accountType)
    val icon = if (account.manualAsset) Icons.Rounded.Diamond else Icons.Rounded.AccountBalanceWallet
    val tint = if (account.manualAsset) financeColors.goldAccent else MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onEditValuation)
            .defaultMinSize(minHeight = 68.dp)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.11f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                StatusPill(
                    label = type.label,
                    textColor = tint,
                    containerColor = tint.copy(alpha = 0.11f)
                )
            }
            val meta = buildList {
                account.maskedAccountNumber?.takeIf { it.isNotBlank() }?.let { add("A/C $it") }
                account.fundingSourceLabel?.takeIf { it.isNotBlank() }?.let { add("From $it") }
                if (investmentSummary != null && investmentSummary.totalInvestedCapitalPaise > 0L) {
                    add("Cost ${IndianCurrencyFormatter.formatCompactPaise(investmentSummary.totalInvestedCapitalPaise)}")
                } else if (account.valuationDateMillis > 0L) {
                    add("Updated ${FinanceDateUtils.formatDayMonth(account.valuationDateMillis)}")
                }
                account.notes?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = IndianCurrencyFormatter.formatPaise(account.currentBalancePaise, showDecimals = true),
                style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (account.currentBalancePaise >= 0L) MaterialTheme.colorScheme.onSurface else financeColors.negative
            )
            if (investmentSummary != null && investmentSummary.totalInvestedCapitalPaise > 0L && investmentSummary.netReturnPaise != 0L) {
                val positive = investmentSummary.netReturnPaise >= 0L
                Text(
                    text = "${if (positive) "+" else ""}${"%.1f".format(investmentSummary.netRoiPercent)}% ROI",
                    style = MoneyLabelSmall,
                    color = if (positive) financeColors.positive else financeColors.negative
                )
            }
        }

        IconButton(onClick = onEditValuation, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Update balance or valuation",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun UpdateValuationSheet(
    account: FinancialAccount,
    onDismiss: () -> Unit,
    onSubmit: (newBalancePaise: Long, dateMillis: Long, notes: String?) -> Unit
) {
    var amountText by remember { mutableStateOf((account.currentBalancePaise / 100.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else "%.2f".format(it) }) }
    var dateMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf(account.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = if (account.manualAsset) "Update Asset Valuation" else "Reconcile Account Balance",
        subtitle = "${account.name} · Current ${IndianCurrencyFormatter.formatPaise(account.currentBalancePaise)}",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("New Value / Balance (₹) *") },
            shape = MaterialTheme.shapes.small,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("valuation_amount_input")
        )

        DatePickerField("Valuation Date", dateMillis, { dateMillis = it })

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
                if (paise == null) {
                    errorMsg = "Please enter a valid rupee amount."
                    return@Button
                }
                onSubmit(paise, dateMillis, notes.trim().takeIf { it.isNotEmpty() })
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_valuation_button")
        ) {
            Text("Save Updated Value")
        }
    }
}
