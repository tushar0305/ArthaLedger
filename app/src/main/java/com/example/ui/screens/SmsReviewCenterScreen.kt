package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryGroupType
import com.example.data.model.FinanceCategory
import com.example.data.model.FinancialAccount
import com.example.data.model.LedgerTxType
import com.example.data.model.SmsDetectedKind
import com.example.data.model.SmsRecordingMode
import com.example.data.model.SmsReviewStatus
import com.example.data.model.SmsTransactionCandidate
import com.example.data.model.SmsTxLifecycleStatus
import com.example.data.model.SuggestedCategoryRule
import com.example.data.sms.SmsInboxReader
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.theme.MoneyTitleMedium
import com.example.ui.viewmodel.FinanceUiState
import java.util.Locale

private enum class SmsFilterTab(val label: String) {
    AWAITING_REVIEW("Awaiting Review"),
    AUTO_RECORDED("Auto-Recorded"),
    DUPLICATES("Duplicates"),
    FAILED_PENDING("Failed / Pending"),
    ALL("All")
}

@Composable
fun SmsReviewCenterScreen(
    uiState: FinanceUiState,
    initialTab: Int = 0,
    onUpdateSmsPreferences: (monitoringEnabled: Boolean?, mode: SmsRecordingMode?, preserveEvidence: Boolean?) -> Unit,
    onScanSmsInbox: (lookbackDays: Int) -> Unit,
    onAnalyzePastedSms: (sender: String, body: String) -> Unit,
    onApproveCandidate: (
        candidate: SmsTransactionCandidate,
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
    ) -> Unit,
    onIgnoreCandidate: (candidateId: String, markAsDuplicate: Boolean) -> Unit,
    onAcceptSuggestedRule: (SuggestedCategoryRule) -> Unit,
    onSaveCategory: (
        existingId: String?,
        name: String,
        groupType: CategoryGroupType,
        iconKey: String,
        colorHex: String,
        subcategories: List<String>,
        isDefault: Boolean,
        archived: Boolean,
        sortOrder: Long
    ) -> Unit,
    onArchiveOrDeleteCategory: (FinanceCategory) -> Unit,
    onSaveCategoryRuleDetailed: (keyword: String, category: String, txDirection: String, subcategory: String?, matchField: String) -> Unit,
    onDeleteCategoryRule: (String) -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    val profile = uiState.userProfile
    val recordingMode = SmsRecordingMode.fromRaw(profile?.smsRecordingMode ?: SmsRecordingMode.REVIEW.name)
    val metrics = uiState.smsReviewMetrics

    var activeTopTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var selectedFilter by remember { mutableStateOf(SmsFilterTab.AWAITING_REVIEW) }
    var hasSmsPermission by remember { mutableStateOf(SmsInboxReader.hasReadSmsPermission(context)) }

    var showDisclosureDialog by remember { mutableStateOf(false) }
    var showPasteSheet by remember { mutableStateOf(false) }
    var editingCandidate by remember { mutableStateOf<SmsTransactionCandidate?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val readGranted = grants[Manifest.permission.READ_SMS] == true || SmsInboxReader.hasReadSmsPermission(context)
        hasSmsPermission = readGranted
        if (readGranted) {
            onUpdateSmsPreferences(true, null, null)
            onScanSmsInbox(30)
        }
    }

    val filteredCandidates = remember(uiState.smsCandidates, selectedFilter) {
        when (selectedFilter) {
            SmsFilterTab.AWAITING_REVIEW -> uiState.smsCandidates.filter {
                it.reviewStatus == SmsReviewStatus.AWAITING_REVIEW.name
            }
            SmsFilterTab.AUTO_RECORDED -> uiState.smsCandidates.filter {
                it.reviewStatus == SmsReviewStatus.AUTO_RECORDED.name
            }
            SmsFilterTab.DUPLICATES -> uiState.smsCandidates.filter {
                it.reviewStatus == SmsReviewStatus.DUPLICATE.name
            }
            SmsFilterTab.FAILED_PENDING -> uiState.smsCandidates.filter {
                it.lifecycleStatus == SmsTxLifecycleStatus.FAILED.name ||
                    it.lifecycleStatus == SmsTxLifecycleStatus.REVERSED.name ||
                    it.lifecycleStatus == SmsTxLifecycleStatus.PENDING.name
            }
            SmsFilterTab.ALL -> uiState.smsCandidates
        }
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("sms_review_center_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ArthaSegmentedControl(
                    items = listOf(
                        if (metrics.awaitingReviewCount > 0) "Review Center (${metrics.awaitingReviewCount})" else "Review Center",
                        "Categories & Rules"
                    ),
                    selectedIndex = activeTopTab,
                    onSelect = { activeTopTab = it },
                    testTagPrefix = "sms_top_tab"
                )
            }

            if (activeTopTab == 1) {
                item {
                    CategoryManagerSection(
                        categories = uiState.effectiveCategories,
                        rules = uiState.categoryRules,
                        onSaveCategory = onSaveCategory,
                        onArchiveOrDeleteCategory = onArchiveOrDeleteCategory,
                        onSaveRule = onSaveCategoryRuleDetailed,
                        onDeleteRule = onDeleteCategoryRule
                    )
                }
            } else {
                // 1. Summary Metrics Strip
                item {
                    ArthaGroupedSurface {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SmsMetricCell(
                                label = "Awaiting Review",
                                value = metrics.awaitingReviewCount.toString(),
                                accent = if (metrics.awaitingReviewCount > 0) financeColors.warning else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            SmsMetricCell(
                                label = "Auto-Saved",
                                value = metrics.autoRecordedCount.toString(),
                                accent = financeColors.positive,
                                modifier = Modifier.weight(1f)
                            )
                            SmsMetricCell(
                                label = "Duplicates",
                                value = metrics.duplicateFlaggedCount.toString(),
                                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            SmsMetricCell(
                                label = "Accuracy",
                                value = "${"%.0f".format(Locale.ENGLISH, metrics.categorizationAccuracyPercent)}%",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 2. SMS Sync, Permission & Recording Mode Control Card
                item {
                    ArthaGroupedSurface(modifier = Modifier.testTag("sms_controls_card")) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Sms,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text("SMS Tracking", style = MaterialTheme.typography.titleMedium)
                                }
                                StatusPill(
                                    label = when {
                                        hasSmsPermission && profile?.smsMonitoringEnabled == true -> "Live Active"
                                        hasSmsPermission -> "Permission Ready"
                                        else -> "Manual / Paste"
                                    },
                                    containerColor = if (hasSmsPermission) financeColors.positiveContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    textColor = if (hasSmsPermission) financeColors.positive else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Recording Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ArthaSegmentedControl(
                                    items = listOf("Automatic", "Review", "Manual"),
                                    selectedIndex = SmsRecordingMode.entries.indexOf(recordingMode).coerceAtLeast(1),
                                    onSelect = { idx ->
                                        onUpdateSmsPreferences(null, SmsRecordingMode.entries[idx], null)
                                    },
                                    testTagPrefix = "sms_mode_segment"
                                )
                                Text(
                                    text = recordingMode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val granted = SmsInboxReader.hasReadSmsPermission(context)
                                        hasSmsPermission = granted
                                        if (granted) {
                                            onScanSmsInbox(30)
                                        } else {
                                            showDisclosureDialog = true
                                        }
                                    },
                                    enabled = !uiState.isSmsScanning,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .height(48.dp)
                                        .testTag("scan_sms_inbox_button")
                                ) {
                                    if (uiState.isSmsScanning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Scanning…")
                                    } else {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (hasSmsPermission) "Scan Inbox (30d)" else "Enable & Scan")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showPasteSheet = true },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("paste_sms_button")
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Paste SMS")
                                }
                            }

                            val lastScan = profile?.smsLastScanMillis ?: 0L
                            Text(
                                text = buildString {
                                    append("OTPs, PINs, CVVs & promo spam are always ignored. ")
                                    if (lastScan > 0L) append("Last scan: ${FinanceDateUtils.formatDate(lastScan)}.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 3. Suggested Rules Banner (learned from repeated corrections)
                if (metrics.suggestedRules.isNotEmpty()) {
                    item {
                        ArthaSectionLabel(title = "Suggested Automatic Rules")
                    }
                    item {
                        ArthaGroupedSurface {
                            metrics.suggestedRules.forEachIndexed { idx, sug ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Always map \"${sug.merchantKeyword}\" → ${sug.suggestedCategory}",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "Based on ${sug.occurrenceCount} reviewed transaction(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { onAcceptSuggestedRule(sug) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Create Rule")
                                    }
                                }
                                if (idx < metrics.suggestedRules.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 44.dp)
                                }
                            }
                        }
                    }
                }

                // 4. Filter Chips & Transaction Queue
                item {
                    HorizontalChipPicker(
                        items = SmsFilterTab.entries,
                        selected = selectedFilter,
                        labelOf = { tab ->
                            when (tab) {
                                SmsFilterTab.AWAITING_REVIEW -> "${tab.label} (${metrics.awaitingReviewCount})"
                                SmsFilterTab.AUTO_RECORDED -> "${tab.label} (${metrics.autoRecordedCount})"
                                SmsFilterTab.DUPLICATES -> "${tab.label} (${metrics.duplicateFlaggedCount})"
                                SmsFilterTab.FAILED_PENDING -> "${tab.label} (${metrics.failedOrReversedCount})"
                                SmsFilterTab.ALL -> "${tab.label} (${metrics.totalDetectedCount})"
                            }
                        },
                        onSelect = { selectedFilter = it }
                    )
                }

                if (filteredCandidates.isEmpty()) {
                    item {
                        ArthaGroupedSurface {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = if (selectedFilter == SmsFilterTab.AWAITING_REVIEW) {
                                        "Review queue is clear"
                                    } else {
                                        "No SMS transactions in ${selectedFilter.label}"
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Tap Scan Inbox or Paste SMS above to detect bank, UPI, card, ATM, salary, or EMI transactions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    item {
                        ArthaGroupedSurface {
                            filteredCandidates.forEachIndexed { idx, candidate ->
                                SmsCandidateRow(
                                    candidate = candidate,
                                    matchedAccount = uiState.accounts.firstOrNull { it.id == candidate.matchedAccountId },
                                    onQuickApprove = {
                                        val kind = SmsDetectedKind.fromRaw(candidate.detectedKind)
                                        val lifecycle = SmsTxLifecycleStatus.fromRaw(candidate.lifecycleStatus)
                                        val acc = uiState.accounts.firstOrNull { it.id == candidate.matchedAccountId }
                                        if (acc == null || lifecycle != SmsTxLifecycleStatus.COMPLETED) {
                                            editingCandidate = candidate
                                        } else {
                                            onApproveCandidate(
                                                candidate,
                                                candidate.amountPaise,
                                                kind,
                                                candidate.suggestedCategory,
                                                candidate.suggestedSubcategory,
                                                candidate.merchantName,
                                                candidate.description,
                                                candidate.transactionDateMillis,
                                                acc,
                                                null,
                                                false,
                                                null,
                                                null,
                                                null,
                                                null,
                                                null
                                            )
                                        }
                                    },
                                    onEdit = { editingCandidate = candidate },
                                    onIgnore = { onIgnoreCandidate(candidate.id, false) }
                                )
                                if (idx < filteredCandidates.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 16.dp)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }

    if (showDisclosureDialog) {
        SmsPermissionDisclosureDialog(
            onDismiss = { showDisclosureDialog = false },
            onProceedToPermission = {
                showDisclosureDialog = false
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                )
            },
            onUsePasteFallback = {
                showDisclosureDialog = false
                showPasteSheet = true
            }
        )
    }

    if (showPasteSheet) {
        PasteSmsSheet(
            onDismiss = { showPasteSheet = false },
            onAnalyze = onAnalyzePastedSms
        )
    }

    editingCandidate?.let { cand ->
        val recentExpenses = remember(uiState.ledger) {
            uiState.ledger.filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.EXPENSE_PAID }.take(25)
        }
        EditSmsCandidateSheet(
            candidate = cand,
            accounts = uiState.accounts,
            categories = uiState.effectiveCategories,
            loans = uiState.loanValuations,
            lendingValuations = uiState.lendingValuations,
            borrowers = uiState.borrowers,
            recentExpenses = recentExpenses,
            onDismiss = { editingCandidate = null },
            onApprove = { amt, kind, cat, sub, merch, desc, date, acc, destAcc, saveRule, loanId, assetId, repLendingId, borrowerId, refundTxId ->
                onApproveCandidate(
                    cand, amt, kind, cat, sub, merch, desc, date, acc, destAcc, saveRule,
                    loanId, assetId, repLendingId, borrowerId, refundTxId
                )
                editingCandidate = null
            }
        )
    }
}

@Composable
private fun SmsMetricCell(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MoneyTitleMedium,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmsCandidateRow(
    candidate: SmsTransactionCandidate,
    matchedAccount: FinancialAccount?,
    onQuickApprove: () -> Unit,
    onEdit: () -> Unit,
    onIgnore: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val kind = SmsDetectedKind.fromRaw(candidate.detectedKind)
    val lifecycle = SmsTxLifecycleStatus.fromRaw(candidate.lifecycleStatus)
    val reviewStatus = SmsReviewStatus.fromRaw(candidate.reviewStatus)
    val isActionable = reviewStatus == SmsReviewStatus.AWAITING_REVIEW || reviewStatus == SmsReviewStatus.DUPLICATE

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = candidate.merchantName.ifBlank { kind.label },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(FinanceDateUtils.formatDate(candidate.transactionDateMillis))
                        append(" · ${candidate.paymentMethod.replace('_', ' ')}")
                        if (!candidate.bankName.isNullOrBlank()) append(" · ${candidate.bankName}")
                        if (!candidate.maskedAccountDigits.isNullOrBlank()) append(" XX${candidate.maskedAccountDigits}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = (if (kind.isDebit) "-" else "+") + IndianCurrencyFormatter.formatPaise(candidate.amountPaise, showDecimals = true),
                style = MoneyBodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    lifecycle == SmsTxLifecycleStatus.FAILED || lifecycle == SmsTxLifecycleStatus.REVERSED -> MaterialTheme.colorScheme.onSurfaceVariant
                    kind.isDebit -> financeColors.negative
                    else -> financeColors.positive
                }
            )
        }

        // Status, Category, Account & Confidence Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                label = candidate.suggestedCategory,
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                textColor = MaterialTheme.colorScheme.primary
            )
            if (matchedAccount != null) {
                StatusPill(
                    label = matchedAccount.name,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (isActionable) {
                StatusPill(
                    label = "Select Account",
                    containerColor = financeColors.warningContainer,
                    textColor = financeColors.warning
                )
            }
            if (lifecycle != SmsTxLifecycleStatus.COMPLETED) {
                StatusPill(
                    label = lifecycle.label,
                    containerColor = financeColors.negativeContainer,
                    textColor = financeColors.negative
                )
            } else if (reviewStatus != SmsReviewStatus.AWAITING_REVIEW) {
                StatusPill(
                    label = reviewStatus.label,
                    containerColor = when (reviewStatus) {
                        SmsReviewStatus.AUTO_RECORDED, SmsReviewStatus.APPROVED -> financeColors.positiveContainer
                        SmsReviewStatus.DUPLICATE -> financeColors.warningContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    textColor = when (reviewStatus) {
                        SmsReviewStatus.AUTO_RECORDED, SmsReviewStatus.APPROVED -> financeColors.positive
                        SmsReviewStatus.DUPLICATE -> financeColors.warning
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        // Transparent explanation of why category was chosen
        if (candidate.categoryReason.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (candidate.aiEnhanced) Icons.Rounded.AutoAwesome else Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${candidate.categoryReason} · ${candidate.confidenceScore}% match",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!candidate.duplicateReason.isNullOrBlank()) {
            ArthaBanner(
                icon = Icons.Rounded.Warning,
                text = "Potential duplicate: ${candidate.duplicateReason}",
                tint = financeColors.warning
            )
        }

        if (isActionable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onQuickApprove,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("approve_sms_${candidate.id}")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (matchedAccount != null && lifecycle == SmsTxLifecycleStatus.COMPLETED) "Approve" else "Review")
                }
                OutlinedButton(
                    onClick = onEdit,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("edit_sms_${candidate.id}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
                Surface(
                    onClick = onIgnore,
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, financeColors.hairline),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("ignore_sms_${candidate.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Ignore transaction",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
