package com.example.domain.engine

import com.example.data.model.BorrowerProfile
import com.example.data.model.BorrowerSummary
import com.example.data.model.CompoundingFrequency
import com.example.data.model.InterestType
import com.example.data.model.LendingRecord
import com.example.data.model.LendingStatementRow
import com.example.data.model.LendingStatus
import com.example.data.model.LendingValuation
import com.example.data.model.RatePeriod
import com.example.data.model.RepaymentAllocationType
import com.example.data.model.RepaymentRecord
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.pow

/**
 * Decimal-safe, event-segmented interest calculation engine for personal money lending.
 *
 * Guarantees:
 * - Accrues strictly from lendingDateMillis with zero double-charging across segments.
 * - Handles partial, principal-only, interest-only, and custom repayments on their exact dates.
 * - Preserves historical segments when interest terms change via [LendingRecord.termHistory].
 * - Separates accrued interest, received interest, and outstanding interest cleanly.
 */
object LendingInterestEngine {

    private val MC = MathContext.DECIMAL128
    private val TEN_THOUSAND = BigDecimal("10000")
    private val TWELVE = BigDecimal("12")

    data class InterestTermsSnapshot(
        val effectiveFromMillis: Long,
        val interestApplicable: Boolean,
        val interestRateBps: Long,
        val ratePeriod: RatePeriod,
        val interestType: InterestType,
        val fixedInterestPaise: Long,
        val compoundingFrequency: CompoundingFrequency
    )

    private sealed interface TimelineEvent {
        val dateMillis: Long
        data class RepaymentEvent(val repayment: RepaymentRecord) : TimelineEvent {
            override val dateMillis: Long = repayment.repaymentDateMillis
        }
        data class TermChangeEvent(val terms: InterestTermsSnapshot) : TimelineEvent {
            override val dateMillis: Long = terms.effectiveFromMillis
        }
    }

    /**
     * Computes suggested principal/interest split for a new repayment before saving.
     */
    fun computeRepaymentAllocation(
        amountPaise: Long,
        allocationType: RepaymentAllocationType,
        currentOutstandingPrincipalPaise: Long,
        currentOutstandingInterestPaise: Long,
        customPrincipalPaise: Long = 0L,
        customInterestPaise: Long = 0L
    ): Pair<Long, Long> {
        if (amountPaise <= 0L) return 0L to 0L
        return when (allocationType) {
            RepaymentAllocationType.PRINCIPAL -> {
                val principalAlloc = amountPaise.coerceAtMost(currentOutstandingPrincipalPaise.coerceAtLeast(0L))
                val overflowToInterest = (amountPaise - principalAlloc).coerceAtLeast(0L)
                principalAlloc to overflowToInterest
            }
            RepaymentAllocationType.INTEREST -> {
                0L to amountPaise
            }
            RepaymentAllocationType.PRINCIPAL_AND_INTEREST -> {
                val interestAlloc = amountPaise.coerceAtMost(currentOutstandingInterestPaise.coerceAtLeast(0L))
                val remaining = (amountPaise - interestAlloc).coerceAtLeast(0L)
                val principalAlloc = remaining.coerceAtMost(currentOutstandingPrincipalPaise.coerceAtLeast(0L))
                val extraInterest = (remaining - principalAlloc).coerceAtLeast(0L)
                principalAlloc to (interestAlloc + extraInterest)
            }
            RepaymentAllocationType.CUSTOM -> {
                val p = customPrincipalPaise.coerceAtLeast(0L)
                val i = customInterestPaise.coerceAtLeast(0L)
                if (p + i == amountPaise) p to i
                else {
                    val safeP = p.coerceAtMost(amountPaise)
                    safeP to (amountPaise - safeP)
                }
            }
        }
    }

    fun evaluateLending(
        record: LendingRecord,
        allRepayments: List<RepaymentRecord>,
        asOfDateMillis: Long = System.currentTimeMillis()
    ): LendingValuation {
        val repayments = allRepayments
            .filter { it.lendingId == record.id && it.repaymentDateMillis <= asOfDateMillis }
            .sortedBy { it.repaymentDateMillis }

        val effectiveAsOf = maxOf(record.lendingDateMillis, asOfDateMillis)
        val termSegments = extractTermTimeline(record)
        var currentTerms = termSegments.first()

        val events = mutableListOf<TimelineEvent>()
        repayments.forEach { events.add(TimelineEvent.RepaymentEvent(it)) }
        termSegments.drop(1)
            .filter { it.effectiveFromMillis in (record.lendingDateMillis + 1)..effectiveAsOf }
            .forEach { events.add(TimelineEvent.TermChangeEvent(it)) }
        events.sortBy { it.dateMillis }

        val statementRows = mutableListOf<LendingStatementRow>()
        statementRows.add(
            LendingStatementRow(
                dateMillis = record.lendingDateMillis,
                label = "Money Lent",
                amountPaise = record.principalPaise,
                isCredit = false,
                details = buildTermsDescription(currentTerms)
            )
        )

        var remainingPrincipal = BigDecimal(record.principalPaise)
        var totalPrincipalRepaid = BigDecimal.ZERO
        var totalAccruedInterest = BigDecimal.ZERO
        var totalInterestReceived = BigDecimal.ZERO
        var unpaidInterest = BigDecimal.ZERO
        var fixedTotalApplied = false

        var cursorDate = record.lendingDateMillis

        fun accrueBetween(fromMillis: Long, toMillis: Long, terms: InterestTermsSnapshot) {
            if (toMillis <= fromMillis) return
            if (!terms.interestApplicable || terms.interestType == InterestType.NONE) return
            if (remainingPrincipal <= BigDecimal.ZERO && unpaidInterest <= BigDecimal.ZERO) return

            val accrued = when (terms.interestType) {
                InterestType.NONE -> BigDecimal.ZERO
                InterestType.FIXED_TOTAL -> {
                    if (!fixedTotalApplied) {
                        fixedTotalApplied = true
                        BigDecimal(terms.fixedInterestPaise)
                    } else {
                        BigDecimal.ZERO
                    }
                }
                InterestType.FIXED_MONTHLY -> {
                    if (remainingPrincipal <= BigDecimal.ZERO) BigDecimal.ZERO
                    else {
                        val months = FinanceDateUtils.exactMonthsBetween(fromMillis, toMillis)
                        val monthlyInterest = if (terms.fixedInterestPaise > 0L) {
                            BigDecimal(terms.fixedInterestPaise)
                        } else {
                            // e.g. 2% per month on remaining principal
                            val monthlyRateDecimal = monthlyRateFraction(terms.interestRateBps, terms.ratePeriod)
                            remainingPrincipal.multiply(monthlyRateDecimal, MC)
                        }
                        monthlyInterest.multiply(months, MC)
                    }
                }
                InterestType.SIMPLE -> {
                    if (remainingPrincipal <= BigDecimal.ZERO) BigDecimal.ZERO
                    else {
                        val months = FinanceDateUtils.exactMonthsBetween(fromMillis, toMillis)
                        val monthlyRateDecimal = monthlyRateFraction(terms.interestRateBps, terms.ratePeriod)
                        remainingPrincipal.multiply(monthlyRateDecimal, MC).multiply(months, MC)
                    }
                }
                InterestType.COMPOUND -> {
                    val base = remainingPrincipal.add(unpaidInterest)
                    if (base <= BigDecimal.ZERO) BigDecimal.ZERO
                    else {
                        val years = FinanceDateUtils.exactMonthsBetween(fromMillis, toMillis)
                            .divide(TWELVE, MC)
                        val annualRate = annualRateFraction(terms.interestRateBps, terms.ratePeriod)
                        val n = terms.compoundingFrequency.periodsPerYear.coerceAtLeast(1)
                        val exponent = n.toDouble() * years.toDouble()
                        val factor = (1.0 + annualRate.toDouble() / n.toDouble()).pow(exponent)
                        if (!factor.isFinite() || factor <= 1.0) BigDecimal.ZERO
                        else {
                            val compoundedTotal = base.multiply(BigDecimal.valueOf(factor), MC)
                            compoundedTotal.subtract(base).max(BigDecimal.ZERO)
                        }
                    }
                }
            }

            if (accrued > BigDecimal.ZERO) {
                val rounded = accrued.setScale(0, RoundingMode.HALF_UP)
                if (rounded > BigDecimal.ZERO) {
                    totalAccruedInterest = totalAccruedInterest.add(rounded)
                    unpaidInterest = unpaidInterest.add(rounded)
                    statementRows.add(
                        LendingStatementRow(
                            dateMillis = toMillis,
                            label = "Interest Accrued",
                            amountPaise = rounded.longValueExact(),
                            isCredit = false,
                            details = "${terms.interestType.label} (${FinanceDateUtils.formatDayMonth(fromMillis)}–${FinanceDateUtils.formatDayMonth(toMillis)})"
                        )
                    )
                }
            }
        }

        for (event in events) {
            val eventDate = event.dateMillis.coerceAtLeast(cursorDate)
            accrueBetween(cursorDate, eventDate, currentTerms)
            cursorDate = eventDate

            when (event) {
                is TimelineEvent.TermChangeEvent -> {
                    currentTerms = event.terms
                    statementRows.add(
                        LendingStatementRow(
                            dateMillis = eventDate,
                            label = "Interest Terms Updated",
                            amountPaise = 0L,
                            isCredit = true,
                            details = buildTermsDescription(currentTerms)
                        )
                    )
                }
                is TimelineEvent.RepaymentEvent -> {
                    val rep = event.repayment
                    val pAlloc = BigDecimal(rep.principalAllocatedPaise)
                    val iAlloc = BigDecimal(rep.interestAllocatedPaise)

                    remainingPrincipal = remainingPrincipal.subtract(pAlloc).max(BigDecimal.ZERO)
                    totalPrincipalRepaid = totalPrincipalRepaid.add(pAlloc)
                    totalInterestReceived = totalInterestReceived.add(iAlloc)
                    unpaidInterest = unpaidInterest.subtract(iAlloc).max(BigDecimal.ZERO)

                    statementRows.add(
                        LendingStatementRow(
                            dateMillis = rep.repaymentDateMillis,
                            label = "Repayment Received",
                            amountPaise = rep.amountPaise,
                            isCredit = true,
                            details = "Principal: ${IndianCurrencyFormatter.formatPaise(rep.principalAllocatedPaise)} · Interest: ${IndianCurrencyFormatter.formatPaise(rep.interestAllocatedPaise)}"
                        )
                    )
                }
            }
        }

        // Accrue from last event up to asOfDateMillis (unless principal & fixed-total are settled)
        if (remainingPrincipal > BigDecimal.ZERO || (currentTerms.interestType == InterestType.FIXED_TOTAL && !fixedTotalApplied)) {
            accrueBetween(cursorDate, effectiveAsOf, currentTerms)
        }

        val remPrincipalLong = remainingPrincipal.setScale(0, RoundingMode.HALF_UP).longValueExact()
        val principalRepaidLong = totalPrincipalRepaid.setScale(0, RoundingMode.HALF_UP).longValueExact()
        val accruedInterestLong = totalAccruedInterest.setScale(0, RoundingMode.HALF_UP).longValueExact()
        val interestReceivedLong = totalInterestReceived.setScale(0, RoundingMode.HALF_UP).longValueExact()
        val outstandingInterestLong = unpaidInterest.setScale(0, RoundingMode.HALF_UP).longValueExact()
        val totalReturnedLong = principalRepaidLong + interestReceivedLong
        val totalOutstandingLong = remPrincipalLong + outstandingInterestLong

        val estimatedMonthlyInterestPaise = if (remPrincipalLong <= 0L || !currentTerms.interestApplicable) {
            0L
        } else {
            when (currentTerms.interestType) {
                InterestType.NONE, InterestType.FIXED_TOTAL -> 0L
                InterestType.FIXED_MONTHLY -> if (currentTerms.fixedInterestPaise > 0L) {
                    currentTerms.fixedInterestPaise
                } else {
                    BigDecimal(remPrincipalLong)
                        .multiply(monthlyRateFraction(currentTerms.interestRateBps, currentTerms.ratePeriod), MC)
                        .setScale(0, RoundingMode.HALF_UP)
                        .longValueExact()
                }
                InterestType.SIMPLE, InterestType.COMPOUND -> {
                    BigDecimal(remPrincipalLong)
                        .multiply(monthlyRateFraction(currentTerms.interestRateBps, currentTerms.ratePeriod), MC)
                        .setScale(0, RoundingMode.HALF_UP)
                        .longValueExact()
                }
            }
        }

        val manualOverride = record.manualStatusOverride?.let { LendingStatus.fromRaw(it) }
        val computedStatus = manualOverride ?: determineAutomaticStatus(
            remainingPrincipalPaise = remPrincipalLong,
            totalOutstandingPaise = totalOutstandingLong,
            totalReturnedPaise = totalReturnedLong,
            lendingDateMillis = record.lendingDateMillis,
            expectedRepaymentDateMillis = record.expectedRepaymentDateMillis,
            asOfDateMillis = asOfDateMillis
        )

        val lastPaymentDate = repayments.lastOrNull()?.repaymentDateMillis
        val nextExpected = computeNextExpectedDate(record, lastPaymentDate, computedStatus, asOfDateMillis)

        return LendingValuation(
            record = record,
            originalPrincipalPaise = record.principalPaise,
            principalRepaidPaise = principalRepaidLong,
            remainingPrincipalPaise = remPrincipalLong,
            accruedInterestPaise = accruedInterestLong,
            interestReceivedPaise = interestReceivedLong,
            outstandingInterestPaise = outstandingInterestLong,
            totalReturnedPaise = totalReturnedLong,
            totalOutstandingPaise = totalOutstandingLong,
            estimatedMonthlyInterestPaise = estimatedMonthlyInterestPaise,
            lastPaymentDateMillis = lastPaymentDate,
            nextExpectedDateMillis = nextExpected,
            computedStatus = computedStatus,
            isManualOverride = manualOverride != null,
            daysElapsed = FinanceDateUtils.daysBetween(record.lendingDateMillis, effectiveAsOf),
            statementRows = statementRows.sortedBy { it.dateMillis }
        )
    }

    fun summarizeBorrowers(
        borrowers: List<BorrowerProfile>,
        lendings: List<LendingRecord>,
        repayments: List<RepaymentRecord>,
        asOfDateMillis: Long = System.currentTimeMillis()
    ): List<BorrowerSummary> {
        val valuations = lendings.map { evaluateLending(it, repayments, asOfDateMillis) }
        val byBorrower = valuations.groupBy { it.record.borrowerId }

        val knownIds = borrowers.map { it.id }.toSet()
        val syntheticBorrowers = valuations
            .filter { it.record.borrowerId !in knownIds }
            .distinctBy { it.record.borrowerId }
            .map {
                BorrowerProfile(
                    id = it.record.borrowerId,
                    userId = it.record.userId,
                    name = it.record.borrowerName
                )
            }

        return (borrowers + syntheticBorrowers).map { borrower ->
            val items = byBorrower[borrower.id].orEmpty()
            val totalLent = items.sumOf { it.originalPrincipalPaise }
            val totalReturned = items.sumOf { it.totalReturnedPaise }
            val remPrincipal = items.sumOf { it.remainingPrincipalPaise }
            val accruedInt = items.sumOf { it.accruedInterestPaise }
            val recInt = items.sumOf { it.interestReceivedPaise }
            val outInt = items.sumOf { it.outstandingInterestPaise }
            val totalOut = items.sumOf { it.totalOutstandingPaise }
            val overdueAmt = items.filter { it.computedStatus == LendingStatus.OVERDUE }
                .sumOf { it.totalOutstandingPaise }
            val lastPay = items.mapNotNull { it.lastPaymentDateMillis }.maxOrNull()
            val nextExp = items
                .filter { it.totalOutstandingPaise > 0L && it.computedStatus != LendingStatus.WRITTEN_OFF }
                .map { it.nextExpectedDateMillis }
                .filter { it > 0L }
                .minOrNull()

            val overallStatus = when {
                items.isEmpty() -> LendingStatus.ACTIVE
                items.any { it.computedStatus == LendingStatus.OVERDUE } -> LendingStatus.OVERDUE
                items.all { it.computedStatus == LendingStatus.FULLY_REPAID } -> LendingStatus.FULLY_REPAID
                items.all { it.computedStatus == LendingStatus.WRITTEN_OFF } -> LendingStatus.WRITTEN_OFF
                items.any { it.computedStatus == LendingStatus.PARTIALLY_REPAID } -> LendingStatus.PARTIALLY_REPAID
                items.any { it.computedStatus == LendingStatus.ON_HOLD } -> LendingStatus.ON_HOLD
                items.any { it.computedStatus == LendingStatus.UPCOMING } -> LendingStatus.UPCOMING
                else -> LendingStatus.ACTIVE
            }

            BorrowerSummary(
                borrower = borrower,
                lendings = items,
                totalLentPaise = totalLent,
                totalReturnedPaise = totalReturned,
                remainingPrincipalPaise = remPrincipal,
                accruedInterestPaise = accruedInt,
                interestReceivedPaise = recInt,
                outstandingInterestPaise = outInt,
                totalOutstandingPaise = totalOut,
                overdueAmountPaise = overdueAmt,
                lastPaymentDateMillis = lastPay,
                nextExpectedDateMillis = nextExp,
                overallStatus = overallStatus
            )
        }.sortedByDescending { it.totalOutstandingPaise }
    }

    private fun extractTermTimeline(record: LendingRecord): List<InterestTermsSnapshot> {
        val parsedHistory = record.termHistory.mapNotNull { map ->
            val effectiveFrom = (map["effectiveFromMillis"] as? Number)?.toLong() ?: return@mapNotNull null
            InterestTermsSnapshot(
                effectiveFromMillis = effectiveFrom,
                interestApplicable = (map["interestApplicable"] as? Boolean) ?: record.interestApplicable,
                interestRateBps = (map["interestRateBps"] as? Number)?.toLong() ?: record.interestRateBps,
                ratePeriod = RatePeriod.fromRaw((map["ratePeriod"] as? String) ?: record.ratePeriod),
                interestType = InterestType.fromRaw((map["interestType"] as? String) ?: record.interestType),
                fixedInterestPaise = (map["fixedInterestPaise"] as? Number)?.toLong() ?: record.fixedInterestPaise,
                compoundingFrequency = CompoundingFrequency.fromRaw((map["compoundingFrequency"] as? String) ?: record.compoundingFrequency)
            )
        }.sortedBy { it.effectiveFromMillis }

        if (parsedHistory.isNotEmpty()) {
            return parsedHistory
        }

        return listOf(
            InterestTermsSnapshot(
                effectiveFromMillis = record.lendingDateMillis,
                interestApplicable = record.interestApplicable,
                interestRateBps = record.interestRateBps,
                ratePeriod = RatePeriod.fromRaw(record.ratePeriod),
                interestType = InterestType.fromRaw(record.interestType),
                fixedInterestPaise = record.fixedInterestPaise,
                compoundingFrequency = CompoundingFrequency.fromRaw(record.compoundingFrequency)
            )
        )
    }

    private fun monthlyRateFraction(rateBps: Long, period: RatePeriod): BigDecimal {
        val rateFraction = BigDecimal(rateBps).divide(TEN_THOUSAND, MC)
        return when (period) {
            RatePeriod.MONTHLY -> rateFraction
            RatePeriod.YEARLY -> rateFraction.divide(TWELVE, MC)
        }
    }

    private fun annualRateFraction(rateBps: Long, period: RatePeriod): BigDecimal {
        val rateFraction = BigDecimal(rateBps).divide(TEN_THOUSAND, MC)
        return when (period) {
            RatePeriod.MONTHLY -> rateFraction.multiply(TWELVE, MC)
            RatePeriod.YEARLY -> rateFraction
        }
    }

    private fun determineAutomaticStatus(
        remainingPrincipalPaise: Long,
        totalOutstandingPaise: Long,
        totalReturnedPaise: Long,
        lendingDateMillis: Long,
        expectedRepaymentDateMillis: Long,
        asOfDateMillis: Long
    ): LendingStatus {
        val today = FinanceDateUtils.startOfDay(asOfDateMillis)
        return when {
            totalOutstandingPaise <= 0L -> LendingStatus.FULLY_REPAID
            lendingDateMillis > FinanceDateUtils.endOfDay(asOfDateMillis) -> LendingStatus.UPCOMING
            expectedRepaymentDateMillis in 1L until today -> LendingStatus.OVERDUE
            totalReturnedPaise > 0L && remainingPrincipalPaise > 0L -> LendingStatus.PARTIALLY_REPAID
            else -> LendingStatus.ACTIVE
        }
    }

    private fun computeNextExpectedDate(
        record: LendingRecord,
        lastPaymentDateMillis: Long?,
        status: LendingStatus,
        asOfDateMillis: Long
    ): Long {
        if (status == LendingStatus.FULLY_REPAID || status == LendingStatus.WRITTEN_OFF) return 0L
        if (record.expectedRepaymentDateMillis > 0L) return record.expectedRepaymentDateMillis
        val base = lastPaymentDateMillis ?: record.lendingDateMillis
        return when (record.repaymentFrequency) {
            "MONTHLY" -> FinanceDateUtils.addMonths(base, 1)
            "QUARTERLY" -> FinanceDateUtils.addMonths(base, 3)
            else -> FinanceDateUtils.addMonths(maxOf(base, asOfDateMillis), 1)
        }
    }

    private fun buildTermsDescription(terms: InterestTermsSnapshot): String {
        if (!terms.interestApplicable || terms.interestType == InterestType.NONE) {
            return "Interest-free lending"
        }
        return when (terms.interestType) {
            InterestType.FIXED_TOTAL -> "Fixed total interest ${IndianCurrencyFormatter.formatPaise(terms.fixedInterestPaise)}"
            InterestType.FIXED_MONTHLY -> if (terms.fixedInterestPaise > 0L) {
                "Fixed ${IndianCurrencyFormatter.formatPaise(terms.fixedInterestPaise)}/mo"
            } else {
                "${IndianCurrencyFormatter.formatBpsAsPercent(terms.interestRateBps)} ${terms.ratePeriod.label} (Fixed Monthly)"
            }
            InterestType.COMPOUND -> "${IndianCurrencyFormatter.formatBpsAsPercent(terms.interestRateBps)} ${terms.ratePeriod.label} · Compound (${terms.compoundingFrequency.label})"
            InterestType.SIMPLE -> "${IndianCurrencyFormatter.formatBpsAsPercent(terms.interestRateBps)} ${terms.ratePeriod.label} · Simple"
            InterestType.NONE -> "No interest"
        }
    }
}
