package com.example.data.model

enum class DateRangePreset(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    LAST_3_MONTHS("Last 3M"),
    THIS_YEAR("This Year"),
    LAST_YEAR("Last Year"),
    CUSTOM("Custom")
}

data class DateRangeFilter(
    val preset: DateRangePreset = DateRangePreset.THIS_MONTH,
    val startMillis: Long,
    val endMillis: Long
)

data class LendingStatementRow(
    val dateMillis: Long,
    val label: String,
    val amountPaise: Long,
    val isCredit: Boolean,
    val details: String
)

data class LendingValuation(
    val record: LendingRecord,
    val originalPrincipalPaise: Long,
    val principalRepaidPaise: Long,
    val remainingPrincipalPaise: Long,
    val accruedInterestPaise: Long,
    val interestReceivedPaise: Long,
    val outstandingInterestPaise: Long,
    val totalReturnedPaise: Long,
    val totalOutstandingPaise: Long,
    val estimatedMonthlyInterestPaise: Long,
    val lastPaymentDateMillis: Long?,
    val nextExpectedDateMillis: Long,
    val computedStatus: LendingStatus,
    val isManualOverride: Boolean,
    val daysElapsed: Long,
    val statementRows: List<LendingStatementRow>
)

data class BorrowerSummary(
    val borrower: BorrowerProfile,
    val lendings: List<LendingValuation>,
    val totalLentPaise: Long,
    val totalReturnedPaise: Long,
    val remainingPrincipalPaise: Long,
    val accruedInterestPaise: Long,
    val interestReceivedPaise: Long,
    val outstandingInterestPaise: Long,
    val totalOutstandingPaise: Long,
    val overdueAmountPaise: Long,
    val lastPaymentDateMillis: Long?,
    val nextExpectedDateMillis: Long?,
    val overallStatus: LendingStatus
)

enum class EmiScheduleStatus(val label: String) {
    PAID("Paid"),
    PARTIALLY_PAID("Partially Paid"),
    SKIPPED("Skipped"),
    PREPAID("Prepaid"),
    DUE_TODAY("Due Today"),
    OVERDUE("Overdue"),
    UPCOMING("Upcoming")
}

data class LoanAmortizationRow(
    val emiNumber: Int,
    val dueDateMillis: Long,
    val emiAmountPaise: Long,
    val principalComponentPaise: Long,
    val interestComponentPaise: Long,
    val remainingPrincipalPaise: Long,
    val paidAmountPaise: Long,
    val lateFeePaise: Long,
    val status: EmiScheduleStatus
)

data class LoanValuation(
    val loan: LoanRecord,
    val originalPrincipalPaise: Long,
    val principalRepaidPaise: Long,
    val principalOutstandingPaise: Long,
    val interestPaidPaise: Long,
    val remainingInterestEstimatePaise: Long,
    val totalPayablePaise: Long,
    val currentEmiPaise: Long,
    val paidEmisCount: Int,
    val remainingTenureMonths: Int,
    val nextEmiDateMillis: Long?,
    val projectedEndDateMillis: Long,
    val completionPercent: Float,
    val schedule: List<LoanAmortizationRow>,
    val overdueCount: Int
)

data class DashboardMetrics(
    val totalLiquidityPaise: Long = 0L,
    val totalManualAssetsPaise: Long = 0L,
    val totalMoneyLentPrincipalPaise: Long = 0L,
    val totalReceivablePaise: Long = 0L,
    val totalOutstandingInterestReceivablePaise: Long = 0L,
    val totalMoneyBorrowedOriginalPaise: Long = 0L,
    val totalOutstandingLoansPaise: Long = 0L,
    val totalRemainingLoanInterestPaise: Long = 0L,
    val totalMonthlyEmiPaise: Long = 0L,
    val totalInterestEarnedPaise: Long = 0L,
    val totalInterestPaidPaise: Long = 0L,
    val periodIncomePaise: Long = 0L,
    val periodExpensesPaise: Long = 0L,
    val yearlyIncomePaise: Long = 0L,
    val yearlyExpensesPaise: Long = 0L,
    val totalAssetsPaise: Long = 0L,
    val totalLiabilitiesPaise: Long = 0L,
    val netWorthPaise: Long = 0L,
    val monthlySavingsPaise: Long = 0L,
    val savingsRatePercent: Float = 0f,
    val activeBorrowersCount: Int = 0,
    val overdueReceivablesPaise: Long = 0L,
    val upcomingReceivables30dPaise: Long = 0L,
    val activeLoansCount: Int = 0,
    val expectedMonthlyInflowPaise: Long = 0L,
    val expectedMonthlyOutflowPaise: Long = 0L,
    val debtToIncomePercent: Float = 0f,
    val lendingRecoveryPercent: Float = 0f,
    val emergencyFundMonths: Float = 0f,
    val upcomingObligations30dPaise: Long = 0L
)

data class CashFlowMonthProjection(
    val yearMonthLabel: String,
    val monthStartMillis: Long,
    val expectedIncomePaise: Long,
    val expectedExpensesPaise: Long,
    val emiOutflowPaise: Long,
    val expectedReceiptsPaise: Long,
    val netMonthlyFlowPaise: Long,
    val projectedClosingBalancePaise: Long,
    val confirmedOutflowPaise: Long = emiOutflowPaise,
    val estimatedOutflowPaise: Long = expectedExpensesPaise,
    val confirmedInflowPaise: Long = expectedReceiptsPaise,
    val estimatedInflowPaise: Long = expectedIncomePaise
)

data class WhatIfScenarioInput(
    val prepayLoanId: String? = null,
    val prepayExtraPaise: Long = 0L,
    val newLendingOutflowPaise: Long = 0L,
    val expectedBorrowerReceiptPaise: Long = 0L,
    val salaryChangePercent: Float = 0f,
    val newLoanAmountPaise: Long = 0L,
    val newLoanRatePercent: Float = 12f,
    val newLoanTenureMonths: Int = 24,
    val delayBorrowerId: String? = null,
    val delayMonths: Int = 0,
    val oneTimePurchasePaise: Long = 0L,
    val monthlySavingsIncreasePaise: Long = 0L,
    val monthlyInvestmentSipPaise: Long = 0L,
    val horizonMonths: Int = 12,
    val deployFromLoanId: String? = null,
    val deployAmountPaise: Long = 0L,
    val deployDestinationLabel: String = "Lending / Business",
    val deployExpectedAnnualReturnPercent: Float = 15f,
    val deployReturnMethod: String = CapitalReturnMethod.SIMPLE_INTEREST.name,
    val reallocateFromAssetId: String? = null,
    val reallocateAmountPaise: Long = 0L,
    val reallocateCurrentReturnPercent: Float = 7f,
    val reallocateTargetReturnPercent: Float = 14f
)

data class WhatIfScenarioResult(
    val baselineEndBalancePaise: Long,
    val simulatedEndBalancePaise: Long,
    val balanceDeltaPaise: Long,
    val simulated6MonthBalancePaise: Long,
    val simulated12MonthBalancePaise: Long,
    val interestSavedByPrepaymentPaise: Long,
    val newLoanEstimatedEmiPaise: Long,
    val allLoansFreeDateLabel: String,
    val simulatedMonthlyProjections: List<CashFlowMonthProjection>,
    val simulatedNetWorthDeltaPaise: Long = 0L,
    val simulatedMonthlySavingsDeltaPaise: Long = 0L,
    val projectedInvestmentCorpusPaise: Long = 0L,
    val goalImpactSummary: String = "",
    val simulatedBorrowingCostPaise: Long = 0L,
    val simulatedExpectedReturnPaise: Long = 0L,
    val simulatedArbitrageNetPaise: Long = 0L,
    val simulatedReallocationDeltaPaise: Long = 0L,
    val scenarioAssumptions: List<String> = emptyList()
)

enum class InsightSeverity { POSITIVE, INFO, WARNING, ALERT }

data class FinancialInsight(
    val id: String,
    val title: String,
    val message: String,
    val assumption: String,
    val severity: InsightSeverity
)

data class CalendarEventItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val dueDateMillis: Long,
    val amountPaise: Long,
    val isInflow: Boolean,
    val type: ReminderType,
    val isOverdue: Boolean,
    val leadDays: Int,
    val personName: String? = null,
    val relatedEntityId: String? = null,
    val completed: Boolean = false,
    val isCustomReminder: Boolean = false
)

enum class ReportType(val title: String, val subtitle: String) {
    COMPLETE_STATEMENT("Complete Financial Statement", "Assets, liabilities, net worth, lending, and loans summary"),
    PERSON_WISE_LENDING("Person-Wise Lending Report", "Borrower balances, principal, accrued & received interest"),
    OUTSTANDING_RECEIVABLES("Outstanding Receivables", "All open principal and interest receivables"),
    INTEREST_EARNED("Interest Earned Report", "Accrued vs received interest across lending contracts"),
    LOAN_OUTSTANDING("Loan Outstanding Report", "Remaining principal, tenure, EMI & interest estimates"),
    EMI_PAYMENT_HISTORY("EMI Payment History", "All recorded EMI, partial & prepayment transactions"),
    INCOME_VS_EXPENSE("Monthly Income vs Expenses", "Category and period income and expense ledger"),
    MONTHLY_CASH_FLOW("Monthly Cash Flow", "12-month projected inflows, outflows & closing balances"),
    ASSETS_VS_LIABILITIES("Assets vs Liabilities", "Liquid balances, manual assets & outstanding debts"),
    NET_WORTH("Net Worth Report", "Complete balance sheet net worth breakdown"),
    OVERDUE_PAYMENTS("Overdue Payments Report", "Overdue borrower repayments and missed EMIs"),
    FINANCIAL_YEAR_SUMMARY("Financial Year Summary", "Indian FY (Apr–Mar) income, interest, EMI & savings"),
    CAPITAL_UTILIZATION("Capital Utilization & Lineage", "Where every rupee came from, where it was deployed, and active balances"),
    BORROWED_VS_RETURNS("Borrowed Funds vs. Returns", "Loan borrowing cost vs. realized, accrued & unrealized deployment returns")
}

// ---- Phase 1-5 Intelligence & Timeline Models ----

enum class ActivityEventCategory(val label: String, val isInflow: Boolean) {
    INCOME("Income", true),
    EXPENSE("Expense", false),
    MONEY_LENT("Money Lent", false),
    REPAYMENT_RECEIVED("Repayment Received", true),
    INTEREST_EARNED("Interest Earned", true),
    LOAN_TAKEN("Loan Taken", true),
    EMI_PAID("EMI Paid", false),
    LOAN_PREPAYMENT("Loan Prepayment", false),
    BILL_DUE("Bill Due", false),
    BILL_PAID("Bill Paid", false),
    SUBSCRIPTION_PAYMENT("Subscription", false),
    ACCOUNT_TRANSFER("Account Transfer", false),
    INVESTMENT("Investment", false),
    GOAL_CONTRIBUTION("Goal Contribution", false),
    BALANCE_ADJUSTMENT("Balance Adjustment", true),
    SYSTEM_ALERT("Alert / Reminder", false)
}

data class UnifiedActivityEvent(
    val id: String,
    val timestampMillis: Long,
    val eventType: ActivityEventCategory,
    val title: String,
    val subtitle: String,
    val amountPaise: Long,
    val accountId: String? = null,
    val accountName: String? = null,
    val relatedEntityType: String? = null, // BORROWER, LOAN, OBLIGATION, ACCOUNT, GOAL, LEDGER
    val relatedEntityId: String? = null,
    val counterpartyName: String? = null,
    val category: String = "Other",
    val statusLabel: String = "Completed",
    val notes: String? = null
)

enum class BriefingActionTarget {
    LENDING, OBLIGATIONS, MONEY, PLANNING, INTELLIGENCE, DOCUMENTS, CAPITAL_FLOW, SMS_REVIEW
}

data class BriefingItem(
    val id: String,
    val title: String,
    val detail: String,
    val amountPaise: Long = 0L,
    val severity: InsightSeverity,
    val target: BriefingActionTarget,
    val actionLabel: String
)

data class DailyBriefing(
    val greeting: String,
    val headline: String,
    val items: List<BriefingItem>,
    val next7DaysObligationsPaise: Long,
    val next7DaysExpectedReceiptsPaise: Long,
    val overdueCount: Int
)

data class CategorySpendSummary(
    val category: String,
    val currentMonthPaise: Long,
    val previousMonthPaise: Long,
    val deltaPercent: Float,
    val sharePercent: Float,
    val fixed: Boolean
)

data class SpendingAnomaly(
    val id: String,
    val title: String,
    val detail: String,
    val amountPaise: Long,
    val category: String
)

data class SpendingIntelligence(
    val todaySpendPaise: Long = 0L,
    val thisWeekSpendPaise: Long = 0L,
    val thisMonthSpendPaise: Long = 0L,
    val lastMonthSpendPaise: Long = 0L,
    val monthOverMonthDeltaPercent: Float = 0f,
    val fixedExpensesPaise: Long = 0L,
    val variableExpensesPaise: Long = 0L,
    val savingsRatePercent: Float = 0f,
    val categoryBreakdown: List<CategorySpendSummary> = emptyList(),
    val topMerchantsOrNotes: List<Pair<String, Long>> = emptyList(),
    val anomalies: List<SpendingAnomaly> = emptyList(),
    val grossThisMonthSpendPaise: Long = thisMonthSpendPaise,
    val thisMonthRefundedPaise: Long = 0L
)

data class DetectedRecurringPayment(
    val id: String,
    val title: String,
    val category: String,
    val estimatedAmountPaise: Long,
    val frequencyLabel: String,
    val nextExpectedDateMillis: Long,
    val occurrenceCount: Int,
    val confidenceLabel: String,
    val suggestedObligationCategory: ObligationCategory
)

data class BorrowerBehaviorMetrics(
    val borrowerId: String,
    val borrowerName: String,
    val totalRepaymentsCount: Int,
    val onTimeCount: Int,
    val delayedCount: Int,
    val averageDelayDays: Int,
    val hasSufficientHistory: Boolean,
    val observationLabel: String
)

data class LendingPortfolioIntelligence(
    val totalOutstandingPaise: Long = 0L,
    val topBorrowerName: String? = null,
    val topBorrowerSharePercent: Float = 0f,
    val topTwoSharePercent: Float = 0f,
    val concentrationNote: String = "",
    val effectiveAnnualizedYieldPercent: Float = 0f,
    val expectedNext30DaysPaise: Long = 0L,
    val borrowerBehaviors: List<BorrowerBehaviorMetrics> = emptyList()
)

data class GoalFeasibilityAssessment(
    val goal: FinancialGoal,
    val monthsRemaining: Int,
    val requiredMonthlyContributionPaise: Long,
    val currentMonthlySavingsPaise: Long,
    val feasibleAtCurrentRate: Boolean,
    val statusLabel: String,
    val alternativeScenario: String
)

data class ProactiveAlert(
    val id: String,
    val title: String,
    val message: String,
    val severity: InsightSeverity,
    val target: BriefingActionTarget,
    val actionLabel: String,
    val metricExplanation: String? = null
)

enum class ForecastScenarioType(val label: String) {
    OPTIMISTIC("Optimistic"),
    EXPECTED("Expected"),
    CONSERVATIVE("Conservative")
}

data class ScenarioHorizonSummary(
    val horizonLabel: String,
    val daysOrMonths: String,
    val optimisticBalancePaise: Long,
    val expectedBalancePaise: Long,
    val conservativeBalancePaise: Long,
    val confirmedOutflowsPaise: Long,
    val estimatedOutflowsPaise: Long,
    val confirmedInflowsPaise: Long,
    val estimatedInflowsPaise: Long
)

data class HealthMetricExplanation(
    val title: String,
    val valueDisplay: String,
    val formula: String,
    val interpretation: String
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val followUpSuggestions: List<String> = emptyList(),
    val groundedSnapshotNote: String? = null
)

data class DocumentExtractionDraft(
    val docType: DocumentType = DocumentType.PAYMENT_RECEIPT,
    val title: String = "",
    val counterparty: String = "",
    val amountPaise: Long = 0L,
    val dateMillis: Long = System.currentTimeMillis(),
    val dueDateMillis: Long = 0L,
    val interestRateBps: Long = 0L,
    val emiPaise: Long = 0L,
    val category: String = "Other",
    val summary: String = "",
    val confidenceNote: String = "",
    val fileUri: String? = null,
    val mimeType: String? = null
)

data class GlobalSearchResults(
    val borrowers: List<BorrowerSummary> = emptyList(),
    val loans: List<LoanValuation> = emptyList(),
    val transactions: List<LedgerTransaction> = emptyList(),
    val accounts: List<FinancialAccount> = emptyList(),
    val obligations: List<FinancialObligation> = emptyList(),
    val documents: List<FinancialDocument> = emptyList(),
    val activityEvents: List<UnifiedActivityEvent> = emptyList(),
    val matchingReports: List<ReportType> = emptyList(),
    val semanticHint: String? = null
) {
    val isEmpty: Boolean
        get() = borrowers.isEmpty() && loans.isEmpty() && transactions.isEmpty() &&
            accounts.isEmpty() && obligations.isEmpty() && documents.isEmpty() &&
            activityEvents.isEmpty() && matchingReports.isEmpty()
}

// ---- Capital Flow, Fund Lineage & Borrowed vs. Returns Derived Models ----

data class CapitalAllocationSummary(
    val allocation: CapitalAllocation,
    val hopDepth: Int,
    val lineagePath: List<String>,
    val activePrincipalPaise: Long,
    val childAllocatedPaise: Long,
    val netRetainedPrincipalPaise: Long,
    val currentValuationPaise: Long,
    val realizedReturnPaise: Long,
    val accruedReturnPaise: Long,
    val unrealizedReturnPaise: Long,
    val totalReturnPaise: Long,
    val attributedBorrowingCostPaise: Long,
    val netRealizedBenefitPaise: Long,
    val netTotalBenefitPaise: Long,
    val annualizedRoiPercent: Float,
    val daysActive: Long,
    val linkedStatusLabel: String,
    val childSummaries: List<CapitalAllocationSummary> = emptyList()
)

data class LoanUtilizationAnalysis(
    val loanValuation: LoanValuation,
    val disbursedPaise: Long,
    val allocatedPaise: Long,
    val unallocatedPaise: Long,
    val utilizationPercent: Float,
    val rootAllocations: List<CapitalAllocationSummary>,
    val allLinkedAllocations: List<CapitalAllocationSummary>,
    val totalBorrowingCostToDatePaise: Long,
    val totalProjectedBorrowingCostPaise: Long,
    val totalRealizedReturnPaise: Long,
    val totalAccruedReturnPaise: Long,
    val totalUnrealizedReturnPaise: Long,
    val totalCombinedReturnPaise: Long,
    val netArbitrageRealizedPaise: Long,
    val netArbitrageTotalPaise: Long,
    val borrowingRatePercent: Float,
    val effectiveReturnRatePercent: Float,
    val arbitrageSpreadPercent: Float,
    val isProfitableToDate: Boolean,
    val verdictLabel: String
)

data class AssetInvestmentSummary(
    val account: FinancialAccount,
    val originalInvestedCapitalPaise: Long,
    val additionalContributionsPaise: Long,
    val totalInvestedCapitalPaise: Long,
    val partialWithdrawalsPaise: Long,
    val currentValuationPaise: Long,
    val realizedReturnsPaise: Long,
    val unrealizedGainLossPaise: Long,
    val netReturnPaise: Long,
    val netRoiPercent: Float,
    val linkedFundingSources: List<Pair<String, Long>>,
    val associatedLiabilityPaise: Long
)

data class CapitalUtilizationBreakdown(
    val destinationType: CapitalDestinationType,
    val allocatedPrincipalPaise: Long,
    val sharePercent: Float,
    val realizedReturnPaise: Long,
    val accruedReturnPaise: Long,
    val unrealizedReturnPaise: Long,
    val allocationCount: Int
)

data class CapitalLineageRootGroup(
    val rootSourceType: CapitalSourceType,
    val rootSourceId: String,
    val rootSourceName: String,
    val totalSourceAmountPaise: Long,
    val totalAllocatedPaise: Long,
    val unallocatedPaise: Long,
    val rootNodes: List<CapitalAllocationSummary>,
    val totalReturnPaise: Long,
    val borrowingCostPaise: Long
)

data class CapitalFlowDashboardSummary(
    val ownCapitalPaise: Long = 0L,
    val borrowedCapitalOutstandingPaise: Long = 0L,
    val totalDisbursedLoansPaise: Long = 0L,
    val allocatedLoanCapitalPaise: Long = 0L,
    val unallocatedLoanCapitalPaise: Long = 0L,
    val investedCapitalPaise: Long = 0L,
    val lentCapitalPaise: Long = 0L,
    val totalActiveAllocatedPaise: Long = 0L,
    val totalBorrowingCostToDatePaise: Long = 0L,
    val totalProjectedBorrowingCostPaise: Long = 0L,
    val totalRealizedReturnPaise: Long = 0L,
    val totalAccruedReturnPaise: Long = 0L,
    val totalUnrealizedReturnPaise: Long = 0L,
    val netRealizedBenefitPaise: Long = 0L,
    val netTotalBenefitPaise: Long = 0L,
    val totalOutstandingLiabilitiesPaise: Long = 0L,
    val utilizationByPurpose: List<CapitalUtilizationBreakdown> = emptyList(),
    val loanAnalyses: List<LoanUtilizationAnalysis> = emptyList(),
    val assetSummaries: List<AssetInvestmentSummary> = emptyList(),
    val allocationSummaries: List<CapitalAllocationSummary> = emptyList(),
    val lineageGroups: List<CapitalLineageRootGroup> = emptyList(),
    val mostExpensiveLoan: LoanUtilizationAnalysis? = null,
    val bestArbitrageLoan: LoanUtilizationAnalysis? = null
)

// ---- SMS Auto-Tracking & Category Intelligence Derived Models ----

data class SmsParsedDraft(
    val messageFingerprint: String,
    val senderAddress: String,
    val bankName: String?,
    val maskedAccountDigits: String?,
    val detectedKind: SmsDetectedKind,
    val lifecycleStatus: SmsTxLifecycleStatus,
    val amountPaise: Long,
    val availableBalancePaise: Long?,
    val merchantName: String,
    val counterpartyName: String?,
    val paymentMethod: PaymentMethod,
    val referenceId: String?,
    val transactionDateMillis: Long,
    val suggestedCategory: String,
    val suggestedSubcategory: String?,
    val categoryReason: String,
    val description: String,
    val confidenceScore: Int,
    val redactedPreview: String,
    val needsAiEnrichment: Boolean = false
)

data class SmsDuplicateMatch(
    val existingId: String,
    val isLedgerEntry: Boolean,
    val reason: String
)

data class SuggestedCategoryRule(
    val merchantKeyword: String,
    val suggestedCategory: String,
    val suggestedSubcategory: String?,
    val txDirection: String,
    val occurrenceCount: Int
)

data class SmsReviewMetrics(
    val totalDetectedCount: Int = 0,
    val autoRecordedCount: Int = 0,
    val awaitingReviewCount: Int = 0,
    val duplicateFlaggedCount: Int = 0,
    val failedOrReversedCount: Int = 0,
    val unrecognizedAccountCount: Int = 0,
    val categorizationAccuracyPercent: Float = 100f,
    val suggestedRules: List<SuggestedCategoryRule> = emptyList()
)



