package com.example.domain.engine

import com.example.data.model.ActivityEventCategory
import com.example.data.model.BorrowerBehaviorMetrics
import com.example.data.model.BorrowerSummary
import com.example.data.model.BriefingActionTarget
import com.example.data.model.BriefingItem
import com.example.data.model.CategoryRule
import com.example.data.model.CategorySpendSummary
import com.example.data.model.DailyBriefing
import com.example.data.model.DashboardMetrics
import com.example.data.model.DateRangePreset
import com.example.data.model.DetectedRecurringPayment
import com.example.data.model.EmiScheduleStatus
import com.example.data.model.FinanceCategories
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialGoal
import com.example.data.model.FinancialObligation
import com.example.data.model.FinancialReminder
import com.example.data.model.GoalFeasibilityAssessment
import com.example.data.model.HealthMetricExplanation
import com.example.data.model.InsightSeverity
import com.example.data.model.LedgerTransaction
import com.example.data.model.LedgerTxType
import com.example.data.model.LendingPortfolioIntelligence
import com.example.data.model.LendingStatus
import com.example.data.model.LendingValuation
import com.example.data.model.LoanValuation
import com.example.data.model.ObligationCategory
import com.example.data.model.ObligationStatus
import com.example.data.model.ProactiveAlert
import com.example.data.model.RepaymentRecord
import com.example.data.model.ScenarioHorizonSummary
import com.example.data.model.SpendingAnomaly
import com.example.data.model.SpendingIntelligence
import com.example.data.model.UnifiedActivityEvent
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Pure deterministic Financial Intelligence Engine.
 * All financial calculations, anomaly checks, recurring detection, borrower patterns,
 * timeline unification, goal feasibility, and proactive alerts run locally in exact paise
 * so the AI layer reasons strictly over verified deterministic numbers.
 */
object FinancialIntelligenceEngine {

    /**
     * Builds a deduplicated, standardized chronological activity timeline across all financial
     * records (ledger entries + upcoming obligations + active reminders) with zero double-counting.
     */
    fun buildUnifiedActivityTimeline(
        ledger: List<LedgerTransaction>,
        accounts: List<FinancialAccount>,
        obligations: List<FinancialObligation>,
        loans: List<LoanValuation>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<UnifiedActivityEvent> {
        val accountMap = accounts.associateBy { it.id }
        val events = mutableListOf<UnifiedActivityEvent>()

        // 1. Completed ledger transactions (canonical source of truth for executed money movement)
        for (tx in ledger) {
            val type = LedgerTxType.fromRaw(tx.txType)
            val categoryLower = tx.category.lowercase(Locale.ENGLISH)
            val eventCategory = when (type) {
                LedgerTxType.INCOME_RECEIVED -> ActivityEventCategory.INCOME
                LedgerTxType.INTEREST_RECEIVED -> ActivityEventCategory.INTEREST_EARNED
                LedgerTxType.MONEY_LENT -> ActivityEventCategory.MONEY_LENT
                LedgerTxType.MONEY_RECEIVED, LedgerTxType.PRINCIPAL_REPAID -> ActivityEventCategory.REPAYMENT_RECEIVED
                LedgerTxType.LOAN_DISBURSED -> ActivityEventCategory.LOAN_TAKEN
                LedgerTxType.EMI_PAID -> ActivityEventCategory.EMI_PAID
                LedgerTxType.PRINCIPAL_PREPAID -> ActivityEventCategory.LOAN_PREPAYMENT
                LedgerTxType.ACCOUNT_TRANSFER -> ActivityEventCategory.ACCOUNT_TRANSFER
                LedgerTxType.ADJUSTMENT -> ActivityEventCategory.BALANCE_ADJUSTMENT
                LedgerTxType.EXPENSE_PAID, LedgerTxType.FEES_AND_CHARGES, LedgerTxType.INTEREST_PAID -> when {
                    categoryLower.contains("subscription") -> ActivityEventCategory.SUBSCRIPTION_PAYMENT
                    categoryLower.contains("investment") || categoryLower.contains("sip") -> ActivityEventCategory.INVESTMENT
                    categoryLower.contains("goal") -> ActivityEventCategory.GOAL_CONTRIBUTION
                    tx.relatedEntityName?.startsWith("Bill:") == true -> ActivityEventCategory.BILL_PAID
                    else -> ActivityEventCategory.EXPENSE
                }
            }
            val relatedType = when (type) {
                LedgerTxType.MONEY_LENT, LedgerTxType.MONEY_RECEIVED,
                LedgerTxType.PRINCIPAL_REPAID, LedgerTxType.INTEREST_RECEIVED -> "BORROWER"
                LedgerTxType.LOAN_DISBURSED, LedgerTxType.EMI_PAID,
                LedgerTxType.PRINCIPAL_PREPAID, LedgerTxType.INTEREST_PAID -> "LOAN"
                LedgerTxType.ACCOUNT_TRANSFER, LedgerTxType.ADJUSTMENT -> "ACCOUNT"
                else -> "LEDGER"
            }
            val accName = tx.accountId?.let { accountMap[it]?.name }
            val title = tx.relatedEntityName?.takeIf { it.isNotBlank() } ?: tx.category
            val subtitleParts = buildList {
                add(eventCategory.label)
                if (accName != null) add(accName)
                if (!tx.notes.isNullOrBlank()) add(tx.notes)
            }
            events.add(
                UnifiedActivityEvent(
                    id = "tx_${tx.id}",
                    timestampMillis = tx.dateMillis,
                    eventType = eventCategory,
                    title = title,
                    subtitle = subtitleParts.joinToString(" · "),
                    amountPaise = tx.amountPaise,
                    accountId = tx.accountId,
                    accountName = accName,
                    relatedEntityType = relatedType,
                    relatedEntityId = tx.relatedEntityId ?: tx.id,
                    counterpartyName = tx.relatedEntityName,
                    category = tx.category,
                    statusLabel = "Completed",
                    notes = tx.notes
                )
            )
        }

        // 2. Upcoming / Overdue Obligations (non-paid only — paid obligations are already in ledger!)
        val thirtyDaysOut = FinanceDateUtils.addDays(nowMillis, 30)
        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val todayEnd = FinanceDateUtils.endOfDay(nowMillis)

        for (ob in obligations) {
            val st = effectiveObligationStatus(ob, nowMillis)
            if (st == ObligationStatus.PAID || st == ObligationStatus.CANCELLED || st == ObligationStatus.SKIPPED) continue
            if (ob.dueDateMillis in 1L..thirtyDaysOut) {
                val accName = ob.paymentAccountId?.let { accountMap[it]?.name }
                events.add(
                    UnifiedActivityEvent(
                        id = "obl_due_${ob.id}",
                        timestampMillis = ob.dueDateMillis,
                        eventType = if (ob.category == ObligationCategory.SUBSCRIPTION.name) {
                            ActivityEventCategory.SUBSCRIPTION_PAYMENT
                        } else {
                            ActivityEventCategory.BILL_DUE
                        },
                        title = ob.name,
                        subtitle = "${ObligationCategory.fromRaw(ob.category).label} · ${st.label}",
                        amountPaise = ob.amountPaise,
                        accountId = ob.paymentAccountId,
                        accountName = accName,
                        relatedEntityType = "OBLIGATION",
                        relatedEntityId = ob.id,
                        counterpartyName = ob.name,
                        category = ObligationCategory.fromRaw(ob.category).label,
                        statusLabel = st.label,
                        notes = ob.notes
                    )
                )
            }
        }

        // 3. Next unpaid EMI due within 14 days (alert event — does not duplicate paid EMIs)
        val fourteenDaysOut = FinanceDateUtils.addDays(nowMillis, 14)
        for (lv in loans) {
            if (lv.principalOutstandingPaise <= 0L) continue
            val nextDue = lv.schedule.firstOrNull {
                it.status == EmiScheduleStatus.OVERDUE ||
                    it.status == EmiScheduleStatus.DUE_TODAY ||
                    (it.status == EmiScheduleStatus.UPCOMING && it.dueDateMillis <= fourteenDaysOut)
            } ?: continue
            val label = when {
                nextDue.dueDateMillis < todayStart -> "Overdue"
                nextDue.dueDateMillis in todayStart..todayEnd -> "Due Today"
                else -> "Upcoming"
            }
            events.add(
                UnifiedActivityEvent(
                    id = "emi_alert_${lv.loan.id}_${nextDue.emiNumber}",
                    timestampMillis = nextDue.dueDateMillis,
                    eventType = ActivityEventCategory.SYSTEM_ALERT,
                    title = "${lv.loan.loanName} · EMI #${nextDue.emiNumber}",
                    subtitle = "${lv.loan.lenderName} · $label",
                    amountPaise = nextDue.emiAmountPaise,
                    accountId = lv.loan.paymentAccountId,
                    accountName = lv.loan.paymentAccountId?.let { accountMap[it]?.name },
                    relatedEntityType = "LOAN",
                    relatedEntityId = lv.loan.id,
                    counterpartyName = lv.loan.lenderName,
                    category = "Loan Payments",
                    statusLabel = label
                )
            )
        }

        return events.sortedByDescending { it.timestampMillis }
    }

    fun effectiveObligationStatus(ob: FinancialObligation, nowMillis: Long = System.currentTimeMillis()): ObligationStatus {
        val raw = ObligationStatus.fromRaw(ob.status)
        if (raw == ObligationStatus.PAID || raw == ObligationStatus.SKIPPED || raw == ObligationStatus.CANCELLED) {
            return raw
        }
        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val todayEnd = FinanceDateUtils.endOfDay(nowMillis)
        return when {
            ob.dueDateMillis <= 0L -> ObligationStatus.UPCOMING
            ob.dueDateMillis < todayStart -> ObligationStatus.OVERDUE
            ob.dueDateMillis in todayStart..todayEnd -> ObligationStatus.DUE_TODAY
            else -> ObligationStatus.UPCOMING
        }
    }

    /**
     * Generates a calm, proactive Daily Financial Briefing answering what needs attention today.
     */
    fun buildDailyBriefing(
        userDisplayName: String?,
        metrics: DashboardMetrics,
        borrowers: List<BorrowerSummary>,
        loans: List<LoanValuation>,
        obligations: List<FinancialObligation>,
        spending: SpendingIntelligence,
        lowBalanceThresholdPaise: Long = 1_000_000L,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyBriefing {
        val hour = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        val timeGreeting = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        val firstName = userDisplayName?.trim()?.substringBefore(" ")?.takeIf { it.isNotBlank() }
        val greeting = if (firstName != null) "$timeGreeting, $firstName" else timeGreeting

        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val sevenDaysOut = FinanceDateUtils.addDays(nowMillis, 7)

        val items = mutableListOf<BriefingItem>()

        // 1. Overdue borrowers
        val overdueBorrowers = borrowers.filter { it.overdueAmountPaise > 0L }
        if (overdueBorrowers.isNotEmpty()) {
            val names = overdueBorrowers.take(2).joinToString(", ") { it.borrower.name }
            val extra = if (overdueBorrowers.size > 2) " +${overdueBorrowers.size - 2} more" else ""
            items.add(
                BriefingItem(
                    id = "brief_overdue_borrowers",
                    title = "${overdueBorrowers.size} overdue borrower repayment(s)",
                    detail = "$names$extra · ${IndianCurrencyFormatter.formatPaise(metrics.overdueReceivablesPaise)} pending",
                    amountPaise = metrics.overdueReceivablesPaise,
                    severity = InsightSeverity.ALERT,
                    target = BriefingActionTarget.LENDING,
                    actionLabel = "Review Lending"
                )
            )
        }

        // 2. EMIs due within 7 days (including overdue EMIs)
        val imminentEmis = loans.flatMap { lv ->
            lv.schedule.filter { row ->
                (row.status == EmiScheduleStatus.OVERDUE ||
                    row.status == EmiScheduleStatus.DUE_TODAY ||
                    (row.status == EmiScheduleStatus.UPCOMING && row.dueDateMillis in todayStart..sevenDaysOut))
            }.map { lv to it }
        }
        val imminentEmiSum = imminentEmis.sumOf { it.second.emiAmountPaise }
        if (imminentEmis.isNotEmpty()) {
            items.add(
                BriefingItem(
                    id = "brief_emis_7d",
                    title = "${imminentEmis.size} EMI(s) due in the next 7 days",
                    detail = "Total ${IndianCurrencyFormatter.formatPaise(imminentEmiSum)} across active loans",
                    amountPaise = imminentEmiSum,
                    severity = if (imminentEmis.any { it.second.status == EmiScheduleStatus.OVERDUE }) InsightSeverity.ALERT else InsightSeverity.WARNING,
                    target = BriefingActionTarget.OBLIGATIONS,
                    actionLabel = "View EMIs"
                )
            )
        }

        // 3. Bills & Obligations due within 7 days or overdue
        val dueObligations = obligations.filter { ob ->
            val st = effectiveObligationStatus(ob, nowMillis)
            st == ObligationStatus.OVERDUE || st == ObligationStatus.DUE_TODAY ||
                (st == ObligationStatus.UPCOMING && ob.dueDateMillis in todayStart..sevenDaysOut)
        }
        val dueObligationsSum = dueObligations.sumOf { it.amountPaise }
        if (dueObligations.isNotEmpty()) {
            val firstTitle = dueObligations.first().name
            items.add(
                BriefingItem(
                    id = "brief_bills_7d",
                    title = "${dueObligations.size} bill(s) or obligation(s) approaching",
                    detail = "$firstTitle${if (dueObligations.size > 1) " and ${dueObligations.size - 1} more" else ""} · ${IndianCurrencyFormatter.formatPaise(dueObligationsSum)}",
                    amountPaise = dueObligationsSum,
                    severity = if (dueObligations.any { effectiveObligationStatus(it, nowMillis) == ObligationStatus.OVERDUE }) InsightSeverity.ALERT else InsightSeverity.WARNING,
                    target = BriefingActionTarget.OBLIGATIONS,
                    actionLabel = "Open Bills"
                )
            )
        }

        // 4. Cash balance risk check against next 7 days commitments
        val totalNext7dOut = imminentEmiSum + dueObligationsSum
        val projectedAfter7d = metrics.totalLiquidityPaise - totalNext7dOut
        if (metrics.totalLiquidityPaise < lowBalanceThresholdPaise || (totalNext7dOut > 0L && projectedAfter7d < lowBalanceThresholdPaise)) {
            items.add(
                BriefingItem(
                    id = "brief_cash_cushion",
                    title = "Liquidity buffer check",
                    detail = "After ${IndianCurrencyFormatter.formatPaise(totalNext7dOut)} in upcoming 7-day bills/EMIs, liquid balance would be ${IndianCurrencyFormatter.formatPaise(projectedAfter7d)}.",
                    amountPaise = projectedAfter7d,
                    severity = InsightSeverity.WARNING,
                    target = BriefingActionTarget.MONEY,
                    actionLabel = "Check Accounts"
                )
            )
        }

        // 5. Expected repayments this week
        val expectedReceipts7d = borrowers.flatMap { it.lendings }
            .filter {
                it.totalOutstandingPaise > 0L &&
                    it.computedStatus != LendingStatus.WRITTEN_OFF &&
                    it.nextExpectedDateMillis in todayStart..sevenDaysOut
            }
            .sumOf { it.totalOutstandingPaise }
        if (expectedReceipts7d > 0L) {
            items.add(
                BriefingItem(
                    id = "brief_receipts_7d",
                    title = "Expected repayments this week",
                    detail = "${IndianCurrencyFormatter.formatPaise(expectedReceipts7d)} scheduled from borrowers in the next 7 days",
                    amountPaise = expectedReceipts7d,
                    severity = InsightSeverity.POSITIVE,
                    target = BriefingActionTarget.LENDING,
                    actionLabel = "Track Receipts"
                )
            )
        }

        // 6. Spending anomaly (non-judgmental)
        spending.anomalies.firstOrNull()?.let { anomaly ->
            items.add(
                BriefingItem(
                    id = "brief_spend_anomaly",
                    title = anomaly.title,
                    detail = anomaly.detail,
                    amountPaise = anomaly.amountPaise,
                    severity = InsightSeverity.INFO,
                    target = BriefingActionTarget.MONEY,
                    actionLabel = "Inspect Spend"
                )
            )
        }

        val overdueCount = overdueBorrowers.size +
            imminentEmis.count { it.second.status == EmiScheduleStatus.OVERDUE } +
            dueObligations.count { effectiveObligationStatus(it, nowMillis) == ObligationStatus.OVERDUE }

        val headline = if (items.isEmpty()) {
            "Everything looks calm today — no overdue repayments or urgent bills."
        } else {
            "Here is what needs your attention today."
        }

        return DailyBriefing(
            greeting = greeting,
            headline = headline,
            items = items.take(5),
            next7DaysObligationsPaise = totalNext7dOut,
            next7DaysExpectedReceiptsPaise = expectedReceipts7d,
            overdueCount = overdueCount
        )
    }

    /**
     * Computes expense & income intelligence: daily/weekly/monthly spend, MoM deltas,
     * fixed vs variable ratio, category/merchant trends, and non-judgmental anomaly detection.
     */
    fun computeSpendingIntelligence(
        ledger: List<LedgerTransaction>,
        nowMillis: Long = System.currentTimeMillis()
    ): SpendingIntelligence {
        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val weekStart = FinanceDateUtils.addDays(todayStart, -6)
        val (thisMonthStart, thisMonthEnd) = FinanceDateUtils.rangeForPreset(DateRangePreset.THIS_MONTH, nowMillis)
        val (lastMonthStart, lastMonthEnd) = FinanceDateUtils.rangeForPreset(DateRangePreset.LAST_MONTH, nowMillis)

        val expenseTxs = ledger.filter {
            val t = LedgerTxType.fromRaw(it.txType)
            t == LedgerTxType.EXPENSE_PAID || t == LedgerTxType.FEES_AND_CHARGES || t == LedgerTxType.INTEREST_PAID
        }
        val expenseById = expenseTxs.associateBy { it.id }

        // Pair refunds (explicitly linked via relatedEntityId, or Refunds category matching an earlier purchase)
        val refundedByExpenseId = mutableMapOf<String, Long>()
        val matchedRefundTxIds = mutableSetOf<String>()
        val incomeTxs = ledger.filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.INCOME_RECEIVED }

        // Pass 1: Explicit links (created via TransactionDetailSheet or SMS Review Center)
        for (tx in incomeTxs) {
            val targetId = tx.relatedEntityId?.takeIf { it.isNotBlank() } ?: continue
            val orig = expenseById[targetId] ?: continue
            val alreadyRefunded = refundedByExpenseId[targetId] ?: 0L
            val remaining = (orig.amountPaise - alreadyRefunded).coerceAtLeast(0L)
            val credit = tx.amountPaise.coerceAtMost(remaining)
            if (credit > 0L) {
                refundedByExpenseId[targetId] = alreadyRefunded + credit
                matchedRefundTxIds.add(tx.id)
            }
        }

        // Pass 2: Unlinked transactions categorized as "Refunds" matched to recent purchases by merchant/amount
        val fortyFiveDaysMs = 45L * 86_400_000L
        for (tx in incomeTxs) {
            if (tx.id in matchedRefundTxIds) continue
            val isRefundCategory = tx.category.equals("Refunds", ignoreCase = true) ||
                tx.category.equals("Refund", ignoreCase = true)
            if (!isRefundCategory) continue

            val refundEntity = tx.relatedEntityName
                ?.removePrefix("Refund for ")
                ?.trim()
                ?.lowercase(Locale.ENGLISH)
                .orEmpty()

            val candidate = expenseTxs
                .filter { exp ->
                    val alreadyRefunded = refundedByExpenseId[exp.id] ?: 0L
                    val remaining = exp.amountPaise - alreadyRefunded
                    remaining >= tx.amountPaise &&
                        exp.dateMillis <= tx.dateMillis &&
                        (tx.dateMillis - exp.dateMillis) <= fortyFiveDaysMs
                }
                .sortedWith(
                    compareByDescending<LedgerTransaction> { exp ->
                        val expEntity = (exp.relatedEntityName ?: exp.notes ?: "").lowercase(Locale.ENGLISH)
                        refundEntity.isNotBlank() && expEntity.isNotBlank() &&
                            (expEntity.contains(refundEntity) || refundEntity.contains(expEntity))
                    }
                        .thenByDescending { it.amountPaise == tx.amountPaise }
                        .thenByDescending { it.dateMillis }
                )
                .firstOrNull { exp ->
                    val expEntity = (exp.relatedEntityName ?: exp.notes ?: "").lowercase(Locale.ENGLISH)
                    val merchantMatch = refundEntity.isNotBlank() && expEntity.isNotBlank() &&
                        (expEntity.contains(refundEntity) || refundEntity.contains(expEntity))
                    merchantMatch || exp.amountPaise == tx.amountPaise
                }

            if (candidate != null) {
                val alreadyRefunded = refundedByExpenseId[candidate.id] ?: 0L
                val remaining = (candidate.amountPaise - alreadyRefunded).coerceAtLeast(0L)
                val credit = tx.amountPaise.coerceAtMost(remaining)
                if (credit > 0L) {
                    refundedByExpenseId[candidate.id] = alreadyRefunded + credit
                    matchedRefundTxIds.add(tx.id)
                }
            }
        }

        fun netAmount(tx: LedgerTransaction): Long =
            (tx.amountPaise - (refundedByExpenseId[tx.id] ?: 0L)).coerceAtLeast(0L)

        val thisMonthIncome = ledger
            .filter {
                it.dateMillis in thisMonthStart..thisMonthEnd &&
                    it.id !in matchedRefundTxIds &&
                    (LedgerTxType.fromRaw(it.txType) == LedgerTxType.INCOME_RECEIVED ||
                        LedgerTxType.fromRaw(it.txType) == LedgerTxType.INTEREST_RECEIVED)
            }
            .sumOf { it.amountPaise }

        val todaySpend = expenseTxs.filter { it.dateMillis >= todayStart }.sumOf { netAmount(it) }
        val weekSpend = expenseTxs.filter { it.dateMillis >= weekStart }.sumOf { netAmount(it) }
        val thisMonthTxs = expenseTxs.filter { it.dateMillis in thisMonthStart..thisMonthEnd }
        val lastMonthTxs = expenseTxs.filter { it.dateMillis in lastMonthStart..lastMonthEnd }

        val grossThisMonthSpend = thisMonthTxs.sumOf { it.amountPaise }
        val thisMonthSpend = thisMonthTxs.sumOf { netAmount(it) }
        val thisMonthRefunded = (grossThisMonthSpend - thisMonthSpend).coerceAtLeast(0L)
        val lastMonthSpend = lastMonthTxs.sumOf { netAmount(it) }
        val momDelta = if (lastMonthSpend > 0L) {
            ((thisMonthSpend - lastMonthSpend).toFloat() / lastMonthSpend.toFloat()) * 100f
        } else 0f

        val fixedSpend = thisMonthTxs.filter { it.category in FinanceCategories.fixedExpenseCategories }.sumOf { netAmount(it) }
        val variableSpend = (thisMonthSpend - fixedSpend).coerceAtLeast(0L)

        val savingsRate = if (thisMonthIncome > 0L) {
            (((thisMonthIncome - thisMonthSpend).toFloat() / thisMonthIncome.toFloat()) * 100f).coerceIn(-200f, 100f)
        } else 0f

        val currentByCat = thisMonthTxs.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { netAmount(it) } }
        val prevByCat = lastMonthTxs.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { netAmount(it) } }
        val allCats = (currentByCat.keys + prevByCat.keys).distinct()

        val breakdown = allCats.map { cat ->
            val cur = currentByCat[cat] ?: 0L
            val prev = prevByCat[cat] ?: 0L
            val delta = if (prev > 0L) ((cur - prev).toFloat() / prev.toFloat()) * 100f else if (cur > 0L) 100f else 0f
            val share = if (thisMonthSpend > 0L) (cur.toFloat() / thisMonthSpend.toFloat()) * 100f else 0f
            CategorySpendSummary(
                category = cat,
                currentMonthPaise = cur,
                previousMonthPaise = prev,
                deltaPercent = delta,
                sharePercent = share,
                fixed = cat in FinanceCategories.fixedExpenseCategories
            )
        }.sortedByDescending { it.currentMonthPaise }

        val topMerchants = thisMonthTxs
            .mapNotNull { tx ->
                val net = netAmount(tx)
                if (net <= 0L) return@mapNotNull null
                val label = tx.relatedEntityName?.takeIf { it.isNotBlank() }
                    ?: tx.notes?.trim()?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                label to net
            }
            .groupBy { it.first }
            .map { (k, v) -> k to v.sumOf { it.second } }
            .sortedByDescending { it.second }
            .take(5)

        // Non-judgmental anomaly detection:
        // 1. Category increase >= 35% MoM AND >= ₹2,000 delta
        // 2. Single expense >= 2.5x average expense AND >= ₹5,000
        val anomalies = mutableListOf<SpendingAnomaly>()
        breakdown
            .filter { it.previousMonthPaise > 0L && it.deltaPercent >= 35f && (it.currentMonthPaise - it.previousMonthPaise) >= 200_000L }
            .take(2)
            .forEach { cat ->
                anomalies.add(
                    SpendingAnomaly(
                        id = "anom_cat_${cat.category}",
                        title = "${cat.category} spend is up ${cat.deltaPercent.toInt()}%",
                        detail = "${IndianCurrencyFormatter.formatPaise(cat.currentMonthPaise)} this month vs ${IndianCurrencyFormatter.formatPaise(cat.previousMonthPaise)} last month.",
                        amountPaise = cat.currentMonthPaise,
                        category = cat.category
                    )
                )
            }

        val activeMonthTxs = thisMonthTxs.filter { netAmount(it) > 0L }
        if (activeMonthTxs.size >= 4 && thisMonthSpend > 0L) {
            val avg = thisMonthSpend / activeMonthTxs.size
            val largeOutlier = activeMonthTxs
                .filter { netAmount(it) >= 500_000L && netAmount(it) >= (avg * 25L) / 10L }
                .maxByOrNull { netAmount(it) }
            if (largeOutlier != null) {
                val net = netAmount(largeOutlier)
                val label = largeOutlier.relatedEntityName ?: largeOutlier.notes ?: largeOutlier.category
                anomalies.add(
                    SpendingAnomaly(
                        id = "anom_tx_${largeOutlier.id}",
                        title = "Larger-than-usual expense noted",
                        detail = "$label (${IndianCurrencyFormatter.formatPaise(net)}) is above your typical expense size this month.",
                        amountPaise = net,
                        category = largeOutlier.category
                    )
                )
            }
        }

        return SpendingIntelligence(
            todaySpendPaise = todaySpend,
            thisWeekSpendPaise = weekSpend,
            thisMonthSpendPaise = thisMonthSpend,
            lastMonthSpendPaise = lastMonthSpend,
            monthOverMonthDeltaPercent = momDelta,
            fixedExpensesPaise = fixedSpend,
            variableExpensesPaise = variableSpend,
            savingsRatePercent = savingsRate,
            categoryBreakdown = breakdown,
            topMerchantsOrNotes = topMerchants,
            anomalies = anomalies,
            grossThisMonthSpendPaise = grossThisMonthSpend,
            thisMonthRefundedPaise = thisMonthRefunded
        )
    }

    /**
     * Suggests a transaction category based on user-learned rules first, then curated Indian merchant heuristics.
     */
    fun suggestCategoryForText(
        text: String,
        direction: String,
        learnedRules: List<CategoryRule>
    ): String? {
        val norm = text.trim().lowercase(Locale.ENGLISH)
        if (norm.length < 2) return null

        // 1. User-learned rules always take highest priority
        val matchedRule = learnedRules
            .filter { it.active && it.txDirection.equals(direction, ignoreCase = true) }
            .sortedByDescending { it.matchCount }
            .firstOrNull { rule ->
                val kw = rule.keyword.trim().lowercase(Locale.ENGLISH)
                kw.isNotBlank() && norm.contains(kw)
            }
        if (matchedRule != null) return matchedRule.category

        if (direction.equals("INCOME", ignoreCase = true)) {
            return when {
                norm.contains("salary") || norm.contains("payroll") -> "Salary"
                norm.contains("interest") || norm.contains("fd ") -> "Interest Income"
                norm.contains("rent") -> "Rental Income"
                norm.contains("freelance") || norm.contains("consult") -> "Freelance Income"
                norm.contains("dividend") || norm.contains("mutual fund") -> "Investment Returns"
                else -> null
            }
        }

        // 2. Built-in Indian merchant/keyword heuristics
        return when {
            listOf("swiggy", "zomato", "cafe", "restaurant", "starbucks", "dominos", "pizza").any { norm.contains(it) } -> "Food"
            listOf("blinkit", "zepto", "bigbasket", "dmart", "instamart", "grocery", "supermarket").any { norm.contains(it) } -> "Groceries"
            listOf("uber", "ola", "rapido", "metro", "petrol", "diesel", "fuel", "fastag", "hpcl", "iocl").any { norm.contains(it) } -> "Transportation"
            listOf("netflix", "spotify", "prime", "hotstar", "youtube", "icloud", "chatgpt", "apple one").any { norm.contains(it) } -> "Subscriptions"
            listOf("electricity", "bescom", "tata power", "airtel", "jio", "act fibernet", "broadband", "gas", "water", "recharge").any { norm.contains(it) } -> "Utilities"
            listOf("rent", "maintenance", "society", "nobroker").any { norm.contains(it) } -> "Housing"
            listOf("amazon", "flipkart", "myntra", "ajio", "nykaa", "decathlon").any { norm.contains(it) } -> "Shopping"
            listOf("apollo", "pharmacy", "1mg", "pharmeasy", "hospital", "clinic", "doctor", "lab").any { norm.contains(it) } -> "Healthcare"
            listOf("flight", "indigo", "irctc", "makemytrip", "hotel", "airbnb").any { norm.contains(it) } -> "Travel"
            listOf("sip", "zerodha", "groww", "coin", "ppf", "nps", "mutual fund").any { norm.contains(it) } -> "Investments"
            listOf("movie", "bookmyshow", "pvr", "inox", "concert").any { norm.contains(it) } -> "Entertainment"
            listOf("tuition", "course", "udemy", "school", "college", "books").any { norm.contains(it) } -> "Education"
            else -> null
        }
    }

    /**
     * Detects likely recurring expenses / subscriptions from historical expense ledger patterns
     * (at least 2 occurrences with ~20-40 day interval or consistent amount), excluding items already tracked.
     */
    fun detectRecurringExpenses(
        ledger: List<LedgerTransaction>,
        existingObligations: List<FinancialObligation>,
        dismissedIds: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<DetectedRecurringPayment> {
        val existingNames = existingObligations
            .filter { ObligationStatus.fromRaw(it.status) != ObligationStatus.CANCELLED }
            .map { it.name.trim().lowercase(Locale.ENGLISH) }
            .toSet()

        val expenseTxs = ledger.filter { LedgerTxType.fromRaw(it.txType) == LedgerTxType.EXPENSE_PAID }
        val grouped = expenseTxs.groupBy { tx ->
            val key = (tx.relatedEntityName?.takeIf { it.isNotBlank() }
                ?: tx.notes?.trim()?.takeIf { it.isNotBlank() }
                ?: tx.category).lowercase(Locale.ENGLISH)
            key
        }

        val detected = mutableListOf<DetectedRecurringPayment>()
        for ((key, list) in grouped) {
            if (list.size < 2) continue
            if (existingNames.any { it.contains(key) || key.contains(it) }) continue

            val sorted = list.sortedBy { it.dateMillis }
            val intervals = sorted.zipWithNext { a, b -> FinanceDateUtils.daysBetween(a.dateMillis, b.dateMillis) }
                .filter { it > 0L }
            if (intervals.isEmpty()) continue

            val avgInterval = intervals.average()
            val isMonthly = avgInterval in 22.0..38.0
            val isQuarterly = avgInterval in 80.0..102.0
            val isWeekly = avgInterval in 5.0..9.0
            if (!isMonthly && !isQuarterly && !isWeekly && !sorted.any { it.recurring }) continue

            val avgAmount = sorted.map { it.amountPaise }.average().toLong()
            val maxDeviation = sorted.maxOf { abs(it.amountPaise - avgAmount) }
            val amountConsistent = avgAmount > 0L && (maxDeviation.toDouble() / avgAmount.toDouble()) <= 0.25

            val id = "rec_${key.replace(Regex("[^a-z0-9]"), "_")}"
            if (id in dismissedIds) continue

            val lastTx = sorted.last()
            val nextExpected = when {
                isMonthly -> FinanceDateUtils.addMonths(lastTx.dateMillis, 1)
                isQuarterly -> FinanceDateUtils.addMonths(lastTx.dateMillis, 3)
                isWeekly -> FinanceDateUtils.addDays(lastTx.dateMillis, 7)
                else -> FinanceDateUtils.addMonths(lastTx.dateMillis, 1)
            }.let { if (it < nowMillis) FinanceDateUtils.addMonths(nowMillis, 1) else it }

            val displayTitle = lastTx.relatedEntityName?.takeIf { it.isNotBlank() }
                ?: lastTx.notes?.trim()?.takeIf { it.isNotBlank() }
                ?: lastTx.category

            val suggestedCat = when {
                lastTx.category.equals("Subscriptions", true) || key.contains("netflix") || key.contains("spotify") -> ObligationCategory.SUBSCRIPTION
                lastTx.category.equals("Housing", true) || lastTx.category.equals("Rent", true) || key.contains("rent") -> ObligationCategory.RENT
                key.contains("electric") || key.contains("power") -> ObligationCategory.ELECTRICITY
                key.contains("fiber") || key.contains("wifi") || key.contains("broadband") -> ObligationCategory.INTERNET
                key.contains("jio") || key.contains("airtel") || key.contains("mobile") -> ObligationCategory.MOBILE
                key.contains("insurance") -> ObligationCategory.INSURANCE
                key.contains("credit") || key.contains("card") -> ObligationCategory.CREDIT_CARD
                else -> ObligationCategory.OTHER
            }

            detected.add(
                DetectedRecurringPayment(
                    id = id,
                    title = displayTitle,
                    category = lastTx.category,
                    estimatedAmountPaise = avgAmount,
                    frequencyLabel = when {
                        isMonthly -> "Monthly"
                        isQuarterly -> "Quarterly"
                        isWeekly -> "Weekly"
                        else -> "Recurring"
                    },
                    nextExpectedDateMillis = nextExpected,
                    occurrenceCount = sorted.size,
                    confidenceLabel = if (sorted.size >= 3 && amountConsistent) "High confidence" else "Suggested pattern",
                    suggestedObligationCategory = suggestedCat
                )
            )
        }

        return detected.sortedByDescending { it.estimatedAmountPaise }
    }

    /**
     * Computes lending portfolio concentration and factual borrower repayment behavior
     * (guarded by minimum history thresholds so borrowers are never unfairly flagged).
     */
    fun computeLendingPortfolioIntelligence(
        borrowers: List<BorrowerSummary>,
        repayments: List<RepaymentRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): LendingPortfolioIntelligence {
        val activeBorrowers = borrowers.filter { it.totalOutstandingPaise > 0L }.sortedByDescending { it.totalOutstandingPaise }
        val totalOut = activeBorrowers.sumOf { it.totalOutstandingPaise }

        val top1 = activeBorrowers.firstOrNull()
        val top1Share = if (totalOut > 0L && top1 != null) (top1.totalOutstandingPaise.toFloat() / totalOut.toFloat()) * 100f else 0f
        val top2Sum = activeBorrowers.take(2).sumOf { it.totalOutstandingPaise }
        val top2Share = if (totalOut > 0L) (top2Sum.toFloat() / totalOut.toFloat()) * 100f else 0f

        val concentrationNote = when {
            activeBorrowers.isEmpty() -> "No active personal lending receivables right now."
            activeBorrowers.size == 1 && top1 != null -> "100% of active lending is currently with ${top1.borrower.name}."
            activeBorrowers.size >= 2 ->
                "${top2Share.toInt()}% of your outstanding lending (${IndianCurrencyFormatter.formatPaise(top2Sum)}) is concentrated in your top 2 borrowers (${activeBorrowers.take(2).joinToString(" & ") { it.borrower.name }})."
            else -> ""
        }

        val allLendings = borrowers.flatMap { it.lendings }.filter { it.computedStatus != LendingStatus.WRITTEN_OFF }
        val activePrincipal = allLendings.sumOf { it.remainingPrincipalPaise }
        val annualizedInterestEst = allLendings.sumOf { it.estimatedMonthlyInterestPaise } * 12L
        val effectiveYield = if (activePrincipal > 0L) {
            (annualizedInterestEst.toFloat() / activePrincipal.toFloat()) * 100f
        } else 0f

        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val thirtyDaysOut = FinanceDateUtils.addDays(nowMillis, 30)
        val expected30d = allLendings
            .filter { it.totalOutstandingPaise > 0L && it.nextExpectedDateMillis in todayStart..thirtyDaysOut }
            .sumOf { it.totalOutstandingPaise }

        val repsByBorrower = repayments.groupBy { it.borrowerId }
        val behaviors = borrowers.map { b ->
            val bReps = repsByBorrower[b.borrower.id].orEmpty()
            val lendingMap = b.lendings.associateBy { it.record.id }
            var onTime = 0
            var delayed = 0
            val delayDaysList = mutableListOf<Long>()

            for (rep in bReps) {
                val expected = lendingMap[rep.lendingId]?.record?.expectedRepaymentDateMillis ?: 0L
                if (expected > 0L) {
                    val diffDays = FinanceDateUtils.daysBetween(expected, rep.repaymentDateMillis)
                    if (rep.repaymentDateMillis > FinanceDateUtils.endOfDay(expected) && diffDays >= 2L) {
                        delayed++
                        delayDaysList.add(diffDays)
                    } else {
                        onTime++
                    }
                } else {
                    onTime++
                }
            }
            val overdueOpenCount = b.lendings.count { it.computedStatus == LendingStatus.OVERDUE }
            // Guard: require at least 2 recorded repayments before asserting a historical repayment pattern
            val hasSufficient = bReps.size >= 2
            val avgDelay = if (delayDaysList.isNotEmpty()) delayDaysList.average().toInt() else 0

            val label = when {
                !hasSufficient -> "Insufficient history (${bReps.size} repayment${if (bReps.size == 1) "" else "s"} recorded)"
                delayed >= 2 -> "Delayed on $delayed of ${bReps.size} repayments (avg +${avgDelay}d)"
                overdueOpenCount > 0 -> "Currently overdue · $onTime prior repayment(s) on time"
                else -> "Consistent on-time record ($onTime/${bReps.size} repayments)"
            }

            BorrowerBehaviorMetrics(
                borrowerId = b.borrower.id,
                borrowerName = b.borrower.name,
                totalRepaymentsCount = bReps.size,
                onTimeCount = onTime,
                delayedCount = delayed,
                averageDelayDays = avgDelay,
                hasSufficientHistory = hasSufficient,
                observationLabel = label
            )
        }

        return LendingPortfolioIntelligence(
            totalOutstandingPaise = totalOut,
            topBorrowerName = top1?.borrower?.name,
            topBorrowerSharePercent = top1Share,
            topTwoSharePercent = top2Share,
            concentrationNote = concentrationNote,
            effectiveAnnualizedYieldPercent = effectiveYield,
            expectedNext30DaysPaise = expected30d,
            borrowerBehaviors = behaviors
        )
    }

    /**
     * Evaluates whether the user's current net monthly savings support each financial goal
     * and calculates concrete alternative timelines or savings increases.
     */
    fun computeGoalFeasibility(
        goals: List<FinancialGoal>,
        metrics: DashboardMetrics,
        nowMillis: Long = System.currentTimeMillis()
    ): List<GoalFeasibilityAssessment> {
        val currentSavings = metrics.monthlySavingsPaise.coerceAtLeast(0L)
        return goals.map { goal ->
            val remaining = (goal.targetAmountPaise - goal.currentAmountPaise).coerceAtLeast(0L)
            val monthsRem = if (goal.targetDateMillis > nowMillis) {
                FinanceDateUtils.exactMonthsBetween(nowMillis, goal.targetDateMillis).toInt().coerceAtLeast(1)
            } else 1

            val requiredMonthly = if (remaining == 0L) 0L else (remaining + monthsRem - 1) / monthsRem
            val feasible = remaining == 0L || currentSavings >= requiredMonthly

            val statusLabel = when {
                remaining == 0L -> "Goal Achieved"
                feasible -> "On Track"
                currentSavings > 0L -> "Needs +${IndianCurrencyFormatter.formatPaise(requiredMonthly - currentSavings)}/mo"
                else -> "Needs Monthly Savings Plan"
            }

            val altScenario = when {
                remaining == 0L -> "Target met! Consider reallocating future surplus to your next priority."
                feasible -> "Your current monthly surplus (${IndianCurrencyFormatter.formatPaise(currentSavings)}/mo) covers the ${IndianCurrencyFormatter.formatPaise(requiredMonthly)}/mo pace."
                currentSavings > 0L -> {
                    val altMonths = ((remaining + currentSavings - 1) / currentSavings).toInt()
                    val altDate = FinanceDateUtils.formatMonthYear(FinanceDateUtils.addMonths(nowMillis, altMonths))
                    "At ${IndianCurrencyFormatter.formatPaise(currentSavings)}/mo, you'd reach this by $altDate (~$altMonths mo), or add ${IndianCurrencyFormatter.formatPaise(requiredMonthly - currentSavings)}/mo to stay on target."
                }
                else -> "Save ${IndianCurrencyFormatter.formatPaise(requiredMonthly)}/mo to hit this target on schedule."
            }

            GoalFeasibilityAssessment(
                goal = goal,
                monthsRemaining = monthsRem,
                requiredMonthlyContributionPaise = requiredMonthly,
                currentMonthlySavingsPaise = currentSavings,
                feasibleAtCurrentRate = feasible,
                statusLabel = statusLabel,
                alternativeScenario = altScenario
            )
        }
    }

    /**
     * Produces severity-ranked proactive alerts (low balance, bills due tomorrow, overdue borrowers,
     * spending spikes, subscription renewals, emergency fund gap).
     */
    fun generateProactiveAlerts(
        metrics: DashboardMetrics,
        borrowers: List<BorrowerSummary>,
        loans: List<LoanValuation>,
        obligations: List<FinancialObligation>,
        spending: SpendingIntelligence,
        lowBalanceThresholdPaise: Long = 1_000_000L,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ProactiveAlert> {
        val alerts = mutableListOf<ProactiveAlert>()
        val todayStart = FinanceDateUtils.startOfDay(nowMillis)
        val tomorrowEnd = FinanceDateUtils.endOfDay(FinanceDateUtils.addDays(nowMillis, 1))
        val sevenDaysOut = FinanceDateUtils.addDays(nowMillis, 7)

        // 1. Overdue obligations / bills
        val overdueBills = obligations.filter { effectiveObligationStatus(it, nowMillis) == ObligationStatus.OVERDUE }
        if (overdueBills.isNotEmpty()) {
            val total = overdueBills.sumOf { it.amountPaise }
            alerts.add(
                ProactiveAlert(
                    id = "alert_overdue_bills",
                    title = "${overdueBills.size} Overdue Bill(s)",
                    message = "${overdueBills.first().name}${if (overdueBills.size > 1) " +${overdueBills.size - 1} more" else ""} totaling ${IndianCurrencyFormatter.formatPaise(total)} need confirmation.",
                    severity = InsightSeverity.ALERT,
                    target = BriefingActionTarget.OBLIGATIONS,
                    actionLabel = "Confirm Paid"
                )
            )
        }

        // 2. Bills or EMIs due today / tomorrow
        val dueTomorrowBills = obligations.filter {
            val st = effectiveObligationStatus(it, nowMillis)
            (st == ObligationStatus.DUE_TODAY || st == ObligationStatus.UPCOMING) &&
                it.dueDateMillis in todayStart..tomorrowEnd
        }
        val dueTomorrowEmis = loans.flatMap { lv ->
            lv.schedule.filter {
                (it.status == EmiScheduleStatus.DUE_TODAY || it.status == EmiScheduleStatus.UPCOMING) &&
                    it.dueDateMillis in todayStart..tomorrowEnd
            }.map { lv to it }
        }
        if (dueTomorrowBills.isNotEmpty() || dueTomorrowEmis.isNotEmpty()) {
            val sum = dueTomorrowBills.sumOf { it.amountPaise } + dueTomorrowEmis.sumOf { it.second.emiAmountPaise }
            alerts.add(
                ProactiveAlert(
                    id = "alert_due_tomorrow",
                    title = "Payments Due Today / Tomorrow",
                    message = "${dueTomorrowBills.size + dueTomorrowEmis.size} scheduled payment(s) totaling ${IndianCurrencyFormatter.formatPaise(sum)} are due within 24 hours.",
                    severity = InsightSeverity.WARNING,
                    target = BriefingActionTarget.OBLIGATIONS,
                    actionLabel = "View Schedule"
                )
            )
        }

        // 3. Overdue borrower alert
        if (metrics.overdueReceivablesPaise > 0L) {
            val count = borrowers.count { it.overdueAmountPaise > 0L }
            alerts.add(
                ProactiveAlert(
                    id = "alert_overdue_borrower",
                    title = "Overdue Borrower Receivable",
                    message = "${IndianCurrencyFormatter.formatPaise(metrics.overdueReceivablesPaise)} overdue across $count borrower(s).",
                    severity = InsightSeverity.ALERT,
                    target = BriefingActionTarget.LENDING,
                    actionLabel = "Open Lending"
                )
            )
        }

        // 4. Projected low cash balance in 7 days
        val out7d = obligations.filter {
            val st = effectiveObligationStatus(it, nowMillis)
            st != ObligationStatus.PAID && st != ObligationStatus.CANCELLED && st != ObligationStatus.SKIPPED &&
                it.dueDateMillis in todayStart..sevenDaysOut
        }.sumOf { it.amountPaise } + loans.flatMap { lv ->
            lv.schedule.filter {
                it.status != EmiScheduleStatus.PAID && it.status != EmiScheduleStatus.PREPAID &&
                    it.dueDateMillis in todayStart..sevenDaysOut
            }
        }.sumOf { it.emiAmountPaise }

        if (metrics.totalLiquidityPaise - out7d < lowBalanceThresholdPaise) {
            alerts.add(
                ProactiveAlert(
                    id = "alert_low_balance",
                    title = "Low Liquid Balance Warning",
                    message = "Current liquidity (${IndianCurrencyFormatter.formatPaise(metrics.totalLiquidityPaise)}) minus 7-day commitments (${IndianCurrencyFormatter.formatPaise(out7d)}) falls below your ${IndianCurrencyFormatter.formatPaise(lowBalanceThresholdPaise)} buffer.",
                    severity = InsightSeverity.WARNING,
                    target = BriefingActionTarget.MONEY,
                    actionLabel = "View Accounts",
                    metricExplanation = "Liquid Balance − Scheduled 7-day EMIs & Obligations < Alert Threshold"
                )
            )
        }

        // 5. Subscription renewals coming up in 7 days
        val subRenewals = obligations.filter {
            it.category == ObligationCategory.SUBSCRIPTION.name &&
                effectiveObligationStatus(it, nowMillis) == ObligationStatus.UPCOMING &&
                it.dueDateMillis in todayStart..sevenDaysOut
        }
        if (subRenewals.isNotEmpty()) {
            alerts.add(
                ProactiveAlert(
                    id = "alert_sub_renewal",
                    title = "Subscription Renewal Approaching",
                    message = "${subRenewals.first().name} (${IndianCurrencyFormatter.formatPaise(subRenewals.first().amountPaise)}) renews on ${FinanceDateUtils.formatDayMonth(subRenewals.first().dueDateMillis)}.",
                    severity = InsightSeverity.INFO,
                    target = BriefingActionTarget.OBLIGATIONS,
                    actionLabel = "Manage Subscriptions"
                )
            )
        }

        // 6. Spending spike anomaly
        spending.anomalies.firstOrNull()?.let { anom ->
            alerts.add(
                ProactiveAlert(
                    id = "alert_spending_spike",
                    title = anom.title,
                    message = anom.detail,
                    severity = InsightSeverity.INFO,
                    target = BriefingActionTarget.MONEY,
                    actionLabel = "See Spending"
                )
            )
        }

        // 7. Emergency fund gap
        if (metrics.expectedMonthlyOutflowPaise > 0L && metrics.emergencyFundMonths < 3f) {
            alerts.add(
                ProactiveAlert(
                    id = "alert_emergency_gap",
                    title = "Emergency Fund Below 3 Months",
                    message = "Your liquid accounts cover ~${"%.1f".format(Locale.ENGLISH, metrics.emergencyFundMonths)} months of essential monthly outflows (EMIs + expenses).",
                    severity = InsightSeverity.WARNING,
                    target = BriefingActionTarget.PLANNING,
                    actionLabel = "Plan Goal",
                    metricExplanation = "Liquid Cash & Bank Balances ÷ (Estimated Monthly Expenses + Monthly EMIs)"
                )
            )
        }

        return alerts
    }

    /**
     * Computes 30d, 90d, 6M, 12M, and 24M scenario forecast summaries separating
     * confirmed obligations from estimated future activity across Optimistic / Expected / Conservative bands.
     */
    fun computeScenarioForecasts(
        startingLiquidityPaise: Long,
        lendings: List<LendingValuation>,
        loans: List<LoanValuation>,
        ledger: List<LedgerTransaction>,
        reminders: List<FinancialReminder>,
        obligations: List<FinancialObligation>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScenarioHorizonSummary> {
        val base24 = FinancialAnalyticsEngine.generateCashFlowForecast(
            monthsCount = 24,
            startingLiquidityPaise = startingLiquidityPaise,
            lendings = lendings,
            loans = loans,
            ledger = ledger,
            reminders = reminders,
            nowMillis = nowMillis,
            obligations = obligations
        )

        val horizons = listOf(
            Triple("30 Days", 1, "1M"),
            Triple("90 Days", 3, "3M"),
            Triple("6 Months", 6, "6M"),
            Triple("12 Months", 12, "12M"),
            Triple("24 Months", 24, "24M")
        )

        return horizons.map { (label, mCount, shortCode) ->
            val slice = base24.take(mCount)
            val confirmedOut = slice.sumOf { it.confirmedOutflowPaise }
            val estimatedOut = slice.sumOf { it.estimatedOutflowPaise }
            val confirmedIn = slice.sumOf { it.confirmedInflowPaise }
            val estimatedIn = slice.sumOf { it.estimatedInflowPaise }

            val expectedEnd = slice.lastOrNull()?.projectedClosingBalancePaise ?: startingLiquidityPaise
            // Optimistic: +5% estimated income, -10% estimated variable spend, 100% expected borrower receipts
            val optDelta = ((estimatedIn * 5L) / 100L) + ((estimatedOut * 10L) / 100L)
            // Conservative: -5% estimated income, +12% estimated variable spend, 50% borrower receipt delay buffer
            val consDelta = -((estimatedIn * 5L) / 100L) - ((estimatedOut * 12L) / 100L) - ((confirmedIn * 50L) / 100L)

            ScenarioHorizonSummary(
                horizonLabel = label,
                daysOrMonths = shortCode,
                optimisticBalancePaise = expectedEnd + optDelta,
                expectedBalancePaise = expectedEnd,
                conservativeBalancePaise = expectedEnd + consDelta,
                confirmedOutflowsPaise = confirmedOut,
                estimatedOutflowsPaise = estimatedOut,
                confirmedInflowsPaise = confirmedIn,
                estimatedInflowsPaise = estimatedIn
            )
        }
    }

    /**
     * Transparent, human-readable explanations of how every Financial Health metric is calculated.
     */
    fun buildHealthMetricExplanations(metrics: DashboardMetrics): List<HealthMetricExplanation> = listOf(
        HealthMetricExplanation(
            title = "Net Worth",
            valueDisplay = IndianCurrencyFormatter.formatPaise(metrics.netWorthPaise),
            formula = "Liquid Cash/Bank (${IndianCurrencyFormatter.formatPaise(metrics.totalLiquidityPaise)}) + Manual Assets (${IndianCurrencyFormatter.formatPaise(metrics.totalManualAssetsPaise)}) + Active Receivables (${IndianCurrencyFormatter.formatPaise(metrics.totalReceivablePaise)}) − Active Loan Principal (${IndianCurrencyFormatter.formatPaise(metrics.totalOutstandingLoansPaise)})",
            interpretation = "Excludes written-off lendings and internal account transfers so balances are never double-counted."
        ),
        HealthMetricExplanation(
            title = "Monthly Savings Rate",
            valueDisplay = "${"%.1f".format(Locale.ENGLISH, metrics.savingsRatePercent)}%",
            formula = "(Monthly Income − Monthly Expenses − Monthly EMIs) ÷ Monthly Income",
            interpretation = "A 20%+ savings rate builds steady resilience; 30%+ accelerates debt freedom and long-term goals."
        ),
        HealthMetricExplanation(
            title = "EMI Share of Income",
            valueDisplay = "${"%.1f".format(Locale.ENGLISH, metrics.debtToIncomePercent)}%",
            formula = "Total Monthly EMIs (${IndianCurrencyFormatter.formatPaise(metrics.totalMonthlyEmiPaise)}) ÷ Monthly Income",
            interpretation = "Keeping monthly EMIs under 35% of income leaves comfortable room for bills and savings."
        ),
        HealthMetricExplanation(
            title = "Emergency Fund Coverage",
            valueDisplay = "${"%.1f".format(Locale.ENGLISH, metrics.emergencyFundMonths)} months",
            formula = "Cash & Bank Balances (${IndianCurrencyFormatter.formatPaise(metrics.totalLiquidityPaise)}) ÷ (Monthly Expenses + Monthly EMIs)",
            interpretation = "Shows how many months your cash and bank balances can cover essential expenses and EMIs."
        ),
        HealthMetricExplanation(
            title = "Money Lent Recovery",
            valueDisplay = "${"%.1f".format(Locale.ENGLISH, metrics.lendingRecoveryPercent)}%",
            formula = "Principal Returned ÷ Total Principal Lent",
            interpretation = "Tracks how much lent principal has come back; interest is tracked separately."
        )
    )
}
