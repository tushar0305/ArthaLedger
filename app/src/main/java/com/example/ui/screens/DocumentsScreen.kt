package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.data.model.DocumentExtractionDraft
import com.example.data.model.DocumentType
import com.example.data.model.FinanceCategories
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialDocument
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import com.example.ui.components.ArthaBanner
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
import com.example.ui.viewmodel.DocumentExtractionUiState
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun DocumentsScreen(
    uiState: FinanceUiState,
    extractionState: DocumentExtractionUiState,
    onAnalyzeDocument: (Context, Uri?, String?, DocumentType, String) -> Unit,
    onClearDraft: () -> Unit,
    onConfirmSaveDocument: (DocumentExtractionDraft, String, String?, String?) -> Unit,
    onDeleteDocument: (String) -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current

    var selectedDocType by remember { mutableStateOf(DocumentType.PAYMENT_RECEIPT) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedMime by remember { mutableStateOf<String?>(null) }
    var pastedText by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<DocumentType?>(null) }
    var deleteCandidate by remember { mutableStateOf<FinancialDocument?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedMime = context.contentResolver.getType(uri) ?: "image/jpeg"
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedMime = context.contentResolver.getType(uri) ?: "application/pdf"
        }
    }

    val filteredDocs = remember(uiState.documents, filterType) {
        if (filterType == null) uiState.documents
        else uiState.documents.filter { DocumentType.fromRaw(it.docType) == filterType }
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("documents_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { ArthaSectionLabel(title = "Scan & Extract") }
            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text("Document Scanner & Vault", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Extract structured fields into an editable draft — nothing is posted until you confirm.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalChipPicker(
                            items = DocumentType.entries,
                            selected = selectedDocType,
                            labelOf = { it.label },
                            onSelect = { selectedDocType = it }
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_doc_photo_button")
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Photo")
                            }
                            OutlinedButton(
                                onClick = { docPicker.launch(arrayOf("application/pdf", "image/*")) },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_doc_file_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("PDF / File")
                            }
                        }

                        if (pickedUri != null) {
                            ArthaBanner(
                                icon = Icons.Rounded.CheckCircle,
                                text = "File attached (${pickedMime ?: "document"})",
                                tint = financeColors.positive
                            )
                        }

                        OutlinedTextField(
                            value = pastedText,
                            onValueChange = { pastedText = it },
                            label = { Text("Paste bill/receipt text or notes (Optional)") },
                            maxLines = 3,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("doc_notes_input")
                        )

                        Button(
                            onClick = {
                                onAnalyzeDocument(context, pickedUri, pickedMime, selectedDocType, pastedText)
                            },
                            enabled = !extractionState.isExtracting && (pickedUri != null || pastedText.isNotBlank()),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("extract_doc_button")
                        ) {
                            if (extractionState.isExtracting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Extracting fields…")
                            } else {
                                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Extract Structured Fields")
                            }
                        }

                        extractionState.errorMessage?.let { err ->
                            ArthaBanner(
                                icon = Icons.Rounded.WarningAmber,
                                text = err,
                                tint = financeColors.negative
                            )
                        }
                    }
                }
            }

            extractionState.draft?.let { draft ->
                item(key = "doc_review_draft") {
                    DocumentDraftReviewCard(
                        initialDraft = draft,
                        accounts = uiState.accounts,
                        onCancel = onClearDraft,
                        onConfirm = { editedDraft, actionMode, accountId, notes ->
                            onConfirmSaveDocument(editedDraft, actionMode, accountId, notes)
                            pickedUri = null
                            pickedMime = null
                            pastedText = ""
                        }
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Document Vault (${uiState.documents.size})")
                    HorizontalChipPicker(
                        items = listOf<DocumentType?>(null) + DocumentType.entries,
                        selected = filterType,
                        labelOf = { it?.label ?: "All Types" },
                        onSelect = { filterType = it }
                    )
                }
            }

            if (filteredDocs.isEmpty()) {
                item {
                    EmptyFinanceState(
                        icon = Icons.Rounded.Description,
                        title = "Document Vault is Empty",
                        description = "Scan or paste any payment receipt, utility bill, bank statement, or loan agreement above to archive."
                    )
                }
            } else {
                item {
                    ArthaGroupedSurface {
                        filteredDocs.forEachIndexed { idx, doc ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(doc.title, style = MaterialTheme.typography.titleSmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusPill(
                                                label = DocumentType.fromRaw(doc.docType).label,
                                                textColor = MaterialTheme.colorScheme.primary,
                                                containerColor = MaterialTheme.colorScheme.primaryContainer
                                            )
                                            doc.linkedEntityType?.let { linked ->
                                                StatusPill(
                                                    label = "Linked: $linked",
                                                    textColor = financeColors.positive,
                                                    containerColor = financeColors.positiveContainer
                                                )
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (doc.extractedAmountPaise > 0L) {
                                            Text(
                                                text = IndianCurrencyFormatter.formatPaise(doc.extractedAmountPaise),
                                                style = MoneyBodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                        IconButton(
                                            onClick = { deleteCandidate = doc },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete document",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                if (!doc.extractedSummary.isNullOrBlank()) {
                                    Text(
                                        text = doc.extractedSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                }
                                val metaLine = buildString {
                                    if (!doc.extractedCounterparty.isNullOrBlank()) append("${doc.extractedCounterparty} · ")
                                    if (doc.extractedDateMillis > 0L) append(FinanceDateUtils.formatDate(doc.extractedDateMillis))
                                    if (doc.extractedDueDateMillis > 0L) append(" · Due ${FinanceDateUtils.formatDate(doc.extractedDueDateMillis)}")
                                }.trimEnd(' ', '·')
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (idx < filteredDocs.lastIndex) {
                                ArthaHairlineDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(64.dp)) }
        }
    }

    deleteCandidate?.let { doc ->
        DestructiveConfirmDialog(
            title = "Delete \"${doc.title}\"?",
            message = "Removes this document entry from your vault. Linked ledger entries or obligations remain intact.",
            onConfirm = {
                onDeleteDocument(doc.id)
                deleteCandidate = null
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@Composable
private fun DocumentDraftReviewCard(
    initialDraft: DocumentExtractionDraft,
    accounts: List<FinancialAccount>,
    onCancel: () -> Unit,
    onConfirm: (DocumentExtractionDraft, String, String?, String?) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var title by remember(initialDraft) { mutableStateOf(initialDraft.title) }
    var counterparty by remember(initialDraft) { mutableStateOf(initialDraft.counterparty) }
    var amountText by remember(initialDraft) {
        mutableStateOf(if (initialDraft.amountPaise > 0L) (initialDraft.amountPaise / 100.0).toString() else "")
    }
    var dateMillis by remember(initialDraft) { mutableStateOf(initialDraft.dateMillis) }
    var dueDateMillis by remember(initialDraft) { mutableStateOf(initialDraft.dueDateMillis) }
    var category by remember(initialDraft) {
        mutableStateOf(
            FinanceCategories.expenseCategories.firstOrNull { it.equals(initialDraft.category, ignoreCase = true) }
                ?: "Other"
        )
    }
    var summary by remember(initialDraft) { mutableStateOf(initialDraft.summary) }
    var actionMode by remember { mutableStateOf("ARCHIVE_ONLY") }
    val liquidAccounts = accounts.filter { !it.manualAsset && !it.archived }
    var selectedAccount by remember { mutableStateOf<FinancialAccount?>(liquidAccounts.firstOrNull()) }

    ArthaGroupedSurface(borderColor = financeColors.warning.copy(alpha = 0.45f)) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ArthaBanner(
                icon = Icons.Rounded.Info,
                text = initialDraft.confidenceNote.ifBlank { "Review extracted fields before saving to your vault or ledger." },
                tint = financeColors.warning
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Document Title *") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = counterparty,
                onValueChange = { counterparty = it },
                label = { Text("Vendor / Bank / Person") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Extracted Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DatePickerField("Document Date", dateMillis.takeIf { it > 0L } ?: System.currentTimeMillis(), { dateMillis = it }, Modifier.weight(1f))
                DatePickerField("Due Date", dueDateMillis.takeIf { it > 0L } ?: FinanceDateUtils.addDays(System.currentTimeMillis(), 7), { dueDateMillis = it }, Modifier.weight(1f))
            }
            Text("Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = FinanceCategories.expenseCategories,
                selected = category,
                labelOf = { it },
                onSelect = { category = it }
            )
            OutlinedTextField(
                value = summary,
                onValueChange = { summary = it },
                label = { Text("Extracted Summary") },
                maxLines = 3,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )

            ArthaHairlineDivider(insetStart = 0.dp)
            Text("Action After Confirmation", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalChipPicker(
                items = listOf("ARCHIVE_ONLY", "CREATE_EXPENSE", "CREATE_OBLIGATION"),
                selected = actionMode,
                labelOf = {
                    when (it) {
                        "CREATE_EXPENSE" -> "Save & Log Expense"
                        "CREATE_OBLIGATION" -> "Save & Add Bill"
                        else -> "Save to Vault Only"
                    }
                },
                onSelect = { actionMode = it }
            )

            if (actionMode != "ARCHIVE_ONLY" && liquidAccounts.isNotEmpty()) {
                HorizontalChipPicker(
                    items = listOf<FinancialAccount?>(null) + liquidAccounts,
                    selected = selectedAccount,
                    labelOf = { it?.name ?: "No account link" },
                    onSelect = { selectedAccount = it }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val edited = initialDraft.copy(
                            title = title.trim().ifBlank { initialDraft.docType.label },
                            counterparty = counterparty.trim(),
                            amountPaise = IndianCurrencyFormatter.parseRupeesToPaise(amountText) ?: 0L,
                            dateMillis = dateMillis,
                            dueDateMillis = dueDateMillis,
                            category = category,
                            summary = summary.trim()
                        )
                        onConfirm(edited, actionMode, selectedAccount?.id, null)
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("confirm_save_doc_button")
                ) {
                    Text("Confirm & Save")
                }
                OutlinedButton(
                    onClick = onCancel,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Discard")
                }
            }
        }
    }
}
