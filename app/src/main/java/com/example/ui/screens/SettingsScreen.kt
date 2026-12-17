package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.export.ReportExportManager
import com.example.data.model.SmsRecordingMode
import com.example.data.sms.SmsInboxReader
import com.example.domain.engine.FinanceDateUtils
import com.example.ui.components.ArthaBanner
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaListRow
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun SettingsScreen(
    uiState: FinanceUiState,
    userEmail: String?,
    userName: String?,
    onSetThemeMode: (String) -> Unit,
    onSetSessionTimeout: (Long) -> Unit,
    onSetReminderLeadDays: (Long) -> Unit,
    onConfigurePin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onLockNow: () -> Unit,
    onSignOut: () -> Unit,
    onFeedbackMessage: (String) -> Unit,
    onUpdateAiPreferences: (
        aiEnabled: Boolean?,
        disclosureAccepted: Boolean?,
        lowBalanceAlertPaise: Long?,
        notificationsEnabled: Boolean?
    ) -> Unit = { _, _, _, _ -> },
    onUpdateSmsPreferences: (
        monitoringEnabled: Boolean?,
        recordingMode: SmsRecordingMode?,
        preserveEvidence: Boolean?
    ) -> Unit = { _, _, _ -> },
    onClearSmsDrafts: () -> Unit = {},
    onOpenSmsReviewCenter: (initialTab: Int) -> Unit = {}
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    val profile = uiState.userProfile
    val currentTheme = profile?.themeMode ?: "SYSTEM"
    val currentTimeout = profile?.sessionTimeoutMinutes ?: 15L
    val currentLeadDays = profile?.reminderLeadDays ?: 3L
    val pinEnabled = profile?.appLockEnabled == true
    val aiEnabled = profile?.aiAssistantEnabled ?: true
    val notificationsEnabled = profile?.notificationsEnabled ?: true
    val lowBalancePaise = profile?.lowBalanceAlertPaise ?: 1_000_000L

    val themeModes = listOf("SYSTEM", "LIGHT", "DARK")
    val themeLabels = listOf("System", "Light", "Dark")
    val selectedThemeIndex = themeModes.indexOf(currentTheme).coerceAtLeast(0)

    var showPinDialog by remember { mutableStateOf(false) }
    var showAuditLog by remember { mutableStateOf(false) }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Account Section
            item { ArthaSectionLabel(title = "Account & Vault") }
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = userName?.takeIf { it.isNotBlank() } ?: "Personal Vault",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = userEmail ?: "Signed in with Google",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sign Out")
                            }
                        }

                        ArthaBanner(
                            icon = Icons.Rounded.Shield,
                            text = "Single-user private cloud isolation active. Banking passwords, UPI PINs, OTPs, and CVVs are never requested or stored.",
                            tint = financeColors.positive
                        )
                    }
                }
            }

            // Appearance & Reminders
            item { ArthaSectionLabel(title = "Appearance & Reminders") }
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Theme", style = MaterialTheme.typography.titleSmall)
                            ArthaSegmentedControl(
                                items = themeLabels,
                                selectedIndex = selectedThemeIndex,
                                onSelect = { idx -> onSetThemeMode(themeModes[idx]) }
                            )
                        }
                        ArthaHairlineDivider(insetStart = 0.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Default Reminder Lead Time", style = MaterialTheme.typography.titleSmall)
                            HorizontalChipPicker(
                                items = listOf(7L, 3L, 1L, 0L),
                                selected = currentLeadDays,
                                labelOf = { if (it == 0L) "Due Date" else "${it} Days Before" },
                                onSelect = onSetReminderLeadDays
                            )
                        }
                    }
                }
            }

            // Intelligence & Privacy Controls
            item { ArthaSectionLabel(title = "Intelligence & Alerts") }
            item {
                ArthaGroupedSurface(modifier = Modifier.testTag("ai_privacy_settings_card")) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("Artha AI Assistant & Extraction", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Sends minimized aggregates (no account numbers, phones, emails, or PINs) via Firebase AI Logic.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = aiEnabled,
                                onCheckedChange = { onUpdateAiPreferences(it, null, null, null) },
                                modifier = Modifier.testTag("toggle_ai_enabled")
                            )
                        }
                        ArthaHairlineDivider(insetStart = 0.dp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("Proactive Financial Alerts", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Surface overdue bills, EMI reminders, and low liquidity warnings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notificationsEnabled,
                                onCheckedChange = { onUpdateAiPreferences(null, null, null, it) },
                                modifier = Modifier.testTag("toggle_alerts_enabled")
                            )
                        }
                        ArthaHairlineDivider(insetStart = 0.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Low Balance Alert Threshold", style = MaterialTheme.typography.titleSmall)
                            HorizontalChipPicker(
                                items = listOf(500_000L, 1_000_000L, 2_500_000L, 5_000_000L, 10_000_000L),
                                selected = lowBalancePaise,
                                labelOf = { "₹${it / 100L}" },
                                onSelect = { onUpdateAiPreferences(null, null, it, null) }
                            )
                        }
                    }
                }
            }

            // SMS Auto-Tracking & Category Controls
            item { ArthaSectionLabel(title = "SMS Auto-Tracking & Categories") }
            item {
                val smsEnabled = profile?.smsMonitoringEnabled == true
                val smsMode = SmsRecordingMode.fromRaw(profile?.smsRecordingMode ?: SmsRecordingMode.REVIEW.name)
                val preserveEvidence = profile?.smsPreserveEvidence == true
                val hasSmsPerm = SmsInboxReader.hasReadSmsPermission(context)

                ArthaGroupedSurface(modifier = Modifier.testTag("sms_settings_card")) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("Live Financial SMS Monitoring", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (hasSmsPerm) {
                                        "Monitors incoming bank, UPI, card, ATM, salary & EMI SMS. OTPs and promos are ignored immediately."
                                    } else {
                                        "Permission not granted yet. Enable from the SMS Review Center or paste SMS manually."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = smsEnabled,
                                onCheckedChange = { onUpdateSmsPreferences(it, null, null) },
                                modifier = Modifier.testTag("toggle_sms_monitoring")
                            )
                        }

                        ArthaHairlineDivider(insetStart = 0.dp)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("SMS Recording Mode", style = MaterialTheme.typography.titleSmall)
                            ArthaSegmentedControl(
                                items = listOf("Automatic", "Review", "Manual"),
                                selectedIndex = SmsRecordingMode.entries.indexOf(smsMode).coerceAtLeast(1),
                                onSelect = { idx -> onUpdateSmsPreferences(null, SmsRecordingMode.entries[idx], null) }
                            )
                            Text(
                                text = smsMode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        ArthaHairlineDivider(insetStart = 0.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("Keep Redacted SMS Preview", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Off by default for maximum privacy. When enabled, stores only masked snippets (no OTPs or full account numbers).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preserveEvidence,
                                onCheckedChange = { onUpdateSmsPreferences(null, null, it) },
                                modifier = Modifier.testTag("toggle_sms_evidence")
                            )
                        }
                    }

                    ArthaHairlineDivider(insetStart = 16.dp)
                    ArthaListRow(
                        title = "Transaction Review Center",
                        subtitle = "${uiState.smsReviewMetrics.awaitingReviewCount} awaiting review · ${uiState.smsReviewMetrics.autoRecordedCount} auto-recorded",
                        leadingIcon = Icons.Rounded.Sms,
                        showChevron = true,
                        onClick = { onOpenSmsReviewCenter(0) },
                        modifier = Modifier.testTag("settings_open_sms_review")
                    )
                    ArthaHairlineDivider(insetStart = 64.dp)
                    ArthaListRow(
                        title = "Categories & Automatic Rules",
                        subtitle = "${uiState.effectiveCategories.count { !it.archived }} active categories · ${uiState.categoryRules.size} rules",
                        leadingIcon = Icons.Rounded.Category,
                        showChevron = true,
                        onClick = { onOpenSmsReviewCenter(1) },
                        modifier = Modifier.testTag("settings_open_categories")
                    )
                    ArthaHairlineDivider(insetStart = 64.dp)
                    ArthaListRow(
                        title = "Clear Ignored & Duplicate SMS Drafts",
                        subtitle = "Removes ignored and duplicate SMS items without affecting your saved ledger",
                        leadingIcon = Icons.Rounded.DeleteSweep,
                        leadingTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onClearSmsDrafts,
                        modifier = Modifier.testTag("settings_clear_sms_drafts")
                    )
                }
            }

            // Security & App Lock
            item { ArthaSectionLabel(title = "Security & App Lock") }
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("4-Digit PIN Vault Lock", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (pinEnabled) "Salted SHA-256 PIN lock is active when resuming Artha Ledger."
                                else "Add an optional 4-digit PIN to protect your financial data on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showPinDialog = true },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("configure_pin_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (pinEnabled) "Change PIN" else "Set 4-Digit PIN")
                            }
                            if (pinEnabled) {
                                OutlinedButton(
                                    onClick = onLockNow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("lock_now_button")
                                ) { Text("Lock Now") }
                            }
                        }
                        if (pinEnabled) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Auto-Lock Session Timeout", style = MaterialTheme.typography.titleSmall)
                                HorizontalChipPicker(
                                    items = listOf(1L, 5L, 15L, 30L, 60L),
                                    selected = currentTimeout,
                                    labelOf = { "${it}m" },
                                    onSelect = onSetSessionTimeout
                                )
                            }
                            TextButton(
                                onClick = onDisablePin,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Disable PIN Lock")
                            }
                        }
                    }
                }
            }

            // Data Backup & Audit Trail
            item { ArthaSectionLabel(title = "Backup & Audit Trail") }
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                ReportExportManager.exportFullBackupJson(
                                    context = context,
                                    accounts = uiState.accounts,
                                    borrowers = uiState.borrowerSummaries,
                                    loans = uiState.loanValuations,
                                    ledger = uiState.ledger
                                ).onSuccess { file ->
                                    ReportExportManager.shareExportedFile(context, file, "application/json")
                                    onFeedbackMessage("Backup exported: ${file.name}")
                                }.onFailure { err ->
                                    onFeedbackMessage(err.localizedMessage ?: "Backup export failed")
                                }
                            },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("export_json_backup_button")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export Complete JSON Backup")
                        }
                        OutlinedButton(
                            onClick = { showAuditLog = !showAuditLog },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("toggle_audit_log_button")
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (showAuditLog) "Hide Immutable Audit History" else "View Immutable Audit History (${uiState.auditLogs.size})")
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = showAuditLog) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ArthaSectionLabel(title = "Immutable Audit Trail")
                        if (uiState.auditLogs.isEmpty()) {
                            ArthaGroupedSurface {
                                Text(
                                    text = "No audit entries recorded yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            val entries = uiState.auditLogs.take(40)
                            ArthaGroupedSurface {
                                entries.forEachIndexed { idx, log ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = log.action,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            val ts = log.createdAt?.toDate()?.time
                                            if (ts != null) {
                                                Text(
                                                    text = FinanceDateUtils.formatDate(ts),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = log.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (idx < entries.lastIndex) {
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

    if (showPinDialog) {
        SetPinDialog(
            onDismiss = { showPinDialog = false },
            onConfirm = { pin ->
                onConfigurePin(pin)
                showPinDialog = false
            }
        )
    }
}

@Composable
private fun SetPinDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Configure 4-Digit PIN", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin1,
                    onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pin1 = it },
                    label = { Text("Enter 4-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin2,
                    onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pin2 = it },
                    label = { Text("Confirm 4-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin1.length != 4 -> errorMsg = "PIN must be exactly 4 digits."
                        pin1 != pin2 -> errorMsg = "PINs do not match."
                        else -> onConfirm(pin1)
                    }
                },
                shape = MaterialTheme.shapes.small
            ) { Text("Save PIN") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
