package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.model.AiChatMessage
import com.example.data.model.BorrowerSummary
import com.example.data.model.CapitalFlowDashboardSummary
import com.example.data.model.DashboardMetrics
import com.example.data.model.DocumentExtractionDraft
import com.example.data.model.DocumentType
import com.example.data.model.FinanceCategories
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialGoal
import com.example.data.model.FinancialObligation
import com.example.data.model.LendingPortfolioIntelligence
import com.example.data.model.LoanValuation
import com.example.data.model.ScenarioHorizonSummary
import com.example.data.model.SpendingIntelligence
import com.example.domain.engine.FinanceDateUtils
import com.example.domain.engine.FinancialIntelligenceEngine
import com.example.domain.engine.IndianCurrencyFormatter
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.InputStream
import java.util.Locale

private const val TAG = "ArthaAiService"

/**
 * Firebase AI Logic service powering Artha Ledger's Financial Assistant,
 * Multimodal Document Intelligence, and Semantic Search Understanding.
 *
 * Security & Financial Integrity Contract:
 * - Routes strictly through `Firebase.ai` protected by Firebase App Check (no client API key).
 * - Never performs primary financial arithmetic; reasons strictly over deterministic snapshot values.
 * - Minimizes PII (excludes email, phone numbers, raw account numbers, PIN hashes).
 * - Never executes transactions autonomously; document extractions are untrusted until user review.
 */
class ArthaAiService {

    private val chatSystemInstruction = content {
        text(
            """
            You are Artha AI, a calm, trustworthy, personal financial analyst inside the Artha Ledger app.
            Rules you MUST follow strictly:
            1. Use ONLY the verified deterministic financial numbers provided in the FINANCIAL_SNAPSHOT context. NEVER invent, guess, or fabricate balances, dates, borrowers, loans, or transactions.
            2. Clearly distinguish ACTUAL recorded figures from ESTIMATES or PROJECTIONS whenever discussing forecasts, expected repayments, or savings.
            3. Reference specific accounts, borrowers, loans, categories, or obligations from the snapshot so the user can verify every statement.
            4. Keep tone supportive, clear, concise, and non-judgmental. Never shame spending.
            5. Use Indian Rupee formatting (₹ with Lakhs/Crores or Indian commas) matching the snapshot.
            6. You CANNOT autonomously transfer money, pay bills, or edit records. If an action is needed, guide the user on which section of Artha Ledger to open.
            7. If the snapshot lacks data to answer a question, say so plainly and tell the user what record to add.
            8. At the very end of your response, add one line starting with `FOLLOW_UPS:` followed by 2 to 3 short, relevant follow-up questions separated by ` | `.
            """.trimIndent()
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = chatSystemInstruction
        )
    }

    private val documentExtractionSchema = Schema.obj(
        properties = mapOf(
            "docType" to Schema.enumeration(
                values = DocumentType.entries.map { it.name },
                description = "Closest matching financial document category"
            ),
            "title" to Schema.string(description = "Short descriptive title for the document, e.g. BESCOM Electricity Bill Oct"),
            "counterparty" to Schema.string(description = "Merchant, bank, lender, insurer, or payee name", nullable = true),
            "amountRupees" to Schema.double(description = "Primary monetary amount in INR rupees (0 if not visible)", nullable = true),
            "dateIso" to Schema.string(description = "Document or payment date in YYYY-MM-DD format if visible", nullable = true),
            "dueDateIso" to Schema.string(description = "Due date, renewal date, or expiry date in YYYY-MM-DD format if visible", nullable = true),
            "interestRatePercent" to Schema.double(description = "Annual interest rate percentage if a loan/credit document (0 if absent)", nullable = true),
            "emiRupees" to Schema.double(description = "Monthly EMI amount in INR rupees if a loan document (0 if absent)", nullable = true),
            "category" to Schema.string(description = "Suggested expense or obligation category from standard categories", nullable = true),
            "summary" to Schema.string(description = "1-2 sentence factual summary citing key visible figures from the document"),
            "confidenceNote" to Schema.string(description = "Brief note on clarity or any fields that the user should double-check")
        ),
        optionalProperties = listOf(
            "counterparty", "amountRupees", "dateIso", "dueDateIso",
            "interestRatePercent", "emiRupees", "category"
        )
    )

    private val documentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = documentExtractionSchema
            }
        )
    }

    private val fastSearchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = Schema.obj(
                    properties = mapOf(
                        "keywords" to Schema.array(Schema.string(), description = "Key entity, person, category, or merchant terms to match"),
                        "daysLookback" to Schema.integer(description = "Number of days back to filter if user mentions a timeframe, else 0"),
                        "intentSummary" to Schema.string(description = "Short 1-line description of what is being searched")
                    ),
                    optionalProperties = listOf("daysLookback")
                )
            }
        )
    }

    private val smsEnrichmentModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = Schema.obj(
                    properties = mapOf(
                        "merchantName" to Schema.string(description = "Clean, normalized merchant or counterparty name (max 60 chars)"),
                        "suggestedCategory" to Schema.string(description = "Exact matching category name from the provided AVAILABLE_CATEGORIES list"),
                        "categoryReason" to Schema.string(description = "Short 1-line reason explaining why this category fits (max 140 chars)"),
                        "confidenceBoost" to Schema.integer(description = "Confidence score 0 to 100 for this classification")
                    )
                )
            }
        )
    }

    /**
     * Builds a compact, privacy-minimized deterministic financial snapshot for AI context.
     * Deliberately strips emails, phone numbers, raw account numbers, and PIN data.
     */
    fun buildMinimizedSnapshot(
        metrics: DashboardMetrics,
        accounts: List<FinancialAccount>,
        borrowers: List<BorrowerSummary>,
        loans: List<LoanValuation>,
        obligations: List<FinancialObligation>,
        goals: List<FinancialGoal>,
        spending: SpendingIntelligence,
        lendingIntel: LendingPortfolioIntelligence,
        scenarioForecasts: List<ScenarioHorizonSummary>,
        capitalFlow: CapitalFlowDashboardSummary = CapitalFlowDashboardSummary(),
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=== VERIFIED FINANCIAL_SNAPSHOT (As of ${FinanceDateUtils.formatDate(nowMillis)}) ===")
        sb.appendLine("ACTUAL TOTALS:")
        sb.appendLine("- Liquid Cash & Bank Balance: ${IndianCurrencyFormatter.formatPaise(metrics.totalLiquidityPaise)}")
        sb.appendLine("- Manual Assets (Gold/Investments/Other): ${IndianCurrencyFormatter.formatPaise(metrics.totalManualAssetsPaise)}")
        sb.appendLine("- Total Lending Receivables (Principal + Accrued Interest): ${IndianCurrencyFormatter.formatPaise(metrics.totalReceivablePaise)} (Principal: ${IndianCurrencyFormatter.formatPaise(metrics.totalMoneyLentPrincipalPaise)}, Unpaid Interest: ${IndianCurrencyFormatter.formatPaise(metrics.totalOutstandingInterestReceivablePaise)})")
        sb.appendLine("- Overdue Receivables: ${IndianCurrencyFormatter.formatPaise(metrics.overdueReceivablesPaise)}")
        sb.appendLine("- Total Active Loan Principal Owed: ${IndianCurrencyFormatter.formatPaise(metrics.totalOutstandingLoansPaise)} across ${metrics.activeLoansCount} active loan(s)")
        sb.appendLine("- Total Monthly EMI Obligation: ${IndianCurrencyFormatter.formatPaise(metrics.totalMonthlyEmiPaise)}")
        sb.appendLine("- Net Worth: ${IndianCurrencyFormatter.formatPaise(metrics.netWorthPaise)} (Assets ${IndianCurrencyFormatter.formatPaise(metrics.totalAssetsPaise)} - Liabilities ${IndianCurrencyFormatter.formatPaise(metrics.totalLiabilitiesPaise)})")
        sb.appendLine("- Monthly Savings: ${IndianCurrencyFormatter.formatPaise(metrics.monthlySavingsPaise)} | Savings Rate: ${"%.1f".format(Locale.ENGLISH, metrics.savingsRatePercent)}% | DTI: ${"%.1f".format(Locale.ENGLISH, metrics.debtToIncomePercent)}% | Emergency Fund: ${"%.1f".format(Locale.ENGLISH, metrics.emergencyFundMonths)} months")
        sb.appendLine("- Interest Earned (Received): ${IndianCurrencyFormatter.formatPaise(metrics.totalInterestEarnedPaise)} | Interest Paid on Loans: ${IndianCurrencyFormatter.formatPaise(metrics.totalInterestPaidPaise)}")

        sb.appendLine("\nACCOUNTS (Active, Masked):")
        val activeAccs = accounts.filter { !it.archived }
        if (activeAccs.isEmpty()) sb.appendLine("- None recorded")
        else activeAccs.take(10).forEach { acc ->
            sb.appendLine("- ${acc.name} (${acc.accountType}): ${IndianCurrencyFormatter.formatPaise(acc.currentBalancePaise)}")
        }

        sb.appendLine("\nSPENDING INTELLIGENCE (This Month vs Last Month):")
        sb.appendLine("- This Month Spend: ${IndianCurrencyFormatter.formatPaise(spending.thisMonthSpendPaise)} (Fixed: ${IndianCurrencyFormatter.formatPaise(spending.fixedExpensesPaise)}, Variable: ${IndianCurrencyFormatter.formatPaise(spending.variableExpensesPaise)})")
        sb.appendLine("- Last Month Spend: ${IndianCurrencyFormatter.formatPaise(spending.lastMonthSpendPaise)} (MoM change: ${"%.1f".format(Locale.ENGLISH, spending.monthOverMonthDeltaPercent)}%)")
        spending.categoryBreakdown.take(6).forEach { cat ->
            sb.appendLine("  * ${cat.category}: ${IndianCurrencyFormatter.formatPaise(cat.currentMonthPaise)} (Last mo: ${IndianCurrencyFormatter.formatPaise(cat.previousMonthPaise)})")
        }

        sb.appendLine("\nBORROWERS / MONEY LENT:")
        val openBorrowers = borrowers.filter { it.totalOutstandingPaise > 0L }
        if (openBorrowers.isEmpty()) sb.appendLine("- No open borrower receivables")
        else {
            if (lendingIntel.concentrationNote.isNotBlank()) sb.appendLine("- Portfolio Note: ${lendingIntel.concentrationNote}")
            openBorrowers.take(10).forEach { b ->
                val nextDate = b.nextExpectedDateMillis?.let { FinanceDateUtils.formatDate(it) } ?: "Flexible"
                sb.appendLine("- ${b.borrower.name}: Total Due ${IndianCurrencyFormatter.formatPaise(b.totalOutstandingPaise)} (Principal ${IndianCurrencyFormatter.formatPaise(b.remainingPrincipalPaise)}, Unpaid Interest ${IndianCurrencyFormatter.formatPaise(b.outstandingInterestPaise)}), Status=${b.overallStatus.label}, Next Expected=$nextDate")
            }
        }

        sb.appendLine("\nACTIVE LOANS:")
        val openLoans = loans.filter { it.principalOutstandingPaise > 0L }
        if (openLoans.isEmpty()) sb.appendLine("- No active loans")
        else openLoans.take(10).forEach { lv ->
            val nextEmi = lv.nextEmiDateMillis?.let { FinanceDateUtils.formatDate(it) } ?: "—"
            sb.appendLine("- ${lv.loan.loanName} (${lv.loan.lenderName}): Outstanding ${IndianCurrencyFormatter.formatPaise(lv.principalOutstandingPaise)}, Rate ${IndianCurrencyFormatter.formatBpsAsPercent(lv.loan.interestRateBps)}, EMI ${IndianCurrencyFormatter.formatPaise(lv.currentEmiPaise)}/mo, Remaining ${lv.remainingTenureMonths}m, Next EMI $nextEmi, Est. Remaining Interest ${IndianCurrencyFormatter.formatPaise(lv.remainingInterestEstimatePaise)}")
        }

        sb.appendLine("\nUPCOMING OBLIGATIONS & BILLS:")
        val openObs = obligations.filter {
            val st = FinancialIntelligenceEngine.effectiveObligationStatus(it, nowMillis)
            st.name != "PAID" && st.name != "CANCELLED" && st.name != "SKIPPED"
        }.sortedBy { it.dueDateMillis }
        if (openObs.isEmpty()) sb.appendLine("- No pending bills/obligations tracked")
        else openObs.take(10).forEach { ob ->
            val st = FinancialIntelligenceEngine.effectiveObligationStatus(ob, nowMillis)
            sb.appendLine("- ${ob.name} (${ob.category}): ${IndianCurrencyFormatter.formatPaise(ob.amountPaise)}${if (ob.estimatedAmount) " [EST]" else ""}, Due ${FinanceDateUtils.formatDate(ob.dueDateMillis)}, Status=${st.label}")
        }

        sb.appendLine("\nGOALS:")
        if (goals.isEmpty()) sb.appendLine("- No goals recorded")
        else goals.take(6).forEach { g ->
            sb.appendLine("- ${g.title}: ${IndianCurrencyFormatter.formatPaise(g.currentAmountPaise)} / ${IndianCurrencyFormatter.formatPaise(g.targetAmountPaise)} by ${FinanceDateUtils.formatDate(g.targetDateMillis)}")
        }

        sb.appendLine("\nFORECAST PROJECTIONS (ESTIMATES — NOT GUARANTEED):")
        scenarioForecasts.forEach { f ->
            sb.appendLine("- ${f.horizonLabel}: Expected=${IndianCurrencyFormatter.formatPaise(f.expectedBalancePaise)} (Optimistic=${IndianCurrencyFormatter.formatPaise(f.optimisticBalancePaise)}, Conservative=${IndianCurrencyFormatter.formatPaise(f.conservativeBalancePaise)}; Confirmed Outflows=${IndianCurrencyFormatter.formatPaise(f.confirmedOutflowsPaise)}, Estimated Outflows=${IndianCurrencyFormatter.formatPaise(f.estimatedOutflowsPaise)})")
        }

        sb.appendLine("\nCAPITAL STRUCTURE, FUND UTILIZATION & ARBITRAGE:")
        val totalCombinedReturns = capitalFlow.totalRealizedReturnPaise + capitalFlow.totalAccruedReturnPaise + capitalFlow.totalUnrealizedReturnPaise
        sb.appendLine("- Own Net Capital: ${IndianCurrencyFormatter.formatPaise(capitalFlow.ownCapitalPaise)} | Borrowed Capital Outstanding: ${IndianCurrencyFormatter.formatPaise(capitalFlow.borrowedCapitalOutstandingPaise)} | Invested Capital: ${IndianCurrencyFormatter.formatPaise(capitalFlow.investedCapitalPaise)}")
        sb.appendLine("- Active Allocated Capital: ${IndianCurrencyFormatter.formatPaise(capitalFlow.totalActiveAllocatedPaise)} (Loan-Funded Allocated: ${IndianCurrencyFormatter.formatPaise(capitalFlow.allocatedLoanCapitalPaise)}, Unallocated Loan Proceeds: ${IndianCurrencyFormatter.formatPaise(capitalFlow.unallocatedLoanCapitalPaise)})")
        sb.appendLine("- Capital Returns vs. Borrowing Cost: Realized ${IndianCurrencyFormatter.formatPaise(capitalFlow.totalRealizedReturnPaise)} + Accrued ${IndianCurrencyFormatter.formatPaise(capitalFlow.totalAccruedReturnPaise)} + Unrealized ${IndianCurrencyFormatter.formatPaise(capitalFlow.totalUnrealizedReturnPaise)} = ${IndianCurrencyFormatter.formatPaise(totalCombinedReturns)} vs Borrowing Cost To Date ${IndianCurrencyFormatter.formatPaise(capitalFlow.totalBorrowingCostToDatePaise)} -> Net Benefit ${IndianCurrencyFormatter.formatPaise(capitalFlow.netTotalBenefitPaise, showPlusSign = true)}")
        capitalFlow.loanAnalyses.take(6).forEach { lu ->
            val v = lu.loanValuation
            sb.appendLine("  * Loan '${v.loan.loanName}': Disbursed ${IndianCurrencyFormatter.formatPaise(lu.disbursedPaise)}, Allocated ${IndianCurrencyFormatter.formatPaise(lu.allocatedPaise)} (${"%.0f".format(Locale.ENGLISH, lu.utilizationPercent)}%), Unallocated ${IndianCurrencyFormatter.formatPaise(lu.unallocatedPaise)}, Returns ${IndianCurrencyFormatter.formatPaise(lu.totalCombinedReturnPaise)} vs Cost To Date ${IndianCurrencyFormatter.formatPaise(lu.totalBorrowingCostToDatePaise)} -> Net ${IndianCurrencyFormatter.formatPaise(lu.netArbitrageTotalPaise, showPlusSign = true)} [${lu.verdictLabel}]")
        }
        return sb.toString()
    }

    /**
     * Streams a multi-turn Gemini response grounded in the deterministic snapshot.
     */
    fun streamFinancialChat(
        userPrompt: String,
        history: List<AiChatMessage>,
        minimizedSnapshot: String
    ): Flow<String> = flow {
        val chatHistory = history.takeLast(8).map { msg ->
            content(if (msg.isUser) "user" else "model") {
                text(msg.text)
            }
        }
        val groundedPrompt = buildString {
            appendLine(minimizedSnapshot)
            appendLine()
            appendLine("USER QUESTION:")
            appendLine(userPrompt.trim())
        }
        try {
            withTimeout(60_000L) {
                val chat = chatModel.startChat(history = chatHistory)
                val accumulated = StringBuilder()
                chat.sendMessageStream(groundedPrompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
                if (accumulated.isBlank()) {
                    throw IllegalStateException("Artha AI returned an empty response. Please try again.")
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Streaming chat timed out", e)
            throw IllegalStateException("AI response timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Streaming chat failed", e)
            throw e
        }
    }

    /**
     * Parses the raw streamed response into clean display text + tappable follow-up suggestions.
     */
    fun extractFollowUps(rawResponse: String): Pair<String, List<String>> {
        val marker = "FOLLOW_UPS:"
        val idx = rawResponse.lastIndexOf(marker)
        if (idx < 0) return rawResponse.trim() to emptyList()
        val body = rawResponse.substring(0, idx).trim()
        val followLine = rawResponse.substring(idx + marker.length).trim()
        val chips = followLine
            .split("|")
            .map { it.trim().trimStart('-', '*', '•', ' ') }
            .filter { it.length in 5..90 }
            .take(3)
        return body to chips
    }

    /**
     * Extracts structured financial metadata from an uploaded document image or text summary
     * using Gemini 3.8 Flash structured JSON output.
     * Results are ALWAYS treated as untrusted drafts requiring explicit user confirmation.
     */
    suspend fun extractDocumentMetadata(
        context: Context,
        fileUri: Uri?,
        mimeType: String?,
        docTypeHint: DocumentType,
        optionalNoteOrText: String
    ): DocumentExtractionDraft = withContext(Dispatchers.IO) {
        val bitmap: Bitmap? = if (fileUri != null && (mimeType?.startsWith("image/") == true || mimeType == null)) {
            decodeSafeBitmap(context, fileUri)
        } else null

        if (bitmap == null && optionalNoteOrText.isBlank()) {
            throw IllegalArgumentException("Please attach an image receipt/bill/agreement or paste document text for AI extraction.")
        }

        val prompt = buildString {
            appendLine("Analyze this financial document (user hint: ${docTypeHint.label}) and extract structured financial fields.")
            appendLine("Standard expense categories: ${FinanceCategories.expenseCategories.joinToString(", ")}.")
            appendLine("Only extract values clearly visible in the document. If a field is not present, omit it or use 0.")
            if (optionalNoteOrText.isNotBlank()) {
                appendLine("Additional user-provided text/notes from the document:")
                appendLine(optionalNoteOrText.take(2500))
            }
        }

        try {
            val response = withTimeout(60_000L) {
                documentModel.generateContent(
                    content {
                        if (bitmap != null) image(bitmap)
                        text(prompt)
                    }
                )
            }
            val jsonString = response.text ?: throw IllegalStateException("AI returned an empty extraction response.")
            val json = JSONObject(jsonString)

            val parsedDocType = DocumentType.fromRaw(json.optString("docType", docTypeHint.name))
            val title = json.optString("title", "").ifBlank { "${parsedDocType.label} Document" }
            val counterparty = json.optString("counterparty", "").takeIf { it != "null" }.orEmpty()
            val amountRupees = json.optDouble("amountRupees", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val amountPaise = IndianCurrencyFormatter.parseRupeesToPaise(
                String.format(Locale.ENGLISH, "%.2f", amountRupees)
            ) ?: 0L
            val dateIso = json.optString("dateIso", "").takeIf { it != "null" }.orEmpty()
            val dueDateIso = json.optString("dueDateIso", "").takeIf { it != "null" }.orEmpty()
            val dateMillis = FinanceDateUtils.parseIsoDate(dateIso) ?: System.currentTimeMillis()
            val dueDateMillis = FinanceDateUtils.parseIsoDate(dueDateIso) ?: 0L
            val ratePct = json.optDouble("interestRatePercent", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val rateBps = (ratePct * 100.0).toLong().coerceIn(0L, 100_000L)
            val emiRupees = json.optDouble("emiRupees", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val emiPaise = IndianCurrencyFormatter.parseRupeesToPaise(
                String.format(Locale.ENGLISH, "%.2f", emiRupees)
            ) ?: 0L
            val category = json.optString("category", "Other").takeIf { it.isNotBlank() && it != "null" } ?: "Other"
            val summary = json.optString("summary", "").takeIf { it != "null" }.orEmpty()
            val confidenceNote = json.optString("confidenceNote", "Verify extracted amounts and dates before saving.")

            DocumentExtractionDraft(
                docType = parsedDocType,
                title = title,
                counterparty = counterparty,
                amountPaise = amountPaise,
                dateMillis = dateMillis,
                dueDateMillis = dueDateMillis,
                interestRateBps = rateBps,
                emiPaise = emiPaise,
                category = category,
                summary = summary,
                confidenceNote = confidenceNote,
                fileUri = fileUri?.toString(),
                mimeType = mimeType
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Document extraction timed out", e)
            throw IllegalStateException("Document extraction timed out after 60 seconds. Please retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Document extraction failed", e)
            throw e
        }
    }

    /**
     * Uses fast Gemini 3.5 Flash-Lite to parse natural-language search queries into keywords and lookback window.
     */
    suspend fun understandSearchQuery(query: String): Triple<List<String>, Int, String> {
        try {
            val response = withTimeout(30_000L) {
                fastSearchModel.generateContent(
                    "Extract search keywords and lookback days from this personal finance search query: \"$query\""
                )
            }
            val json = JSONObject(response.text ?: throw IllegalStateException("Empty search parse"))
            val kwArr = json.optJSONArray("keywords")
            val keywords = buildList {
                if (kwArr != null) {
                    for (i in 0 until kwArr.length()) {
                        kwArr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                }
            }
            val days = json.optInt("daysLookback", 0).coerceIn(0, 3650)
            val intent = json.optString("intentSummary", "")
            return Triple(keywords, days, intent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Semantic search parse failed", e)
            throw e
        }
    }

    /**
     * Uses fast Gemini 3.5 Flash-Lite to enrich an ambiguous, already-redacted financial SMS.
     * Security Contract:
     * - Caller MUST pass redacted non-OTP text only.
     * - Never modifies numeric amounts; only refines merchant name and suggested category from [availableCategories].
     */
    suspend fun enrichAmbiguousSms(
        redactedSnippet: String,
        sender: String,
        detectedKindLabel: String,
        availableCategories: List<String>
    ): SmsAiEnrichmentResult? = withContext(Dispatchers.IO) {
        if (redactedSnippet.isBlank() || availableCategories.isEmpty()) return@withContext null
        val prompt = buildString {
            appendLine("Classify this redacted Indian financial SMS alert.")
            appendLine("Sender: ${sender.take(32)}")
            appendLine("Detected Type: $detectedKindLabel")
            appendLine("AVAILABLE_CATEGORIES: ${availableCategories.joinToString(", ")}")
            appendLine("Pick suggestedCategory strictly from AVAILABLE_CATEGORIES. Normalize merchantName cleanly.")
            appendLine("Redacted SMS: ${redactedSnippet.take(350)}")
        }
        try {
            val response = withTimeout(18_000L) {
                smsEnrichmentModel.generateContent(prompt)
            }
            val json = JSONObject(response.text ?: return@withContext null)
            val merchant = json.optString("merchantName", "").trim().take(80)
            val rawCategory = json.optString("suggestedCategory", "").trim()
            val validCategory = availableCategories.firstOrNull { it.equals(rawCategory, ignoreCase = true) }
                ?: return@withContext null
            val reason = json.optString("categoryReason", "").trim().take(180)
                .ifBlank { "AI classified based on redacted merchant context" }
            val confidence = json.optInt("confidenceBoost", 75).coerceIn(40, 95)
            SmsAiEnrichmentResult(
                merchantName = merchant,
                suggestedCategory = validCategory,
                categoryReason = reason,
                confidenceScore = confidence
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Never log SMS text; log only failure class
            Log.w(TAG, "Optional SMS AI enrichment skipped (${e.javaClass.simpleName})")
            null
        }
    }

    private fun decodeSafeBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream: InputStream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1280) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream: InputStream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode document image URI", e)
            null
        }
    }
}
