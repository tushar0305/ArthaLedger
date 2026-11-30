package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CalendarEventItem
import com.example.data.model.ReminderType
import com.example.domain.engine.FinanceDateUtils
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
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyBodyMedium
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun CalendarRemindersScreen(
    uiState: FinanceUiState,
    onAddReminder: (title: String, type: String, dueDateMillis: Long, amountPaise: Long, leadDays: Long, personName: String?, notes: String?) -> Unit,
    onToggleReminder: (reminderId: String, completed: Boolean) -> Unit,
    onDeleteReminder: (String) -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    var showAddSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<CalendarEventItem?>(null) }

    val now = System.currentTimeMillis()
    val in7Days = now + 7L * 86_400_000L
    val in30Days = now + 30L * 86_400_000L

    val overdueEvents = remember(uiState.calendarEvents) {
        uiState.calendarEvents.filter { it.isOverdue && !it.completed }
    }
    val next7Days = remember(uiState.calendarEvents) {
        uiState.calendarEvents.filter { !it.isOverdue && !it.completed && it.dueDateMillis <= in7Days }
    }
    val next30Days = remember(uiState.calendarEvents) {
        uiState.calendarEvents.filter { !it.isOverdue && !it.completed && it.dueDateMillis in (in7Days + 1L)..in30Days }
    }
    val laterEvents = remember(uiState.calendarEvents) {
        uiState.calendarEvents.filter { !it.isOverdue && !it.completed && it.dueDateMillis > in30Days }
    }
    val completedCustom = remember(uiState.calendarEvents) {
        uiState.calendarEvents.filter { it.completed && it.isCustomReminder }
    }

    fun launchManualReminderShare(event: CalendarEventItem) {
        val person = event.personName ?: "there"
        val amt = IndianCurrencyFormatter.formatPaise(event.amountPaise)
        val dateStr = FinanceDateUtils.formatDate(event.dueDateMillis)
        val draftText = "Hi $person, a gentle reminder regarding $amt (${event.title}) due on $dateStr. Please let me know once convenient. Thank you."
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Payment Reminder · $dateStr")
            putExtra(Intent.EXTRA_TEXT, draftText)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Send Manual Reminder"))
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("calendar_reminders_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Financial Calendar", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${overdueEvents.size} overdue · ${next7Days.size} due within 7 days",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (overdueEvents.isNotEmpty()) financeColors.negative else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { showAddSheet = true },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("add_reminder_button")
                            ) {
                                Icon(Icons.Rounded.AddAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add")
                            }
                        }
                        ArthaBanner(
                            icon = Icons.Rounded.Info,
                            text = "Borrower reminders are strictly manual — Artha Ledger drafts a polite message you review and send yourself.",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (uiState.calendarEvents.isEmpty()) {
                item {
                    EmptyFinanceState(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Your Calendar is Clear",
                        description = "Upcoming loan EMIs, expected borrower repayments, interest collections, and custom bills automatically appear here.",
                        actionLabel = "Add Custom Reminder",
                        onAction = { showAddSheet = true }
                    )
                }
            } else {
                val buckets = listOf(
                    Triple("Overdue (${overdueEvents.size})", overdueEvents, true),
                    Triple("Due Within 7 Days (${next7Days.size})", next7Days, false),
                    Triple("Next 30 Days (${next30Days.size})", next30Days, false),
                    Triple("Upcoming Later (${laterEvents.size})", laterEvents, false),
                    Triple("Completed Reminders (${completedCustom.size})", completedCustom, false)
                )

                buckets.forEach { (title, events, highlightDanger) ->
                    if (events.isNotEmpty()) {
                        item(key = "hdr_$title") {
                            ArthaSectionLabel(title = title)
                        }
                        item(key = "grp_$title") {
                            ArthaGroupedSurface(
                                borderColor = if (highlightDanger) financeColors.negative.copy(alpha = 0.4f) else financeColors.hairline
                            ) {
                                events.forEachIndexed { idx, ev ->
                                    CalendarEventInsetRow(
                                        event = ev,
                                        onShareDraft = { launchManualReminderShare(ev) },
                                        onToggle = { onToggleReminder(ev.id, !ev.completed) },
                                        onDelete = { deleteCandidate = ev }
                                    )
                                    if (idx < events.lastIndex) {
                                        ArthaHairlineDivider(insetStart = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }

    if (showAddSheet) {
        AddReminderSheet(
            defaultLeadDays = uiState.userProfile?.reminderLeadDays ?: 3L,
            onDismiss = { showAddSheet = false },
            onSubmit = { title, type, dueMillis, amt, lead, person, notes ->
                onAddReminder(title, type, dueMillis, amt, lead, person, notes)
                showAddSheet = false
            }
        )
    }

    deleteCandidate?.let { ev ->
        DestructiveConfirmDialog(
            title = "Delete Reminder?",
            message = "Remove \"${ev.title}\" from your calendar reminders?",
            onConfirm = {
                onDeleteReminder(ev.id)
                deleteCandidate = null
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@Composable
private fun CalendarEventInsetRow(
    event: CalendarEventItem,
    onShareDraft: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val badgeColor = when {
        event.completed -> financeColors.positive
        event.isOverdue -> financeColors.negative
        event.isInflow -> financeColors.positive
        else -> financeColors.warning
    }
    val badgeBg = when {
        event.completed -> financeColors.positiveContainer
        event.isOverdue -> financeColors.negativeContainer
        event.isInflow -> financeColors.positiveContainer
        else -> financeColors.warningContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (event.isCustomReminder) 6.dp else 16.dp,
                end = 12.dp,
                top = 12.dp,
                bottom = 12.dp
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (event.isCustomReminder) {
                    IconButton(
                        onClick = onToggle,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (event.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = "Toggle reminder completed",
                            tint = if (event.completed) financeColors.positive else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(event.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${FinanceDateUtils.formatDate(event.dueDateMillis)} · ${event.subtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (event.amountPaise > 0L) {
                    Text(
                        text = (if (event.isInflow) "+" else "-") + IndianCurrencyFormatter.formatPaise(event.amountPaise),
                        style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (event.isInflow) financeColors.positive else financeColors.negative
                    )
                }
                StatusPill(
                    label = if (event.isOverdue && !event.completed) "Overdue" else event.type.label,
                    textColor = badgeColor,
                    containerColor = badgeBg
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (event.isCustomReminder) 10.dp else 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Alert: ${if (event.leadDays == 0) "On due date" else "${event.leadDays}d before"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (event.type == ReminderType.REPAYMENT_EXPECTED || event.type == ReminderType.INTEREST_COLLECTION || !event.personName.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onShareDraft,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Draft Reminder", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (event.isCustomReminder) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete reminder",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddReminderSheet(
    defaultLeadDays: Long,
    onDismiss: () -> Unit,
    onSubmit: (title: String, type: String, dueDateMillis: Long, amountPaise: Long, leadDays: Long, personName: String?, notes: String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var reminderType by remember { mutableStateOf(ReminderType.RECURRING_BILL) }
    var dueDateMillis by remember { mutableStateOf(System.currentTimeMillis() + 3L * 86_400_000L) }
    var amountText by remember { mutableStateOf("") }
    var leadDays by remember { mutableStateOf(defaultLeadDays) }
    var personName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Add Financial Reminder",
        subtitle = "Schedule a custom bill, renewal, or payment follow-up",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Reminder Title (e.g. Broadband Bill) *") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reminder_title_input")
        )
        HorizontalChipPicker(
            items = ReminderType.entries,
            selected = reminderType,
            labelOf = { it.label },
            onSelect = { reminderType = it }
        )
        DatePickerField("Due Date", dueDateMillis, { dueDateMillis = it })
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Expected Amount (₹, Optional)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Reminder Lead Time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = listOf(7L, 3L, 1L, 0L),
            selected = leadDays,
            labelOf = { if (it == 0L) "On Due Date" else "${it}d Before" },
            onSelect = { leadDays = it }
        )
        OutlinedTextField(
            value = personName,
            onValueChange = { personName = it },
            label = { Text("Related Person / Payee (Optional)") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )
        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                if (title.isBlank()) {
                    errorMsg = "Please enter a reminder title."
                    return@Button
                }
                val amt = IndianCurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L
                onSubmit(
                    title.trim(),
                    reminderType.name,
                    dueDateMillis,
                    amt.coerceAtLeast(0L),
                    leadDays,
                    personName.trim().takeIf { it.isNotEmpty() },
                    notes.trim().takeIf { it.isNotEmpty() }
                )
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("submit_reminder_button")
        ) {
            Text("Save Reminder")
        }
    }
}
