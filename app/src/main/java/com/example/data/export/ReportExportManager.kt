package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.BorrowerSummary
import com.example.data.model.CapitalDestinationType
import com.example.data.model.CapitalFlowDashboardSummary
import com.example.data.model.CashFlowMonthProjection
import com.example.data.model.DashboardMetrics
import com.example.data.model.EmiPaymentRecord
import com.example.data.model.EmiScheduleStatus
import com.example.data.model.FinancialAccount
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.LendingStatus
import com.example.data.model.LoanValuation
import com.example.data.model.ReportType
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.IndianCurrencyFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class ReportTableData(
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryLines: List<Pair<String, String>>
)

object ReportExportManager {

    fun buildReportData(
        reportType: ReportType,
        metrics: DashboardMetrics,
        accounts: List<FinancialAccount>,
        borrowers: List<BorrowerSummary>,
        loans: List<LoanValuation>,
        emiPayments: List<EmiPaymentRecord>,
        ledger: List<LedgerTransaction>,
        forecast: List<CashFlowMonthProjection>,
        startMillis: Long,
        endMillis: Long,
        capitalSummary: CapitalFlowDashboardSummary = CapitalFlowDashboardSummary()
    ): ReportTableData {
        val periodLabel = "${FinanceDateUtils.formatDate(startMillis)} to ${FinanceDateUtils.formatDate(endMillis)}"
        val filteredLedger = ledger.filter { it.dateMillis in startMillis..endMillis }

        return when (reportType) {
            ReportType.COMPLETE_STATEMENT -> ReportTableData(
                title = reportType.title,
                subtitle = "As of ${FinanceDateUtils.formatDate(System.currentTimeMillis())} · Period: $periodLabel",
                headers = listOf("Metric", "Amount (INR)", "Category"),
                rows = listOf(
                    listOf("Total Cash & Bank Liquidity", fmt(metrics.totalLiquidityPaise), "Liquid Assets"),
                    listOf("Manual Assets (Gold, FD, Inv.)", fmt(metrics.totalManualAssetsPaise), "Assets"),
                    listOf("Total Lending Receivables (P + I)", fmt(metrics.totalReceivablePaise), "Receivables"),
                    listOf("Total Assets", fmt(metrics.totalAssetsPaise), "Balance Sheet"),
                    listOf("Total Outstanding Loans", fmt(metrics.totalOutstandingLoansPaise), "Liabilities"),
                    listOf("Net Worth", fmt(metrics.netWorthPaise), "Balance Sheet"),
                    listOf("Total Monthly EMI Obligation", fmt(metrics.totalMonthlyEmiPaise), "Commitments"),
                    listOf("Interest Earned (Received)", fmt(metrics.totalInterestEarnedPaise), "Lending"),
                    listOf("Interest Paid on Loans", fmt(metrics.totalInterestPaidPaise), "Loans"),
                    listOf("Period Income", fmt(metrics.periodIncomePaise), "Cash Flow"),
                    listOf("Period Expenses", fmt(metrics.periodExpensesPaise), "Cash Flow")
                ),
                summaryLines = listOf(
                    "Net Worth" to fmt(metrics.netWorthPaise),
                    "Total Assets" to fmt(metrics.totalAssetsPaise),
                    "Total Liabilities" to fmt(metrics.totalLiabilitiesPaise)
                )
            )
            ReportType.PERSON_WISE_LENDING -> ReportTableData(
                title = reportType.title,
                subtitle = "Generated ${FinanceDateUtils.formatDate(System.currentTimeMillis())}",
                headers = listOf("Person", "Lent", "Returned", "Rem. Principal", "Outst. Interest", "Total Due", "Status"),
                rows = borrowers.map { b ->
                    listOf(
                        b.borrower.name,
                        fmt(b.totalLentPaise),
                        fmt(b.totalReturnedPaise),
                        fmt(b.remainingPrincipalPaise),
                        fmt(b.outstandingInterestPaise),
                        fmt(b.totalOutstandingPaise),
                        b.overallStatus.label
                    )
                },
                summaryLines = listOf(
                    "Active Borrowers" to "${borrowers.count { it.totalOutstandingPaise > 0L }}",
                    "Total Receivable" to fmt(metrics.totalReceivablePaise)
                )
            )
            ReportType.OUTSTANDING_RECEIVABLES -> ReportTableData(
                title = reportType.title,
                subtitle = "Open lending contracts as of ${FinanceDateUtils.formatDate(System.currentTimeMillis())}",
                headers = listOf("Borrower", "Principal Due", "Interest Due", "Total Due", "Expected Date", "Status"),
                rows = borrowers.flatMap { it.lendings }
                    .filter { it.totalOutstandingPaise > 0L && it.computedStatus != LendingStatus.WRITTEN_OFF }
                    .map { l ->
                        listOf(
                            l.record.borrowerName,
                            fmt(l.remainingPrincipalPaise),
                            fmt(l.outstandingInterestPaise),
                            fmt(l.totalOutstandingPaise),
                            FinanceDateUtils.formatDate(l.nextExpectedDateMillis),
                            l.computedStatus.label
                        )
                    },
                summaryLines = listOf("Total Outstanding Receivables" to fmt(metrics.totalReceivablePaise))
            )
            ReportType.INTEREST_EARNED -> ReportTableData(
                title = reportType.title,
                subtitle = "Accrued vs received interest across borrowers",
                headers = listOf("Borrower", "Accrued Interest", "Interest Received", "Pending Interest"),
                rows = borrowers.map { b ->
                    listOf(
                        b.borrower.name,
                        fmt(b.accruedInterestPaise),
                        fmt(b.interestReceivedPaise),
                        fmt(b.outstandingInterestPaise)
                    )
                },
                summaryLines = listOf(
                    "Total Interest Received" to fmt(metrics.totalInterestEarnedPaise),
                    "Pending Interest" to fmt(metrics.totalOutstandingInterestReceivablePaise)
                )
            )
            ReportType.LOAN_OUTSTANDING -> ReportTableData(
                title = reportType.title,
                subtitle = "Active & closed personal loans",
                headers = listOf("Loan", "Lender", "Original", "Outstanding", "EMI", "Rem. Months", "Rem. Interest"),
                rows = loans.map { l ->
                    listOf(
                        l.loan.loanName,
                        l.loan.lenderName,
                        fmt(l.originalPrincipalPaise),
                        fmt(l.principalOutstandingPaise),
                        fmt(l.currentEmiPaise),
                        "${l.remainingTenureMonths}m",
                        fmt(l.remainingInterestEstimatePaise)
                    )
                },
                summaryLines = listOf(
                    "Total Principal Remaining" to fmt(metrics.totalOutstandingLoansPaise),
                    "Monthly EMI Burden" to fmt(metrics.totalMonthlyEmiPaise)
                )
            )
            ReportType.EMI_PAYMENT_HISTORY -> ReportTableData(
                title = reportType.title,
                subtitle = "Period: $periodLabel",
                headers = listOf("Date", "Loan", "EMI #", "Type", "Paid", "Principal", "Interest"),
                rows = emiPayments
                    .filter { it.paymentDateMillis in startMillis..endMillis }
                    .sortedByDescending { it.paymentDateMillis }
                    .map { p ->
                        listOf(
                            FinanceDateUtils.formatDate(p.paymentDateMillis),
                            p.loanName,
                            if (p.emiNumber > 0) "#${p.emiNumber}" else "Extra",
                            p.paymentType,
                            fmt(p.amountPaidPaise),
                            fmt(p.principalComponentPaise),
                            fmt(p.interestComponentPaise)
                        )
                    },
                summaryLines = listOf("Total Interest Paid" to fmt(metrics.totalInterestPaidPaise))
            )
            ReportType.INCOME_VS_EXPENSE -> {
                val ieTx = filteredLedger.filter {
                    val t = LedgerTxType.fromRaw(it.txType)
                    t == LedgerTxType.INCOME_RECEIVED || t == LedgerTxType.EXPENSE_PAID || t == LedgerTxType.INTEREST_RECEIVED
                }
                ReportTableData(
                    title = reportType.title,
                    subtitle = "Period: $periodLabel",
                    headers = listOf("Date", "Type", "Category", "Method", "Amount"),
                    rows = ieTx.map { tx ->
                        listOf(
                            FinanceDateUtils.formatDate(tx.dateMillis),
                            LedgerTxType.fromRaw(tx.txType).label,
                            tx.category,
                            tx.paymentMethod,
                            fmt(tx.amountPaise)
                        )
                    },
                    summaryLines = listOf(
                        "Period Income" to fmt(metrics.periodIncomePaise),
                        "Period Expenses" to fmt(metrics.periodExpensesPaise)
                    )
                )
            }
            ReportType.MONTHLY_CASH_FLOW -> ReportTableData(
                title = reportType.title,
                subtitle = "Projected 12-Month Cash Flow Forecast",
                headers = listOf("Month", "Income", "Expenses", "EMI", "Receipts", "Closing Bal."),
                rows = forecast.map { f ->
                    listOf(
                        f.yearMonthLabel,
                        fmt(f.expectedIncomePaise),
                        fmt(f.expectedExpensesPaise),
                        fmt(f.emiOutflowPaise),
                        fmt(f.expectedReceiptsPaise),
                        fmt(f.projectedClosingBalancePaise)
                    )
                },
                summaryLines = listOf(
                    "Projected End Balance" to fmt(forecast.lastOrNull()?.projectedClosingBalancePaise ?: metrics.totalLiquidityPaise)
                )
            )
            ReportType.ASSETS_VS_LIABILITIES -> ReportTableData(
                title = reportType.title,
                subtitle = "Accounts, Manual Assets, Receivables & Loans",
                headers = listOf("Holding / Liability", "Classification", "Amount (INR)"),
                rows = accounts.filter { !it.archived }.map { a ->
                    listOf(a.name, if (a.manualAsset) "Manual Asset" else "Liquid Account", fmt(a.currentBalancePaise))
                } + listOf(
                    listOf("Personal Lending Receivables", "Receivable Asset", fmt(metrics.totalReceivablePaise))
                ) + loans.filter { it.principalOutstandingPaise > 0L }.map { l ->
                    listOf("${l.loan.loanName} (${l.loan.lenderName})", "Loan Liability", "-${fmt(l.principalOutstandingPaise)}")
                },
                summaryLines = listOf(
                    "Total Assets" to fmt(metrics.totalAssetsPaise),
                    "Total Liabilities" to fmt(metrics.totalLiabilitiesPaise),
                    "Net Worth" to fmt(metrics.netWorthPaise)
                )
            )
            ReportType.NET_WORTH -> ReportTableData(
                title = reportType.title,
                subtitle = "Net Worth Composition",
                headers = listOf("Component", "Value (INR)", "Share"),
                rows = listOf(
                    listOf("Cash & Bank Liquidity", fmt(metrics.totalLiquidityPaise), pct(metrics.totalLiquidityPaise, metrics.totalAssetsPaise)),
                    listOf("Manual Assets (Gold/Investments)", fmt(metrics.totalManualAssetsPaise), pct(metrics.totalManualAssetsPaise, metrics.totalAssetsPaise)),
                    listOf("Lending Receivables (P + I)", fmt(metrics.totalReceivablePaise), pct(metrics.totalReceivablePaise, metrics.totalAssetsPaise)),
                    listOf("Outstanding Loans (Liability)", "-${fmt(metrics.totalOutstandingLoansPaise)}", "Liability"),
                    listOf("Net Worth", fmt(metrics.netWorthPaise), "100%")
                ),
                summaryLines = listOf("Net Worth" to fmt(metrics.netWorthPaise))
            )
            ReportType.OVERDUE_PAYMENTS -> {
                val overdueLendings = borrowers.flatMap { it.lendings }
                    .filter { it.computedStatus == LendingStatus.OVERDUE }
                    .map { l ->
                        listOf("Receivable", l.record.borrowerName, FinanceDateUtils.formatDate(l.nextExpectedDateMillis), fmt(l.totalOutstandingPaise))
                    }
                val overdueEmis = loans.flatMap { lv ->
                    lv.schedule.filter { it.status == EmiScheduleStatus.OVERDUE || it.status == EmiScheduleStatus.SKIPPED }
                        .map { row ->
                            listOf("Loan EMI", "${lv.loan.loanName} #${row.emiNumber}", FinanceDateUtils.formatDate(row.dueDateMillis), fmt(row.emiAmountPaise))
                        }
                }
                ReportTableData(
                    title = reportType.title,
                    subtitle = "All overdue receivables and missed/overdue EMIs",
                    headers = listOf("Category", "Counterparty / Loan", "Due Date", "Overdue Amount"),
                    rows = overdueLendings + overdueEmis,
                    summaryLines = listOf("Overdue Receivables" to fmt(metrics.overdueReceivablesPaise))
                )
            }
            ReportType.FINANCIAL_YEAR_SUMMARY -> {
                val (fyStart, fyEnd) = FinanceDateUtils.indianFinancialYearBounds()
                val fyTx = ledger.filter { it.dateMillis in fyStart..fyEnd }
                val fyIncome = fyTx.filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.INCOME_RECEIVED }.sumOf { it.amountPaise }
                val fyInterestEarned = fyTx.sumOf {
                    when (LedgerTxType.fromRaw(it.txType)) {
                        LedgerTxType.INTEREST_RECEIVED -> it.amountPaise
                        LedgerTxType.MONEY_RECEIVED -> it.interestPortionPaise
                        else -> 0L
                    }
                }
                val fyExpense = fyTx.filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.EXPENSE_PAID }.sumOf { it.amountPaise }
                val fyEmiPaid = fyTx.filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.EMI_PAID }.sumOf { it.amountPaise }
                val fyInterestPaid = fyTx.filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.EMI_PAID }.sumOf { it.interestPortionPaise }
                ReportTableData(
                    title = reportType.title,
                    subtitle = "Indian Financial Year: ${FinanceDateUtils.formatDate(fyStart)} – ${FinanceDateUtils.formatDate(fyEnd)}",
                    headers = listOf("FY Line Item", "Amount (INR)"),
                    rows = listOf(
                        listOf("Salary & Business Income", fmt(fyIncome)),
                        listOf("Interest Earned from Lending", fmt(fyInterestEarned)),
                        listOf("Operating Living Expenses", fmt(fyExpense)),
                        listOf("Total Loan EMIs Paid", fmt(fyEmiPaid)),
                        listOf("Loan Interest Component Paid", fmt(fyInterestPaid)),
                        listOf("Net FY Cash Surplus", fmt(fyIncome + fyInterestEarned - fyExpense - fyEmiPaid))
                    ),
                    summaryLines = listOf("Net FY Surplus" to fmt(fyIncome + fyInterestEarned - fyExpense - fyEmiPaid))
                )
            }
            ReportType.CAPITAL_UTILIZATION -> ReportTableData(
                title = reportType.title,
                subtitle = "Fund lineage & active allocation status as of ${FinanceDateUtils.formatDate(System.currentTimeMillis())}",
                headers = listOf("Root Source", "Destination", "Category", "Active Amt", "Realized", "Unrealized", "Status"),
                rows = capitalSummary.allocationSummaries.map { s ->
                    listOf(
                        s.allocation.rootSourceName.ifBlank { s.allocation.sourceName },
                        s.allocation.destinationName,
                        CapitalDestinationType.fromRaw(s.allocation.destinationType).shortLabel,
                        fmt(s.netRetainedPrincipalPaise),
                        fmt(s.realizedReturnPaise),
                        fmt(s.unrealizedReturnPaise),
                        s.linkedStatusLabel
                    )
                },
                summaryLines = listOf(
                    "Own Capital (Equity)" to fmt(capitalSummary.ownCapitalPaise),
                    "Borrowed Capital Outstanding" to fmt(capitalSummary.borrowedCapitalOutstandingPaise),
                    "Unallocated Loan Proceeds" to fmt(capitalSummary.unallocatedLoanCapitalPaise),
                    "Total Realized Returns" to fmt(capitalSummary.totalRealizedReturnPaise)
                )
            )
            ReportType.BORROWED_VS_RETURNS -> ReportTableData(
                title = reportType.title,
                subtitle = "Loan-wise borrowing cost vs. deployed capital returns (Realized / Accrued / Unrealized)",
                headers = listOf("Loan", "Allocated", "Borrow Cost", "Realized", "Accrued+Paper", "Net Benefit", "Spread"),
                rows = capitalSummary.loanAnalyses.map { la ->
                    val nonCash = la.totalAccruedReturnPaise + la.totalUnrealizedReturnPaise
                    listOf(
                        la.loanValuation.loan.loanName,
                        "${fmt(la.allocatedPaise)} (${la.utilizationPercent.toInt()}%)",
                        fmt(la.totalBorrowingCostToDatePaise),
                        fmt(la.totalRealizedReturnPaise),
                        fmt(nonCash),
                        fmt(la.netArbitrageTotalPaise),
                        "${"%+.1f".format(la.arbitrageSpreadPercent)}%"
                    )
                },
                summaryLines = listOf(
                    "Total Borrowing Cost (To Date)" to fmt(capitalSummary.totalBorrowingCostToDatePaise),
                    "Total Realized Cash Returns" to fmt(capitalSummary.totalRealizedReturnPaise),
                    "Total Accrued & Unrealized Returns" to fmt(capitalSummary.totalAccruedReturnPaise + capitalSummary.totalUnrealizedReturnPaise),
                    "Net Capital Benefit (Total)" to fmt(capitalSummary.netTotalBenefitPaise)
                )
            )
        }
    }

    fun exportReportAsPdf(context: Context, table: ReportTableData): Result<File> = try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = table.title.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val outFile = File(dir, "artha_${safeName}_${System.currentTimeMillis()}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val titlePaint = Paint().apply {
            color = Color.rgb(11, 93, 74)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10f
            isAntiAlias = true
        }
        val headerBgPaint = Paint().apply { color = Color.rgb(232, 245, 240) }
        val headerTextPaint = Paint().apply {
            color = Color.rgb(11, 93, 74)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val rowTextPaint = Paint().apply {
            color = Color.BLACK
            textSize = 9f
            isAntiAlias = true
        }
        val dividerPaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 0.7f
        }

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas: Canvas = page.canvas
        var y = 48f

        fun drawHeader() {
            canvas.drawText("ARTHA LEDGER · ${table.title}", margin, y, titlePaint)
            y += 18f
            canvas.drawText(table.subtitle, margin, y, subtitlePaint)
            y += 18f
            val colCount = table.headers.size.coerceAtLeast(1)
            val colWidth = (pageWidth - margin * 2) / colCount
            canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 6f, headerBgPaint)
            table.headers.forEachIndexed { idx, h ->
                canvas.drawText(h.take(18), margin + idx * colWidth + 3f, y, headerTextPaint)
            }
            y += 16f
        }

        drawHeader()

        val colCount = table.headers.size.coerceAtLeast(1)
        val colWidth = (pageWidth - margin * 2) / colCount

        if (table.rows.isEmpty()) {
            canvas.drawText("No records in selected period.", margin, y + 10f, rowTextPaint)
            y += 24f
        } else {
            for (row in table.rows) {
                if (y > pageHeight - 70f) {
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = 48f
                    drawHeader()
                }
                row.forEachIndexed { idx, cell ->
                    canvas.drawText(cell.take(22), margin + idx * colWidth + 3f, y, rowTextPaint)
                }
                canvas.drawLine(margin, y + 4f, pageWidth - margin, y + 4f, dividerPaint)
                y += 16f
            }
        }

        y += 12f
        table.summaryLines.forEach { (k, v) ->
            if (y > pageHeight - 40f) {
                pdf.finishPage(page)
                pageNumber++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = 48f
            }
            canvas.drawText("$k: $v", margin, y, headerTextPaint)
            y += 16f
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun exportReportAsExcelCsv(context: Context, table: ReportTableData): Result<File> = try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = table.title.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val outFile = File(dir, "artha_${safeName}_${System.currentTimeMillis()}.csv")

        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM so Microsoft Excel displays ₹ correctly
        sb.appendLine("\"${escapeCsv(table.title)}\",\"${escapeCsv(table.subtitle)}\"")
        sb.appendLine(table.headers.joinToString(",") { "\"${escapeCsv(it)}\"" })
        table.rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { "\"${escapeCsv(it)}\"" })
        }
        sb.appendLine()
        table.summaryLines.forEach { (k, v) ->
            sb.appendLine("\"${escapeCsv(k)}\",\"${escapeCsv(v)}\"")
        }
        outFile.writeText(sb.toString(), Charsets.UTF_8)
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun exportFullBackupJson(
        context: Context,
        accounts: List<FinancialAccount>,
        borrowers: List<BorrowerSummary>,
        loans: List<LoanValuation>,
        ledger: List<LedgerTransaction>
    ): Result<File> = try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(dir, "artha_backup_${System.currentTimeMillis()}.json")
        val root = JSONObject().apply {
            put("app", "Artha Ledger")
            put("exportedAtMillis", System.currentTimeMillis())
            put("accounts", JSONArray(accounts.map { a ->
                JSONObject().apply {
                    put("name", a.name)
                    put("accountType", a.accountType)
                    put("manualAsset", a.manualAsset)
                    put("currentBalancePaise", a.currentBalancePaise)
                    put("maskedAccountNumber", a.maskedAccountNumber ?: "")
                }
            }))
            put("borrowers", JSONArray(borrowers.map { b ->
                JSONObject().apply {
                    put("name", b.borrower.name)
                    put("phone", b.borrower.phone ?: "")
                    put("totalLentPaise", b.totalLentPaise)
                    put("totalOutstandingPaise", b.totalOutstandingPaise)
                }
            }))
            put("loans", JSONArray(loans.map { l ->
                JSONObject().apply {
                    put("loanName", l.loan.loanName)
                    put("lenderName", l.loan.lenderName)
                    put("originalPrincipalPaise", l.originalPrincipalPaise)
                    put("principalOutstandingPaise", l.principalOutstandingPaise)
                    put("emiAmountPaise", l.currentEmiPaise)
                }
            }))
            put("ledgerCount", ledger.size)
        }
        outFile.writeText(root.toString(2), Charsets.UTF_8)
        Result.success(outFile)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun shareExportedFile(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Artha Ledger Export · ${file.name}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share or Save Report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun fmt(paise: Long): String = IndianCurrencyFormatter.formatPaise(paise)

    private fun pct(part: Long, total: Long): String {
        if (total <= 0L) return "0%"
        return "${((part.toDouble() / total.toDouble()) * 100.0).toInt()}%"
    }

    private fun escapeCsv(v: String): String = v.replace("\"", "\"\"")
}
