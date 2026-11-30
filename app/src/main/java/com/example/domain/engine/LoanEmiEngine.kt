package com.example.domain.engine

import com.example.data.model.EmiPaymentRecord
import com.example.data.model.EmiPaymentType
import com.example.data.model.EmiScheduleStatus
import com.example.data.model.LoanAmortizationRow
import com.example.data.model.LoanCalcMethod
import com.example.data.model.LoanRecord
import com.example.data.model.LoanStatus
import com.example.data.model.LoanValuation
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow

/**
 * Decimal-safe Loan & EMI Amortization Engine.
 * Supports Reducing Balance & Flat Rate loans, floating rate/EMI changes, partial EMIs,
 * skipped EMIs with late fees, extra principal prepayments, and foreclosure settlements.
 */
object LoanEmiEngine {

    private val MC = MathContext.DECIMAL128
    private val TEN_THOUSAND = BigDecimal("10000")
    private val TWELVE = BigDecimal("12")

    /**
     * Calculates standard monthly EMI in paise.
     * Example: ₹5,00,000 (50,000,000 paise) at 12% p.a. (1200 bps) for 36 months -> ₹16,607.15 (1,660,715 paise).
     */
    fun calculateEmiPaise(
        principalPaise: Long,
        annualRateBps: Long,
        tenureMonths: Int,
        method: LoanCalcMethod = LoanCalcMethod.REDUCING_BALANCE
    ): Long {
        if (principalPaise <= 0L || tenureMonths <= 0) return 0L
        val principal = BigDecimal(principalPaise)
        if (annualRateBps <= 0L) {
            return principal.divide(BigDecimal(tenureMonths), 0, RoundingMode.HALF_UP).longValueExact()
        }

        return when (method) {
            LoanCalcMethod.FLAT_RATE -> {
                val years = BigDecimal(tenureMonths).divide(TWELVE, MC)
                val annualRate = BigDecimal(annualRateBps).divide(TEN_THOUSAND, MC)
                val totalInterest = principal.multiply(annualRate, MC).multiply(years, MC)
                principal.add(totalInterest)
                    .divide(BigDecimal(tenureMonths), 0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
            LoanCalcMethod.REDUCING_BALANCE -> {
                val monthlyRate = BigDecimal(annualRateBps).divide(TEN_THOUSAND, MC).divide(TWELVE, MC)
                val onePlusR = BigDecimal.ONE.add(monthlyRate, MC)
                val pow = onePlusR.pow(tenureMonths, MC)
                val numerator = principal.multiply(monthlyRate, MC).multiply(pow, MC)
                val denominator = pow.subtract(BigDecimal.ONE, MC)
                if (denominator <= BigDecimal.ZERO) return 0L
                numerator.divide(denominator, 0, RoundingMode.HALF_UP).longValueExact()
            }
        }
    }

    /**
     * Auto-calculates tenure in months when Principal, Rate, and EMI are provided.
     */
    fun calculateTenureMonths(
        principalPaise: Long,
        annualRateBps: Long,
        emiPaise: Long,
        method: LoanCalcMethod = LoanCalcMethod.REDUCING_BALANCE
    ): Int {
        if (principalPaise <= 0L || emiPaise <= 0L) return 12
        if (annualRateBps <= 0L) {
            return ceil(principalPaise.toDouble() / emiPaise.toDouble()).toInt().coerceIn(1, 480)
        }
        val r = (annualRateBps.toDouble() / 10000.0) / 12.0
        return when (method) {
            LoanCalcMethod.FLAT_RATE -> {
                val monthlyInterest = principalPaise.toDouble() * r
                val monthlyPrincipal = emiPaise.toDouble() - monthlyInterest
                if (monthlyPrincipal <= 0.0) 480
                else ceil(principalPaise.toDouble() / monthlyPrincipal).toInt().coerceIn(1, 480)
            }
            LoanCalcMethod.REDUCING_BALANCE -> {
                val monthlyInterest = principalPaise.toDouble() * r
                if (emiPaise.toDouble() <= monthlyInterest) 480
                else {
                    val ratio = emiPaise.toDouble() / (emiPaise.toDouble() - monthlyInterest)
                    ceil(ln(ratio) / ln(1.0 + r)).toInt().coerceIn(1, 480)
                }
            }
        }
    }

    fun evaluateLoan(
        loan: LoanRecord,
        allPayments: List<EmiPaymentRecord>,
        asOfDateMillis: Long = System.currentTimeMillis()
    ): LoanValuation {
        val payments = allPayments
            .filter { it.loanId == loan.id }
            .sortedWith(compareBy<EmiPaymentRecord> { it.emiNumber }.thenBy { it.paymentDateMillis })

        val method = LoanCalcMethod.fromRaw(loan.calculationMethod)
        val regularByEmiNum = payments
            .filter { it.emiNumber > 0L }
            .groupBy { it.emiNumber.toInt() }
        val extraPrepayments = payments
            .filter { it.paymentType == EmiPaymentType.EXTRA_PRINCIPAL.name || it.paymentType == EmiPaymentType.FORECLOSURE.name }
        val foreclosed = LoanStatus.fromRaw(loan.status) == LoanStatus.FORECLOSED ||
            payments.any { it.paymentType == EmiPaymentType.FORECLOSURE.name }

        val todayStart = FinanceDateUtils.startOfDay(asOfDateMillis)
        val todayEnd = FinanceDateUtils.endOfDay(asOfDateMillis)

        var balance = BigDecimal(loan.originalPrincipalPaise)
        var principalRepaidTotal = 0L
        var interestPaidTotal = 0L
        var remainingInterestEstimate = 0L
        val schedule = mutableListOf<LoanAmortizationRow>()

        val monthlyRate = BigDecimal(loan.interestRateBps).divide(TEN_THOUSAND, MC).divide(TWELVE, MC)
        val flatMonthlyInterest = BigDecimal(loan.originalPrincipalPaise).multiply(monthlyRate, MC)
            .setScale(0, RoundingMode.HALF_UP)

        val baseEmi = if (loan.emiAmountPaise > 0L) loan.emiAmountPaise
        else calculateEmiPaise(loan.originalPrincipalPaise, loan.interestRateBps, loan.tenureMonths.toInt(), method)

        var maxRows = loan.tenureMonths.toInt().coerceIn(1, 480)
        var emiNum = 1
        var appliedExtraIds = mutableSetOf<String>()

        while (emiNum <= maxRows && balance > BigDecimal.ZERO) {
            val dueDate = FinanceDateUtils.addMonths(
                loan.emiStartDateMillis,
                emiNum - 1,
                loan.emiDueDay.toInt()
            )

            // Apply any extra principal prepayments occurring on or before this EMI date
            for (extra in extraPrepayments) {
                if (extra.id !in appliedExtraIds && extra.paymentDateMillis <= dueDate) {
                    appliedExtraIds.add(extra.id)
                    val pDec = BigDecimal(extra.principalComponentPaise.coerceAtMost(balance.longValueExact()))
                    balance = balance.subtract(pDec).max(BigDecimal.ZERO)
                    principalRepaidTotal += pDec.longValueExact()
                    interestPaidTotal += extra.interestComponentPaise
                }
            }

            if (balance <= BigDecimal.ZERO) {
                schedule.add(
                    LoanAmortizationRow(
                        emiNumber = emiNum,
                        dueDateMillis = dueDate,
                        emiAmountPaise = 0L,
                        principalComponentPaise = 0L,
                        interestComponentPaise = 0L,
                        remainingPrincipalPaise = 0L,
                        paidAmountPaise = 0L,
                        lateFeePaise = 0L,
                        status = EmiScheduleStatus.PREPAID
                    )
                )
                break
            }

            val scheduledInterest = when (method) {
                LoanCalcMethod.FLAT_RATE -> flatMonthlyInterest
                LoanCalcMethod.REDUCING_BALANCE -> balance.multiply(monthlyRate, MC).setScale(0, RoundingMode.HALF_UP)
            }

            val isFinalScheduled = emiNum == maxRows
            val rawPrincipal = BigDecimal(baseEmi).subtract(scheduledInterest).max(BigDecimal.ZERO)
            val scheduledPrincipal = if (rawPrincipal >= balance || isFinalScheduled) {
                balance
            } else {
                rawPrincipal
            }
            val scheduledEmi = scheduledPrincipal.add(scheduledInterest).longValueExact()

            val recordedForRow = regularByEmiNum[emiNum].orEmpty()
            val paidSum = recordedForRow.sumOf { it.amountPaidPaise }
            val lateFeeSum = recordedForRow.sumOf { it.lateFeePaise }
            val hasSkipped = recordedForRow.any { it.paymentType == EmiPaymentType.SKIPPED.name }

            val status: EmiScheduleStatus
            val actualPrincipalReduced: BigDecimal
            val actualInterestForRow: Long

            when {
                foreclosed && recordedForRow.isEmpty() -> {
                    status = EmiScheduleStatus.PREPAID
                    actualPrincipalReduced = BigDecimal.ZERO
                    actualInterestForRow = 0L
                }
                hasSkipped && paidSum == 0L -> {
                    status = EmiScheduleStatus.SKIPPED
                    actualPrincipalReduced = BigDecimal.ZERO
                    actualInterestForRow = 0L
                    remainingInterestEstimate += scheduledInterest.longValueExact()
                }
                recordedForRow.isNotEmpty() -> {
                    val recPrincipal = recordedForRow.sumOf { it.principalComponentPaise }
                    val recInterest = recordedForRow.sumOf { it.interestComponentPaise }
                    actualPrincipalReduced = BigDecimal(recPrincipal).min(balance)
                    actualInterestForRow = recInterest
                    principalRepaidTotal += actualPrincipalReduced.longValueExact()
                    interestPaidTotal += actualInterestForRow
                    status = if (paidSum + 100L >= scheduledEmi || actualPrincipalReduced >= balance) {
                        EmiScheduleStatus.PAID
                    } else {
                        EmiScheduleStatus.PARTIALLY_PAID
                    }
                }
                else -> {
                    status = when {
                        dueDate in todayStart..todayEnd -> EmiScheduleStatus.DUE_TODAY
                        dueDate < todayStart -> EmiScheduleStatus.OVERDUE
                        else -> EmiScheduleStatus.UPCOMING
                    }
                    actualPrincipalReduced = scheduledPrincipal
                    actualInterestForRow = scheduledInterest.longValueExact()
                    remainingInterestEstimate += actualInterestForRow
                }
            }

            balance = balance.subtract(actualPrincipalReduced).max(BigDecimal.ZERO)

            schedule.add(
                LoanAmortizationRow(
                    emiNumber = emiNum,
                    dueDateMillis = dueDate,
                    emiAmountPaise = scheduledEmi,
                    principalComponentPaise = scheduledPrincipal.longValueExact(),
                    interestComponentPaise = scheduledInterest.longValueExact(),
                    remainingPrincipalPaise = balance.longValueExact(),
                    paidAmountPaise = paidSum,
                    lateFeePaise = lateFeeSum,
                    status = status
                )
            )

            // If unpaid/skipped pushed balance beyond original tenure, allow up to 60 extra rows safely
            if (emiNum == maxRows && balance > BigDecimal.ZERO && maxRows < loan.tenureMonths.toInt() + 60 && !foreclosed) {
                maxRows += 1
            }
            emiNum++
        }

        // Apply any remaining extra prepayments dated after the final EMI loop
        for (extra in extraPrepayments) {
            if (extra.id !in appliedExtraIds) {
                appliedExtraIds.add(extra.id)
                principalRepaidTotal += extra.principalComponentPaise
                interestPaidTotal += extra.interestComponentPaise
            }
        }

        val principalOutstanding = if (foreclosed || LoanStatus.fromRaw(loan.status) == LoanStatus.CLOSED) {
            0L
        } else {
            (loan.originalPrincipalPaise - principalRepaidTotal).coerceAtLeast(0L)
        }

        if (principalOutstanding == 0L) {
            remainingInterestEstimate = 0L
        }

        val paidCount = schedule.count { it.status == EmiScheduleStatus.PAID || it.status == EmiScheduleStatus.PREPAID }
        val unpaidRows = schedule.filter {
            it.status == EmiScheduleStatus.UPCOMING ||
                it.status == EmiScheduleStatus.DUE_TODAY ||
                it.status == EmiScheduleStatus.OVERDUE ||
                it.status == EmiScheduleStatus.PARTIALLY_PAID ||
                it.status == EmiScheduleStatus.SKIPPED
        }
        val overdueCount = schedule.count { it.status == EmiScheduleStatus.OVERDUE || it.status == EmiScheduleStatus.SKIPPED }
        val nextEmiDate = if (principalOutstanding <= 0L) null else unpaidRows.firstOrNull()?.dueDateMillis
        val endDate = schedule.lastOrNull()?.dueDateMillis
            ?: FinanceDateUtils.addMonths(loan.emiStartDateMillis, (loan.tenureMonths.toInt() - 1).coerceAtLeast(0))

        val completionPercent = if (loan.originalPrincipalPaise <= 0L) 100f
        else ((principalRepaidTotal.toFloat() / loan.originalPrincipalPaise.toFloat()) * 100f).coerceIn(0f, 100f)

        val totalPayable = loan.originalPrincipalPaise + interestPaidTotal + remainingInterestEstimate +
            loan.processingFeePaise + loan.otherChargesPaise

        return LoanValuation(
            loan = loan,
            originalPrincipalPaise = loan.originalPrincipalPaise,
            principalRepaidPaise = principalRepaidTotal.coerceAtMost(loan.originalPrincipalPaise),
            principalOutstandingPaise = principalOutstanding,
            interestPaidPaise = interestPaidTotal,
            remainingInterestEstimatePaise = remainingInterestEstimate,
            totalPayablePaise = totalPayable,
            currentEmiPaise = baseEmi,
            paidEmisCount = paidCount,
            remainingTenureMonths = if (principalOutstanding <= 0L) 0 else unpaidRows.size,
            nextEmiDateMillis = nextEmiDate,
            projectedEndDateMillis = endDate,
            completionPercent = completionPercent,
            schedule = schedule,
            overdueCount = overdueCount
        )
    }

    /**
     * Estimates total interest saved and months reduced if the user makes an immediate lump-sum
     * prepayment of [prepayAmountPaise] against [valuation].
     */
    fun estimatePrepaymentSavings(
        valuation: LoanValuation,
        prepayAmountPaise: Long
    ): Pair<Long, Int> {
        if (prepayAmountPaise <= 0L || valuation.principalOutstandingPaise <= 0L) return 0L to 0
        val currentRemInterest = valuation.remainingInterestEstimatePaise
        val newPrincipal = (valuation.principalOutstandingPaise - prepayAmountPaise).coerceAtLeast(0L)
        if (newPrincipal == 0L) {
            return currentRemInterest to valuation.remainingTenureMonths
        }

        val monthlyRate = BigDecimal(valuation.loan.interestRateBps)
            .divide(TEN_THOUSAND, MC)
            .divide(TWELVE, MC)
        val emi = BigDecimal(valuation.currentEmiPaise)
        var bal = BigDecimal(newPrincipal)
        var newInterest = BigDecimal.ZERO
        var months = 0

        while (bal > BigDecimal.ZERO && months < 480) {
            val interest = bal.multiply(monthlyRate, MC).setScale(0, RoundingMode.HALF_UP)
            val principalPay = emi.subtract(interest)
            if (principalPay <= BigDecimal.ZERO) break
            val actualPrincipal = principalPay.min(bal)
            bal = bal.subtract(actualPrincipal).max(BigDecimal.ZERO)
            newInterest = newInterest.add(interest)
            months++
        }

        val savedInterest = (currentRemInterest - newInterest.longValueExact()).coerceAtLeast(0L)
        val monthsSaved = (valuation.remainingTenureMonths - months).coerceAtLeast(0)
        return savedInterest to monthsSaved
    }
}
