package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AiChatMessage
import com.example.data.model.BriefingActionTarget
import com.example.data.model.FinanceCategories
import com.example.data.model.InsightSeverity
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaProgressBar
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.AiAssistantUiState
import com.example.ui.viewmodel.FinanceUiState

private val STARTER_PROMPTS = listOf(
    "How much did I spend this month?",
    "What payments are due this week?",
    "Where did my loan money go?",
    "Am I earning more than my loan costs?",
    "What happens if I prepay ₹50,000?",
    "Where did my salary go?"
)

@Composable
fun IntelligenceScreen(
    uiState: FinanceUiState,
    aiState: AiAssistantUiState,
    initialTab: Int = 0,
    onSendAiMessage: (String) -> Unit,
    onClearAiChat: () -> Unit,
    onAcceptAiDisclosure: () -> Unit,
    onNavigateTarget: (BriefingActionTarget) -> Unit,
    onOpenSettings: () -> Unit,
    onSaveCategoryRule: (keyword: String, category: String, isIncome: Boolean) -> Unit,
    onDeleteCategoryRule: (String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    ArthaPageContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("intelligence_screen")
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                ArthaSegmentedControl(
                    items = listOf(
                        "Assistant",
                        "Insights",
                        if (uiState.proactiveAlerts.isNotEmpty()) "Alerts (${uiState.proactiveAlerts.size})" else "Alerts"
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    testTagPrefix = "intelligence_tab"
                )
            }

            when (selectedTab) {
                0 -> AiAssistantTab(
                    uiState = uiState,
                    aiState = aiState,
                    onSend = onSendAiMessage,
                    onClear = onClearAiChat,
                    onAcceptDisclosure = onAcceptAiDisclosure,
                    onOpenSettings = onOpenSettings
                )
                1 -> SpendingAndLendingInsightsTab(
                    uiState = uiState,
                    onSaveCategoryRule = onSaveCategoryRule,
                    onDeleteCategoryRule = onDeleteCategoryRule
                )
                2 -> ProactiveAlertsTab(
                    uiState = uiState,
                    onNavigateTarget = onNavigateTarget
                )
            }
        }
    }
}

@Composable
private fun AiAssistantTab(
    uiState: FinanceUiState,
    aiState: AiAssistantUiState,
    onSend: (String) -> Unit,
    onClear: () -> Unit,
    onAcceptDisclosure: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val profile = uiState.userProfile
    val aiEnabled = profile?.aiAssistantEnabled ?: true
    val disclosureAccepted = profile?.aiDataDisclosureAccepted ?: false
    var inputText by remember { mutableStateOf("") }

    if (!aiEnabled) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyFinanceState(
                icon = Icons.Rounded.Forum,
                title = "Financial Assistant is paused",
                description = "Cloud AI analysis is turned off in Settings. All deterministic analytics, alerts, and forecasts continue locally.",
                actionLabel = "Open AI Settings",
                onAction = onOpenSettings
            )
        }
        return
    }

    if (!disclosureAccepted) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            Column {
                                Text("Privacy & Grounding", style = MaterialTheme.typography.titleMedium)
                                Text("How Artha analyzes your ledger", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            text = "Artha uses Gemini via Firebase AI Logic to answer natural-language questions about your recorded finances:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "Only minimized aggregates are shared — never bank account numbers, phone numbers, emails, PINs, or UTRs.",
                                "All rupee calculations run deterministically on Artha Ledger's local engine.",
                                "The assistant never executes payments or edits records without your confirmation.",
                                "You can pause or disable cloud AI anytime in Settings."
                            ).forEach { point ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text("•", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    Text(point, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onAcceptDisclosure,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("accept_ai_disclosure_button")
                            ) {
                                Text("Enable & Continue")
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Settings")
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Subtle grounding status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Grounded in your verified ledger · Actual vs Estimated labeled",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (aiState.messages.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset conversation", modifier = Modifier.size(18.dp))
                }
            }
        }

        // Messages / Starter Prompts
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (aiState.messages.isEmpty() && !aiState.isGenerating) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Ask about your finances",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Ask in plain English about your spending, loans, bills, or savings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        ArthaSectionLabel(title = "Suggested Questions")
                        ArthaGroupedSurface {
                            STARTER_PROMPTS.forEachIndexed { idx, prompt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.Button) { onSend(prompt) }
                                        .defaultMinSize(minHeight = 52.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (idx < STARTER_PROMPTS.lastIndex) {
                                    ArthaHairlineDivider(insetStart = 16.dp)
                                }
                            }
                        }
                    }
                }
            }

            items(aiState.messages, key = { it.id }) { msg ->
                ChatBubble(msg = msg, onFollowUpClick = onSend)
            }

            if (aiState.isGenerating) {
                item(key = "streaming_bubble") {
                    ArthaGroupedSurface {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Reviewing your ledger…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (aiState.streamingText.isNotBlank()) {
                                Text(aiState.streamingText, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            aiState.errorMessage?.let { err ->
                item(key = "ai_error") {
                    ArthaBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        text = err,
                        tint = financeColors.negative,
                        containerColor = financeColors.negativeContainer
                    )
                }
            }
        }

        // Clean Pill Composer
        ArthaHairlineDivider(insetStart = 0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(24.dp),
                color = financeColors.surfaceSubtle,
                border = BorderStroke(0.5.dp, financeColors.hairline)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "Ask about cash flow, loans, or lending…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_chat_input")
                    )
                }
            }
            val canSend = inputText.isNotBlank() && !aiState.isGenerating
            IconButton(
                onClick = {
                    val q = inputText.trim()
                    if (q.isNotEmpty()) {
                        onSend(q)
                        inputText = ""
                    }
                },
                enabled = canSend,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (canSend) MaterialTheme.colorScheme.primary
                        else financeColors.surfaceSubtle
                    )
                    .testTag("ai_chat_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send question",
                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    msg: AiChatMessage,
    onFollowUpClick: (String) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (msg.isUser) 18.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 18.dp
            ),
            color = if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            border = if (msg.isUser) null else BorderStroke(0.5.dp, financeColors.hairline),
            modifier = Modifier.widthIn(max = 380.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )
                msg.groundedSnapshotNote?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!msg.isUser && msg.followUpSuggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                msg.followUpSuggestions.forEach { suggestion ->
                    Surface(
                        onClick = { onFollowUpClick(suggestion) },
                        shape = RoundedCornerShape(999.dp),
                        color = financeColors.surfaceSubtle,
                        border = BorderStroke(0.5.dp, financeColors.hairline),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpendingAndLendingInsightsTab(
    uiState: FinanceUiState,
    onSaveCategoryRule: (keyword: String, category: String, isIncome: Boolean) -> Unit,
    onDeleteCategoryRule: (String) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val spend = uiState.spendingIntelligence
    val lending = uiState.lendingIntelligence
    var showAddRuleDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ArthaSectionLabel(title = "Spending Intelligence")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        label = "This Month",
                        value = IndianCurrencyFormatter.formatCompactPaise(spend.thisMonthSpendPaise),
                        subtitle = "MoM ${if (spend.monthOverMonthDeltaPercent >= 0f) "+" else ""}${spend.monthOverMonthDeltaPercent.toInt()}%",
                        icon = Icons.Rounded.Lightbulb,
                        accentColor = if (spend.monthOverMonthDeltaPercent > 15f) financeColors.negative else financeColors.positive,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "This Week",
                        value = IndianCurrencyFormatter.formatCompactPaise(spend.thisWeekSpendPaise),
                        subtitle = "Today ${IndianCurrencyFormatter.formatCompactPaise(spend.todaySpendPaise)}",
                        icon = Icons.Rounded.Info,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            val totalFv = (spend.fixedExpensesPaise + spend.variableExpensesPaise).coerceAtLeast(1L)
            val fixedRatio = (spend.fixedExpensesPaise.toFloat() / totalFv.toFloat()).coerceIn(0f, 1f)
            ArthaGroupedSurface {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Fixed vs Variable Mix", style = MaterialTheme.typography.titleSmall)
                    ArthaProgressBar(
                        progress = fixedRatio,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = financeColors.goldAccent.copy(alpha = 0.28f),
                        height = 8.dp
                    )
                    KeyValueRow("Fixed Bills & Essentials (${(fixedRatio * 100).toInt()}%)", IndianCurrencyFormatter.formatPaise(spend.fixedExpensesPaise))
                    KeyValueRow("Everyday & Flexible Spend (${((1f - fixedRatio) * 100).toInt()}%)", IndianCurrencyFormatter.formatPaise(spend.variableExpensesPaise))
                    if (spend.thisMonthRefundedPaise > 0L) {
                        KeyValueRow(
                            label = "Refunds Offset (Gross ${IndianCurrencyFormatter.formatPaise(spend.grossThisMonthSpendPaise)})",
                            value = "-${IndianCurrencyFormatter.formatPaise(spend.thisMonthRefundedPaise)}",
                            valueColor = financeColors.positive
                        )
                    }
                    KeyValueRow(
                        label = "Monthly Savings Rate",
                        value = "${spend.savingsRatePercent.toInt()}%",
                        valueColor = if (spend.savingsRatePercent >= 20f) financeColors.positive else financeColors.warning,
                        boldValue = true
                    )
                }
            }
        }

        if (spend.anomalies.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Spending Observations")
                    ArthaGroupedSurface {
                        spend.anomalies.forEachIndexed { idx, anomaly ->
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(anomaly.title, style = MaterialTheme.typography.titleSmall, color = financeColors.warning)
                                Text(anomaly.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (idx < spend.anomalies.lastIndex) {
                                ArthaHairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArthaSectionLabel(title = "Lending Portfolio")
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KeyValueRow("Avg. Interest Earned", "${"%.1f".format(lending.effectiveAnnualizedYieldPercent)}% p.a.", valueColor = financeColors.positive, boldValue = true)
                        KeyValueRow("Expected Receipts (30d)", IndianCurrencyFormatter.formatPaise(lending.expectedNext30DaysPaise))
                        if (lending.concentrationNote.isNotBlank()) {
                            Text(lending.concentrationNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (lending.borrowerBehaviors.isNotEmpty()) {
                        ArthaHairlineDivider(insetStart = 16.dp)
                        lending.borrowerBehaviors.take(5).forEachIndexed { idx, b ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(b.borrowerName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                StatusPill(
                                    label = b.observationLabel,
                                    textColor = if (!b.hasSufficientHistory) MaterialTheme.colorScheme.onSurfaceVariant
                                    else if (b.delayedCount == 0) financeColors.positive else financeColors.warning,
                                    containerColor = if (!b.hasSufficientHistory) financeColors.surfaceSubtle
                                    else if (b.delayedCount == 0) financeColors.positiveContainer else financeColors.warningContainer
                                )
                            }
                            if (idx < lending.borrowerBehaviors.take(5).lastIndex) {
                                ArthaHairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArthaSectionLabel(
                    title = "Learned Category Rules (${uiState.categoryRules.size})",
                    actionLabel = "Add Rule",
                    onAction = { showAddRuleDialog = true }
                )
                if (uiState.categoryRules.isEmpty()) {
                    ArthaGroupedSurface {
                        Text(
                            text = "No custom keyword rules yet. Add rules like \"swiggy\" → Food or \"bescom\" → Utilities.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    ArthaGroupedSurface {
                        uiState.categoryRules.forEachIndexed { idx, rule ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("\"${rule.keyword}\" → ${rule.category}", style = MaterialTheme.typography.titleSmall)
                                    Text("${rule.txDirection} · matched ${rule.matchCount}×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = { onDeleteCategoryRule(rule.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete category rule", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < uiState.categoryRules.lastIndex) {
                                ArthaHairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showAddRuleDialog) {
        AddCategoryRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onSave = { kw, cat, isInc ->
                onSaveCategoryRule(kw, cat, isInc)
                showAddRuleDialog = false
            }
        )
    }
}

@Composable
private fun AddCategoryRuleDialog(
    onDismiss: () -> Unit,
    onSave: (keyword: String, category: String, isIncome: Boolean) -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    var isIncome by remember { mutableStateOf(false) }
    val categories = if (isIncome) FinanceCategories.incomeCategories else FinanceCategories.expenseCategories
    var selectedCategory by remember(isIncome) { mutableStateOf(categories.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Add Category Rule", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalChipPicker(
                    items = listOf(false, true),
                    selected = isIncome,
                    labelOf = { if (it) "Income" else "Expense" },
                    onSelect = { isIncome = it }
                )
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text("Keyword (e.g. swiggy, uber, rent)") },
                    shape = MaterialTheme.shapes.small,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalChipPicker(
                    items = categories,
                    selected = selectedCategory,
                    labelOf = { it },
                    onSelect = { selectedCategory = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (keyword.trim().length >= 2) onSave(keyword.trim(), selectedCategory, isIncome) },
                enabled = keyword.trim().length >= 2,
                shape = MaterialTheme.shapes.small
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Rule")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ProactiveAlertsTab(
    uiState: FinanceUiState,
    onNavigateTarget: (BriefingActionTarget) -> Unit
) {
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (uiState.proactiveAlerts.isEmpty()) {
            item {
                EmptyFinanceState(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "All clear",
                    description = "Overdue receivables, upcoming EMIs, low liquidity buffers, spending spikes, and concentration notices surface here automatically."
                )
            }
        } else {
            item {
                ArthaGroupedSurface {
                    uiState.proactiveAlerts.forEachIndexed { idx, alert ->
                        val (tint, bg) = when (alert.severity) {
                            InsightSeverity.ALERT -> financeColors.negative to financeColors.negativeContainer
                            InsightSeverity.WARNING -> financeColors.warning to financeColors.warningContainer
                            InsightSeverity.POSITIVE -> financeColors.positive to financeColors.positiveContainer
                            InsightSeverity.INFO -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onNavigateTarget(alert.target) }
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = alert.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                StatusPill(label = alert.severity.name, textColor = tint, containerColor = bg)
                            }
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            alert.metricExplanation?.let { exp ->
                                Text(exp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = alert.actionLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (idx < uiState.proactiveAlerts.lastIndex) {
                            ArthaHairlineDivider(insetStart = 16.dp)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
