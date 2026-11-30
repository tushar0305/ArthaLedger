package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.export.ReportExportManager
import com.example.data.model.DateRangePreset
import com.example.data.model.ReportType
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaPageContainer
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.EmptyFinanceState
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.KeyValueRow
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MoneyLabelSmall
import com.example.ui.viewmodel.FinanceUiState

@Composable
fun ReportsScreen(
    uiState: FinanceUiState,
    onSelectDatePreset: (DateRangePreset) -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val financeColors = LocalFinanceColors.current
    var selectedReport by remember { mutableStateOf(ReportType.COMPLETE_STATEMENT) }

    val reportData = remember(
        selectedReport,
        uiState.metrics,
        uiState.accounts,
        uiState.borrowerSummaries,
        uiState.loanValuations,
        uiState.emiPayments,
        uiState.ledger,
        uiState.cashFlowForecast,
        uiState.capitalFlowSummary,
        uiState.dateRange
    ) {
        ReportExportManager.buildReportData(
            reportType = selectedReport,
            metrics = uiState.metrics,
            accounts = uiState.accounts,
            borrowers = uiState.borrowerSummaries,
            loans = uiState.loanValuations,
            emiPayments = uiState.emiPayments,
            ledger = uiState.ledger,
            forecast = uiState.cashFlowForecast,
            startMillis = uiState.dateRange.startMillis,
            endMillis = uiState.dateRange.endMillis,
            capitalSummary = uiState.capitalFlowSummary
        )
    }

    ArthaPageContainer {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("reports_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Date Period")
                    HorizontalChipPicker(
                        items = DateRangePreset.entries.filter { it != DateRangePreset.CUSTOM },
                        selected = uiState.dateRange.preset,
                        labelOf = { it.label },
                        onSelect = onSelectDatePreset
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArthaSectionLabel(title = "Statement Type (${ReportType.entries.size})")
                    HorizontalChipPicker(
                        items = ReportType.entries,
                        selected = selectedReport,
                        labelOf = { it.title },
                        onSelect = { selectedReport = it }
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            ReportExportManager.exportReportAsPdf(context, reportData)
                                .onSuccess { file ->
                                    ReportExportManager.shareExportedFile(context, file, "application/pdf")
                                    onFeedbackMessage("PDF generated: ${file.name}")
                                }
                                .onFailure { err ->
                                    onFeedbackMessage(err.localizedMessage ?: "PDF export failed")
                                }
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_pdf_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            ReportExportManager.exportReportAsExcelCsv(context, reportData)
                                .onSuccess { file ->
                                    ReportExportManager.shareExportedFile(context, file, "text/csv")
                                    onFeedbackMessage("Excel CSV generated: ${file.name}")
                                }
                                .onFailure { err ->
                                    onFeedbackMessage(err.localizedMessage ?: "CSV export failed")
                                }
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_csv_button")
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Excel")
                    }
                }
            }

            item {
                ArthaSectionLabel(title = "Statement Preview")
            }

            item {
                ArthaGroupedSurface {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(reportData.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                reportData.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (reportData.rows.isEmpty()) {
                            EmptyFinanceState(
                                icon = Icons.Rounded.Description,
                                title = "No Data for This Report",
                                description = "Add matching records or choose a broader date filter to populate this statement."
                            )
                        } else {
                            val hScroll = rememberScrollState()
                            val colWidth = if (reportData.headers.size <= 3) 140.dp else 116.dp
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, financeColors.hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(hScroll)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .background(financeColors.surfaceSubtle)
                                            .padding(vertical = 10.dp, horizontal = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        reportData.headers.forEach { header ->
                                            Text(
                                                text = header,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.width(colWidth)
                                            )
                                        }
                                    }
                                    ArthaHairlineDivider(insetStart = 0.dp)
                                    reportData.rows.forEachIndexed { rowIndex, cells ->
                                        Row(
                                            modifier = Modifier
                                                .background(
                                                    if (rowIndex % 2 == 1) financeColors.surfaceSubtle.copy(alpha = 0.45f)
                                                    else MaterialTheme.colorScheme.surface
                                                )
                                                .padding(vertical = 9.dp, horizontal = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            cells.forEach { cell ->
                                                Text(
                                                    text = cell,
                                                    style = MoneyLabelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.width(colWidth)
                                                )
                                            }
                                        }
                                        if (rowIndex < reportData.rows.lastIndex) {
                                            ArthaHairlineDivider(insetStart = 0.dp)
                                        }
                                    }
                                }
                            }
                        }

                        if (reportData.summaryLines.isNotEmpty()) {
                            ArthaHairlineDivider(insetStart = 0.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                reportData.summaryLines.forEach { (k, v) ->
                                    KeyValueRow(k, v, valueColor = financeColors.positive, boldValue = true)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }
}
